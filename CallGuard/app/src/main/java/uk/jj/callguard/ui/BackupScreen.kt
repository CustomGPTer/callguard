// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

import uk.jj.callguard.R
import uk.jj.callguard.Shown
import uk.jj.callguard.Str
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
        TopBar(Str.t(R.string.backup), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Text(Str.t(R.string.a_backup_holds_every_kept_call), style = Type.body, color = p.inkSoft)
            SectionLabel(Str.t(R.string.backup_password))
            CalmCard(Modifier.fillMaxWidth()) {
                Text(if (s.hasBackupPassword) Str.t(R.string.password_set) else Str.t(R.string.no_password_yet), style = Type.bodyMedium, color = if (s.hasBackupPassword) p.safe else p.warn)
                Gap(4.dp)
                Text(Str.t(R.string.youll_need_it_to_open_a), style = Type.small, color = p.inkSoft)
                Gap(12.dp)
                SecondaryButton(if (s.hasBackupPassword) Str.t(R.string.change_password) else Str.t(R.string.set_a_password), Modifier.fillMaxWidth().testTag("setpw"), icon = Icons.Outlined.Key) { setPw = true }
            }
            SectionLabel(Str.t(R.string.back_up_now))
            CalmCard(Modifier.fillMaxWidth()) {
                Text(Str.q(R.plurals.calls_to_back_up, calls.size, calls.size), style = Type.bodyMedium, color = p.ink)
                Text(if (s.backupLastAt > 0) Str.f(R.string.last_backup, Format.whenText(s.backupLastAt, platform.now())) else Str.t(R.string.never_backed_up), style = Type.small, color = p.inkSoft)
                Gap(12.dp)
                PrimaryButton(if (busy == "now") Str.t(R.string.backing_up) else Str.t(R.string.back_up_now), Modifier.fillMaxWidth().testTag("backupNow"), icon = Icons.Outlined.Backup, enabled = s.hasBackupPassword, color = p.accent) {
                    if (busy.isEmpty()) { busy = "now"; platform.backupNow(Backup.fileName(s.fileTitle, LocalDate.now())) { e -> busy = ""; result = e ?: Str.t(R.string.backup_saved) } }
                }
                Gap(8.dp)
                Text(Str.t(R.string.you_choose_where_it_goes_this), style = Type.small, color = p.inkFaint)
            }
            SectionLabel(Str.t(R.string.automatic_backup))
            CalmCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(vertical = 6.dp)) {
                ListRow(Icons.Outlined.Schedule, Str.t(R.string.back_up_every_day), Str.t(R.string.when_theres_a_new_call_into),
                    trailing = { CalmSwitch(s.backupAuto) { on -> if (on && (!s.hasBackupPassword || s.backupFolderUri.isEmpty())) platform.toast(Str.t(R.string.set_a_password_and_choose_a)) else store.updateSettings { it.copy(backupAuto = on) } } })
                Divider()
                ListRow(Icons.Outlined.FolderOpen, Str.t(R.string.folder), Shown.folder(s.backupFolderName).ifBlank { Str.t(R.string.choose_a_folder) }, onClick = {
                    platform.pickFolder { uri, name -> if (uri != null) store.updateSettings { it.copy(backupFolderUri = uri, backupFolderName = name ?: Shown.CHOSEN_FOLDER, backupLastError = "") } }
                })
                if (s.backupLastError.isNotBlank()) Text(Shown.message(s.backupLastError), style = Type.small, color = p.danger, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                if (s.backupAuto) TextButtonCalm(if (busy == "folder") Str.t(R.string.backing_up) else Str.t(R.string.back_up_to_this_folder_now), color = p.accent, modifier = Modifier.padding(start = 6.dp)) {
                    if (busy.isEmpty()) { busy = "folder"; platform.backupToFolderNow { e -> busy = ""; result = e ?: Str.t(R.string.backup_saved) } }
                }
            }
            SectionLabel(Str.t(R.string.restore))
            CalmCard(Modifier.fillMaxWidth()) {
                Text(Str.t(R.string.bring_calls_back_from_a_backup), style = Type.small, color = p.inkSoft)
                Gap(12.dp)
                SecondaryButton(Str.t(R.string.restore_from_a_backup), Modifier.fillMaxWidth(), icon = Icons.Outlined.Restore) { platform.pickBackup { u -> if (u != null) restoreUri = u } }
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
        platform.toast(Str.t(R.string.backup_password_set))
    }
    restoreUri?.let { u ->
        var pw by remember { mutableStateOf("") }
        var working by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!working) restoreUri = null }, containerColor = p.surface,
            title = { Text(Str.t(R.string.backup_password), style = Type.heading, color = p.ink) },
            text = { Column { Text(Str.t(R.string.the_password_that_was_set_when), style = Type.small, color = p.inkSoft); Gap(10.dp); PwField(Str.t(R.string.password), pw) { pw = it } } },
            confirmButton = { TextButtonCalm(if (working) Str.t(R.string.restoring) else Str.t(R.string.restore), color = p.accent) {
                if (!working && pw.isNotEmpty()) { working = true; platform.restore(u, pw) { _, msg -> working = false; restoreUri = null; result = msg } }
            } },
            dismissButton = { TextButtonCalm(Str.t(R.string.cancel), color = p.ink) { if (!working) restoreUri = null } },
        )
    }
    result?.let { r ->
        AlertDialog(onDismissRequest = { result = null }, containerColor = p.surface,
            text = { Text(r, style = Type.body, color = p.ink) }, confirmButton = { TextButtonCalm(Str.t(R.string.ok), color = p.ink) { result = null } })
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
        title = { Text(Str.t(R.string.backup_password), style = Type.heading, color = p.ink) },
        text = {
            Column {
                Text(Str.f(R.string.at_least_letters_or_numbers_write, Backup.MIN_PASSWORD), style = Type.small, color = p.inkSoft)
                Gap(10.dp); PwField(Str.t(R.string.password), a) { a = it }
                Gap(8.dp); PwField(Str.t(R.string.type_it_again), b) { b = it }
                if (b.isNotEmpty() && a != b) { Gap(6.dp); Text(Str.t(R.string.these_dont_match_yet), style = Type.small, color = p.danger) }
            }
        },
        confirmButton = { TextButtonCalm(Str.t(R.string.save), color = if (ok) p.accent else p.inkFaint) { if (ok) onSet(a) } },
        dismissButton = { TextButtonCalm(Str.t(R.string.cancel), color = p.ink, onClick = onCancel) },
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
