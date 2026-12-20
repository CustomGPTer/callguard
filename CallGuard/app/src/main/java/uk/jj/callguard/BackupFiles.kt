// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import uk.jj.callguard.data.Backup
import java.io.File
import java.io.OutputStream
import java.time.LocalDate

/** Writes and reads password-locked backups. No account or sign-in; the person picks where they go. */
object BackupFiles {

    private fun app(c: Context) = c.applicationContext as CallGuardApp

    /** Writes a full backup into [out]. Returns null when it worked, otherwise a plain-English reason. */
    @Synchronized
    fun writeTo(context: Context, out: OutputStream): String? {
        val store = app(context).store
        val s = store.settings.value
        if (!s.hasBackupPassword) return "Set a backup password first."
        return runCatching {
            Backup.write(out, Backup.unb64(s.backupKey), Backup.unb64(s.backupSalt), Backup.ITERATIONS, s, store.calls.value, app(context).vault, System.currentTimeMillis())
            store.updateSettings { it.copy(backupLastAt = System.currentTimeMillis(), backupLastError = "") }
            null
        }.getOrElse { "The backup couldn't be saved. Please try again." }
    }

    /** Daily automatic backup into the chosen folder, keeping the newest three. */
    @Synchronized
    fun writeToFolder(context: Context): String? {
        val store = app(context).store
        val s = store.settings.value
        if (!s.hasBackupPassword) return "Set a backup password first."
        if (s.backupFolderUri.isEmpty()) return "Choose a folder first."
        return runCatching {
            val tree = Uri.parse(s.backupFolderUri)
            val r = context.contentResolver
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val name = Backup.fileName(s.appTitle, LocalDate.now())
            children(context, tree).filter { it.first == name }.forEach { DocumentsContract.deleteDocument(r, it.second) }
            val doc = DocumentsContract.createDocument(r, parent, "application/octet-stream", name) ?: error("no file")
            val err = r.openOutputStream(doc, "wt")?.use { writeTo(context, it) } ?: "Couldn't write the file"
            if (err != null) error(err)
            val prune = Backup.toPrune(children(context, tree).map { it.first })
            children(context, tree).filter { it.first in prune }.forEach { runCatching { DocumentsContract.deleteDocument(r, it.second) } }
            null
        }.getOrElse { e ->
            val msg = if (e is SecurityException) "CallGuard can no longer reach that folder. Please choose it again." else "The automatic backup couldn't be saved. Please check the folder."
            store.updateSettings { it.copy(backupLastError = msg) }
            msg
        }
    }

    /** When the app goes into the background: at most once a day, and only if there's anything to back up. */
    fun maybeAuto(context: Context) {
        val s = app(context).store.settings.value
        if (!s.backupAuto || !s.hasBackupPassword || s.backupFolderUri.isEmpty()) return
        if (System.currentTimeMillis() - s.backupLastAt < 20L * 3600 * 1000) return
        if (app(context).store.calls.value.none { it.addedAt > s.backupLastAt }) return
        val c = context.applicationContext
        Thread({ writeToFolder(c) }, "callguard-backup").start()
    }

    /** Restores from [uri]. Returns a message for the person. */
    fun restore(context: Context, uri: Uri, password: String): Pair<Boolean, String> {
        val store = app(context).store
        return try {
            val res = context.contentResolver.openInputStream(uri)?.use { inp ->
                Backup.restore(inp, password, store.calls.value, app(context).vault, File(context.cacheDir, "restore"), { store.nextId() }) { store.addCall(it) }
            } ?: return false to "Couldn't open that file."
            store.updateSettings { Backup.mergeSettings(it, res.settings) }
            uk.jj.callguard.speech.CallJobs.now(context)
            true to when {
                res.added == 0 && res.skipped > 0 -> "Everything in that backup is already on this phone."
                res.added == 0 -> "That backup had no calls in it."
                else -> "${res.added} call${if (res.added == 1) "" else "s"} restored" + if (res.skipped > 0) " (${res.skipped} already here)." else "."
            }
        } catch (_: Backup.WrongPassword) {
            false to "That password doesn't open this backup."
        } catch (_: Backup.NotABackup) {
            false to "That isn't a CallGuard backup, or it's incomplete."
        } catch (_: Throwable) {
            false to "The backup couldn't be restored."
        }
    }

    private fun children(context: Context, tree: Uri): List<Pair<String, Uri>> {
        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val out = mutableListOf<Pair<String, Uri>>()
        context.contentResolver.query(kids, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { c ->
            while (c.moveToNext()) out += c.getString(0) to DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(1))
        }
        return out
    }
}
