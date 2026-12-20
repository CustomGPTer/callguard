// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.data

import android.content.Context
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/**
 * Locked storage for the recordings. Each one is a single file of AES-GCM sealed chunks:
 * "CGA1", then for each chunk its length and the sealed bytes. Chunking keeps memory low for long calls.
 * The SHA-256 fingerprint is taken from the audio exactly as captured, before it is locked, so it can
 * be checked later against the unlocked audio to show nothing has changed.
 */
class Vault(private val dir: File, private val sealer: Sealer) {

    data class Put(val file: String, val sha256: String, val size: Long)

    init { dir.mkdirs() }

    /** Locks everything from [input] into a new vault file. */
    fun put(input: InputStream, name: String = "rec-" + System.nanoTime()): Put {
        val target = File(dir, "$name.cga")
        val tmp = File(dir, "$name.cga.part")
        val md = MessageDigest.getInstance("SHA-256")
        var total = 0L
        DataOutputStream(tmp.outputStream().buffered()).use { out ->
            out.write(MAGIC)
            val buf = ByteArray(CHUNK)
            while (true) {
                val n = readFully(input, buf)
                if (n <= 0) break
                md.update(buf, 0, n); total += n
                val sealed = sealer.seal(buf.copyOf(n))
                out.writeInt(sealed.size); out.write(sealed)
                if (n < buf.size) break
            }
        }
        if (!tmp.renameTo(target)) { tmp.copyTo(target, true); tmp.delete() }
        return Put(target.name, hex(md.digest()), total)
    }

    /** Unlocks [file] into [out]. Returns the SHA-256 of what was written. */
    fun open(file: String, out: OutputStream): String {
        val md = MessageDigest.getInstance("SHA-256")
        DataInputStream(File(dir, file).inputStream().buffered()).use { inp ->
            val magic = ByteArray(4); inp.readFully(magic)
            require(magic.contentEquals(MAGIC)) { "Not a CallGuard recording" }
            while (true) {
                val len = runCatching { inp.readInt() }.getOrNull() ?: break
                val sealed = ByteArray(len); inp.readFully(sealed)
                val plain = sealer.open(sealed)
                md.update(plain); out.write(plain)
            }
        }
        return hex(md.digest())
    }

    /** Re-checks the fingerprint without keeping the audio anywhere. */
    fun fingerprint(file: String): String = open(file, object : OutputStream() {
        override fun write(b: Int) {}
        override fun write(b: ByteArray, off: Int, len: Int) {}
    })

    fun exists(file: String) = File(dir, file).exists()

    fun delete(file: String) { File(dir, file).delete() }

    fun usedBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0

    companion object {
        private val MAGIC = "CGA1".toByteArray()
        private const val CHUNK = 256 * 1024

        fun open(context: Context) = Vault(File(context.filesDir, "vault"), KeystoreSealer("callguard_vault_key"))

        fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it) }

        private fun readFully(input: InputStream, buf: ByteArray): Int {
            var off = 0
            while (off < buf.size) {
                val n = input.read(buf, off, buf.size - off)
                if (n < 0) break
                off += n
            }
            return off
        }
    }
}
