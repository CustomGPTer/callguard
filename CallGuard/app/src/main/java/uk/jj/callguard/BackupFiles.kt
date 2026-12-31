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
        if (!s.hasBackupPassword) return Str.t(R.string.set_a_backup_password_first)
        return runCatching {
            Backup.write(out, Backup.unb64(s.backupKey), Backup.unb64(s.backupSalt), Backup.ITERATIONS, s, store.calls.value, app(context).vault, System.currentTimeMillis())
            store.updateSettings { it.copy(backupLastAt = System.currentTimeMillis(), backupLastError = "") }
            null
        }.getOrElse { Str.t(R.string.the_backup_couldnt_be_saved_please) }
    }

    /** Daily automatic backup into the chosen folder, keeping the newest three. */
    @Synchronized
    fun writeToFolder(context: Context): String? {
        val store = app(context).store
        val s = store.settings.value
        if (!s.hasBackupPassword) return Str.t(R.string.set_a_backup_password_first)
        if (s.backupFolderUri.isEmpty()) return Str.t(R.string.choose_a_folder_first)
        return runCatching {
            val tree = Uri.parse(s.backupFolderUri)
            val r = context.contentResolver
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val name = Backup.fileName(s.fileTitle, LocalDate.now())
            children(context, tree).filter { it.first == name }.forEach { DocumentsContract.deleteDocument(r, it.second) }
            val doc = DocumentsContract.createDocument(r, parent, "application/octet-stream", name) ?: error("no file")
            val err = r.openOutputStream(doc, "wt")?.use { writeTo(context, it) } ?: "Couldn't write the file"
            if (err != null) error(err)
            val prune = Backup.toPrune(children(context, tree).map { it.first })
            children(context, tree).filter { it.first in prune }.forEach { runCatching { DocumentsContract.deleteDocument(r, it.second) } }
            null
        }.getOrElse { e ->
            val msg = if (e is SecurityException) Shown.FOLDER_LOST else Shown.AUTO_FAILED
            store.updateSettings { it.copy(backupLastError = msg) }
            Shown.message(msg)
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
            } ?: return false to Str.t(R.string.couldnt_open_that_file)
            store.updateSettings { Backup.mergeSettings(it, res.settings) }
            uk.jj.callguard.speech.CallJobs.now(context)
            true to when {
                res.added == 0 && res.skipped > 0 -> Str.t(R.string.everything_in_that_backup_is_already)
                res.added == 0 -> Str.t(R.string.that_backup_had_no_calls_in)
                res.skipped > 0 -> Str.q(R.plurals.calls_restored_some_here, res.added, res.added, res.skipped)
                else -> Str.q(R.plurals.calls_restored, res.added, res.added)
            }
        } catch (_: Backup.WrongPassword) {
            false to Str.t(R.string.that_password_doesnt_open_this_backup)
        } catch (_: Backup.NotABackup) {
            false to Str.t(R.string.that_isnt_a_callguard_backup_or)
        } catch (_: Throwable) {
            false to Str.t(R.string.the_backup_couldnt_be_restored)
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
