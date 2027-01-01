// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

import uk.jj.callguard.R
import uk.jj.callguard.Shown
import uk.jj.callguard.Str
import android.media.MediaPlayer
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import uk.jj.callguard.data.CallRecord
import uk.jj.callguard.data.Store
import uk.jj.callguard.logic.Format
import uk.jj.callguard.logic.Pin

@Composable
fun DetailScreen(store: Store, platform: Platform, nav: Nav, id: Long) {
    val p = LocalPalette.current
    val calls by store.calls.collectAsState()
    val s by store.settings.collectAsState()
    val c = calls.firstOrNull { it.id == id }
    // Gone (deleted): leave, but only if this page is still the one showing.
    if (c == null) { LaunchedEffect(Unit) { if (nav.top == Route.Detail(id)) nav.back() }; return }
    var verify by remember { mutableStateOf<Boolean?>(null) }
    var checking by remember { mutableStateOf(false) }
    var askDelete by remember { mutableIntStateOf(0) }  // 0 none, 1 "it's evidence" warning, 2 PIN, 3 plain confirm
    var note by remember(c.id) { mutableStateOf(c.note) }
    val seek = remember(c.id) { androidx.compose.runtime.mutableLongStateOf(-1L) }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(if (c.scam) Str.t(R.string.scam_call) else Str.t(R.string.kept_call), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            // Who and when
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Gap(4.dp)
                Text(if (c.name.isNotBlank()) c.name else Format.number(c.number), style = Type.title, color = p.ink, textAlign = TextAlign.Center)
                if (c.name.isNotBlank() && c.number.isNotBlank()) Text(Format.number(c.number), style = Type.body, color = p.inkSoft)
                Gap(4.dp)
                Text("${c.direction.label} · ${Format.whenText(c.time, platform.now())}", style = Type.body, color = p.inkSoft, textAlign = TextAlign.Center)
                if (c.scam || c.evidence) {
                    Gap(10.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (c.scam) Pill(Str.t(R.string.marked_as_a_scam), p.danger)
                        if (c.evidence) Pill(Str.t(R.string.kept_as_evidence), p.gold)
                    }
                }
            }
            Gap(18.dp)
            Player(c, platform, seek) { if (!c.heard) store.updateCall(c.id) { it.copy(heard = true) } }
            WarningCard(c, s)
            Shown.sideNote(c.capture)?.let { OneSideCard(it) { nav.go(Route.GuidePart(0)) } }

            SectionLabel(Str.t(R.string.mark_this_call))
            BigToggle(Icons.Outlined.Report, Str.t(R.string.this_was_a_scam), Str.t(R.string.marks_it_in_red_and_keeps), c.scam, p.danger) { on ->
                store.updateCall(c.id) { it.copy(scam = on, evidence = it.evidence || on) }
            }
            Gap(10.dp)
            BigToggle(Icons.Outlined.Gavel, Str.t(R.string.keep_as_evidence), Str.t(R.string.shows_it_on_the_evidence_list), c.evidence, p.gold) { on ->
                store.updateCall(c.id) { it.copy(evidence = on) }
            }

            TranscriptCard(c, s, platform) { ms -> seek.longValue = ms }

            SectionLabel(Str.t(R.string.your_note))
            OutlinedTextField(
                value = note, onValueChange = { note = it; store.updateCall(c.id) { r -> r.copy(note = it) } },
                modifier = Modifier.fillMaxWidth().testTag("note"), minLines = 3,
                placeholder = { Text(Str.t(R.string.what_did_they_say_who_did), style = Type.body, color = p.inkFaint) },
                textStyle = Type.body.copy(color = p.ink), shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.line, focusedContainerColor = p.surface, unfocusedContainerColor = p.surface),
            )

            ActSection(c, s, platform, nav)

            SectionLabel(Str.t(R.string.proof_it_hasnt_been_changed))
            CalmCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Fingerprint, null, tint = p.accent, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(Str.t(R.string.fingerprint_sha_256), style = Type.bodyMedium, color = p.ink)
                }
                Gap(8.dp)
                Text(Format.fingerprint(c.sha256), style = Type.mono, color = p.inkSoft, modifier = Modifier.testTag("sha"))
                Gap(8.dp)
                Text(Str.t(R.string.taken_when_the_call_was_kept), style = Type.small, color = p.inkFaint)
                Gap(14.dp)
                when (verify) {
                    true -> ResultBanner(true, Str.t(R.string.unchanged_since_it_was_kept))
                    false -> ResultBanner(false, Str.t(R.string.this_recording_doesnt_match_its_fingerprint))
                    null -> SecondaryButton(if (checking) Str.t(R.string.checking) else Str.t(R.string.check_it_now), Modifier.fillMaxWidth(), icon = Icons.Outlined.CheckCircle) {
                        if (!checking) { checking = true; platform.verify(c) { verify = it ?: false; checking = false } }
                    }
                }
            }

            SectionLabel(Str.t(R.string.details))
            CalmCard(Modifier.fillMaxWidth()) {
                Fact(Str.t(R.string.call_started), Format.exact(c.time))
                Fact(Str.t(R.string.length), Format.duration(c.durationMs))
                Fact(Str.t(R.string.number), c.number.ifBlank { Str.t(R.string.hidden) })
                Fact(Str.t(R.string.saved_contact), if (c.known) Str.t(R.string.yes) else Str.t(R.string.no))
                Fact(Str.t(R.string.recorded_by), c.source.label + if (c.capture.isNotBlank() && c.capture != Str.inEnglish { c.source.label }) " (${Shown.capture(c.capture)})" else "")
                Fact(Str.t(R.string.kept_on), Format.exact(c.addedAt))
                if (c.original.isNotBlank()) Fact(Str.t(R.string.original_file), c.original)
                Fact(Str.t(R.string.size), Format.size(c.size), last = true)
            }

            if (c.number.isNotBlank() && !c.known) {
                Gap(18.dp)
                Text(Str.t(R.string.dont_ring_this_number_back_if), style = Type.small, color = p.inkSoft)
            }
            Gap(22.dp)
            TextButtonCalm(Str.t(R.string.delete_this_recording), Modifier.fillMaxWidth().testTag("delete"), color = p.danger) {
                askDelete = if (c.evidence || c.scam) 1 else if (s.hasPin) 2 else 3
            }
            Gap(18.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }

    val gone = { platform.deleteCall(c); askDelete = 0; nav.back(); platform.toast(Str.t(R.string.recording_deleted)) }
    when (askDelete) {
        1 -> AlertDialog(
            onDismissRequest = { askDelete = 0 }, containerColor = p.surface,
            title = { Text(Str.t(R.string.this_is_evidence), style = Type.heading, color = p.ink) },
            text = { Text(Str.t(R.string.you_marked_this_call_as_a), style = Type.body, color = p.inkSoft) },
            confirmButton = { TextButtonCalm(Str.t(R.string.delete_anyway), color = p.danger) { askDelete = if (s.hasPin) 2 else 3 } },
            dismissButton = { TextButtonCalm(Str.t(R.string.keep_it), color = p.ink) { askDelete = 0 } },
        )
        2 -> PinConfirmDialog(s.pinLength, check = { Pin.check(it, s.pinSalt, s.pinHash) }, onCancel = { askDelete = 0 }, onOk = gone)
        3 -> AlertDialog(
            onDismissRequest = { askDelete = 0 }, containerColor = p.surface,
            title = { Text(Str.t(R.string.delete_this_recording_2), style = Type.heading, color = p.ink) },
            text = { Text(Str.t(R.string.it_cant_be_got_back_afterwards), style = Type.body, color = p.inkSoft) },
            confirmButton = { TextButtonCalm(Str.t(R.string.delete), color = p.danger) { gone() } },
            dismissButton = { TextButtonCalm(Str.t(R.string.keep_it), color = p.ink) { askDelete = 0 } },
        )
    }
}

@Composable
private fun Fact(label: String, value: String, last: Boolean = false) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(bottom = if (last) 0.dp else 12.dp)) {
        Text(label.uppercase(Str.locale()), style = Type.label.copy(fontSize = Type.label.fontSize * 0.92f), color = p.inkFaint)
        Text(value, style = Type.body, color = p.ink)
    }
}

@Composable
private fun ResultBanner(ok: Boolean, text: String) {
    val p = LocalPalette.current
    val c = if (ok) p.safe else p.danger
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.copy(alpha = 0.12f)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline, null, tint = c, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = Type.bodyMedium, color = c)
    }
}

/** A large on/off row that is easy to hit and says plainly what it does. */
@Composable
fun BigToggle(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, on: Boolean, tint: Color, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    CalmCard(Modifier.fillMaxWidth(), onClick = { onChange(!on) }, border = if (on) tint else null, color = if (on) tint.copy(alpha = 0.08f).compositeOnSurface(p.surface) else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(icon, 46.dp, tint = tint, bg = tint.copy(alpha = 0.12f))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = Type.bodyMedium, color = p.ink)
                Text(sub, style = Type.small, color = p.inkSoft)
            }
            Spacer(Modifier.width(8.dp))
            CalmSwitch(on, onChange)
        }
    }
}

fun Color.compositeOnSurface(surface: Color): Color = Color(
    red * alpha + surface.red * (1 - alpha), green * alpha + surface.green * (1 - alpha), blue * alpha + surface.blue * (1 - alpha), 1f,
)

/** Play, pause and skip, with a draggable position bar. */
@Composable
fun Player(c: CallRecord, platform: Platform, seek: androidx.compose.runtime.MutableLongState? = null, onPlayed: () -> Unit) {
    val p = LocalPalette.current
    val mp = remember(c.id) { MediaPlayer() }
    var ready by remember(c.id) { mutableStateOf(false) }
    var loading by remember(c.id) { mutableStateOf(false) }
    var playing by remember(c.id) { mutableStateOf(false) }
    var pos by remember(c.id) { mutableIntStateOf(0) }
    var length by remember(c.id) { mutableIntStateOf(c.durationMs.toInt()) }
    var drag by remember(c.id) { mutableFloatStateOf(-1f) }
    DisposableEffect(c.id) {
        onDispose { runCatching { mp.release() }; platform.releaseAudio() }
    }
    LaunchedEffect(playing) {
        while (playing) { runCatching { pos = mp.currentPosition; if (!mp.isPlaying) playing = false }; delay(200) }
    }
    fun play() {
        if (ready) { runCatching { mp.start() }; playing = true; return }
        loading = true
        platform.audioFor(c) { path ->
            loading = false
            if (path == null) { platform.toast(Str.t(R.string.couldnt_open_this_recording)); return@audioFor }
            runCatching {
                mp.setDataSource(path); mp.prepare()
                length = mp.duration.takeIf { it > 0 } ?: length
                mp.setOnCompletionListener { playing = false; pos = 0 }
                seek?.let { if (it.longValue >= 0) { mp.seekTo(it.longValue.toInt()); pos = it.longValue.toInt(); it.longValue = -1 } }
                ready = true; mp.start(); playing = true; onPlayed()
            }.onFailure { platform.toast(Str.t(R.string.couldnt_play_this_recording)) }
        }
    }
    // A tap on a transcript line jumps here.
    val want = seek?.longValue ?: -1L
    LaunchedEffect(want) {
        if (want >= 0 && ready) { runCatching { mp.seekTo(want.toInt()); pos = want.toInt(); mp.start() }; playing = true; seek?.longValue = -1 }
        else if (want >= 0 && !loading) play()
    }
    CalmCard(Modifier.fillMaxWidth().testTag("player")) {
        val frac = if (drag >= 0f) drag else if (length > 0) pos / length.toFloat() else 0f
        LevelSlider(frac, p.accent, onChange = { drag = it }, steps = 0, range = 0f..1f, onDone = {
            if (ready) runCatching { mp.seekTo((drag * length).toInt()); pos = (drag * length).toInt() }
            drag = -1f
        })
        Row(Modifier.fillMaxWidth()) {
            Text(Format.clockTime((frac * length).toLong()), style = Type.counter, color = p.inkSoft)
            Spacer(Modifier.weight(1f))
            Text(Format.clockTime(length.toLong()), style = Type.counter, color = p.inkSoft)
        }
        Gap(8.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            RoundKey(Icons.Outlined.Replay10, Str.t(R.string.back_10_seconds), 60.dp) { if (ready) runCatching { mp.seekTo((mp.currentPosition - 10_000).coerceAtLeast(0)); pos = mp.currentPosition } }
            Box(
                Modifier.size(84.dp).clip(CircleShape).background(p.accent).testTag("play")
                    .clickable { if (playing) { runCatching { mp.pause() }; playing = false } else play() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) Str.t(R.string.pause) else Str.t(R.string.play), tint = p.onInk.takeIf { !p.dark } ?: Color(0xFF0C1220), modifier = Modifier.size(46.dp))
            }
            RoundKey(Icons.Outlined.Forward10, Str.t(R.string.forward_10_seconds), 60.dp) { if (ready) runCatching { mp.seekTo((mp.currentPosition + 10_000).coerceAtMost(length)); pos = mp.currentPosition } }
        }
        if (loading) { Gap(8.dp); Text(Str.t(R.string.unlocking), style = Type.small, color = p.inkFaint, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
    }
}

@Composable
private fun RoundKey(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(size).clip(CircleShape).border(1.5.dp, p.line, CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = p.ink, modifier = Modifier.size(30.dp))
    }
}

/** Asks for the PIN before something that can't be undone. */
@Composable
fun PinConfirmDialog(length: Int, check: (String) -> Boolean, onCancel: () -> Unit, onOk: () -> Unit) {
    val p = LocalPalette.current
    var entry by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onCancel, containerColor = p.surface,
        title = { Text(Str.t(R.string.enter_your_pin_to_delete), style = Type.heading, color = p.ink) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (wrong) Str.t(R.string.that_pin_isnt_right_try_again) else Str.t(R.string.this_keeps_recordings_safe_from_being), style = Type.small, color = if (wrong) p.danger else p.inkSoft, textAlign = TextAlign.Center)
                Gap(16.dp)
                PinDots(entry.length, length)
                Gap(16.dp)
                PinPad(onDigit = { d ->
                    if (entry.length >= length) return@PinPad
                    entry += d
                    if (entry.length == length) { if (check(entry)) onOk() else { wrong = true; entry = "" } }
                }, onBack = { entry = entry.dropLast(1) })
            }
        },
        confirmButton = { TextButtonCalm(Str.t(R.string.cancel), color = p.ink, onClick = onCancel) },
    )
}
