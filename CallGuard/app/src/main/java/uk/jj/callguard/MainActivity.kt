// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import uk.jj.callguard.capture.GuardService
import uk.jj.callguard.capture.Health
import uk.jj.callguard.capture.Keeper
import uk.jj.callguard.data.CallRecord
import uk.jj.callguard.ui.CallGuardRoot
import uk.jj.callguard.ui.LockGate
import uk.jj.callguard.ui.Nav
import uk.jj.callguard.ui.Platform

class MainActivity : FragmentActivity() {

    private val gate = LockGate()
    private var nav = Nav()
    private var stoppedAt = 0L
    private val app get() = application as CallGuardApp

    private var permissionsDone: (() -> Unit)? = null
    private val askPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        GuardService.instance?.relisten()
        permissionsDone?.invoke(); permissionsDone = null
    }
    private var folderJob: ((String?, String?) -> Unit)? = null
    private val openTree = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val job = folderJob; folderJob = null
        if (uri == null) { job?.invoke(null, null); return@registerForActivityResult }
        runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            .onFailure { runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        val name = runCatching {
            val doc = android.provider.DocumentsContract.buildDocumentUriUsingTree(uri, android.provider.DocumentsContract.getTreeDocumentId(uri))
            contentResolver.query(doc, arrayOf(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull() ?: Shown.CHOSEN_FOLDER
        job?.invoke(uri.toString(), name)
    }

    private var saveJob: Pair<java.io.File, (Boolean) -> Unit>? = null
    private val createZip = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val job = saveJob; saveJob = null
        if (uri == null || job == null) { job?.second?.invoke(false); return@registerForActivityResult }
        Thread {
            val ok = runCatching { contentResolver.openOutputStream(uri, "wt")?.use { o -> job.first.inputStream().use { it.copyTo(o) } } != null }.getOrDefault(false)
            runOnUiThread { job.second(ok) }
        }.start()
    }
    private var backupJob: ((String?) -> Unit)? = null
    private val createBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val job = backupJob; backupJob = null
        if (uri == null) { job?.invoke(Str.t(R.string.not_saved)); return@registerForActivityResult }
        Thread {
            val err = runCatching { contentResolver.openOutputStream(uri, "wt")?.use { BackupFiles.writeTo(this, it) } ?: Str.t(R.string.couldnt_write_the_file) }.getOrElse { Str.t(R.string.the_backup_couldnt_be_saved) }
            runOnUiThread { job?.invoke(err) }
        }.start()
    }
    private var pickJob: ((String?) -> Unit)? = null
    private val openBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> val j = pickJob; pickJob = null; j?.invoke(uri?.toString()) }
    private var contactJob: ((String?, String?) -> Unit)? = null
    private val pickPhone = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val job = contactJob; contactJob = null
        val uri = r.data?.data
        if (uri == null) { job?.invoke(null, null); return@registerForActivityResult }
        val got = runCatching {
            contentResolver.query(uri, arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) to c.getString(1) else null
            }
        }.getOrNull()
        job?.invoke(got?.first, got?.second)
    }

    private val platform = object : Platform {
        override fun health(): Health {
            val all = listOf(
                android.Manifest.permission.RECORD_AUDIO, android.Manifest.permission.READ_PHONE_STATE, android.Manifest.permission.READ_CALL_LOG,
                android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.READ_MEDIA_AUDIO, android.Manifest.permission.READ_EXTERNAL_STORAGE,
                android.Manifest.permission.POST_NOTIFICATIONS,
            )
            val granted = all.filter { ContextCompat.checkSelfPermission(this@MainActivity, it) == PackageManager.PERMISSION_GRANTED }.toSet()
            return Health(granted, GuardService.enabled(this@MainActivity))
        }
        override fun requestPermissions(perms: List<String>, onDone: () -> Unit) {
            permissionsDone = onDone
            runCatching { askPermissions.launch(perms.toTypedArray()) }.onFailure { permissionsDone = null; onDone() }
        }
        override fun openAccessibility() = launch(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        override fun openAppInfo() = launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        override fun openPhoneApp() {
            val samsung = packageManager.getLaunchIntentForPackage("com.samsung.android.dialer")
            launch(samsung ?: Intent(Intent.ACTION_DIAL))
        }
        override fun importNow(everything: Boolean, onDone: (Int) -> Unit) =
            Keeper.importAsync(this@MainActivity, everything) { n -> runOnUiThread { onDone(n) } }
        override fun countEarlier(onDone: (Int) -> Unit) {
            Thread { val n = runCatching { Keeper.earlier(this@MainActivity).size }.getOrDefault(0); runOnUiThread { onDone(n) } }.start()
        }
        override fun verify(rec: CallRecord, onDone: (Boolean?) -> Unit) {
            Thread { val r = runCatching { app.vault.fingerprint(rec.file) == rec.sha256 }.getOrNull(); runOnUiThread { onDone(r) } }.start()
        }
        override fun deleteCall(rec: CallRecord) = Keeper.delete(this@MainActivity, rec)
        override fun audioFor(rec: CallRecord, onReady: (String?) -> Unit) {
            Thread { val f = Keeper.unlockToTemp(this@MainActivity, rec); runOnUiThread { onReady(f?.absolutePath) } }.start()
        }
        override fun releaseAudio() { java.io.File(cacheDir, "play").listFiles()?.forEach { it.delete() } }
        override fun pickFolder(onDone: (uri: String?, name: String?) -> Unit) {
            folderJob = onDone
            runCatching { openTree.launch(null) }.onFailure { folderJob = null; onDone(null, null) }
        }
        override fun makePack(rec: CallRecord, onReady: (java.io.File?) -> Unit) {
            Thread {
                val f = runCatching { uk.jj.callguard.report.Report.packTo(rec, app.store.settings.value, System.currentTimeMillis(), app.vault, java.io.File(cacheDir, "shared")) }.getOrNull()
                runOnUiThread { onReady(f) }
            }.start()
        }
        override fun sendFile(file: java.io.File, to: uk.jj.callguard.data.Trusted?, subject: String, body: String) {
            runCatching {
                val uri = androidx.core.content.FileProvider.getUriForFile(this@MainActivity, "$packageName.files", file)
                val send = Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, body).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (to != null && to.email.isNotBlank()) send.putExtra(Intent.EXTRA_EMAIL, arrayOf(to.email))
                startActivity(Intent.createChooser(send, if (to != null) Str.f(R.string.send_to, to.name) else Str.t(R.string.send_evidence_pack)))
            }
        }
        override fun saveFile(file: java.io.File, mime: String, onDone: (Boolean) -> Unit) {
            saveJob = file to onDone
            runCatching { createZip.launch(file.name) }.onFailure { saveJob = null; onDone(false) }
        }
        override fun text(phone: String, message: String) = launch(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(phone))).putExtra("sms_body", message))
        override fun blockNumber(number: String) {
            runCatching {
                getSystemService(android.content.ClipboardManager::class.java)?.setPrimaryClip(android.content.ClipData.newPlainText(Str.t(R.string.number), number))
            }
            val tm = getSystemService(android.telecom.TelecomManager::class.java)
            val i = runCatching { tm?.createManageBlockedNumbersIntent() }.getOrNull()
            if (i != null) { launch(i); toast(Str.t(R.string.number_copied_tap_add_then_paste)) } else toast(Str.t(R.string.number_copied_block_it_in_your))
        }
        override fun pickContact(onDone: (name: String?, phone: String?) -> Unit) {
            contactJob = onDone
            runCatching { pickPhone.launch(Intent(Intent.ACTION_PICK, android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }.onFailure { contactJob = null; onDone(null, null) }
        }
        override fun writeDownAgain(rec: CallRecord?) {
            uk.jj.callguard.speech.Transcriber.resetTries(this@MainActivity)
            if (rec != null) app.store.updateCall(rec.id) { it.copy(words = uk.jj.callguard.data.Words.WAITING, wordsAt = 0, transcript = emptyList()) }
            uk.jj.callguard.speech.CallJobs.now(this@MainActivity)
        }
        override fun backupNow(fileName: String, onDone: (String?) -> Unit) {
            backupJob = onDone
            runCatching { createBackup.launch(fileName) }.onFailure { backupJob = null; onDone(Str.t(R.string.couldnt_open_the_save_screen)) }
        }
        override fun pickBackup(onPicked: (String?) -> Unit) {
            pickJob = onPicked
            runCatching { openBackup.launch(arrayOf("*/*")) }.onFailure { pickJob = null; onPicked(null) }
        }
        override fun restore(uri: String, password: String, onDone: (Boolean, String) -> Unit) {
            Thread { val r = BackupFiles.restore(this@MainActivity, Uri.parse(uri), password); runOnUiThread { onDone(r.first, r.second) } }.start()
        }
        override fun backupToFolderNow(onDone: (String?) -> Unit) {
            Thread { val r = BackupFiles.writeToFolder(this@MainActivity); runOnUiThread { onDone(r) } }.start()
        }
        override fun started() {
            Keeper.importAsync(this@MainActivity)
            uk.jj.callguard.speech.CallJobs.watch(this@MainActivity)
        }
        override fun dial(number: String) = launch(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")))
        override fun openUrl(url: String) = launch(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        override fun email(to: String, subject: String) = launch(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$to?subject=" + Uri.encode(subject))))
        override fun applyLauncher(icon: String, name: String) = LauncherSwitcher.apply(this@MainActivity, icon, name)
        override fun language(tag: String) {
            Str.choose(tag)
            uk.jj.callguard.capture.CallCapture.renameChannel(this@MainActivity)
            kept = nav
            recreate()
        }
        override fun canUseBiometric(): Boolean =
            BiometricManager.from(this@MainActivity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
        override fun askBiometric(onSuccess: () -> Unit) {
            val prompt = BiometricPrompt(this@MainActivity, ContextCompat.getMainExecutor(this@MainActivity), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            })
            runCatching {
                prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(Str.t(R.string.unlock)).setNegativeButtonText(Str.t(R.string.use_pin))
                    .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK).build())
            }
        }
        override fun keepScreenOn(on: Boolean) {
            if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        override fun toast(text: String) = android.widget.Toast.makeText(this@MainActivity, text, android.widget.Toast.LENGTH_LONG).show()
        override val versionName: String = BuildConfig.VERSION_NAME
        override val isSamsung: Boolean = Keeper.isSamsung()
        override val sdk: Int = Build.VERSION.SDK_INT
    }

    private fun launch(i: Intent) {
        try { startActivity(i) } catch (_: ActivityNotFoundException) { } catch (_: SecurityException) { }
    }

    override fun attachBaseContext(base: Context) { super.attachBaseContext(base); Str.apply(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Recordings never appear in the recent-apps preview or in screenshots taken by other apps.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val store = app.store
        // Opened again only to change language: stay on the same screen, already unlocked.
        val same = kept; kept = null
        if (same != null) nav = same
        gate.locked = store.settings.value.hasPin && same == null
        setContent { CallGuardRoot(store, platform, gate, nav, showOpening = savedInstanceState == null) }
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = SystemClock.elapsedRealtime()
        app.store.flush()
        platform.releaseAudio()
        BackupFiles.maybeAuto(this)
    }

    override fun onStart() {
        super.onStart()
        val store = app.store
        if (store.settings.value.hasPin && stoppedAt > 0 && SystemClock.elapsedRealtime() - stoppedAt > 30_000) gate.locked = true
        // Evidence packs hold an unlocked copy of the recording for the app it was sent through.
        // Give that app an hour to take it, then remove it.
        java.io.File(cacheDir, "shared").listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 60 * 60_000L }?.forEach { it.delete() }
        if (store.settings.value.onboarded) {
            Keeper.importAsync(this)
            uk.jj.callguard.speech.CallJobs.watch(this)
            if (uk.jj.callguard.speech.Transcriber.pending(this).isNotEmpty()) uk.jj.callguard.speech.CallJobs.now(this)
        }
    }

    private companion object {
        /** Where the person was when they changed the language, for the moment it takes to open the screen again. */
        var kept: Nav? = null
    }
}
