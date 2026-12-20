// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

import androidx.compose.material.icons.outlined.Code
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uk.jj.callguard.LauncherSwitcher
import uk.jj.callguard.TorusLinks
import uk.jj.callguard.capture.Fix
import uk.jj.callguard.capture.Health
import uk.jj.callguard.data.Store
import uk.jj.callguard.data.TextSize
import uk.jj.callguard.data.ThemeMode
import uk.jj.callguard.logic.Format
import uk.jj.callguard.logic.Pin

@Composable
fun SettingsScreen(store: Store, platform: Platform, nav: Nav, health: Health, showBar: Boolean) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val last by store.lastCheck.collectAsState()
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        if (showBar) TopBar("Settings", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (!showBar) Text("Settings", style = Type.display.copy(fontSize = Type.display.fontSize * 0.9f), color = p.ink, modifier = Modifier.statusBarsPadding().padding(start = 20.dp, top = 8.dp, bottom = 6.dp))
            Group("Protection") {
                ListRow(Icons.Outlined.Shield, "Protection status", if (health.ok(s)) "Everything is working" else health.problems(s).first().title, onClick = { nav.go(Route.Fix) })
                Divider()
                ListRow(Icons.Outlined.Mic, "How calls are recorded", "${if (s.usePhoneRecorder) "Phone's recorder" else ""}${if (s.usePhoneRecorder && s.useBuiltIn) " + " else ""}${if (s.useBuiltIn) "CallGuard recorder" else ""}${if (!s.usePhoneRecorder && !s.useBuiltIn) "Off" else ""} · ${s.rule.title}", onClick = { nav.go(Route.Capture) })
                if (s.useBuiltIn) {
                    Divider()
                    ListRow(Icons.Outlined.VolumeUp, "Turn the speaker on", "So CallGuard's recorder catches the caller clearly", trailing = { CalmSwitch(s.autoSpeaker) { on -> store.updateSettings { it.copy(autoSpeaker = on) } } })
                }
            }
            Group("Evidence") {
                ListRow(Icons.Outlined.Notes, "Write down what was said", "On this phone, so you can read calls back", trailing = { CalmSwitch(s.writeDown) { on -> store.updateSettings { it.copy(writeDown = on) }; if (on) platform.writeDownAgain(null) } })
                Divider()
                ListRow(Icons.Outlined.People, "People I trust", if (s.trusted.isEmpty()) "Add up to three people" else s.trusted.joinToString { it.name }, onClick = { nav.go(Route.Trusted) })
                Divider()
                ListRow(Icons.Outlined.WarningAmber, "Warning words", if (s.myWords.isEmpty()) "Built-in scam phrases" else "Built in, plus ${s.myWords.size} of your own", onClick = { nav.go(Route.Words) })
            }
            Group("Phone recordings") {
                ListRow(Icons.Outlined.Refresh, if (busy) "Looking…" else "Look for new recordings now", if (last > 0) "Last looked ${Format.whenText(last, platform.now())}" else "Checks the phone's call recordings folder", onClick = {
                    if (!busy) { busy = true; platform.importNow(false) { n -> busy = false; platform.toast(if (n == 0) "No new recordings" else "$n new recording${if (n == 1) "" else "s"} kept") } }
                })
                Divider()
                ListRow(Icons.Outlined.Download, "Bring in every call recording", "Including ones from before CallGuard, and ones from saved contacts", onClick = {
                    if (!busy) { busy = true; platform.importNow(true) { n -> busy = false; platform.toast(if (n == 0) "Nothing new to bring in" else "$n recording${if (n == 1) "" else "s"} brought in") } }
                })
                Divider()
                ListRow(Icons.Outlined.FolderOpen, "Another recordings folder", s.folderName.ifBlank { "For phones that keep call recordings somewhere unusual" }, onClick = {
                    platform.pickFolder { uri, name -> if (uri != null) { store.updateSettings { it.copy(folderUri = uri, folderName = name ?: "Chosen folder") }; platform.importNow(false) { } } }
                })
            }
            Group("Easy to use") {
                ListRow(Icons.Outlined.PhoneAndroid, "Simple layout", "One calm screen with big buttons", trailing = { CalmSwitch(s.simpleMode) { on -> store.updateSettings { it.copy(simpleMode = on) }; nav.home(); nav.tab = 0 } })
                Divider()
                Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                    Text("Writing size", style = Type.bodyMedium, color = p.ink); Gap(10.dp)
                    Segmented(TextSize.entries.map { it.title }, s.textSize.ordinal) { i -> store.updateSettings { it.copy(textSize = TextSize.entries[i]) } }
                }
                Divider()
                Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                    Text("Colours", style = Type.bodyMedium, color = p.ink); Gap(10.dp)
                    Segmented(listOf("Like my phone", "Light", "Dark"), s.theme.ordinal) { i -> store.updateSettings { it.copy(theme = ThemeMode.entries[i]) } }
                }
                Divider()
                ListRow(Icons.Outlined.Animation, "Less movement", "Turns off animations", trailing = { CalmSwitch(s.reduceMotion) { on -> store.updateSettings { it.copy(reduceMotion = on) } } })
            }
            Group("Privacy and lock") {
                ListRow(Icons.Outlined.Lock, "Change PIN", "Needed to open CallGuard and to delete recordings", onClick = { nav.go(Route.LockSetup) })
                if (platform.canUseBiometric()) {
                    Divider()
                    ListRow(Icons.Outlined.Fingerprint, "Fingerprint or face", "Unlock without typing the PIN", trailing = { CalmSwitch(s.lockBiometric) { on -> store.updateSettings { it.copy(lockBiometric = on) } } })
                }
                Divider()
                ListRow(Icons.Outlined.Backup, "Backup and restore", if (s.backupLastAt > 0) "Last backup ${Format.whenText(s.backupLastAt, platform.now())}" else "Keep a locked copy somewhere safe", onClick = { nav.go(Route.Backup) })
                Divider()
                ListRow(Icons.Outlined.Palette, "Name and icon", "Show CallGuard as \"${s.appTitle}\" on the home screen", onClick = { nav.go(Route.AppIcon) })
            }
            Group("About") {
                ListRow(Icons.Outlined.Info, "About CallGuard", "Version ${platform.versionName}", onClick = { nav.go(Route.About) })
                Divider()
                ListRow(Icons.Outlined.Apps, "More apps", "torusapps.com", onClick = { platform.openUrl(TorusLinks.HOME) })
            }
            Gap(24.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.padding(horizontal = 18.dp)) {
        SectionLabel(title, Modifier.padding(start = 4.dp))
        Column(Modifier.fillMaxWidth().clip(CardShape).background(p.surface).border(1.dp, p.line, CardShape)) { content() }
    }
}

/** Shows anything stopping CallGuard, each with the steps to put it right. */
@Composable
fun FixScreen(store: Store, platform: Platform, nav: Nav, health: Health, refresh: () -> Unit) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val problems = health.problems(s)
    Column(Modifier.fillMaxSize()) {
        TopBar("Protection", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            StatusHero(s, health, showFix = false) { }
            if (problems.isEmpty()) {
                Gap(18.dp)
                Text("Everything is switched on. There's nothing you need to do during a call.", style = Type.body, color = p.inkSoft)
            }
            for (pr in problems) {
                SectionLabel(pr.title)
                when (pr.fix) {
                    Fix.PERMISSIONS -> PermissionsCard(s, health, platform, refresh)
                    Fix.KEEPER -> KeeperCard(health, platform)
                    Fix.CAPTURE -> CalmCard(Modifier.fillMaxWidth()) {
                        Text(pr.detail, style = Type.body, color = p.ink)
                        Gap(10.dp)
                        Text("Things to try: make sure no other app is using the microphone, check Microphone access is on in the quick settings panel, and keep the call keeper switched on. If your phone has its own call recorder, switching that on is the most reliable way.", style = Type.small, color = p.inkSoft)
                        Gap(12.dp)
                        SecondaryButton("Got it", Modifier.fillMaxWidth()) { store.updateSettings { it.copy(captureProblem = "") } }
                    }
                    Fix.PHONE_RECORDER -> if (!s.useBuiltIn && !s.usePhoneRecorder) {
                        Text(pr.detail, style = Type.body, color = p.inkSoft); Gap(12.dp)
                        PrimaryButton("Choose how to record", Modifier.fillMaxWidth()) { nav.go(Route.Capture) }
                    } else PhoneRecorderCard(s, store, platform)
                }
            }
            Gap(24.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

/** Which recorder(s) to use and which calls to keep. */
@Composable
fun CaptureScreen(store: Store, platform: Platform, nav: Nav, health: Health, refresh: () -> Unit) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    Column(Modifier.fillMaxSize()) {
        TopBar("Recording", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            SectionLabel("Which calls to keep")
            RuleChoice(s.rule) { r -> store.updateSettings { it.copy(rule = r) } }
            SectionLabel("Recorders")
            BigToggle(Icons.Outlined.Mic, "CallGuard's own recorder (recommended)", "Records through the microphone with the speaker on. Silent: the caller is never told.", s.useBuiltIn, p.accent) { on -> store.updateSettings { it.copy(useBuiltIn = on) } }
            Gap(12.dp)
            RecorderCards(s, store, health, platform)
            Gap(16.dp)
            Text("Recording your own calls for your own use is allowed in the UK.", style = Type.small, color = p.inkFaint)
            Gap(24.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
fun AppIconScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    var icon by remember { mutableStateOf(s.launcherIcon) }
    var name by remember { mutableStateOf(s.launcherName) }
    val changed = icon != s.launcherIcon || name != s.launcherName
    Column(Modifier.fillMaxSize()) {
        TopBar("Name and icon", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Gap(8.dp)
                LauncherIconPreview(icon, 96.dp)
                Gap(8.dp)
                Text(LauncherSwitcher.names.first { it.first == name }.second, style = Type.bodyMedium, color = p.ink)
                Text("How it will look on your home screen", style = Type.small, color = p.inkFaint)
            }
            Gap(8.dp)
            Text("A plain name keeps CallGuard low-key if someone else sees your screen, for example a scammer who has talked you into sharing it.", style = Type.small, color = p.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            SectionLabel("Icon")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                LauncherSwitcher.icons.forEach { i ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(18.dp)).clickable { icon = i }.padding(6.dp)) {
                        Box(Modifier.border(3.dp, if (i == icon) p.ink else Color.Transparent, RoundedCornerShape(22.dp)).padding(4.dp)) { LauncherIconPreview(i, 64.dp) }
                        Text(iconRes.getValue(i).third, style = Type.small, color = if (i == icon) p.ink else p.inkSoft)
                    }
                }
            }
            SectionLabel("Home-screen name")
            ChipFlow { LauncherSwitcher.names.forEach { (k, v) -> SelectChip(v, k == name) { name = k } } }
            Gap(26.dp)
            PrimaryButton("Use this", Modifier.fillMaxWidth(), enabled = changed) {
                store.updateSettings { it.copy(launcherIcon = icon, launcherName = name) }
                platform.applyLauncher(icon, name)
                platform.toast("Your home screen may take a moment to update")
                nav.back()
            }
            Gap(24.dp)
        }
    }
}

@Composable
fun ChangePinScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    var stage by remember { mutableStateOf(if (s.hasPin) 0 else 1) }  // 0 current, 1 new, 2 confirm
    var entry by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        TopBar("Change PIN", onBack = { nav.back() })
        Column(Modifier.fillMaxWidth().weight(1f).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(when (stage) { 0 -> "Enter your current PIN"; 1 -> "Enter a new 4-number PIN"; else -> "Enter it again to check" }, style = Type.heading, color = p.ink)
            Gap(6.dp)
            Text(msg, style = Type.body, color = p.danger)
            Gap(18.dp)
            PinDots(entry.length, 4)
            Gap(28.dp)
            PinPad(onDigit = { d ->
                if (entry.length >= 4) return@PinPad
                entry += d
                if (entry.length < 4) return@PinPad
                when (stage) {
                    0 -> if (Pin.check(entry, s.pinSalt, s.pinHash)) { stage = 1; msg = "" } else msg = "That PIN isn't right"
                    1 -> { first = entry; stage = 2; msg = "" }
                    else -> if (entry == first) {
                        val salt = Pin.newSalt()
                        store.updateSettings { it.copy(pinSalt = salt, pinHash = Pin.hash(entry, salt), pinLength = 4) }
                        platform.toast("PIN changed"); nav.back()
                    } else { msg = "Those didn't match. Start again."; stage = 1 }
                }
                entry = ""
            }, onBack = { entry = entry.dropLast(1) })
        }
    }
}

@Composable
fun AboutScreen(platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize()) {
        TopBar("About", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                LauncherIconPreview("shield", 92.dp)
                Gap(14.dp)
                Text("CallGuard", style = Type.title, color = p.ink)
                Text("Version ${platform.versionName}", style = Type.body, color = p.inkSoft)
                Gap(6.dp)
                Text(TorusLinks.DEVELOPER, style = Type.body, color = p.inkSoft)
                Gap(14.dp)
                Text("Keeps a private, locked copy of calls from scammers and fraudsters, for the person who uses this phone. No internet access, no account, no adverts, no tracking.", style = Type.body, color = p.inkSoft, textAlign = TextAlign.Center)
                Text("CallGuard by Jonathan Jackson – torusapps.com. Free software under GPL-3.0.", style = Type.small, color = p.inkSoft, textAlign = TextAlign.Center)
            }
            Column(Modifier.padding(horizontal = 18.dp).clip(CardShape).background(p.surface).border(1.dp, p.line, CardShape)) {
                ListRow(Icons.Outlined.SystemUpdate, "Check for updates", "Opens CallGuard's page on torusapps.com", onClick = { platform.openUrl(TorusLinks.PAGE) })
                Divider()
                ListRow(Icons.Outlined.Apps, "More apps", "torusapps.com", onClick = { platform.openUrl(TorusLinks.HOME) })
                Divider()
                ListRow(Icons.Outlined.Policy, "Privacy policy", null, onClick = { platform.openUrl(TorusLinks.PRIVACY) })
                Divider()
                ListRow(Icons.Outlined.Email, "Contact", TorusLinks.EMAIL, onClick = { platform.email(TorusLinks.EMAIL, "CallGuard") })
                Divider()
                ListRow(Icons.Outlined.Code, "Open source (GPL-3.0)", "View source and licence", onClick = { platform.openUrl("https://github.com/CustomGPTer/callguard") })
                Divider()
                ListRow(Icons.Outlined.Description, "Licences", "Fonts and the speech engine", onClick = { nav.go(Route.Licences) })
            }
            Gap(24.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
fun LicencesScreen(nav: Nav) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val texts = remember {
        listOf("DM Sans" to "licences/dmsans-OFL.txt", "Newsreader" to "licences/newsreader-OFL.txt", "whisper.cpp speech engine and model" to "licences/whisper-MIT.txt").map { (n, f) ->
            n to runCatching { ctx.assets.open(f).bufferedReader().readText() }.getOrDefault("SIL Open Font License 1.1")
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("Licences", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            texts.forEach { (n, t) ->
                SectionLabel(n)
                CalmCard(Modifier.fillMaxWidth()) { Text(t, style = Type.small, color = p.inkSoft) }
            }
            Gap(24.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}
