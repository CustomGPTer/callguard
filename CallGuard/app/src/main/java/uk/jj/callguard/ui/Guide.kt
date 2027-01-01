// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.HeadsetOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import uk.jj.callguard.R
import uk.jj.callguard.Str
import uk.jj.callguard.TorusLinks
import uk.jj.callguard.data.RecordRule
import uk.jj.callguard.data.Store
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** The six parts of the guide: title and what it is about. */
private val parts = listOf(
    R.string.g1_title to R.string.g1_sub,
    R.string.g2_title to R.string.g2_sub,
    R.string.g3_title to R.string.g3_sub,
    R.string.g4_title to R.string.g4_sub,
    R.string.g5_title to R.string.g5_sub,
    R.string.g6_title to R.string.g6_sub,
)

/** Offered on the home screen until the guide has been opened or put off. */
@Composable
fun GuideCard(store: Store, nav: Nav) {
    val p = LocalPalette.current
    CalmCard(Modifier.fillMaxWidth().testTag("guide-card"), border = p.accent.copy(alpha = 0.45f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(Icons.Outlined.MenuBook, 44.dp, tint = p.accent, bg = p.accentSoft)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(Str.t(R.string.guide_title), style = Type.heading, color = p.ink)
                Text(Str.t(R.string.guide_card_text), style = Type.small, color = p.inkSoft)
            }
        }
        Gap(14.dp)
        PrimaryButton(Str.t(R.string.guide_read), Modifier.fillMaxWidth().testTag("guide-open"), color = p.accent) { nav.go(Route.Guide) }
        Gap(4.dp)
        TextButtonCalm(Str.t(R.string.not_now), Modifier.fillMaxWidth().testTag("guide-later")) { store.updateSettings { it.copy(guideSeen = true) } }
    }
}

/** The guide's contents page. */
@Composable
fun GuideScreen(store: Store, nav: Nav) {
    val p = LocalPalette.current
    LaunchedEffect(Unit) { store.updateSettings { if (it.guideSeen) it else it.copy(guideSeen = true) } }
    Column(Modifier.fillMaxSize()) {
        TopBar("", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Text(Str.t(R.string.guide_title), style = Type.display, color = p.ink, modifier = Modifier.semantics { heading() })
            Gap(8.dp)
            Text(Str.t(R.string.guide_sub), style = Type.body, color = p.inkSoft)
            Gap(16.dp)
            parts.forEachIndexed { i, (title, sub) ->
                val first = i == 0
                val ink = if (first) Color.White else p.ink
                CalmCard(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("part_$i"), onClick = { nav.go(Route.GuidePart(i)) },
                    color = if (first) p.heroBottom else null, border = if (first) p.heroTop else null, padding = PaddingValues(18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(if (first) Color.White.copy(alpha = 0.16f) else p.accentSoft), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", style = Type.heading, color = if (first) Color.White else p.accent)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(Str.t(title), style = Type.heading, color = ink)
                            Text(Str.t(sub), style = Type.small, color = if (first) Color.White.copy(alpha = 0.85f) else p.inkSoft)
                        }
                        Icon(Icons.Outlined.ChevronRight, null, tint = if (first) Color.White else p.inkSoft)
                    }
                }
            }
            Gap(20.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

/** One part of the guide, with Back and Next docked at the bottom. */
@Composable
fun GuidePartScreen(store: Store, platform: Platform, nav: Nav, part: Int) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    val at = part.coerceIn(0, parts.lastIndex)
    LaunchedEffect(Unit) { store.updateSettings { if (it.guideSeen) it else it.copy(guideSeen = true) } }
    Column(Modifier.fillMaxSize()) {
        TopBar(Str.f(R.string.guide_part, at + 1, parts.size), onBack = { nav.back() })
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            parts.indices.forEach { i -> Box(Modifier.weight(1f).height(5.dp).clip(CircleShape).background(if (i <= at) p.accent else p.line)) }
        }
        androidx.compose.runtime.key(at) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                Gap(18.dp)
                Text(Str.t(parts[at].first), style = Type.title, color = p.ink, modifier = Modifier.semantics { heading() })
                Gap(8.dp)
                when (at) {
                    0 -> Voices()
                    1 -> TryIt(nav)
                    2 -> WhichCalls(s.rule, nav)
                    3 -> DuringCall()
                    4 -> AfterCall()
                    else -> Answers(platform, nav)
                }
                Gap(24.dp)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        Row(Modifier.fillMaxWidth().background(p.surface).navigationBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (at > 0) TextButtonCalm(Str.t(R.string.back), Modifier.testTag("guide-back")) { nav.swap(Route.GuidePart(at - 1)) }
            Spacer(Modifier.weight(1f))
            val last = at == parts.lastIndex
            PrimaryButton(Str.t(if (last) R.string.got_it else R.string.next), Modifier.testTag("guide-next")) {
                if (last) nav.home() else nav.swap(Route.GuidePart(at + 1))
            }
        }
    }
}

@Composable
private fun Intro(text: String) {
    Text(text, style = Type.body, color = LocalPalette.current.inkSoft)
    Gap(18.dp)
}

@Composable
private fun Voices() {
    Intro(Str.t(R.string.g1_intro))
    BothVoices()
    SectionLabel(Str.t(R.string.g_do))
    CalmCard(Modifier.fillMaxWidth()) { MarkedLines(true, listOf(R.string.g1_do1, R.string.g1_do2, R.string.g1_do3)) }
    SectionLabel(Str.t(R.string.g_dont))
    CalmCard(Modifier.fillMaxWidth()) { MarkedLines(false, listOf(R.string.g1_dont1, R.string.g1_dont2, R.string.g1_dont3)) }
    Gap(14.dp)
    HeadsetNote()
}

@Composable
private fun TryIt(nav: Nav) {
    Intro(Str.t(R.string.g2_intro))
    CalmCard(Modifier.fillMaxWidth()) {
        NumberedLine(1, Str.f(R.string.g2_s1, Str.t(R.string.settings), Str.t(R.string.how_calls_are_recorded), RecordRule.ALL.title))
        SecondaryButton(Str.t(R.string.g2_open), Modifier.fillMaxWidth().testTag("guide-setting")) { nav.go(Route.Capture) }
        Gap(16.dp)
        NumberedLine(2, Str.t(R.string.g2_s2))
        NumberedLine(3, Str.t(R.string.g2_s3))
        NumberedLine(4, Str.t(R.string.g2_s4))
        NumberedLine(5, Str.f(R.string.g2_s5, RecordRule.UNKNOWN.title))
    }
}

@Composable
private fun WhichCalls(now: RecordRule, nav: Nav) {
    val p = LocalPalette.current
    Intro(Str.f(R.string.g3_intro, Str.t(R.string.settings), Str.t(R.string.how_calls_are_recorded)))
    RecordRule.entries.forEach { r ->
        CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), border = if (r == now) p.accent else null) {
            Text(if (r == RecordRule.UNKNOWN) Str.f(R.string.recommended, r.title) else r.title, style = Type.bodyMedium, color = p.ink)
            Gap(2.dp)
            Text(r.help, style = Type.small, color = p.inkSoft)
        }
    }
    SecondaryButton(Str.t(R.string.g2_open), Modifier.fillMaxWidth()) { nav.go(Route.Capture) }
    GoodToKnow(listOf(R.string.g3_n1, R.string.g3_n2, R.string.g3_n3))
}

@Composable
private fun DuringCall() {
    Gap(8.dp)
    CalmCard(Modifier.fillMaxWidth()) {
        listOf(R.string.g4_s1, R.string.g4_s2, R.string.g4_s3, R.string.g4_s4).forEachIndexed { i, t -> NumberedLine(i + 1, Str.t(t)) }
    }
    GoodToKnow(listOf(R.string.g4_n1, R.string.g4_n2, R.string.g4_n3))
}

@Composable
private fun AfterCall() {
    Gap(8.dp)
    CalmCard(Modifier.fillMaxWidth()) {
        NumberedLine(1, Str.t(R.string.g5_s1))
        NumberedLine(2, Str.t(R.string.g5_s2))
        NumberedLine(3, Str.f(R.string.g5_s3, Str.t(R.string.this_was_a_scam)))
        NumberedLine(4, Str.f(R.string.g5_s4, Str.t(R.string.make_evidence_pack)))
    }
    GoodToKnow(listOf(R.string.g5_n1))
}

@Composable
private fun Answers(platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val settings = Str.t(R.string.settings)
    var open by rememberSaveable { mutableIntStateOf(0) }
    val all: List<Triple<String, String, (@Composable () -> Unit)?>> = listOf(
        Triple(Str.t(R.string.g6_q1), Str.t(R.string.g6_a1)) { SecondaryButton(Str.t(R.string.how_to_get_both_voices), Modifier.fillMaxWidth()) { nav.swap(Route.GuidePart(0)) } },
        Triple(Str.t(R.string.g6_q2), Str.f(R.string.g6_a2, settings, Str.t(R.string.how_calls_are_recorded)), null),
        Triple(Str.t(R.string.g6_q3), Str.t(R.string.g6_a3), null),
        Triple(Str.t(R.string.g6_q4), Str.f(R.string.g6_a4, Str.t(R.string.needs_a_quick_fix), Str.t(R.string.fix_it_now))) { SecondaryButton(Str.t(R.string.open_app_info), Modifier.fillMaxWidth()) { platform.openAppInfo() } },
        Triple(Str.t(R.string.greyed_out_or_says_restricted_setting), Str.t(R.string.android_does_this_for_apps_that)) { SecondaryButton(Str.t(R.string.open_app_info), Modifier.fillMaxWidth()) { platform.openAppInfo() } },
        Triple(Str.t(R.string.g6_q5), Str.f(R.string.g6_a5, settings, Str.t(R.string.turn_the_speaker_on)), null),
    )
    Gap(8.dp)
    all.forEachIndexed { i, (q, a, more) ->
        val on = open == i
        CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("answer_$i"), onClick = { open = if (on) -1 else i }, border = if (on) p.accent.copy(alpha = 0.5f) else null) {
            Column(if (LocalReduceMotion.current) Modifier else Modifier.animateContentSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(q, style = Type.bodyMedium, color = p.ink, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    Icon(if (on) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = p.inkSoft)
                }
                if (on) {
                    Gap(8.dp)
                    Text(a, style = Type.body, color = p.inkSoft)
                    if (more != null) { Gap(14.dp); more() }
                }
            }
        }
    }
    ListRow(Icons.Outlined.Balance, Str.t(R.string.recording_calls_your_rights), Str.t(R.string.the_general_position_in_the_uk), onClick = { nav.go(Route.Rights) })
    ListRow(Icons.Outlined.Email, Str.t(R.string.g6_email), TorusLinks.EMAIL, onClick = { platform.email(TorusLinks.EMAIL, "CallGuard") })
}

/** Two pictures: what the recording holds with the speaker on, and with earphones. Also shown in setup. */
@Composable
fun BothVoices() {
    val p = LocalPalette.current
    VoicePicture(Icons.Outlined.VolumeUp, Str.t(R.string.g_speaker_on), both = true, p.safe)
    Gap(10.dp)
    VoicePicture(Icons.Outlined.Headphones, Str.t(R.string.g_headset), both = false, p.danger)
}

@Composable
private fun VoicePicture(icon: ImageVector, title: String, both: Boolean, tint: Color) {
    val p = LocalPalette.current
    val t = loop(2400)
    CalmCard(Modifier.fillMaxWidth(), border = tint.copy(alpha = 0.55f), padding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(icon, 40.dp, tint = tint, bg = tint.copy(alpha = 0.12f))
            Spacer(Modifier.width(12.dp))
            Text(title, style = Type.heading, color = p.ink, modifier = Modifier.weight(1f))
        }
        Gap(12.dp)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(p.heroTop, p.heroBottom))).padding(horizontal = 14.dp, vertical = 12.dp)) {
            VoiceLine(Str.t(R.string.g_you), true, Color(0xFF8FBBFF), t, 0f)
            Gap(8.dp)
            VoiceLine(Str.t(R.string.g_caller), both, Color(0xFF7FE0AE), t, 0.37f)
        }
        Gap(12.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mark(both, 26)
            Spacer(Modifier.width(10.dp))
            Text(Str.t(if (both) R.string.g_both else R.string.g_one), style = Type.bodyMedium, color = tint, modifier = Modifier.weight(1f))
        }
    }
}

/** A voice as a row of bars, or a flat dotted line when it isn't on the recording. */
@Composable
private fun VoiceLine(who: String, heard: Boolean, tint: Color, t: Float, shift: Float) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(who, style = Type.smallMedium, color = Color.White.copy(alpha = if (heard) 1f else 0.7f), modifier = Modifier.width(104.dp))
        Spacer(Modifier.width(8.dp))
        Canvas(Modifier.weight(1f).height(34.dp)) {
            val w = 4.dp.toPx(); val gap = 4.dp.toPx()
            val n = (size.width / (w + gap)).toInt()
            for (i in 0 until n) {
                val x = i * (w + gap)
                if (!heard) { drawCircle(Color.White.copy(alpha = 0.35f), w * 0.4f, Offset(x + w / 2, size.height / 2)); continue }
                // Words with short gaps between them, moving gently unless movement is turned off.
                val k = i / n.toFloat()
                val talk = abs(sin((k * 3.2f + shift) * PI.toFloat() * 2)) * (0.45f + 0.55f * abs(sin(i * 2.4f + shift * 9)))
                val live = if (t >= 0f) 0.82f + 0.18f * sin((t + k + shift) * PI.toFloat() * 2) else 1f
                val h = (size.height * (0.14f + 0.86f * talk) * live).coerceAtLeast(w)
                drawRoundRect(tint, Offset(x, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
            }
        }
    }
}

@Composable
private fun Mark(good: Boolean, dp: Int) {
    val p = LocalPalette.current
    val c = if (good) p.safe else p.danger
    Box(Modifier.size(dp.dp).clip(CircleShape).background(c.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
        Icon(if (good) Icons.Outlined.Check else Icons.Outlined.Close, null, tint = c, modifier = Modifier.size((dp * 0.68f).dp))
    }
}

@Composable
private fun MarkedLines(good: Boolean, lines: List<Int>) {
    val p = LocalPalette.current
    lines.forEachIndexed { i, t ->
        Row(Modifier.padding(bottom = if (i == lines.lastIndex) 0.dp else 14.dp)) {
            Mark(good, 28)
            Spacer(Modifier.width(12.dp))
            Text(Str.t(t), style = Type.body, color = p.ink, modifier = Modifier.weight(1f).padding(top = 2.dp))
        }
    }
}

@Composable
private fun GoodToKnow(lines: List<Int>) {
    val p = LocalPalette.current
    SectionLabel(Str.t(R.string.g_good_to_know))
    CalmCard(Modifier.fillMaxWidth()) {
        lines.forEachIndexed { i, t ->
            Row(Modifier.padding(bottom = if (i == lines.lastIndex) 0.dp else 14.dp)) {
                Icon(Icons.Outlined.Info, null, tint = p.accent, modifier = Modifier.padding(top = 1.dp).size(22.dp))
                Spacer(Modifier.width(12.dp))
                Text(Str.t(t), style = Type.body, color = p.ink, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** The one limit everyone needs to know: no earphones, no Bluetooth. */
@Composable
fun HeadsetNote() {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.warn.copy(alpha = 0.12f)).padding(16.dp).testTag("headset-note")) {
        Icon(Icons.Outlined.HeadsetOff, null, tint = p.warn, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Text(Str.t(R.string.cant_hear_headset), style = Type.small, color = p.ink, modifier = Modifier.weight(1f))
    }
}

/** On a kept call that may only have the person's own voice. */
@Composable
fun OneSideCard(note: String, onGuide: () -> Unit) {
    val p = LocalPalette.current
    Gap(14.dp)
    CalmCard(Modifier.fillMaxWidth().testTag("one-side"), border = p.warn.copy(alpha = 0.6f), color = p.warn.copy(alpha = 0.08f).compositeOnSurface(p.surface)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.WarningAmber, null, tint = p.warn, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(10.dp))
            Text(Str.t(R.string.only_your_side), style = Type.heading, color = p.ink, modifier = Modifier.weight(1f))
        }
        Gap(8.dp)
        Text(note, style = Type.body, color = p.inkSoft)
        Gap(12.dp)
        SecondaryButton(Str.t(R.string.how_to_get_both_voices), Modifier.fillMaxWidth(), onClick = onGuide)
    }
}
