// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import uk.jj.callguard.data.Backup
import uk.jj.callguard.data.Store
import uk.jj.callguard.logic.Format
import java.time.LocalDate

/** Password-locked backups: save one anywhere (including Google Drive), an automatic daily copy, and restore. */
@Composable
fun BackupScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val calls by store.calls.collectAsState()
    var setPw by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf("") }
    var restoreUri by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        TopBar("Backup", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Text("A backup holds every kept call, its recording, what was said and your notes, locked with a password. Keep it somewhere safe, like Google Drive or a memory card, so nothing is lost if this phone is.", style = Type.body, color = p.inkSoft)
            SectionLabel("Backup password")
            CalmCard(Modifier.fillMaxWidth()) {
                Text(if (s.hasBackupPassword) "Password set" else "No password yet", style = Type.bodyMedium, color = if (s.hasBackupPassword) p.safe else p.warn)
                Gap(4.dp)
                Text("You'll need it to open a backup on a new phone. CallGuard doesn't keep the password itself, so write it down somewhere safe.", style = Type.small, color = p.inkSoft)
                Gap(12.dp)
                SecondaryButton(if (s.hasBackupPassword) "Change password" else "Set a password", Modifier.fillMaxWidth().testTag("setpw"), icon = Icons.Outlined.Key) { setPw = true }
            }
            SectionLabel("Back up now")
            CalmCard(Modifier.fillMaxWidth()) {
                Text("${calls.size} call${if (calls.size == 1) "" else "s"} to back up", style = Type.bodyMedium, color = p.ink)
                Text(if (s.backupLastAt > 0) "Last backup ${Format.whenText(s.backupLastAt, platform.now())}" else "Never backed up", style = Type.small, color = p.inkSoft)
                Gap(12.dp)
                PrimaryButton(if (busy == "now") "Backing up…" else "Back up now", Modifier.fillMaxWidth().testTag("backupNow"), icon = Icons.Outlined.Backup, enabled = s.hasBackupPassword, color = p.accent) {
                    if (busy.isEmpty()) { busy = "now"; platform.backupNow(Backup.fileName(s.appTitle, LocalDate.now())) { e -> busy = ""; result = e ?: "Backup saved." } }
                }
                Gap(8.dp)
                Text("You choose where it goes: this phone, a memory card, or Google Drive (pick Drive in the list on the left of the save screen).", style = Type.small, color = p.inkFaint)
            }
            SectionLabel("Automatic backup")
            CalmCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(vertical = 6.dp)) {
                ListRow(Icons.Outlined.Schedule, "Back up every day", "When there's a new call, into the folder below. Keeps the newest three.",
                    trailing = { CalmSwitch(s.backupAuto) { on -> if (on && (!s.hasBackupPassword || s.backupFolderUri.isEmpty())) platform.toast("Set a password and choose a folder first") else store.updateSettings { it.copy(backupAuto = on) } } })
                Divider()
                ListRow(Icons.Outlined.FolderOpen, "Folder", s.backupFolderName.ifBlank { "Choose a folder" }, onClick = {
                    platform.pickFolder { uri, name -> if (uri != null) store.updateSettings { it.copy(backupFolderUri = uri, backupFolderName = name ?: "Chosen folder", backupLastError = "") } }
                })
                if (s.backupLastError.isNotBlank()) Text(s.backupLastError, style = Type.small, color = p.danger, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                if (s.backupAuto) TextButtonCalm(if (busy == "folder") "Backing up…" else "Back up to this folder now", color = p.accent, modifier = Modifier.padding(start = 6.dp)) {
                    if (busy.isEmpty()) { busy = "folder"; platform.backupToFolderNow { e -> busy = ""; result = e ?: "Backup saved." } }
                }
            }
            SectionLabel("Restore")
            CalmCard(Modifier.fillMaxWidth()) {
                Text("Bring calls back from a backup, for example on a new phone. Calls already on this phone are left as they are; nothing is deleted.", style = Type.small, color = p.inkSoft)
                Gap(12.dp)
                SecondaryButton("Restore from a backup", Modifier.fillMaxWidth(), icon = Icons.Outlined.Restore) { platform.pickBackup { u -> if (u != null) restoreUri = u } }
            }
            Gap(24.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }

    if (setPw) PasswordDialog(onCancel = { setPw = false }) { pw ->
        setPw = false
        // Making the key takes a second on purpose (it slows down guessing), so it's done off the screen's thread.
        Thread {
            val salt = Backup.newSalt()
            val key = Backup.deriveKey(pw, salt)
            store.updateSettings { it.copy(backupSalt = Backup.b64(salt), backupKey = Backup.b64(key)) }
        }.start()
        platform.toast("Backup password set")
    }
    restoreUri?.let { u ->
        var pw by remember { mutableStateOf("") }
        var working by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!working) restoreUri = null }, containerColor = p.surface,
            title = { Text("Backup password", style = Type.heading, color = p.ink) },
            text = { Column { Text("The password that was set when this backup was made.", style = Type.small, color = p.inkSoft); Gap(10.dp); PwField("Password", pw) { pw = it } } },
            confirmButton = { TextButtonCalm(if (working) "Restoring…" else "Restore", color = p.accent) {
                if (!working && pw.isNotEmpty()) { working = true; platform.restore(u, pw) { _, msg -> working = false; restoreUri = null; result = msg } }
            } },
            dismissButton = { TextButtonCalm("Cancel", color = p.ink) { if (!working) restoreUri = null } },
        )
    }
    result?.let { r ->
        AlertDialog(onDismissRequest = { result = null }, containerColor = p.surface,
            text = { Text(r, style = Type.body, color = p.ink) }, confirmButton = { TextButtonCalm("OK", color = p.ink) { result = null } })
    }
}

@Composable
private fun PasswordDialog(onCancel: () -> Unit, onSet: (String) -> Unit) {
    val p = LocalPalette.current
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    val ok = a.length >= Backup.MIN_PASSWORD && a == b
    AlertDialog(
        onDismissRequest = onCancel, containerColor = p.surface,
        title = { Text("Backup password", style = Type.heading, color = p.ink) },
        text = {
            Column {
                Text("At least ${Backup.MIN_PASSWORD} letters or numbers. Write it down: without it a backup can't be opened, not even by the developer.", style = Type.small, color = p.inkSoft)
                Gap(10.dp); PwField("Password", a) { a = it }
                Gap(8.dp); PwField("Type it again", b) { b = it }
                if (b.isNotEmpty() && a != b) { Gap(6.dp); Text("These don't match yet.", style = Type.small, color = p.danger) }
            }
        },
        confirmButton = { TextButtonCalm("Save", color = if (ok) p.accent else p.inkFaint) { if (ok) onSet(a) } },
        dismissButton = { TextButtonCalm("Cancel", color = p.ink, onClick = onCancel) },
    )
}

@Composable
private fun PwField(label: String, value: String, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        textStyle = Type.body.copy(color = p.ink), shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.line, focusedContainerColor = p.surface, unfocusedContainerColor = p.surface))
}
