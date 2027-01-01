// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.report

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.text.style.StyleSpan
import uk.jj.callguard.Shown
import uk.jj.callguard.Str
import uk.jj.callguard.data.CallRecord
import uk.jj.callguard.data.Settings
import uk.jj.callguard.data.Vault
import uk.jj.callguard.logic.Flags
import uk.jj.callguard.logic.Format
import uk.jj.callguard.logic.Heard
import uk.jj.callguard.logic.Help
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * The evidence report (A4 PDF) and the evidence pack (a zip of the report, the original recording and
 * a fingerprints file). Made on the phone; only leaves it if the person shares it.
 * Always in English, whatever language the app is shown in: it is for Report Fraud, the police and banks in the UK.
 */
object Report {

    private const val W = 595   // A4 at 72 dpi
    private const val H = 842
    private const val M = 48

    fun baseName(c: CallRecord) = "Call evidence " + java.text.SimpleDateFormat("yyyy-MM-dd HHmm", java.util.Locale.UK).format(c.time)

    /** Draws the report. [now] is when it was made. */
    fun pdf(c: CallRecord, s: Settings, now: Long): ByteArray {
        val doc = PdfDocument()
        var page: PdfDocument.Page? = null
        draw(c, s, now, newPage = { n -> page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, n).create()); page!!.canvas }, endPage = { page?.let { doc.finishPage(it) }; page = null })
        val out = ByteArrayOutputStream()
        doc.writeTo(out); doc.close()
        return out.toByteArray()
    }

    /** Lays the report out onto pages that [newPage] supplies (A4 at 72 dpi), calling [endPage] as each fills. */
    fun draw(c: CallRecord, s: Settings, now: Long, newPage: (Int) -> android.graphics.Canvas, endPage: () -> Unit) = Str.inEnglish {
        val w = Writer(newPage, endPage)
        w.title("Call evidence report")
        w.small("Made ${Format.exact(now)}${if (s.reportName.isNotBlank()) " for ${s.reportName}" else ""} with CallGuard, an app that keeps a locked copy of calls on the phone of the person who received or made them.")
        w.gap(14)

        w.heading("The call")
        w.fact("Number", if (c.number.isBlank()) "Hidden number" else Format.number(c.number))
        if (c.name.isNotBlank()) w.fact("Name in contacts", c.name)
        w.fact("Direction", c.direction.label)
        w.fact("Started", Format.exact(c.time))
        w.fact("Length", Format.duration(c.durationMs))
        w.fact("Marked as a scam", if (c.scam) "Yes" else "No")
        w.gap(10)

        w.heading("The recording")
        w.fact("Recorded by", c.source.label + if (c.capture.isNotBlank() && c.capture != c.source.label) " (${c.capture})" else "")
        when (Shown.heard(c.capture)) {
            Heard.OFF -> w.small("The phone's speaker was off during this call, so the recording may hold only the voice of the person using this phone.")
            Heard.HEADSET -> w.small("This call went through earphones, a headset or Bluetooth, so the recording may hold only the voice of the person using this phone.")
            Heard.PART -> w.small("The phone's speaker was off for part of this call, so some of what the other person said may be missing.")
            else -> {}
        }
        if (c.original.isNotBlank()) w.fact("Original file name", c.original)
        w.fact("Kept by CallGuard", Format.exact(c.addedAt))
        w.fact("Size", Format.size(c.size))
        w.fact("SHA-256 fingerprint", Format.fingerprint(c.sha256), mono = true)
        w.small("The fingerprint was taken from the audio as it was captured, before it was locked on the phone. Anyone can check the attached recording against it (for example with \"certutil -hashfile <file> SHA256\" on Windows or \"shasum -a 256 <file>\" on a Mac). If even one second had been changed, the fingerprint would be completely different.")
        w.gap(10)

        if (c.note.isNotBlank()) {
            w.heading("Notes made by the person")
            w.body(c.note)
            w.gap(10)
        }

        val hits = Flags.find(c.transcript, s.myWords)
        when (Flags.level(hits)) {
            Flags.Level.SCAM -> {
                w.heading("Warning signs heard")
                for ((g, phrases) in Flags.summary(hits)) {
                    w.bodyBold(g.title)
                    w.body("Heard: " + phrases.joinToString(", ") { "\"$it\"" } + ". " + g.why)
                }
                w.gap(10)
            }
            Flags.Level.CHECK -> {
                w.heading("Words worth checking")
                w.body("Heard: " + hits.map { it.phrase }.distinct().joinToString(", ") { "\"$it\"" } + ". Scammers use these words, but so do ordinary callers, so on their own they don't show this call was a scam.")
                w.gap(10)
            }
            Flags.Level.NONE -> {}
        }

        w.heading("What was said")
        if (c.transcript.isEmpty()) w.body("Not written down.")
        else {
            w.small("Written down automatically on the phone. It may contain mistakes; the recording is the true record.")
            w.gap(4)
            val byLine = hits.groupBy { it.lineIndex }
            c.transcript.forEachIndexed { i, line ->
                val sb = SpannableStringBuilder(Format.clockTime(line.startMs) + "   " + line.text)
                val off = Format.clockTime(line.startMs).length + 3
                sb.setSpan(StyleSpan(Typeface.BOLD), 0, off - 3, 0)
                byLine[i]?.forEach { h -> sb.setSpan(BackgroundColorSpan(0xFFFFE08A.toInt()), off + h.start, off + h.end, 0) }
                w.spanned(sb)
            }
        }
        w.gap(14)
        w.heading("Where to report a scam (UK)")
        Help.all.filter { it.number != "999" }.forEach { w.body("${it.name.substringBefore(" (")}: ${if (it.number.length <= 4) it.number else Format.number(it.number)}. ${it.what}") }
        w.finish()
    }

    /** Writes the evidence pack zip to [out]: report, original recording, fingerprints and a read-me. */
    fun pack(c: CallRecord, s: Settings, now: Long, vault: Vault, out: OutputStream, pdf: ByteArray = pdf(c, s, now)) = Str.inEnglish {
        val pdfSha = Vault.hex(MessageDigest.getInstance("SHA-256").digest(pdf))
        val audioName = c.original.ifBlank { "recording.m4a" }
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry(baseName(c) + ".pdf")); z.write(pdf); z.closeEntry()
            z.putNextEntry(ZipEntry(audioName))
            val audioSha = vault.open(c.file, object : OutputStream() {
                override fun write(b: Int) = z.write(b)
                override fun write(b: ByteArray, off: Int, len: Int) = z.write(b, off, len)
            })
            z.closeEntry()
            z.putNextEntry(ZipEntry("Fingerprints.txt"))
            z.write(("SHA-256 fingerprints\r\n\r\n" +
                "$audioName\r\n  $audioSha\r\n  (recorded when the call was kept: ${c.sha256}${if (audioSha == c.sha256) " - matches" else " - DOES NOT MATCH"})\r\n\r\n" +
                "${baseName(c)}.pdf\r\n  $pdfSha\r\n").toByteArray())
            z.closeEntry()
            z.putNextEntry(ZipEntry("Read me.txt"))
            z.write(("This evidence pack was made by CallGuard on ${Format.exact(now)}.\r\n\r\n" +
                "It holds the original recording of the call, exactly as it was captured, a report with the call's details and what was said, " +
                "and the SHA-256 fingerprints of both. The recording's fingerprint was taken when the call was kept, so it shows the recording " +
                "hasn't been changed since.\r\n\r\nPlease keep this pack together.\r\n").toByteArray())
            z.closeEntry()
        }
    }

    fun packTo(c: CallRecord, s: Settings, now: Long, vault: Vault, dir: File): File {
        dir.mkdirs(); dir.listFiles()?.forEach { it.delete() }
        val f = File(dir, baseName(c) + ".zip")
        f.outputStream().use { pack(c, s, now, vault, it) }
        return f
    }

    /** Lays text out down A4 pages, starting a new page when one fills. */
    private class Writer(private val newPage: (Int) -> android.graphics.Canvas, private val endPage: () -> Unit) {
        private var page: android.graphics.Canvas? = null
        private var y = 0f
        private var n = 0
        private val ink = 0xFF14213D.toInt()
        private val soft = 0xFF4D5B75.toInt()
        private val accent = 0xFF1F5FBF.toInt()
        private fun paint(size: Float, bold: Boolean = false, color: Int = ink, mono: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color
            typeface = if (mono) Typeface.MONOSPACE else Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }

        private fun ensure(h: Float) {
            if (page == null || y + h > H - M - 20) {
                page?.let { footer(it); endPage() }
                n++
                page = newPage(n).also { it.drawColor(Color.WHITE) }
                y = M.toFloat()
                if (n == 1) page!!.drawRect(0f, 0f, W.toFloat(), 6f, Paint().apply { color = accent })
            }
        }

        private fun footer(p: android.graphics.Canvas) {
            p.drawText("CallGuard call evidence report · page $n", M.toFloat(), (H - 24).toFloat(), paint(8f, color = soft))
        }

        private fun draw(text: CharSequence, tp: TextPaint, indent: Float = 0f, after: Float = 4f) {
            val width = (W - 2 * M - indent).toInt()
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, width).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1f).build()
            // Split across pages line by line if needed.
            var line = 0
            while (line < layout.lineCount) {
                ensure(layout.getLineBottom(line) - layout.getLineTop(line).toFloat())
                val room = H - M - 20 - y
                var last = line
                while (last + 1 < layout.lineCount && layout.getLineBottom(last + 1) - layout.getLineTop(line) <= room) last++
                val c = page!!
                c.save()
                c.translate(M + indent, y - layout.getLineTop(line))
                c.clipRect(0f, layout.getLineTop(line).toFloat(), width.toFloat(), layout.getLineBottom(last).toFloat())
                layout.draw(c)
                c.restore()
                y += layout.getLineBottom(last) - layout.getLineTop(line)
                line = last + 1
                if (line < layout.lineCount) { page?.let { footer(it); endPage() }; page = null }
            }
            y += after
        }

        fun title(t: String) { ensure(40f); draw(t, paint(22f, bold = true), after = 6f) }
        fun heading(t: String) { ensure(36f); y += 4; draw(t.uppercase(), paint(10f, bold = true, color = accent), after = 6f) }
        fun body(t: String) = draw(t, paint(10.5f))
        fun bodyBold(t: String) = draw(t, paint(10.5f, bold = true), after = 1f)
        fun small(t: String) = draw(t, paint(8.5f, color = soft))
        fun spanned(t: CharSequence) = draw(t, paint(10f), after = 3f)
        fun gap(h: Int) { y += h }
        fun fact(label: String, value: String, mono: Boolean = false) {
            val sb = SpannableStringBuilder("$label:  $value")
            sb.setSpan(StyleSpan(Typeface.BOLD), 0, label.length + 1, 0)
            draw(sb, paint(10.5f, mono = false).also { if (mono) it.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL) }, after = 2f)
        }
        fun finish() { page?.let { footer(it); endPage() }; page = null }
    }
}
