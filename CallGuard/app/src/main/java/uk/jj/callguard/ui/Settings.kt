// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

import uk.jj.callguard.R
import uk.jj.callguard.Shown
import uk.jj.callguard.Str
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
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
import androidx.compose.material3.Icon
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
        if (showBar) TopBar(Str.t(R.string.settings), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            if (!showBar) Text(Str.t(R.string.settings), style = Type.display.copy(fontSize = Type.display.fontSize * 0.9f), color = p.ink, modifier = Modifier.statusBarsPadding().padding(start = 20.dp, top = 8.dp, bottom = 6.dp))
            Group(Str.t(R.string.protection)) {
                ListRow(Icons.Outlined.Shield, Str.t(R.string.protection_status), if (health.ok(s)) Str.t(R.string.everything_is_working) else health.problems(s).first().title, onClick = { nav.go(Route.Fix) })
                Divider()
                ListRow(Icons.Outlined.Mic, Str.t(R.string.how_calls_are_recorded), "${recordersInUse(s)} · ${s.rule.title}", onClick = { nav.go(Route.Capture) })
                if (s.useBuiltIn) {
                    Divider()
                    ListRow(Icons.Outlined.VolumeUp, Str.t(R.string.turn_the_speaker_on), Str.t(R.string.so_callguards_recorder_catches_the_caller), trailing = { CalmSwitch(s.autoSpeaker) { on -> store.updateSettings { it.copy(autoSpeaker = on) } } })
                }
                Divider()
                ListRow(Icons.Outlined.MenuBook, Str.t(R.string.guide_title), Str.t(R.string.guide_card_text), onClick = { nav.go(Route.Guide) })
            }
            Group(Str.t(R.string.evidence)) {
                ListRow(Icons.Outlined.Notes, Str.t(R.string.write_down_what_was_said), Str.t(R.string.on_this_phone_so_you_can), trailing = { CalmSwitch(s.writeDown) { on -> store.updateSettings { it.copy(writeDown = on) }; if (on) platform.writeDownAgain(null) } })
                Divider()
                ListRow(Icons.Outlined.People, Str.t(R.string.people_i_trust), if (s.trusted.isEmpty()) Str.t(R.string.add_up_to_three_people) else s.trusted.joinToString { it.name }, onClick = { nav.go(Route.Trusted) })
                Divider()
                ListRow(Icons.Outlined.WarningAmber, Str.t(R.string.warning_words), if (s.myWords.isEmpty()) Str.t(R.string.built_in_scam_phrases) else Str.f(R.string.built_in_plus_of_your_own, s.myWords.size), onClick = { nav.go(Route.Words) })
            }
            Group(Str.t(R.string.phone_recordings)) {
                ListRow(Icons.Outlined.Refresh, if (busy) Str.t(R.string.looking) else Str.t(R.string.look_for_new_recordings_now), if (last > 0) Str.f(R.string.last_looked, Format.whenText(last, platform.now())) else Str.t(R.string.checks_the_phones_call_recordings_folder), onClick = {
                    if (!busy) { busy = true; platform.importNow(false) { n -> busy = false; platform.toast(if (n == 0) Str.t(R.string.no_new_recordings) else Str.q(R.plurals.new_recordings_kept, n, n)) } }
                })
                Divider()
                ListRow(Icons.Outlined.Download, Str.t(R.string.bring_in_every_call_recording), Str.t(R.string.including_ones_from_before_callguard_and), onClick = {
                    if (!busy) { busy = true; platform.importNow(true) { n -> busy = false; platform.toast(if (n == 0) Str.t(R.string.nothing_new_to_bring_in) else Str.q(R.plurals.recordings_brought_in, n, n)) } }
                })
                Divider()
                ListRow(Icons.Outlined.FolderOpen, Str.t(R.string.another_recordings_folder), Shown.folder(s.folderName).ifBlank { Str.t(R.string.for_phones_that_keep_call_recordings) }, onClick = {
                    platform.pickFolder { uri, name -> if (uri != null) { store.updateSettings { it.copy(folderUri = uri, folderName = name ?: Shown.CHOSEN_FOLDER) }; platform.importNow(false) { } } }
                })
            }
            Group(Str.t(R.string.easy_to_use)) {
                ListRow(Icons.Outlined.PhoneAndroid, Str.t(R.string.simple_layout), Str.t(R.string.one_calm_screen_with_big_buttons), trailing = { CalmSwitch(s.simpleMode) { on -> store.updateSettings { it.copy(simpleMode = on) }; nav.home(); nav.tab = 0 } })
                Divider()
                Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                    Text(Str.t(R.string.writing_size), style = Type.bodyMedium, color = p.ink); Gap(10.dp)
                    Segmented(TextSize.entries.map { it.title }, s.textSize.ordinal) { i -> store.updateSettings { it.copy(textSize = TextSize.entries[i]) } }
                }
                Divider()
                Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                    Text(Str.t(R.string.colours), style = Type.bodyMedium, color = p.ink); Gap(10.dp)
                    Segmented(listOf(Str.t(R.string.like_my_phone), Str.t(R.string.light), Str.t(R.string.dark)), s.theme.ordinal) { i -> store.updateSettings { it.copy(theme = ThemeMode.entries[i]) } }
                }
                Divider()
                ListRow(Icons.Outlined.Animation, Str.t(R.string.less_movement), Str.t(R.string.turns_off_animations), trailing = { CalmSwitch(s.reduceMotion) { on -> store.updateSettings { it.copy(reduceMotion = on) } } })
                Divider()
                ListRow(Icons.Outlined.Language, Str.t(R.string.language), Str.name(Str.language()), onClick = { nav.go(Route.Language) })
            }
            Group(Str.t(R.string.privacy_and_lock)) {
                ListRow(Icons.Outlined.Lock, Str.t(R.string.change_pin), Str.t(R.string.needed_to_open_callguard_and_to), onClick = { nav.go(Route.LockSetup) })
                if (platform.canUseBiometric()) {
                    Divider()
                    ListRow(Icons.Outlined.Fingerprint, Str.t(R.string.fingerprint_or_face), Str.t(R.string.unlock_without_typing_the_pin), trailing = { CalmSwitch(s.lockBiometric) { on -> store.updateSettings { it.copy(lockBiometric = on) } } })
                }
                Divider()
                ListRow(Icons.Outlined.Backup, Str.t(R.string.backup_and_restore), if (s.backupLastAt > 0) Str.f(R.string.last_backup, Format.whenText(s.backupLastAt, platform.now())) else Str.t(R.string.keep_a_locked_copy_somewhere_safe), onClick = { nav.go(Route.Backup) })
                Divider()
                ListRow(Icons.Outlined.Palette, Str.t(R.string.name_and_icon), Str.f(R.string.show_callguard_as_on_the_home, s.appTitle), onClick = { nav.go(Route.AppIcon) })
            }
            Group(Str.t(R.string.about)) {
                ListRow(Icons.Outlined.Info, Str.t(R.string.about_callguard), Str.f(R.string.version, platform.versionName), onClick = { nav.go(Route.About) })
                Divider()
                ListRow(Icons.Outlined.Apps, Str.t(R.string.more_apps), "torusapps.com", onClick = { platform.openUrl(TorusLinks.HOME) })
            }
            Gap(24.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

/** Which recorders are on, in words: "Phone's recorder + CallGuard recorder", or "Off". */
private fun recordersInUse(s: uk.jj.callguard.data.Settings): String {
    val on = ArrayList<String>()
    if (s.usePhoneRecorder) on += Str.t(R.string.phones_recorder)
    if (s.useBuiltIn) on += Str.t(R.string.callguard_recorder)
    return on.joinToString(" + ").ifEmpty { Str.t(R.string.recorders_off) }
}

/** The language the app is shown in: the phone's own, or one picked here. It changes straight away. */
@Composable
fun LanguageScreen(platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val now = Str.language()
    Column(Modifier.fillMaxSize()) {
        TopBar(Str.t(R.string.language), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            for (tag in listOf("") + Str.LANGUAGES) {
                val on = tag == now
                CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), onClick = { if (!on) platform.language(tag) }, border = if (on) p.accent else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (on) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null, tint = if (on) p.accent else p.inkFaint, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(14.dp))
                        Text(Str.name(tag), style = Type.body, color = p.ink)
                    }
                }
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
        TopBar(Str.t(R.string.protection), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            StatusHero(s, health, showFix = false) { }
            if (problems.isEmpty()) {
                Gap(18.dp)
                Text(Str.t(R.string.everything_is_switched_on_theres_nothing), style = Type.body, color = p.inkSoft)
            }
            for (pr in problems) {
                SectionLabel(pr.title)
                when (pr.fix) {
                    Fix.PERMISSIONS -> PermissionsCard(s, health, platform, refresh)
                    Fix.KEEPER -> KeeperCard(health, platform)
                    Fix.CAPTURE -> CalmCard(Modifier.fillMaxWidth()) {
                        Text(pr.detail, style = Type.body, color = p.ink)
                        Gap(10.dp)
                        if (Shown.oneSide(s.captureProblem)) {
                            Gap(4.dp)
                            PrimaryButton(Str.t(R.string.how_to_get_both_voices), Modifier.fillMaxWidth().testTag("voices")) { nav.go(Route.GuidePart(0)) }
                        } else Text(Str.t(R.string.things_to_try_make_sure_no), style = Type.small, color = p.inkSoft)
                        Gap(12.dp)
                        SecondaryButton(Str.t(R.string.got_it), Modifier.fillMaxWidth()) { store.updateSettings { it.copy(captureProblem = "") } }
                    }
                    Fix.PHONE_RECORDER -> if (!s.useBuiltIn && !s.usePhoneRecorder) {
                        Text(pr.detail, style = Type.body, color = p.inkSoft); Gap(12.dp)
                        PrimaryButton(Str.t(R.string.choose_how_to_record), Modifier.fillMaxWidth()) { nav.go(Route.Capture) }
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
        TopBar(Str.t(R.string.recording), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            SectionLabel(Str.t(R.string.which_calls_to_keep))
            RuleChoice(s.rule) { r -> store.updateSettings { it.copy(rule = r) } }
            SectionLabel(Str.t(R.string.recorders))
            BigToggle(Icons.Outlined.Mic, Str.t(R.string.callguards_own_recorder_recommended), Str.t(R.string.records_through_the_microphone_with_the), s.useBuiltIn, p.accent) { on -> store.updateSettings { it.copy(useBuiltIn = on) } }
            if (s.useBuiltIn) {
                Gap(12.dp)
                HeadsetNote()
            }
            Gap(12.dp)
            RecorderCards(s, store, health, platform)
            Gap(16.dp)
            Text(Str.t(R.string.recording_your_own_calls_for_your), style = Type.small, color = p.inkFaint)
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
        TopBar(Str.t(R.string.name_and_icon), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Gap(8.dp)
                LauncherIconPreview(icon, 96.dp)
                Gap(8.dp)
                Text(LauncherSwitcher.label(name), style = Type.bodyMedium, color = p.ink)
                Text(Str.t(R.string.how_it_will_look_on_your), style = Type.small, color = p.inkFaint)
            }
            Gap(8.dp)
            Text(Str.t(R.string.a_plain_name_keeps_callguard_low), style = Type.small, color = p.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            SectionLabel(Str.t(R.string.icon))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                LauncherSwitcher.icons.forEach { i ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(18.dp)).clickable { icon = i }.padding(6.dp)) {
                        Box(Modifier.border(3.dp, if (i == icon) p.ink else Color.Transparent, RoundedCornerShape(22.dp)).padding(4.dp)) { LauncherIconPreview(i, 64.dp) }
                        Text(Str.t(iconRes.getValue(i).third), style = Type.small, color = if (i == icon) p.ink else p.inkSoft)
                    }
                }
            }
            SectionLabel(Str.t(R.string.home_screen_name))
            ChipFlow { LauncherSwitcher.names.forEach { k -> SelectChip(LauncherSwitcher.label(k), k == name) { name = k } } }
            Gap(26.dp)
            PrimaryButton(Str.t(R.string.use_this), Modifier.fillMaxWidth(), enabled = changed) {
                store.updateSettings { it.copy(launcherIcon = icon, launcherName = name) }
                platform.applyLauncher(icon, name)
                platform.toast(Str.t(R.string.your_home_screen_may_take_a))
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
        TopBar(Str.t(R.string.change_pin), onBack = { nav.back() })
        Column(Modifier.fillMaxWidth().weight(1f).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(when (stage) { 0 -> Str.t(R.string.enter_your_current_pin); 1 -> Str.t(R.string.enter_a_new_4_number_pin); else -> Str.t(R.string.enter_it_again_to_check) }, style = Type.heading, color = p.ink)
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
                    0 -> if (Pin.check(entry, s.pinSalt, s.pinHash)) { stage = 1; msg = "" } else msg = Str.t(R.string.that_pin_isnt_right)
                    1 -> { first = entry; stage = 2; msg = "" }
                    else -> if (entry == first) {
                        val salt = Pin.newSalt()
                        store.updateSettings { it.copy(pinSalt = salt, pinHash = Pin.hash(entry, salt), pinLength = 4) }
                        platform.toast(Str.t(R.string.pin_changed)); nav.back()
                    } else { msg = Str.t(R.string.those_didnt_match_start_again); stage = 1 }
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
        TopBar(Str.t(R.string.about), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                LauncherIconPreview("shield", 92.dp)
                Gap(14.dp)
                Text("CallGuard", style = Type.title, color = p.ink)
                Text(Str.f(R.string.version, platform.versionName), style = Type.body, color = p.inkSoft)
                Gap(6.dp)
                Text(TorusLinks.DEVELOPER, style = Type.body, color = p.inkSoft)
                Gap(14.dp)
                Text(Str.t(R.string.keeps_a_private_locked_copy_of), style = Type.body, color = p.inkSoft, textAlign = TextAlign.Center)
                Text(Str.t(R.string.callguard_by_jonathan_jackson_torusapps_com), style = Type.small, color = p.inkSoft, textAlign = TextAlign.Center)
            }
            Column(Modifier.padding(horizontal = 18.dp).clip(CardShape).background(p.surface).border(1.dp, p.line, CardShape)) {
                ListRow(Icons.Outlined.SystemUpdate, Str.t(R.string.check_for_updates), Str.t(R.string.opens_callguards_page_on_torusapps_com), onClick = { platform.openUrl(TorusLinks.PAGE) })
                Divider()
                ListRow(Icons.Outlined.Apps, Str.t(R.string.more_apps), "torusapps.com", onClick = { platform.openUrl(TorusLinks.HOME) })
                Divider()
                ListRow(Icons.Outlined.Policy, Str.t(R.string.privacy_policy), null, onClick = { platform.openUrl(TorusLinks.PRIVACY) })
                Divider()
                ListRow(Icons.Outlined.Email, Str.t(R.string.contact), TorusLinks.EMAIL, onClick = { platform.email(TorusLinks.EMAIL, "CallGuard") })
                Divider()
                ListRow(Icons.Outlined.Code, Str.t(R.string.open_source_gpl_3_0), Str.t(R.string.view_source_and_licence), onClick = { platform.openUrl("https://github.com/CustomGPTer/callguard") })
                Divider()
                ListRow(Icons.Outlined.Description, Str.t(R.string.licences), Str.t(R.string.fonts_and_the_speech_engine), onClick = { nav.go(Route.Licences) })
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
        listOf("DM Sans" to "licences/dmsans-OFL.txt", "Newsreader" to "licences/newsreader-OFL.txt", Str.t(R.string.whisper_cpp_speech_engine_and_model) to "licences/whisper-MIT.txt").map { (n, f) ->
            n to runCatching { ctx.assets.open(f).bufferedReader().readText() }.getOrDefault("SIL Open Font License 1.1")
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar(Str.t(R.string.licences), onBack = { nav.back() })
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
