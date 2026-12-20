// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Seals bytes with AES-GCM. On a phone the key lives in the Android Keystore and never leaves it. */
interface Sealer {
    fun seal(plain: ByteArray): ByteArray
    fun open(sealed: ByteArray): ByteArray
}

open class AesSealer(private val keyFor: () -> SecretKey) : Sealer {
    override fun seal(plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, keyFor())
        val iv = c.iv
        return byteArrayOf(iv.size.toByte()) + iv + c.doFinal(plain)
    }

    override fun open(sealed: ByteArray): ByteArray {
        val n = sealed[0].toInt()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, keyFor(), GCMParameterSpec(128, sealed, 1, n))
        return c.doFinal(sealed, 1 + n, sealed.size - 1 - n)
    }
}

class KeystoreSealer(alias: String) : AesSealer({ keystoreKey(alias) })

private fun keystoreKey(alias: String): SecretKey {
    val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (ks.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
    val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    gen.init(
        KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
    )
    return gen.generateKey()
}

/**
 * The call list and settings, in one encrypted file. The recordings themselves are in the [Vault].
 * Safe to use from the app screens and from the background call keeper at the same time.
 */
class Store(private val file: File, private val sealer: Sealer?) {

    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "callguard-store").apply { isDaemon = true } }
    private val lock = Any()

    private val _settings = MutableStateFlow(Settings())
    private val _calls = MutableStateFlow<List<CallRecord>>(emptyList())
    private val _seen = MutableStateFlow<Set<String>>(emptySet())
    private val _lastCheck = MutableStateFlow(0L)

    val settings: StateFlow<Settings> = _settings.asStateFlow()
    /** Newest first. */
    val calls: StateFlow<List<CallRecord>> = _calls.asStateFlow()
    /** Phone recordings already looked at (brought in or passed over), so they are never brought in twice. */
    val seen: StateFlow<Set<String>> = _seen.asStateFlow()
    /** When CallGuard last checked for new phone recordings. */
    val lastCheck: StateFlow<Long> = _lastCheck.asStateFlow()

    init { load() }

    private fun load() {
        if (!file.exists()) return
        runCatching {
            val raw = file.readBytes()
            val body = when (raw.firstOrNull()) {
                'E'.code.toByte() -> sealer!!.open(raw.copyOfRange(1, raw.size))
                else -> raw.copyOfRange(1, raw.size)
            }
            val o = JSONObject(String(body, Charsets.UTF_8))
            _settings.value = o.optJSONObject("settings")?.let { Settings.fromJson(it) } ?: Settings()
            _calls.value = o.optJSONArray("calls").objects().mapNotNull { runCatching { CallRecord.fromJson(it) }.getOrNull() }.sortedByDescending { it.time }
            _seen.value = o.optJSONArray("seen").strings().toSet()
            _lastCheck.value = o.optLong("lastCheck")
        }.onFailure {
            // Keep a copy of anything that could not be read rather than overwrite it.
            runCatching { file.copyTo(File(file.parentFile, file.name + ".unreadable-" + System.currentTimeMillis())) }
        }
    }

    private fun snapshot(): ByteArray {
        val o = JSONObject()
        o.put("app", "callguard"); o.put("version", 1)
        o.put("settings", _settings.value.toJson())
        o.put("calls", JSONArray().apply { _calls.value.forEach { put(it.toJson()) } })
        o.put("seen", JSONArray().apply { _seen.value.forEach { put(it) } })
        o.put("lastCheck", _lastCheck.value)
        return o.toString().toByteArray(Charsets.UTF_8)
    }

    /** Saves in the order changes were made: the snapshot is taken and queued under the same lock as the change. */
    private fun persist() {
        synchronized(lock) {
            val bytes = snapshot()
            io.execute { writeNow(bytes) }
        }
    }

    @Synchronized
    private fun writeNow(plain: ByteArray) {
        val out = if (sealer == null) byteArrayOf('P'.code.toByte()) + plain
            else runCatching { byteArrayOf('E'.code.toByte()) + sealer!!.seal(plain) }.getOrNull() ?: return  // never fall back to plain text
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeBytes(out)
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    /** Waits for any pending save to finish. */
    fun flush() { runCatching { io.submit { }.get() } }

    fun updateSettings(f: (Settings) -> Settings) { synchronized(lock) { _settings.value = f(_settings.value) }; persist() }

    fun nextId(): Long = synchronized(lock) { maxOf(System.currentTimeMillis(), (_calls.value.maxOfOrNull { it.id } ?: 0) + 1) }

    fun addCall(c: CallRecord, seenKey: String? = null) {
        synchronized(lock) {
            _calls.value = (_calls.value.filterNot { it.id == c.id } + c).sortedByDescending { it.time }
            if (seenKey != null) _seen.value = _seen.value + seenKey
        }
        persist()
    }

    fun updateCall(id: Long, f: (CallRecord) -> CallRecord) {
        synchronized(lock) { _calls.value = _calls.value.map { if (it.id == id) f(it) else it } }
        persist()
    }

    fun removeCall(id: Long) {
        synchronized(lock) { _calls.value = _calls.value.filterNot { it.id == id } }
        persist()
    }

    fun call(id: Long): CallRecord? = _calls.value.firstOrNull { it.id == id }

    fun markSeen(keys: Collection<String>) {
        if (keys.isEmpty()) return
        synchronized(lock) { _seen.value = _seen.value + keys }
        persist()
    }

    /** Forget which phone recordings were passed over, so a full look brings them in. Ones already kept stay kept. */
    fun forgetPassedOver(keep: Set<String>) {
        synchronized(lock) { _seen.value = _seen.value.intersect(keep) }
        persist()
    }

    fun setLastCheck(t: Long) { synchronized(lock) { _lastCheck.value = t }; persist() }

    companion object {
        fun open(context: Context): Store = Store(File(context.filesDir, "callguard.dat"), KeystoreSealer("callguard_data_key"))
    }
}
