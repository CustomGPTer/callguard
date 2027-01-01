// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.capture

import uk.jj.callguard.Shown
import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import uk.jj.callguard.CallGuardApp
import uk.jj.callguard.data.CallRecord
import uk.jj.callguard.data.Direction
import uk.jj.callguard.data.Settings
import uk.jj.callguard.data.Source
import uk.jj.callguard.logic.FileNames
import uk.jj.callguard.logic.Heard
import uk.jj.callguard.logic.Rules
import java.io.File

/** Turns finished calls and the phone's own call recordings into locked, fingerprinted CallGuard records. */
object Keeper {

    private fun app(c: Context) = c.applicationContext as CallGuardApp
    fun settings(c: Context): Settings = app(c).store.settings.value

    /** A call recording found on the phone, not yet in CallGuard. */
    data class Found(val key: String, val name: String, val size: Long, val modified: Long, val durationMs: Long, val uri: Uri, val mime: String, val fromFolder: Boolean)

    // ---- CallGuard's own recordings --------------------------------------------------------

    /** Notes that CallGuard's own recorder didn't manage the last call properly, so the home screen can say so. */
    fun problem(context: Context, text: String) = app(context).store.updateSettings { it.copy(captureProblem = text) }

    /** Files a finished recording: works out who it was with, applies the keep rule, locks it away. Call off the main thread. */
    fun finish(context: Context, live: CallCapture.Live, ended: Long, number: String, asked: Boolean): CallRecord? {
        val f = live.file
        try {
            val length = ended - live.started
            if (length < Rules.MIN_CALL_MS || !f.exists() || f.length() < 1024) return null
            val s = settings(context)
            val match = CallLogs.find(context, live.started, number)
            val num = match?.number?.ifBlank { null } ?: number
            val contact = if (match == null) CallLogs.contactName(context, num) else null
            val known = match?.known ?: (contact != null)
            if (!Rules.keep(s.rule, known, asked)) return null
            val store = app(context).store
            // The phone's own recorder already brought this call in (both recorders on): its copy is the clearer one.
            if (store.calls.value.any { it.source == Source.PHONE && sameCall(it.time, live.started, it.number, num) }) return null
            val side = when { !live.wanted -> null; live.heard == Heard.OFF -> Shown.ONE_SIDE; live.heard == Heard.HEADSET -> Shown.ONE_SIDE_HEADSET; else -> null }
            if (live.silent) problem(context, Shown.SILENCE)
            else if (side != null) problem(context, side)
            else if (s.captureProblem.isNotBlank()) store.updateSettings { it.copy(captureProblem = "") }
            val put = f.inputStream().use { app(context).vault.put(it) }
            val rec = CallRecord(
                id = store.nextId(), time = live.started, durationMs = match?.durationMs?.takeIf { it > 0 } ?: length,
                number = num, name = match?.name ?: contact.orEmpty(), known = known, direction = match?.direction ?: Direction.UNKNOWN,
                source = Source.BUILTIN, file = put.file, sha256 = put.sha256, size = put.size, original = f.name,
                mime = "audio/mp4", addedAt = System.currentTimeMillis(), capture = live.capture,
            )
            store.addCall(rec)
            uk.jj.callguard.speech.CallJobs.now(context)
            return rec
        } finally {
            f.delete()
        }
    }

    // ---- The phone's own call recordings ------------------------------------------------------

    /** Folders phones keep call recordings in (Samsung first). */
    val phoneFolders = listOf(
        "Recordings/Call/%", "Call/%", "Recordings/Call recordings/%", "Recordings/Call Recordings/%",
        "Music/Recordings/Call Recordings/%", "MIUI/sound_recorder/call_rec/%", "Sounds/CallRecord/%", "Record/Call/%",
    )

    fun canReadAudio(c: Context): Boolean {
        val p = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        return c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    }

    /** Every call recording CallGuard can see on the phone, kept or not. */
    fun findAll(context: Context): List<Found> {
        val out = ArrayList<Found>()
        if (canReadAudio(context)) runCatching {
            val sel = phoneFolders.joinToString(" OR ") { "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?" }
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE,
                    MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.Audio.AudioColumns.DURATION, MediaStore.MediaColumns.MIME_TYPE),
                "($sel) AND ${MediaStore.MediaColumns.IS_PENDING} = 0", phoneFolders.toTypedArray(), null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    if (!FileNames.isAudio(name)) continue
                    val size = c.getLong(2)
                    out += Found("$name|$size", name, size, c.getLong(3) * 1000, c.getLong(4),
                        ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(0)), c.getString(5) ?: "audio/mp4", false)
                }
            }
        }
        val s = settings(context)
        if (s.folderUri.isNotBlank()) runCatching {
            val tree = Uri.parse(s.folderUri)
            val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            context.contentResolver.query(kids, arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED, DocumentsContract.Document.COLUMN_MIME_TYPE,
            ), null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    if (!FileNames.isAudio(name)) continue
                    val size = c.getLong(2)
                    val key = "$name|$size"
                    if (out.any { it.key == key }) continue
                    out += Found(key, name, size, c.getLong(3), 0, DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)), c.getString(4) ?: "audio/*", true)
                }
            }
        }
        return out.sortedBy { it.modified }
    }

    /** Recordings made before CallGuard was set up, that haven't been brought in. */
    fun earlier(context: Context): List<Found> {
        val s = settings(context)
        val kept = keptKeys(context)
        return findAll(context).filter { it.key !in kept && it.modified < s.importFrom }
    }

    private fun keptKeys(context: Context): Set<String> = app(context).store.calls.value.map { "${it.original}|${it.size}" }.toSet()

    /**
     * Brings new phone call recordings into CallGuard. Normally only ones made since setup that fit the
     * keep rule; with [everything] it brings in every call recording on the phone not already kept.
     * Returns how many were added. Call off the main thread.
     */
    @Synchronized
    fun importPhone(context: Context, everything: Boolean = false): Int {
        val s = settings(context)
        if (!everything && !s.usePhoneRecorder && s.folderUri.isBlank()) return 0
        val store = app(context).store
        val kept = keptKeys(context)
        val seen = store.seen.value
        var added = 0
        val passed = ArrayList<String>()
        val now = System.currentTimeMillis()
        for (f in findAll(context)) {
            if (f.key in kept) continue
            // A file touched in the last few seconds may still be being written; the next look will pick it up.
            if (now - f.modified < 6_000) continue
            if (!everything && (f.key in seen || f.modified < s.importFrom)) continue
            if (!everything && !f.fromFolder && !s.usePhoneRecorder) continue
            val info = FileNames.parse(f.name)
            val start = info.time ?: (f.modified - f.durationMs).coerceAtLeast(0)
            val match = CallLogs.find(context, start, info.number)
            val number = match?.number?.ifBlank { null } ?: info.number.ifBlank { CallLogs.numberForName(context, info.who).orEmpty() }
            val contact = CallLogs.contactName(context, number)
            // A recording named after a person rather than a number almost always means a saved contact.
            val known = match?.known ?: (contact != null || (info.who.isNotBlank() && !FileNames.looksLikeNumber(info.who)))
            // With "only when I ask" a phone recording exists only because the person pressed Record, so it is always kept.
            if (!everything && !Rules.keep(s.rule, known, askedToKeep = s.rule == uk.jj.callguard.data.RecordRule.MANUAL)) { passed += f.key; continue }
            val put = runCatching { context.contentResolver.openInputStream(f.uri)?.use { app(context).vault.put(it) } }.getOrNull() ?: continue
            val rec = CallRecord(
                id = store.nextId(), time = start, durationMs = f.durationMs.takeIf { it > 0 } ?: match?.durationMs ?: 0,
                number = number, name = match?.name?.ifBlank { null } ?: contact ?: if (known) info.who else "",
                known = known, direction = match?.direction ?: Direction.UNKNOWN,
                source = if (f.fromFolder) Source.FOLDER else Source.PHONE, file = put.file, sha256 = put.sha256, size = put.size,
                original = f.name, mime = f.mime, addedAt = System.currentTimeMillis(),
                capture = if (f.fromFolder) Shown.FROM + s.folderName.ifBlank { "chosen folder" } else phoneRecorderName(),
            )
            store.addCall(rec, f.key)
            // With both recorders on, CallGuard's own copy of the same call is dropped for the phone's clearer one,
            // unless the person has already marked it or written a note on it.
            store.calls.value.filter { it.source == Source.BUILTIN && !it.scam && !it.evidence && it.note.isBlank() && sameCall(it.time, start, it.number, number) }
                .forEach { delete(context, it); if (Shown.oneSide(s.captureProblem)) problem(context, "") }
            added++
        }
        store.markSeen(passed)
        store.setLastCheck(System.currentTimeMillis())
        if (added > 0) uk.jj.callguard.speech.CallJobs.now(context)
        return added
    }

    /** Whether two recordings are of the same call: started within a minute and a half, with the same (or an unknown) number. */
    fun sameCall(t1: Long, t2: Long, n1: String, n2: String): Boolean =
        kotlin.math.abs(t1 - t2) < 90_000 && (n1.isBlank() || n2.isBlank() || Rules.sameNumber(n1, n2))

    fun importAsync(context: Context, everything: Boolean = false, delayMs: Long = 0, done: ((Int) -> Unit)? = null) {
        val c = context.applicationContext
        Thread {
            if (delayMs > 0) Thread.sleep(delayMs)
            val n = runCatching { importPhone(c, everything) }.getOrDefault(0)
            done?.invoke(n)
        }.start()
    }

    fun isSamsung() = Build.MANUFACTURER.equals("samsung", ignoreCase = true)

    fun phoneRecorderName() = if (isSamsung()) Shown.SAMSUNG else Shown.PHONE

    /** Removes the recording and its record. */
    fun delete(context: Context, rec: CallRecord) {
        app(context).vault.delete(rec.file)
        app(context).store.removeCall(rec.id)
    }

    /** Unlocks a recording into a temporary file for playing; the file is removed when playing stops. */
    fun unlockToTemp(context: Context, rec: CallRecord): File? = runCatching {
        val dir = File(context.cacheDir, "play").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val f = File(dir, "p${rec.id}.m4a")
        f.outputStream().use { app(context).vault.open(rec.file, it) }
        f
    }.getOrNull()
}
