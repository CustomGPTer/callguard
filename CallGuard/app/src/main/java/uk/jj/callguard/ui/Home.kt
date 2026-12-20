// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallMade
import androidx.compose.material.icons.automirrored.outlined.CallReceived
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import uk.jj.callguard.capture.Health
import uk.jj.callguard.data.CallRecord
import uk.jj.callguard.data.Direction
import uk.jj.callguard.data.RecordRule
import uk.jj.callguard.data.Settings
import uk.jj.callguard.data.Store
import uk.jj.callguard.logic.Format

/** A looping 0..1 value for gentle movement; stands still with reduce motion on. */
@Composable
fun loop(ms: Int): Float {
    if (LocalReduceMotion.current) return -1f
    val t = rememberInfiniteTransition(label = "loop")
    val v by t.animateFloat(0f, 1f, infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Restart), label = "v")
    return v
}

fun ruleLine(s: Settings) = when (s.rule) {
    RecordRule.UNKNOWN -> "Calls with numbers not in your contacts are being kept."
    RecordRule.ALL -> "Every call is being kept."
    RecordRule.MANUAL -> "Calls are kept when you choose to record them."
}

/** The big status card at the top of the home screen. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun StatusHero(s: Settings, health: Health, showFix: Boolean = true, onFix: () -> Unit) {
    val p = LocalPalette.current
    val ok = health.ok(s)
    val problems = health.problems(s)
    val voice = loop(2600)
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp))
            .background(Brush.linearGradient(if (ok) listOf(p.heroTop, p.heroBottom) else listOf(Color(0xFF7A4A12), Color(0xFF4E2D0A))))
            .testTag("hero"),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val c = Offset(size.width * 0.86f, size.height * 0.2f)
            drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Transparent), c, size.width * 0.6f), size.width * 0.6f, c)
            if (ok && voice >= 0f) for (k in 0 until 2) {
                val r = (voice + k * 0.5f) % 1f
                drawCircle(Color.White.copy(alpha = 0.18f * (1 - r)), size.height * (0.3f + 0.6f * r), Offset(size.width * 0.18f, size.height * 0.42f), style = Stroke(1.5.dp.toPx()))
            }
        }
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (ok) BrandShield(Modifier.size(64.dp))
                else Box(Modifier.size(64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.WarningAmber, null, tint = Color.White, modifier = Modifier.size(34.dp))
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (ok) "You're protected" else "Needs a quick fix", style = Type.title, color = Color.White)
                    Text(if (ok) ruleLine(s) else problems.first().title + ".", style = Type.body, color = Color.White.copy(alpha = 0.85f))
                }
            }
            if (ok) {
                Gap(14.dp)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroChip(Icons.Outlined.Lock, "Locked")
                    HeroChip(Icons.Outlined.CloudOff, "Never sent")
                    HeroChip(Icons.Outlined.Fingerprint, "Proof kept")
                }
            } else if (showFix) {
                Gap(16.dp)
                PrimaryButton("Fix it now", Modifier.fillMaxWidth().testTag("fix"), color = Color.White, textColor = Color(0xFF4E2D0A), onClick = onFix)
            }
        }
    }
}

@Composable
private fun HeroChip(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(text, style = Type.small.copy(fontSize = Type.small.fontSize * 0.88f), color = Color.White, maxLines = 1)
    }
}

/** One kept call in a list. Big touch target, plain words. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CallRow(c: CallRecord, now: Long, myWords: List<String> = emptyList(), onClick: () -> Unit) {
    val p = LocalPalette.current
    CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), onClick = onClick, padding = PaddingValues(16.dp), border = if (c.scam) p.danger.copy(alpha = 0.6f) else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val icon = when {
                c.scam -> Icons.Outlined.Report
                c.direction == Direction.OUT -> Icons.AutoMirrored.Outlined.CallMade
                c.direction == Direction.IN -> Icons.AutoMirrored.Outlined.CallReceived
                else -> Icons.Outlined.Call
            }
            IconBubble(icon, 52.dp, tint = if (c.scam) p.danger else p.accent, bg = if (c.scam) p.danger.copy(alpha = 0.12f) else p.accentSoft)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(if (c.name.isNotBlank()) c.name else Format.number(c.number), style = Type.bodyMedium.copy(fontSize = Type.bodyMedium.fontSize * 1.08f), color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${Format.whenText(c.time, now)} · ${Format.duration(c.durationMs)}", style = Type.small, color = p.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val warn = androidx.compose.runtime.remember(c.transcript, myWords) { warningCount(c.transcript, myWords) }
                if (c.scam || c.evidence || !c.heard || warn > 0) {
                    Gap(6.dp)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (c.scam) Pill("Scam", p.danger)
                        if (warn > 0 && !c.scam) Pill(if (warn == 1) "1 warning sign" else "$warn warning signs", p.danger)
                        if (c.evidence) Pill("Evidence", p.gold)
                        if (!c.heard && !c.scam) Pill("New", p.accent)
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyCalls(s: Settings) {
    val p = LocalPalette.current
    CalmCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            BrandShield(Modifier.size(80.dp))
            Gap(14.dp)
            Text("No calls kept yet", style = Type.heading, color = p.ink)
            Gap(6.dp)
            Text(
                when (s.rule) {
                    RecordRule.UNKNOWN -> "When a number that isn't in your contacts rings, CallGuard quietly keeps a copy here. The caller won't hear anything different."
                    RecordRule.ALL -> "Your next call will appear here. The caller won't hear anything different."
                    RecordRule.MANUAL -> "During a call, pull down from the top of the screen and tap \"Keep this call\". The call will appear here."
                },
                style = Type.body, color = p.inkSoft, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

/** Simple mode: one calm screen with the status, the calls and help. No tabs. */
@Composable
fun SimpleHome(store: Store, platform: Platform, nav: Nav, health: Health) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val calls by store.calls.collectAsState()
    val now = platform.now()
    LazyColumn(Modifier.fillMaxSize().testTag("simple"), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 28.dp)) {
        item {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(s.appTitle, style = Type.display.copy(fontSize = Type.display.fontSize * 0.9f), color = p.ink, modifier = Modifier.weight(1f))
                IconButton(onClick = { nav.go(Route.Settings) }, modifier = Modifier.size(56.dp).testTag("settings")) {
                    Icon(Icons.Outlined.Settings, "Settings", tint = p.ink, modifier = Modifier.size(30.dp))
                }
            }
        }
        item { StatusHero(s, health) { nav.go(Route.Fix) } }
        item {
            Gap(14.dp)
            ScamHelpCard(platform, nav)
        }
        item { SectionLabel(if (calls.isEmpty()) "Kept calls" else "Kept calls (${calls.size})") }
        if (calls.isEmpty()) item { EmptyCalls(s) }
        items(calls, key = { it.id }) { c -> CallRow(c, now, s.myWords) { nav.go(Route.Detail(c.id)) } }
        item {
            Gap(10.dp)
            Text("Everything stays locked on this phone. Nothing is ever sent anywhere unless you choose to share it.",
                style = Type.small, color = p.inkFaint, modifier = Modifier.padding(horizontal = 6.dp))
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

/** "Had a scam call?" with the two most useful buttons. */
@Composable
fun ScamHelpCard(platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    CalmCard(Modifier.fillMaxWidth(), border = p.danger.copy(alpha = 0.35f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(Icons.Outlined.Shield, 44.dp, tint = p.danger, bg = p.danger.copy(alpha = 0.12f))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Had a worrying call?", style = Type.heading, color = p.ink)
                Text("Hang up. Then get help.", style = Type.small, color = p.inkSoft)
            }
        }
        Gap(14.dp)
        PrimaryButton("What to do now", Modifier.fillMaxWidth().testTag("help"), color = p.danger) { nav.go(Route.Help) }
        Gap(10.dp)
        SecondaryButton("Call my bank on 159", Modifier.fillMaxWidth(), icon = Icons.Outlined.Call) { platform.dial("159") }
    }
}

/** Full mode, Calls tab. */
@Composable
fun CallsTab(store: Store, platform: Platform, nav: Nav, health: Health) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val calls by store.calls.collectAsState()
    val now = platform.now()
    val groups = calls.groupBy { Format.dayName(it.time, now) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(s.appTitle, style = Type.display.copy(fontSize = Type.display.fontSize * 0.9f), color = p.ink, modifier = Modifier.weight(1f))
            }
        }
        item { StatusHero(s, health) { nav.go(Route.Fix) } }
        if (calls.isEmpty()) { item { Gap(14.dp); EmptyCalls(s) } }
        for ((day, list) in groups) {
            item(key = "h$day") { SectionLabel(day) }
            items(list, key = { it.id }) { c -> CallRow(c, now, s.myWords) { nav.go(Route.Detail(c.id)) } }
        }
    }
}

/** Full mode, Evidence tab: calls marked as scams or kept as evidence, and how they're protected. */
@Composable
fun EvidenceTab(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val calls by store.calls.collectAsState()
    val s by store.settings.collectAsState()
    val marked = androidx.compose.runtime.remember(calls, s.myWords) { calls.filter { it.scam || it.evidence || warningCount(it.transcript, s.myWords) > 0 } }
    val now = platform.now()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 24.dp)) {
        item {
            Text("Evidence", style = Type.display.copy(fontSize = Type.display.fontSize * 0.9f), color = p.ink,
                modifier = Modifier.statusBarsPadding().padding(top = 8.dp, bottom = 6.dp))
            Text("Calls marked as a scam or evidence, and calls where warning signs were heard.", style = Type.body, color = p.inkSoft)
        }
        item { SectionLabel("Calls to look at (${marked.size})") }
        if (marked.isEmpty()) item {
            CalmCard(Modifier.fillMaxWidth()) {
                Text("Nothing marked yet", style = Type.heading, color = p.ink)
                Gap(6.dp)
                Text("Open a call and tap \"This was a scam\" or \"Keep as evidence\". Marked calls are kept safe from accidental deletion.", style = Type.body, color = p.inkSoft)
            }
        }
        items(marked, key = { it.id }) { c -> CallRow(c, now, s.myWords) { nav.go(Route.Detail(c.id)) } }
        item {
            SectionLabel("How your evidence is protected")
            CalmCard(Modifier.fillMaxWidth()) {
                ProtectLine(Icons.Outlined.Lock, "Locked on this phone", "Every recording is encrypted with a key held in your phone's secure hardware. Other apps can't open it.")
                Gap(14.dp)
                ProtectLine(Icons.Outlined.Fingerprint, "Fingerprinted", "CallGuard takes a SHA-256 fingerprint the moment a call is kept. You can re-check it any time to show the recording hasn't been changed.")
                Gap(14.dp)
                ProtectLine(Icons.Outlined.CloudOff, "Never sent anywhere", "CallGuard has no internet access. Nothing leaves the phone unless you choose to share it.")
            }
        }
    }
}

@Composable
fun ProtectLine(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String) {
    val p = LocalPalette.current
    Row {
        IconBubble(icon, 40.dp, tint = p.accent, bg = p.accentSoft)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.bodyMedium, color = p.ink)
            Text(text, style = Type.small, color = p.inkSoft)
        }
    }
}
