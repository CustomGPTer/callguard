// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.callguard.data.CallRecord
import uk.jj.callguard.data.Direction
import uk.jj.callguard.data.Line
import uk.jj.callguard.data.Settings
import uk.jj.callguard.data.Source
import uk.jj.callguard.data.Store
import uk.jj.callguard.data.Trusted
import uk.jj.callguard.data.Vault
import uk.jj.callguard.data.Words
import uk.jj.callguard.logic.Flags
import uk.jj.callguard.report.Report
import uk.jj.callguard.speech.Resampler
import uk.jj.callguard.speech.Tidy
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlin.math.PI
import kotlin.math.sin

val scamLines = listOf(
    Line(0, 4000, "Hello, this is Daniel from the fraud team at your bank."),
    Line(4000, 9000, "We've seen suspicious activity and your account has been compromised."),
    Line(9000, 15000, "You need to move your money to a safe account right now."),
    Line(15000, 20000, "Please read me the code we sent to your phone."),
    Line(20000, 24000, "And don't tell anyone, not even the staff at your branch."),
    Line(24000, 27000, "Are you fine to do that?"),
)

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class Stage2Test {

    @Test fun findsScamTalk() {
        val hits = Flags.find(scamLines)
        val phrases = hits.map { it.phrase }
        assertTrue("fraud team" in phrases); assertTrue("safe account" in phrases); assertTrue("move your money" in phrases)
        assertTrue("right now" in phrases); assertTrue("the code we sent" in phrases); assertTrue("don't tell anyone" in phrases)
        assertTrue("suspicious activity" in phrases); assertTrue("account has been compromised" in phrases)
        assertFalse(phrases.any { it == "fine" })
        // "don't tell anyone" wins over the shorter "don't tell your"; no overlaps within a line.
        hits.groupBy { it.lineIndex }.values.forEach { hs -> val s = hs.sortedBy { it.start }; s.zipWithNext().forEach { (a, b) -> assertTrue(a.end <= b.start) } }
        val groups = Flags.summary(hits).map { it.first.key }
        assertTrue(groups.containsAll(listOf("bank", "codes", "rush", "secret")))
    }

    @Test fun wholeWordsAndOwnWords() {
        assertTrue(Flags.find(listOf(Line(0, 1, "I was arrested? No, I'm a courtier."))).isEmpty())
        val mine = Flags.find(listOf(Line(0, 1, "This is Barclays calling about your card.")), listOf("Barclays"))
        assertEquals(listOf("barclays"), mine.map { it.phrase }); assertEquals(Flags.MINE, mine[0].group)
        assertTrue(Flags.find(listOf(Line(0, 1, "Don’t tell anyone about this"))).any { it.phrase == "don't tell anyone" })
    }

    @Test fun tidiesTranscript() {
        assertEquals("", Tidy.text(" [MUSIC] ")); assertEquals("", Tidy.text("(phone ringing)")); assertEquals("", Tidy.text(" ... "))
        assertEquals("Hello there.", Tidy.text("  Hello   there. "))
        val m = Tidy.merge(listOf(Line(0, 1000, "Hello."), Line(1100, 3000, "This is the bank calling about your account."), Line(9000, 12000, "Another, much later, separate sentence here.")))
        assertEquals(2, m.size); assertEquals("Hello. This is the bank calling about your account.", m[0].text); assertEquals(0, m[0].startMs)
    }

    @Test fun resamplesToSixteenKhzMono() {
        // One second of 440 Hz stereo at 44.1 kHz becomes one second at 16 kHz.
        val r = Resampler(60_000)
        val n = 44_100
        val st = ShortArray(n * 2) { i -> (10_000 * sin(2 * PI * 440 * (i / 2) / 44_100.0)).toInt().toShort() }
        r.add(st.copyOfRange(0, 30_000), 2, 44_100); r.add(st.copyOfRange(30_000, st.size), 2, 44_100)
        val out = r.result()
        assertTrue("got ${out.size}", out.size in 15_990..16_010)
        // Still a 440 Hz wave: about 880 zero crossings a second.
        val crossings = out.toList().zipWithNext().count { (a, b) -> (a < 0) != (b < 0) }
        assertTrue("crossings $crossings", crossings in 860..900)
        // 8 kHz mono doubles up.
        val r2 = Resampler(60_000); r2.add(ShortArray(8_000) { 100 }, 1, 8_000)
        assertTrue(r2.result().size in 15_990..16_010)
        // Stops at the limit.
        val r3 = Resampler(1_000); r3.add(ShortArray(48_000), 1, 16_000)
        assertEquals(16_000, r3.result().size)
    }

    @Test fun keepsTranscriptAndTrustedPeople() {
        val f = File(Files.createTempDirectory("s").toFile(), "callguard.dat")
        val a = Store(f, TestAes())
        a.updateSettings { it.copy(trusted = listOf(Trusted("Sarah Jones", "07700900111", "sarah@example.com")), myWords = listOf("barclays"), reportName = "Margaret Jones", writeDown = false) }
        a.addCall(CallRecord(5, 1000, 27_000, "02079460000", direction = Direction.IN, source = Source.PHONE, file = "x", sha256 = "ab", size = 1, words = Words.DONE, transcript = scamLines))
        a.flush()
        val b = Store(f, TestAes())
        assertEquals("Sarah Jones", b.settings.value.trusted[0].name)
        assertEquals(listOf("barclays"), b.settings.value.myWords)
        assertEquals(false, b.settings.value.writeDown)
        assertEquals(Words.DONE, b.calls.value[0].words)
        assertEquals(scamLines, b.calls.value[0].transcript)
        // Calls kept before this version are waiting to be written down.
        assertEquals(Words.WAITING, CallRecord.fromJson(org.json.JSONObject("""{"id":1,"time":1,"file":"f"}""")).words)
    }

    @Test fun evidencePack() {
        val dir = Files.createTempDirectory("v").toFile()
        val v = Vault(File(dir, "vault"), TestAes())
        val audio = ByteArray(50_000) { (it % 97).toByte() }
        val put = v.put(ByteArrayInputStream(audio))
        val c = CallRecord(7, 1796382000000L, 27_000, "02079460000", direction = Direction.IN, source = Source.PHONE, file = put.file, sha256 = put.sha256, size = put.size,
            original = "Call recording 02079460000_261204_110000.m4a", scam = true, note = "Said to move savings.", words = Words.DONE, transcript = scamLines, capture = "Samsung call recorder")
        // Robolectric has no PDF writer, so draw the same pages onto pictures to check them by eye.
        File("build/shots").mkdirs()
        var bmp: android.graphics.Bitmap? = null; var pages = 0
        Report.draw(c, Settings(reportName = "Margaret Jones"), 1796385600000L,
            newPage = { n -> pages = n; bmp = android.graphics.Bitmap.createBitmap(595 * 2, 842 * 2, android.graphics.Bitmap.Config.ARGB_8888); android.graphics.Canvas(bmp!!).apply { scale(2f, 2f) } },
            endPage = { File("build/shots/40_report_page$pages.png").outputStream().use { bmp!!.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } })
        assertTrue(pages >= 1)
        val out = ByteArrayOutputStream()
        Report.pack(c, Settings(), 1796385600000L, v, out, pdf = "%PDF-1.4 test".toByteArray())
        val names = ArrayList<String>(); var gotAudio = ByteArray(0); var prints = ""
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                names += e.name
                val b = z.readBytes()
                if (e.name.endsWith(".m4a")) gotAudio = b
                if (e.name == "Fingerprints.txt") prints = String(b)
            }
        }
        assertEquals(4, names.size)
        assertTrue(gotAudio.contentEquals(audio))
        assertTrue(prints.contains(Vault.hex(MessageDigest.getInstance("SHA-256").digest(audio)) + "\r\n  (recorded when the call was kept: ${put.sha256} - matches)"))
    }
}
