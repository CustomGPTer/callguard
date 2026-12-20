// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Password-locked backups of everything: the call list, the recordings and the settings worth carrying to a new
 * phone. Format: "CALLGBK1", salt length + salt, iterations, then chunks (length, IV, AES-GCM) of a zip holding
 * calls.json and one file per recording. Each chunk is bound to its position and the last one is marked, so a
 * cut-short or re-ordered file is caught. The password is all that's needed on a new phone.
 */
object Backup {
    private val MAGIC = "CALLGBK1".toByteArray(Charsets.US_ASCII)
    const val ITERATIONS = 120_000
    const val MIN_PASSWORD = 6
    private const val CHUNK = 256 * 1024

    class WrongPassword : Exception()
    class NotABackup : Exception()

    fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }
    fun b64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
    fun unb64(s: String): ByteArray = Base64.getDecoder().decode(s)

    fun deriveKey(password: String, salt: ByteArray, iterations: Int = ITERATIONS): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded.also { spec.clearPassword() }
    }

    private fun aad(index: Long, last: Boolean) = ByteBuffer.allocate(MAGIC.size + 9).put(MAGIC).putLong(index).put(if (last) 1 else 0).array()

    /** Encrypting stream: everything written to it is chunked and sealed into [out]. */
    private class SealOut(private val out: DataOutputStream, private val key: ByteArray) : OutputStream() {
        private val buf = ByteArray(CHUNK)
        private var n = 0
        private var index = 0L
        override fun write(b: Int) { if (n == CHUNK) flushChunk(false); buf[n++] = b.toByte() }
        override fun write(b: ByteArray, off: Int, len: Int) {
            var o = off; var l = len
            while (l > 0) {
                if (n == CHUNK) flushChunk(false)
                val k = minOf(l, CHUNK - n); System.arraycopy(b, o, buf, n, k); n += k; o += k; l -= k
            }
        }
        private fun flushChunk(last: Boolean) {
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            c.updateAAD(aad(index++, last))
            val ct = c.doFinal(buf, 0, n)
            out.writeInt(ct.size); out.write(iv); out.write(ct); n = 0
        }
        override fun close() { flushChunk(true); out.flush() }
    }

    /** Decrypting stream over a backup body. Throws WrongPassword on the first chunk that doesn't open. */
    private class OpenIn(private val inp: DataInputStream, private val key: ByteArray) : InputStream() {
        private var buf = ByteArray(0)
        private var at = 0
        private var index = 0L
        private var done = false
        private fun next(): Boolean {
            if (done) return false
            val len = runCatching { inp.readInt() }.getOrNull() ?: throw NotABackup()  // ended before the last chunk
            if (len < 16 || len > CHUNK + 64) throw NotABackup()
            val iv = ByteArray(12); val ct = ByteArray(len)
            try { inp.readFully(iv); inp.readFully(ct) } catch (_: java.io.EOFException) { throw NotABackup() }  // cut short
            for (last in listOf(false, true)) {
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                c.updateAAD(aad(index, last))
                val plain = runCatching { c.doFinal(ct) }.getOrNull() ?: continue
                buf = plain; at = 0; index++; done = last
                return true
            }
            throw WrongPassword()
        }
        override fun read(): Int { while (at >= buf.size) if (!next()) return -1; return buf[at++].toInt() and 0xFF }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            while (at >= buf.size) if (!next()) return -1
            val k = minOf(len, buf.size - at); System.arraycopy(buf, at, b, off, k); at += k; return k
        }
    }

    /** The settings that travel with a backup. This phone's lock, icon and recorder choices stay as they are. */
    private fun portable(s: Settings) = JSONObject().apply {
        put("rule", s.rule.name); put("writeDown", s.writeDown); put("myWords", JSONArray(s.myWords)); put("reportName", s.reportName)
        put("trusted", JSONArray().apply { s.trusted.forEach { put(it.toJson()) } }); put("textSize", s.textSize.name); put("simpleMode", s.simpleMode)
    }

    /** Writes a backup of [calls] (audio read from [vault]) and [settings] to [out], locked with [key]. */
    fun write(out: OutputStream, key: ByteArray, salt: ByteArray, iterations: Int, settings: Settings, calls: List<CallRecord>, vault: Vault, now: Long) {
        val d = DataOutputStream(out.buffered())
        d.write(MAGIC); d.writeByte(salt.size); d.write(salt); d.writeInt(iterations)
        val sealed = SealOut(d, key)
        ZipOutputStream(sealed).use { z ->
            z.setLevel(0)  // audio doesn't shrink; storing is quicker
            val meta = JSONObject().put("app", "callguard").put("version", 1).put("made", now).put("settings", portable(settings))
                .put("calls", JSONArray().apply { calls.forEach { put(it.toJson()) } })
            z.putNextEntry(ZipEntry("calls.json")); z.write(meta.toString().toByteArray()); z.closeEntry()
            for (c in calls) {
                if (!vault.exists(c.file)) continue
                z.putNextEntry(ZipEntry("audio/${c.id}"))
                vault.open(c.file, object : OutputStream() {
                    override fun write(b: Int) = z.write(b)
                    override fun write(b: ByteArray, off: Int, len: Int) = z.write(b, off, len)
                })
                z.closeEntry()
            }
        }
        d.flush()
    }

    data class Header(val salt: ByteArray, val iterations: Int)

    fun header(inp: DataInputStream): Header {
        val m = ByteArray(MAGIC.size)
        runCatching { inp.readFully(m) }.getOrElse { throw NotABackup() }
        if (!m.contentEquals(MAGIC)) throw NotABackup()
        val salt = ByteArray(inp.readUnsignedByte()); inp.readFully(salt)
        return Header(salt, inp.readInt())
    }

    data class Result(val added: Int, val skipped: Int, val settings: JSONObject?)

    /**
     * Restores a backup: every call not already on this phone (same fingerprint) is added with its recording,
     * locked into [vault]. Returns what happened; [apply] receives each new call to store.
     */
    fun restore(inp: InputStream, password: String, existing: List<CallRecord>, vault: Vault, temp: File, nextId: () -> Long, apply: (CallRecord) -> Unit): Result {
        val d = DataInputStream(inp.buffered())
        val h = header(d)
        val key = deriveKey(password, h.salt, h.iterations)
        val have = existing.map { it.sha256 }.toSet()
        var meta: JSONObject? = null
        val pending = HashMap<Long, File>()
        temp.mkdirs(); temp.listFiles()?.forEach { it.delete() }
        try { ZipInputStream(OpenIn(d, key)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                when {
                    e.name == "calls.json" -> meta = JSONObject(String(z.readBytes()))
                    e.name.startsWith("audio/") -> {
                        val id = e.name.removePrefix("audio/").toLongOrNull() ?: continue
                        val f = File(temp, "a$id"); f.outputStream().use { z.copyTo(it) }; pending[id] = f
                    }
                }
            }
        } } catch (e: WrongPassword) { throw e } catch (e: NotABackup) { throw e } catch (_: java.io.IOException) { throw NotABackup() }
        val m = meta ?: throw NotABackup()
        if (m.optString("app") != "callguard") throw NotABackup()
        var added = 0; var skipped = 0
        try {
            for (o in m.optJSONArray("calls").objects()) {
                val c = runCatching { CallRecord.fromJson(o) }.getOrNull() ?: continue
                val f = pending[c.id]
                if (c.sha256 in have || f == null) { skipped++; continue }
                val put = f.inputStream().use { vault.put(it) }
                if (put.sha256 != c.sha256) { vault.delete(put.file); skipped++; continue }  // never restore a recording that doesn't match its fingerprint
                apply(c.copy(id = nextId(), file = put.file, size = put.size))
                added++
            }
        } finally {
            temp.listFiles()?.forEach { it.delete() }
        }
        return Result(added, skipped, m.optJSONObject("settings"))
    }

    /** Applies a backup's portable settings over this phone's, keeping the lock, icon and recorders. */
    fun mergeSettings(mine: Settings, from: JSONObject?): Settings {
        if (from == null) return mine
        return mine.copy(
            rule = enumOr(from.optString("rule"), mine.rule), writeDown = from.optBoolean("writeDown", mine.writeDown),
            myWords = (mine.myWords + from.optJSONArray("myWords").strings()).filter { it.isNotBlank() }.distinct(),
            reportName = mine.reportName.ifBlank { from.optString("reportName") },
            trusted = mine.trusted.ifEmpty { from.optJSONArray("trusted").objects().map { Trusted.fromJson(it) }.take(3) },
        )
    }

    /** File name for a backup made on a given day, using the app's home-screen name so it stays low-key. */
    fun fileName(appTitle: String, date: java.time.LocalDate): String =
        appTitle.trim().ifBlank { "CallGuard" }.replace(Regex("[^A-Za-z0-9 ]"), "").trim().replace(' ', '-') + "-backup-" + date + ".dat"

    /** Which old automatic backups to delete, keeping the newest [keep]. */
    fun toPrune(names: List<String>, keep: Int = 3): List<String> =
        names.filter { Regex(".+-backup-\\d{4}-\\d{2}-\\d{2}\\.dat").matches(it) }.sortedBy { it.takeLast(14) }.dropLast(keep)

}
