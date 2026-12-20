// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.jj.callguard.data.Backup
import uk.jj.callguard.data.CallRecord
import uk.jj.callguard.data.Direction
import uk.jj.callguard.data.RecordRule
import uk.jj.callguard.data.Settings
import uk.jj.callguard.data.Source
import uk.jj.callguard.data.Trusted
import uk.jj.callguard.data.Vault
import uk.jj.callguard.data.Words
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Stage3Test {
    private fun vault() = Vault(Files.createTempDirectory("v").toFile(), TestAes())

    private fun made(): Triple<ByteArray, List<CallRecord>, ByteArray> {
        val v = vault()
        val big = ByteArray(700_000) { (it * 7 % 251).toByte() }
        val small = ByteArray(1234) { 3 }
        val a = v.put(ByteArrayInputStream(big)); val b = v.put(ByteArrayInputStream(small))
        val calls = listOf(
            CallRecord(1, 1000, 60_000, "02079460000", direction = Direction.IN, source = Source.PHONE, file = a.file, sha256 = a.sha256, size = a.size, scam = true, words = Words.DONE, transcript = scamLines, note = "Bank scam"),
            CallRecord(2, 2000, 10_000, "07700900123", source = Source.BUILTIN, file = b.file, sha256 = b.sha256, size = b.size),
        )
        val salt = Backup.newSalt(); val key = Backup.deriveKey("purple-cat-42", salt)
        val s = Settings(rule = RecordRule.ALL, myWords = listOf("barclays"), trusted = listOf(Trusted("Sarah", "07700900111")), reportName = "Margaret", pinHash = "secret")
        val out = ByteArrayOutputStream()
        Backup.write(out, key, salt, Backup.ITERATIONS, s, calls, v, 5000)
        return Triple(out.toByteArray(), calls, big)
    }

    @Test fun roundTrip() {
        val (file, calls, big) = made()
        assertTrue(!String(file, Charsets.ISO_8859_1).contains("Bank scam"))
        val v2 = vault(); val got = ArrayList<CallRecord>(); var id = 100L
        val r = Backup.restore(ByteArrayInputStream(file), "purple-cat-42", emptyList(), v2, Files.createTempDirectory("t").toFile(), { id++ }) { got += it }
        assertEquals(2, r.added); assertEquals(0, r.skipped)
        val c = got.first { it.number == "02079460000" }
        assertEquals("Bank scam", c.note); assertEquals(scamLines, c.transcript); assertTrue(c.scam)
        val out = ByteArrayOutputStream(); assertEquals(calls[0].sha256, v2.open(c.file, out)); assertTrue(out.toByteArray().contentEquals(big))
        // Restoring again onto a phone that has them adds nothing.
        val again = Backup.restore(ByteArrayInputStream(file), "purple-cat-42", got, v2, Files.createTempDirectory("t").toFile(), { id++ }) { }
        assertEquals(0, again.added); assertEquals(2, again.skipped)
        // Settings travel, but not the lock.
        val merged = Backup.mergeSettings(Settings(pinHash = "mine"), r.settings)
        assertEquals(RecordRule.ALL, merged.rule); assertEquals(listOf("barclays"), merged.myWords); assertEquals("Sarah", merged.trusted[0].name)
        assertEquals("mine", merged.pinHash); assertEquals("Margaret", merged.reportName)
    }

    @Test fun wrongPasswordAndDamage() {
        val (file, _, _) = made()
        val t = Files.createTempDirectory("t").toFile()
        assertTrue(runCatching { Backup.restore(ByteArrayInputStream(file), "wrong-password", emptyList(), vault(), t, { 1 }) { } }.exceptionOrNull() is Backup.WrongPassword)
        assertTrue(runCatching { Backup.restore(ByteArrayInputStream(file.copyOf(file.size - 300_000)), "purple-cat-42", emptyList(), vault(), t, { 1 }) { } }.exceptionOrNull() is Backup.NotABackup)
        assertTrue(runCatching { Backup.restore(ByteArrayInputStream("hello".toByteArray()), "x", emptyList(), vault(), t, { 1 }) { } }.exceptionOrNull() is Backup.NotABackup)
        val bad = file.copyOf(); bad[bad.size - 100] = (bad[bad.size - 100] + 1).toByte()
        assertTrue(runCatching { Backup.restore(ByteArrayInputStream(bad), "purple-cat-42", emptyList(), vault(), t, { 1 }) { } }.isFailure)
    }

    @Test fun names() {
        assertEquals("CallGuard-backup-2026-12-04.dat", Backup.fileName("CallGuard", LocalDate.of(2026, 12, 4)))
        assertEquals("Notes-backup-2026-12-04.dat", Backup.fileName("Notes", LocalDate.of(2026, 12, 4)))
        val names = (1..6).map { "Notes-backup-2026-12-0$it.dat" } + "other.txt"
        assertEquals(listOf("Notes-backup-2026-12-01.dat", "Notes-backup-2026-12-02.dat", "Notes-backup-2026-12-03.dat"), Backup.toPrune(names))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReviewTest {
    @Test fun stretchesCoverEverythingOnce() {
        val rate = 16_000; val slice = 120 * rate; val size = 7 * 60 * rate + 1234
        var at = 0; val covered = ArrayList<Pair<Int, Int>>()
        while (at < size) { val (from, n) = uk.jj.callguard.speech.Stretch.next(at, size, slice, rate); assertTrue(from <= at); covered += from to n; at = from + n }
        assertEquals(size, at)
        assertEquals(0, covered[0].first)
        covered.zipWithNext().forEach { (a, b) -> assertEquals(a.first + a.second - rate, b.first) }
        // Resuming from a saved point starts a second early.
        assertEquals(120 * rate - rate, uk.jj.callguard.speech.Stretch.next(120 * rate, size, slice, rate).first)
        assertTrue(uk.jj.callguard.speech.Stretch.isNew(0, 0)); assertTrue(uk.jj.callguard.speech.Stretch.isNew(119_800, 120_000))
        assertTrue(!uk.jj.callguard.speech.Stretch.isNew(119_500, 120_000))
    }

    @Test fun resamplerSizedFromLength() {
        val r = uk.jj.callguard.speech.Resampler(60 * 60_000L, 32_000)
        r.add(ShortArray(48_000) { 1 }, 1, 48_000); r.add(ShortArray(48_000) { 1 }, 1, 48_000)
        val (d, n) = r.raw(); assertTrue(n in 31_990..32_010); assertTrue(d.size >= n)
    }

    @Test fun oddCharactersDontShiftHighlights() {
        val line = uk.jj.callguard.data.Line(0, 1, "İstanbul bank: move your money to a SAFE ACCOUNT now")
        val hits = uk.jj.callguard.logic.Flags.find(listOf(line))
        for (h in hits) assertEquals(h.phrase, line.text.substring(h.start, h.end).lowercase())
        assertTrue(hits.any { it.phrase == "safe account" })
    }

    @Test fun manualModeNeedsNotifications() {
        val s = Settings(onboarded = true, useBuiltIn = true, usePhoneRecorder = false, rule = RecordRule.MANUAL)
        val base = setOf(android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.READ_PHONE_STATE, android.Manifest.permission.READ_CALL_LOG, android.Manifest.permission.READ_CONTACTS)
        assertTrue(!uk.jj.callguard.capture.Health(base, true, 34).ok(s))
        assertTrue(uk.jj.callguard.capture.Health(base + android.Manifest.permission.POST_NOTIFICATIONS, true, 34).ok(s))
        assertTrue(uk.jj.callguard.capture.Health(base, true, 34).ok(s.copy(rule = RecordRule.UNKNOWN)))
        // A failed recording shows until dismissed or the next good one.
        assertEquals(uk.jj.callguard.capture.Fix.CAPTURE, uk.jj.callguard.capture.Health(base, true, 34).problems(s.copy(rule = RecordRule.UNKNOWN, captureProblem = "x")).single().fix)
    }

    @Test fun oldSavedCallsStillLoad() {
        val c = CallRecord.fromJson(org.json.JSONObject("""{"id":1,"time":1,"file":"f","words":"WORKING"}"""))
        assertEquals(Words.WORKING, c.words); assertEquals(0L, c.wordsAt)
        assertEquals("", Settings.fromJson(org.json.JSONObject("{}")).captureProblem)
    }

    @Test fun samsungSetupsMoveToSilentRecorder() {
        val old = org.json.JSONObject().put("onboarded", true).put("usePhoneRecorder", true).put("useBuiltIn", false)
        val m = Settings.fromJson(old)
        assertTrue(m.useBuiltIn); assertTrue(!m.usePhoneRecorder); assertEquals(2, m.schema)
        // Someone who chose both, or set up after this change, is left alone.
        val both = Settings.fromJson(org.json.JSONObject().put("onboarded", true).put("usePhoneRecorder", true).put("useBuiltIn", true))
        assertTrue(both.usePhoneRecorder && both.useBuiltIn)
        val now = Settings.fromJson(Settings(onboarded = true, usePhoneRecorder = true, useBuiltIn = false).toJson())
        assertTrue(now.usePhoneRecorder && !now.useBuiltIn)
        assertTrue(!Settings().usePhoneRecorder && Settings().useBuiltIn)
    }
}
