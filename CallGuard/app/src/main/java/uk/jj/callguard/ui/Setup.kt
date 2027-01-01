// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

import uk.jj.callguard.R
import uk.jj.callguard.Str
import android.Manifest
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uk.jj.callguard.capture.Health
import uk.jj.callguard.data.RecordRule
import uk.jj.callguard.data.Settings
import uk.jj.callguard.data.Store
import uk.jj.callguard.data.TextSize
import uk.jj.callguard.logic.Pin

private enum class Step { WELCOME, TEXT, PIN, ALLOW, RECORDER, VOICES, RULE, EARLIER, DONE }

/** First-run setup: a few big, plain steps. Each one can be changed later in Settings. */
@Composable
fun Setup(store: Store, platform: Platform, health: Health, refresh: () -> Unit, start: Int = 0) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    var at by rememberSaveable { mutableIntStateOf(start) }
    var earlier by remember { mutableIntStateOf(-1) }
    val steps = Step.entries.filter { it != Step.EARLIER || (s.usePhoneRecorder && earlier > 0) }
    val step = steps[at.coerceIn(0, steps.lastIndex)]
    LaunchedEffect(Unit) {
        // CallGuard's own recorder on every phone: it is the one that never tells the caller.
        if (s.setupAt == 0L) store.updateSettings { it.copy(setupAt = platform.now(), importFrom = platform.now(), usePhoneRecorder = false, useBuiltIn = true) }
    }
    LaunchedEffect(step) { if (step == Step.RULE && s.usePhoneRecorder) platform.countEarlier { earlier = it } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        // Progress
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.forEachIndexed { i, _ ->
                val w by animateDpAsState(if (i == at) 26.dp else 8.dp, tween(250), label = "dot")
                Box(Modifier.height(8.dp).width(w).clip(CircleShape).background(if (i <= at) p.accent else p.line))
            }
        }
        AnimatedContent(step, Modifier.weight(1f), transitionSpec = { (slideInHorizontally(tween(260)) { it / 6 } + fadeIn(tween(220))) togetherWith fadeOut(tween(140)) }, label = "step") { st ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
                when (st) {
                    Step.WELCOME -> Welcome()
                    Step.TEXT -> TextStep(s, store)
                    Step.PIN -> PinStep(s, store, platform) { }
                    Step.ALLOW -> {
                        StepTitle(Str.t(R.string.allow_what_callguard_needs), Str.t(R.string.android_asks_you_to_agree_to))
                        PermissionsCard(s, health, platform, refresh)
                    }
                    Step.RECORDER -> {
                        StepTitle(Str.t(R.string.how_calls_are_recorded), Str.t(R.string.callguard_records_the_call_itself_and))
                        RecorderCards(s, store, health, platform)
                    }
                    Step.VOICES -> {
                        StepTitle(Str.t(R.string.g1_title), Str.t(R.string.g1_intro))
                        BothVoices()
                        Gap(12.dp)
                        HeadsetNote()
                    }
                    Step.RULE -> {
                        StepTitle(Str.t(R.string.which_calls_to_keep), Str.t(R.string.you_can_change_this_any_time))
                        RuleChoice(s.rule) { r -> store.updateSettings { it.copy(rule = r) } }
                    }
                    Step.EARLIER -> {
                        StepTitle(Str.t(R.string.earlier_call_recordings), Str.q(R.plurals.earlier_recordings, earlier, earlier))
                        PrimaryButton(Str.t(R.string.bring_them_in), Modifier.fillMaxWidth().testTag("import")) {
                            platform.importNow(true) { n -> platform.toast(Str.q(R.plurals.recordings_brought_in, n, n)); earlier = 0; at = steps.indexOf(Step.DONE).coerceAtLeast(0) }
                        }
                        Gap(10.dp)
                        Text(Str.t(R.string.the_originals_stay_where_they_are), style = Type.small, color = p.inkFaint)
                    }
                    Step.DONE -> Done(s, health)
                }
                Gap(24.dp)
            }
        }
        // Buttons, docked at the bottom.
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (at > 0 && step != Step.DONE) TextButtonCalm(Str.t(R.string.back)) { at-- } else Spacer(Modifier.width(1.dp))
            Spacer(Modifier.weight(1f))
            val canGo = when (step) { Step.PIN -> s.hasPin; else -> true }
            PrimaryButton(
                when (step) { Step.WELCOME -> Str.t(R.string.get_started); Step.DONE -> Str.t(R.string.open_callguard); Step.EARLIER -> Str.t(R.string.not_now); else -> Str.t(R.string.next) },
                Modifier.testTag("next"), enabled = canGo,
            ) {
                if (step == Step.DONE) { store.updateSettings { it.copy(onboarded = true) }; platform.started() }
                else { at = (at + 1).coerceAtMost(steps.lastIndex); refresh() }
            }
        }
    }
}

@Composable
private fun StepTitle(title: String, sub: String) {
    val p = LocalPalette.current
    Gap(8.dp)
    Text(title, style = Type.display, color = p.ink)
    Gap(10.dp)
    Text(sub, style = Type.body, color = p.inkSoft)
    Gap(22.dp)
}

@Composable
private fun Welcome() {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(20.dp)
        BrandIcon(Modifier.size(132.dp))
        Gap(24.dp)
        Text(Str.t(R.string.welcome_to_callguard), style = Type.display, color = p.ink, textAlign = TextAlign.Center)
        Gap(10.dp)
        Text(Str.t(R.string.callguard_quietly_keeps_a_copy_of), style = Type.body, color = p.inkSoft, textAlign = TextAlign.Center)
    }
    Gap(26.dp)
    CalmCard(Modifier.fillMaxWidth()) {
        ProtectLine(Icons.Outlined.VolumeOff, Str.t(R.string.the_caller_cant_tell), Str.t(R.string.no_beep_no_tone_no_message))
        Gap(14.dp)
        ProtectLine(Icons.Outlined.Lock, Str.t(R.string.locked_away), Str.t(R.string.every_recording_is_encrypted_on_this))
        Gap(14.dp)
        ProtectLine(Icons.Outlined.Fingerprint, Str.t(R.string.proof_its_real), Str.t(R.string.a_fingerprint_shows_the_recording_hasnt))
        Gap(14.dp)
        ProtectLine(Icons.Outlined.CloudOff, Str.t(R.string.stays_on_your_phone), Str.t(R.string.callguard_has_no_internet_access_nothing_2))
    }
}

@Composable
private fun TextStep(s: Settings, store: Store) {
    val p = LocalPalette.current
    StepTitle(Str.t(R.string.make_it_easy_to_read), Str.t(R.string.pick_the_writing_size_thats_comfortable))
    TextSize.entries.forEach { t ->
        val on = s.textSize == t
        CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), onClick = { store.updateSettings { it.copy(textSize = t) } }, border = if (on) p.accent else null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (on) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null, tint = if (on) p.accent else p.inkFaint, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(14.dp))
                Text(t.title, style = Type.body.copy(fontSize = Type.body.fontSize * (t.scale / s.textSize.scale)), color = p.ink)
            }
        }
    }
    Gap(10.dp)
    BigToggle(Icons.Outlined.PhoneAndroid, Str.t(R.string.simple_layout), Str.t(R.string.one_calm_screen_with_big_buttons_2), s.simpleMode, p.accent) { on ->
        store.updateSettings { it.copy(simpleMode = on) }
    }
}

@Composable
private fun PinStep(s: Settings, store: Store, platform: Platform, onSet: () -> Unit) {
    val p = LocalPalette.current
    var first by remember { mutableStateOf("") }
    var entry by remember { mutableStateOf("") }
    var mismatch by remember { mutableStateOf(false) }
    val done = s.hasPin
    StepTitle(Str.t(R.string.choose_a_pin), if (done) Str.t(R.string.your_pin_is_set_recordings_can) else Str.t(R.string.recordings_are_locked_behind_this_pin))
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (done) {
            Icon(Icons.Outlined.CheckCircle, null, tint = p.safe, modifier = Modifier.size(64.dp))
            Gap(10.dp)
            Text(Str.t(R.string.pin_set), style = Type.heading, color = p.ink)
            Gap(8.dp)
            TextButtonCalm(Str.t(R.string.choose_a_different_pin), color = p.accent) { store.updateSettings { it.copy(pinHash = "", pinSalt = "") }; first = ""; entry = "" }
        } else {
            Text(if (mismatch) Str.t(R.string.those_didnt_match_start_again) else if (first.isEmpty()) Str.t(R.string.enter_4_numbers) else Str.t(R.string.enter_them_again_to_check), style = Type.bodyMedium, color = if (mismatch) p.danger else p.inkSoft)
            Gap(16.dp)
            PinDots(entry.length, 4)
            Gap(22.dp)
            PinPad(onDigit = { d ->
                if (entry.length >= 4) return@PinPad
                entry += d; mismatch = false
                if (entry.length == 4) {
                    if (first.isEmpty()) { first = entry; entry = "" }
                    else if (first == entry) {
                        val salt = Pin.newSalt()
                        store.updateSettings { it.copy(pinSalt = salt, pinHash = Pin.hash(entry, salt), pinLength = 4) }
                        onSet()
                    } else { mismatch = true; first = ""; entry = "" }
                }
            }, onBack = { entry = entry.dropLast(1) })
        }
    }
    if (done && platform.canUseBiometric()) {
        Gap(18.dp)
        BigToggle(Icons.Outlined.Fingerprint, Str.t(R.string.unlock_with_fingerprint_or_face), Str.t(R.string.quicker_than_typing_the_pin_the), s.lockBiometric, p.accent) { on -> store.updateSettings { it.copy(lockBiometric = on) } }
    }
}

@Composable
private fun Done(s: Settings, health: Health) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(30.dp)
        BrandIcon(Modifier.size(132.dp))
        Gap(22.dp)
        Text(if (health.ok(s)) Str.t(R.string.youre_protected) else Str.t(R.string.nearly_there), style = Type.display, color = p.ink, textAlign = TextAlign.Center)
        Gap(10.dp)
        Text(
            if (health.ok(s)) Str.f(R.string.you_dont_need_to_do_anything, ruleLine(s)) else Str.t(R.string.one_or_two_things_still_need),
            style = Type.body, color = p.inkSoft, textAlign = TextAlign.Center,
        )
    }
}

/** The three keep rules as big choices. */
@Composable
fun RuleChoice(rule: RecordRule, onPick: (RecordRule) -> Unit) {
    val p = LocalPalette.current
    RecordRule.entries.forEach { r ->
        val on = r == rule
        CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("rule_${r.name}"), onClick = { onPick(r) }, border = if (on) p.accent else null) {
            Row {
                Icon(if (on) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null, tint = if (on) p.accent else p.inkFaint, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (r == RecordRule.UNKNOWN) Str.f(R.string.recommended, r.title) else r.title, style = Type.bodyMedium, color = p.ink)
                    Gap(2.dp)
                    Text(r.help, style = Type.small, color = p.inkSoft)
                }
            }
        }
    }
}

/** Runtime permissions, with one button that asks for all the missing ones. */
@Composable
fun PermissionsCard(s: Settings, health: Health, platform: Platform, refresh: () -> Unit) {
    val p = LocalPalette.current
    val needed = health.needed(s)
    CalmCard(Modifier.fillMaxWidth()) {
        needed.forEachIndexed { i, perm ->
            val ok = perm in health.granted
            Row(Modifier.fillMaxWidth().padding(bottom = if (i == needed.lastIndex) 0.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null, tint = if (ok) p.safe else p.inkFaint, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(Health.friendly(perm).replaceFirstChar { it.uppercase(Str.locale()) }, style = Type.bodyMedium, color = p.ink)
                    Text(why(perm), style = Type.small, color = p.inkSoft)
                }
            }
        }
    }
    Gap(16.dp)
    if (needed.any { it !in health.granted }) PrimaryButton(Str.t(R.string.allow), Modifier.fillMaxWidth().testTag("allow")) {
        platform.requestPermissions(needed.filter { it !in health.granted }) { refresh() }
    } else Text(Str.t(R.string.all_allowed_thank_you), style = Type.bodyMedium, color = p.safe)
}

private fun why(perm: String) = when (perm) {
    Manifest.permission.RECORD_AUDIO -> Str.t(R.string.to_record_the_call)
    Manifest.permission.READ_PHONE_STATE -> Str.t(R.string.to_know_when_a_call_starts)
    Manifest.permission.READ_CALL_LOG -> Str.t(R.string.to_label_each_recording_with_the)
    Manifest.permission.READ_CONTACTS -> Str.t(R.string.to_tell_strangers_from_people_you)
    Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_EXTERNAL_STORAGE -> Str.t(R.string.to_pick_up_recordings_made_by)
    Manifest.permission.POST_NOTIFICATIONS -> Str.t(R.string.for_the_quiet_notice_during_a)
    else -> ""
}

/**
 * CallGuard's own recorder (silent, the default on every phone) with its setup steps, and the optional phone recorder.
 * Many phones' own recorders, including newer Samsung and Pixel phones, now tell the caller they're being recorded,
 * so that one is off unless the person turns it on knowing that.
 */
@Composable
fun RecorderCards(s: Settings, store: Store, health: Health, platform: Platform) {
    val p = LocalPalette.current
    if (s.useBuiltIn) KeeperCard(health, platform)
    Gap(18.dp)
    BigToggle(Icons.Outlined.PhoneAndroid, Str.t(R.string.also_pick_up_my_phones_own), Str.t(R.string.if_you_record_calls_with_your), s.usePhoneRecorder, p.accent) { on ->
        store.updateSettings { it.copy(usePhoneRecorder = on) }
    }
    Gap(8.dp)
    Text(Str.t(R.string.careful_many_phones_own_call_recorders),
        style = Type.small, color = p.warn, modifier = Modifier.padding(horizontal = 4.dp))
    if (s.usePhoneRecorder && platform.isSamsung) {
        Gap(14.dp)
        PhoneRecorderCard(s, store, platform)
    }
}

@Composable
fun PhoneRecorderCard(s: Settings, store: Store, platform: Platform) {
    val p = LocalPalette.current
    CalmCard(Modifier.fillMaxWidth()) {
        Text(if (s.rule == RecordRule.MANUAL) Str.t(R.string.record_with_samsungs_record_button) else Str.t(R.string.switch_on_samsungs_automatic_call_recording), style = Type.heading, color = p.ink)
        Gap(6.dp)
        Text(Str.t(R.string.newer_samsung_phones_say_this_call), style = Type.small, color = p.warn)
        Gap(12.dp)
        val steps = if (s.rule == RecordRule.MANUAL) listOf(
            Str.t(R.string.during_a_call_you_want_to),
            Str.t(R.string.tap_record_call_samsung_saves_it),
            Str.t(R.string.if_youd_rather_not_have_to),
        ) else listOf(
            Str.t(R.string.open_the_phone_app_button_below),
            Str.t(R.string.tap_the_three_dots_at_the),
            Str.t(R.string.tap_record_calls_then_auto_record),
            Str.f(R.string.choose, if (s.rule == RecordRule.ALL) Str.t(R.string.all_calls) else Str.t(R.string.calls_with_unsaved_numbers)),
        )
        steps.forEachIndexed { i, t -> NumberedLine(i + 1, t) }
        Gap(6.dp)
        SecondaryButton(Str.t(R.string.open_the_phone_app), Modifier.fillMaxWidth(), icon = Icons.Outlined.PhoneAndroid) { platform.openPhoneApp() }
        Gap(12.dp)
        BigToggle(Icons.Outlined.CheckCircle, if (s.rule == RecordRule.MANUAL) Str.t(R.string.i_know_how_to_do_this) else Str.t(R.string.ive_switched_it_on), Str.t(R.string.tick_once_its_done), s.phoneRecorderConfirmed, p.safe) { on ->
            store.updateSettings { it.copy(phoneRecorderConfirmed = on, usePhoneRecorder = true) }
        }
    }
}

/** Turning on the accessibility service, including Android 13's "restricted setting" step for apps from outside the Play Store. */
@Composable
fun KeeperCard(health: Health, platform: Platform) {
    val p = LocalPalette.current
    CalmCard(Modifier.fillMaxWidth(), border = if (health.keeperOn) p.safe else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Str.t(R.string.turn_on_the_call_keeper), style = Type.heading, color = p.ink, modifier = Modifier.weight(1f))
            Pill(if (health.keeperOn) Str.t(R.string.keeper_on) else Str.t(R.string.keeper_off), if (health.keeperOn) p.safe else p.warn)
        }
        Gap(10.dp)
        if (health.keeperOn) {
            Text(Str.t(R.string.the_call_keeper_is_on_callguard), style = Type.body, color = p.inkSoft)
        } else {
            Text(Str.t(R.string.android_only_lets_an_app_record), style = Type.body, color = p.inkSoft)
            Gap(12.dp)
            NumberedLine(1, Str.t(R.string.tap_open_accessibility_below))
            NumberedLine(2, Str.f(R.string.tap_installed_apps_or_downloaded_apps, Str.phone(R.string.guard_service_label)))
            NumberedLine(3, Str.t(R.string.switch_it_on_and_tap_allow))
            SecondaryButton(Str.t(R.string.open_accessibility), Modifier.fillMaxWidth().testTag("a11y"), icon = Icons.Outlined.Accessibility) { platform.openAccessibility() }
            if (platform.sdk >= 33) {
                Gap(16.dp)
                Text(Str.t(R.string.greyed_out_or_says_restricted_setting), style = Type.bodyMedium, color = p.ink)
                Gap(4.dp)
                Text(Str.t(R.string.android_does_this_for_apps_that), style = Type.small, color = p.inkSoft)
                Gap(10.dp)
                SecondaryButton(Str.t(R.string.open_app_info), Modifier.fillMaxWidth()) { platform.openAppInfo() }
            }
        }
    }
}

@Composable
fun NumberedLine(n: Int, text: String) {
    val p = LocalPalette.current
    Row(Modifier.padding(bottom = 12.dp)) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(p.accentSoft), contentAlignment = Alignment.Center) { Text("$n", style = Type.smallMedium, color = p.accent) }
        Spacer(Modifier.width(12.dp))
        Text(text, style = Type.body, color = p.ink, modifier = Modifier.weight(1f))
    }
}
