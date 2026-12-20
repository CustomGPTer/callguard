// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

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

private enum class Step { WELCOME, TEXT, PIN, ALLOW, RECORDER, RULE, EARLIER, DONE }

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
                        StepTitle("Allow what CallGuard needs", "Android asks you to agree to each of these. CallGuard uses them only to keep and label your calls, on this phone.")
                        PermissionsCard(s, health, platform, refresh)
                    }
                    Step.RECORDER -> {
                        StepTitle("How calls are recorded", "CallGuard records the call itself and turns the speaker on so it catches the caller clearly. No beep, no tone, no message: the caller can't tell.")
                        RecorderCards(s, store, health, platform)
                    }
                    Step.RULE -> {
                        StepTitle("Which calls to keep", "You can change this any time.")
                        RuleChoice(s.rule) { r -> store.updateSettings { it.copy(rule = r) } }
                    }
                    Step.EARLIER -> {
                        StepTitle("Earlier call recordings", "Your phone already has $earlier call recording${if (earlier == 1) "" else "s"} from before today. CallGuard can lock them away too, so you have them as evidence.")
                        PrimaryButton("Bring them in", Modifier.fillMaxWidth().testTag("import")) {
                            platform.importNow(true) { n -> platform.toast("$n recording${if (n == 1) "" else "s"} brought in"); earlier = 0; at = steps.indexOf(Step.DONE).coerceAtLeast(0) }
                        }
                        Gap(10.dp)
                        Text("The originals stay where they are, in your phone's recordings folder.", style = Type.small, color = p.inkFaint)
                    }
                    Step.DONE -> Done(s, health)
                }
                Gap(24.dp)
            }
        }
        // Buttons, docked at the bottom.
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 22.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (at > 0 && step != Step.DONE) TextButtonCalm("Back") { at-- } else Spacer(Modifier.width(1.dp))
            Spacer(Modifier.weight(1f))
            val canGo = when (step) { Step.PIN -> s.hasPin; else -> true }
            PrimaryButton(
                when (step) { Step.WELCOME -> "Get started"; Step.DONE -> "Open CallGuard"; Step.EARLIER -> "Not now"; else -> "Next" },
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
        Text("Welcome to CallGuard", style = Type.display, color = p.ink, textAlign = TextAlign.Center)
        Gap(10.dp)
        Text("CallGuard quietly keeps a copy of calls from scammers and fraudsters, so you have proof of what was said.", style = Type.body, color = p.inkSoft, textAlign = TextAlign.Center)
    }
    Gap(26.dp)
    CalmCard(Modifier.fillMaxWidth()) {
        ProtectLine(Icons.Outlined.VolumeOff, "The caller can't tell", "No beep, no tone, no message. Nothing changes on their end.")
        Gap(14.dp)
        ProtectLine(Icons.Outlined.Lock, "Locked away", "Every recording is encrypted on this phone, behind your PIN.")
        Gap(14.dp)
        ProtectLine(Icons.Outlined.Fingerprint, "Proof it's real", "A fingerprint shows the recording hasn't been changed.")
        Gap(14.dp)
        ProtectLine(Icons.Outlined.CloudOff, "Stays on your phone", "CallGuard has no internet access. Nothing is ever sent anywhere.")
    }
}

@Composable
private fun TextStep(s: Settings, store: Store) {
    val p = LocalPalette.current
    StepTitle("Make it easy to read", "Pick the writing size that's comfortable. This is how it will look.")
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
    BigToggle(Icons.Outlined.PhoneAndroid, "Simple layout", "One calm screen with big buttons. Turn off for tabs and extra options.", s.simpleMode, p.accent) { on ->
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
    StepTitle("Choose a PIN", if (done) "Your PIN is set. Recordings can only be opened or deleted with it." else "Recordings are locked behind this PIN, so no one else can listen to them or delete them.")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (done) {
            Icon(Icons.Outlined.CheckCircle, null, tint = p.safe, modifier = Modifier.size(64.dp))
            Gap(10.dp)
            Text("PIN set", style = Type.heading, color = p.ink)
            Gap(8.dp)
            TextButtonCalm("Choose a different PIN", color = p.accent) { store.updateSettings { it.copy(pinHash = "", pinSalt = "") }; first = ""; entry = "" }
        } else {
            Text(if (mismatch) "Those didn't match. Start again." else if (first.isEmpty()) "Enter 4 numbers" else "Enter them again to check", style = Type.bodyMedium, color = if (mismatch) p.danger else p.inkSoft)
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
        BigToggle(Icons.Outlined.Fingerprint, "Unlock with fingerprint or face", "Quicker than typing the PIN. The PIN still works.", s.lockBiometric, p.accent) { on -> store.updateSettings { it.copy(lockBiometric = on) } }
    }
}

@Composable
private fun Done(s: Settings, health: Health) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Gap(30.dp)
        BrandIcon(Modifier.size(132.dp))
        Gap(22.dp)
        Text(if (health.ok(s)) "You're protected" else "Nearly there", style = Type.display, color = p.ink, textAlign = TextAlign.Center)
        Gap(10.dp)
        Text(
            if (health.ok(s)) ruleLine(s) + " You don't need to do anything during a call." else "One or two things still need switching on. The home screen will show you what, with a button to fix it.",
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
                    Text(r.title + if (r == RecordRule.UNKNOWN) "  (recommended)" else "", style = Type.bodyMedium, color = p.ink)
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
                    Text(Health.friendly(perm).replaceFirstChar { it.uppercase() }, style = Type.bodyMedium, color = p.ink)
                    Text(why(perm), style = Type.small, color = p.inkSoft)
                }
            }
        }
    }
    Gap(16.dp)
    if (needed.any { it !in health.granted }) PrimaryButton("Allow", Modifier.fillMaxWidth().testTag("allow")) {
        platform.requestPermissions(needed.filter { it !in health.granted }) { refresh() }
    } else Text("All allowed. Thank you.", style = Type.bodyMedium, color = p.safe)
}

private fun why(perm: String) = when (Health.friendly(perm)) {
    "microphone" -> "To record the call."
    "phone" -> "To know when a call starts and ends."
    "call history" -> "To label each recording with the number and time."
    "contacts" -> "To tell strangers from people you know. Contacts are never recorded unless you choose."
    "music and audio" -> "To pick up recordings made by your phone's own call recorder."
    "notifications" -> "For the quiet notice during a call. Optional."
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
    BigToggle(Icons.Outlined.PhoneAndroid, "Also pick up my phone's own call recordings", "If you record calls with your phone's own recorder, CallGuard locks those away too.", s.usePhoneRecorder, p.accent) { on ->
        store.updateSettings { it.copy(usePhoneRecorder = on) }
    }
    Gap(8.dp)
    Text("Careful: many phones' own call recorders, including newer Samsung and Pixel phones, say \"This call is being recorded\" to the caller, and it can't be switched off. CallGuard's own recorder never does.",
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
        Text(if (s.rule == RecordRule.MANUAL) "Record with Samsung's Record button" else "Switch on Samsung's automatic call recording", style = Type.heading, color = p.ink)
        Gap(6.dp)
        Text("Newer Samsung phones say \"This call is being recorded\" to the caller when this records.", style = Type.small, color = p.warn)
        Gap(12.dp)
        val steps = if (s.rule == RecordRule.MANUAL) listOf(
            "During a call you want to keep, tap the three dots ⋮ on the call screen.",
            "Tap Record call. Samsung saves it and CallGuard locks it away when the call ends.",
            "If you'd rather not have to remember, choose \"Numbers not in my contacts\" and switch on automatic recording.",
        ) else listOf(
            "Open the Phone app (button below).",
            "Tap the three dots ⋮ at the top right, then Settings.",
            "Tap Record calls, then Auto record calls, and switch it on.",
            "Choose \"${if (s.rule == RecordRule.ALL) "All calls" else "Calls with unsaved numbers"}\".",
        )
        steps.forEachIndexed { i, t -> NumberedLine(i + 1, t) }
        Gap(6.dp)
        SecondaryButton("Open the Phone app", Modifier.fillMaxWidth(), icon = Icons.Outlined.PhoneAndroid) { platform.openPhoneApp() }
        Gap(12.dp)
        BigToggle(Icons.Outlined.CheckCircle, if (s.rule == RecordRule.MANUAL) "I know how to do this" else "I've switched it on", "Tick once it's done.", s.phoneRecorderConfirmed, p.safe) { on ->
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
            Text("Turn on the call keeper", style = Type.heading, color = p.ink, modifier = Modifier.weight(1f))
            Pill(if (health.keeperOn) "On" else "Off", if (health.keeperOn) p.safe else p.warn)
        }
        Gap(10.dp)
        if (health.keeperOn) {
            Text("The call keeper is on. CallGuard can now record calls.", style = Type.body, color = p.inkSoft)
        } else {
            Text("Android only lets an app record calls in the background through an Accessibility setting.", style = Type.body, color = p.inkSoft)
            Gap(12.dp)
            NumberedLine(1, "Tap \"Open Accessibility\" below.")
            NumberedLine(2, "Tap Installed apps (or Downloaded apps), then \"CallGuard call keeper\".")
            NumberedLine(3, "Switch it on and tap Allow.")
            SecondaryButton("Open Accessibility", Modifier.fillMaxWidth().testTag("a11y"), icon = Icons.Outlined.Accessibility) { platform.openAccessibility() }
            if (platform.sdk >= 33) {
                Gap(16.dp)
                Text("Greyed out, or says \"Restricted setting\"?", style = Type.bodyMedium, color = p.ink)
                Gap(4.dp)
                Text("Android does this for apps that don't come from the Play Store. Tap \"Open app info\", then the three dots ⋮ at the top right, then \"Allow restricted settings\". Then try step 1 again.", style = Type.small, color = p.inkSoft)
                Gap(10.dp)
                SecondaryButton("Open app info", Modifier.fillMaxWidth()) { platform.openAppInfo() }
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
