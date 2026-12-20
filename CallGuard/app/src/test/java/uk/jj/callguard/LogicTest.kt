// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard

import android.Manifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.jj.callguard.capture.Fix
import uk.jj.callguard.capture.Health
import uk.jj.callguard.data.AesSealer
import uk.jj.callguard.data.CallRecord
import uk.jj.callguard.data.Direction
import uk.jj.callguard.data.RecordRule
import uk.jj.callguard.data.Sealer
import uk.jj.callguard.data.Settings
import uk.jj.callguard.data.Source
import uk.jj.callguard.data.Store
import uk.jj.callguard.data.Vault
import uk.jj.callguard.logic.FileNames
import uk.jj.callguard.logic.Format
import uk.jj.callguard.logic.Rules
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.time.ZoneId
import javax.crypto.KeyGenerator

class PlainSealer : Sealer {
    override fun seal(plain: ByteArray) = plain
    override fun open(sealed: ByteArray) = sealed
}

/** Real AES-GCM with a key held in memory, standing in for the phone's Keystore. */
class TestAes : AesSealer({ key }) {
    companion object { val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey() }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LogicTest {
    private val uk = ZoneId.of("Europe/London")

    @Test fun samsungNames() {
        val a = FileNames.parse("Call recording Mum_241204_113522.m4a", uk)
        assertEquals("Mum", a.who); assertEquals("", a.number)
        assertEquals(Format.exact(a.time!!, uk), "4 December 2024 at 11:35:22 (GMT)")
        val b = FileNames.parse("Call recording 07700 900123_261203_090501.m4a", uk)
        assertEquals("07700900123", b.number)
        val c = FileNames.parse("07700900123_261203_090501.m4a", uk)
        assertEquals("07700900123", c.number)
        val d = FileNames.parse("Call recording +447700900123_260715_140000.m4a", uk)
        assertEquals("+447700900123", d.number)
        assertEquals("15 July 2026 at 14:00:00 (UTC+01:00)", Format.exact(d.time!!, uk))
    }

    @Test fun otherPhonesNames() {
        val x = FileNames.parse("Bank(03001232040)_20261204101500.mp3", uk)
        assertEquals("Bank", x.who); assertEquals("03001232040", x.number); assertTrue(x.time != null)
        val y = FileNames.parse("call_20261204_101500_07700900123.amr", uk)
        assertTrue(y.time != null)
        val z = FileNames.parse("Unknown caller.m4a", uk)
        assertNull(z.time); assertEquals("Unknown caller", z.who)
        assertTrue(FileNames.isAudio("a.M4A")); assertFalse(FileNames.isAudio("a.jpg"))
    }

    @Test fun keepRules() {
        assertTrue(Rules.keep(RecordRule.UNKNOWN, known = false, askedToKeep = false))
        assertFalse(Rules.keep(RecordRule.UNKNOWN, known = true, askedToKeep = false))
        assertTrue(Rules.keep(RecordRule.UNKNOWN, known = true, askedToKeep = true))
        assertTrue(Rules.keep(RecordRule.ALL, known = true, askedToKeep = false))
        assertFalse(Rules.keep(RecordRule.MANUAL, known = false, askedToKeep = false))
        assertTrue(Rules.keep(RecordRule.MANUAL, known = true, askedToKeep = true))
        assertFalse(Rules.startOnConnect(RecordRule.MANUAL)); assertTrue(Rules.startOnConnect(RecordRule.UNKNOWN))
    }

    @Test fun numbers() {
        assertTrue(Rules.sameNumber("+44 7700 900123", "07700900123"))
        assertTrue(Rules.sameNumber("447700900123", "07700 900 123"))
        assertFalse(Rules.sameNumber("07700900123", "07700900124"))
        assertFalse(Rules.sameNumber("", ""))
        assertEquals("07700 900123", Format.number("+447700900123"))
        assertEquals("020 7946 0000", Format.number("02079460000"))
        assertEquals("0161 496 0000", Format.number("01614960000"))
        assertEquals("0300 123 2040", Format.number("03001232040"))
        assertEquals("Hidden number", Format.number(""))
    }

    @Test fun formats() {
        assertEquals("4 min 12 sec", Format.duration(252_000))
        assertEquals("45 sec", Format.duration(45_400))
        assertEquals("1h 2m", Format.duration(3_725_000))
        assertEquals("4:12", Format.clockTime(252_000))
        assertEquals("1:02:05", Format.clockTime(3_725_000))
        assertEquals("0123abcd 4567ef01", Format.fingerprint("0123abcd4567ef01"))
        assertEquals("2.5 MB", Format.size(2_500_000))
    }

    @Test fun vaultLocksAndFingerprints() {
        val dir = Files.createTempDirectory("v").toFile()
        val v = Vault(dir, TestAes())
        val audio = ByteArray(700_000) { (it * 31 % 251).toByte() }  // spans three chunks
        val put = v.put(ByteArrayInputStream(audio), "a")
        val expected = Vault.hex(MessageDigest.getInstance("SHA-256").digest(audio))
        assertEquals(expected, put.sha256)
        assertEquals(audio.size.toLong(), put.size)
        // The file on disk is not the audio.
        val raw = File(dir, put.file).readBytes()
        assertFalse(String(raw, Charsets.ISO_8859_1).contains(String(audio.copyOfRange(1000, 1064), Charsets.ISO_8859_1)))
        val out = ByteArrayOutputStream()
        assertEquals(expected, v.open(put.file, out))
        assertTrue(out.toByteArray().contentEquals(audio))
        assertEquals(expected, v.fingerprint(put.file))
        // Tampering is caught.
        raw[raw.size - 5] = (raw[raw.size - 5] + 1).toByte()
        File(dir, put.file).writeBytes(raw)
        assertTrue(runCatching { v.fingerprint(put.file) }.isFailure)
        // Exact multiple of the chunk size, and empty.
        val even = ByteArray(256 * 1024 * 2) { 7 }
        val p2 = v.put(ByteArrayInputStream(even), "b")
        assertEquals(even.size.toLong(), p2.size); assertEquals(Vault.hex(MessageDigest.getInstance("SHA-256").digest(even)), v.fingerprint(p2.file))
        val p3 = v.put(ByteArrayInputStream(ByteArray(0)), "c")
        assertEquals(0L, p3.size)
    }

    @Test fun storeKeepsEverything() {
        val f = File(Files.createTempDirectory("s").toFile(), "callguard.dat")
        val a = Store(f, TestAes())
        a.updateSettings { it.copy(onboarded = true, rule = RecordRule.ALL, pinHash = "h", pinSalt = "s") }
        a.addCall(CallRecord(1, 1000, 60_000, "07700900123", direction = Direction.IN, source = Source.PHONE, file = "x.cga", sha256 = "ab", size = 10, original = "o.m4a", note = "Said they were the bank"), "o.m4a|10")
        a.markSeen(listOf("p|1"))
        a.flush()
        val b = Store(f, TestAes())
        assertEquals(RecordRule.ALL, b.settings.value.rule)
        assertEquals(1, b.calls.value.size)
        assertEquals("Said they were the bank", b.calls.value[0].note)
        assertEquals(setOf("o.m4a|10", "p|1"), b.seen.value)
        assertTrue(f.readBytes()[0] == 'E'.code.toByte())
        assertFalse(String(f.readBytes()).contains("Said they were"))
    }

    @Test fun health() {
        val s = Settings(onboarded = true, useBuiltIn = true, usePhoneRecorder = false)
        val none = Health(emptySet(), keeperOn = false, sdk = 34)
        assertEquals(listOf(Fix.PERMISSIONS, Fix.KEEPER), none.problems(s).map { it.fix })
        val all = Health(setOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS), keeperOn = true, sdk = 34)
        assertTrue(all.ok(s))
        val samsung = Settings(onboarded = true, useBuiltIn = false, usePhoneRecorder = true)
        val sg = Health(setOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.READ_CONTACTS, Manifest.permission.READ_MEDIA_AUDIO), keeperOn = false, sdk = 34)
        assertEquals(listOf(Fix.PHONE_RECORDER), sg.problems(samsung).map { it.fix })
        assertTrue(sg.ok(samsung.copy(phoneRecorderConfirmed = true)))
    }
}
