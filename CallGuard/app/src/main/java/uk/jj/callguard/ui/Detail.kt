// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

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
        TopBar(if (c.scam) "Scam call" else "Kept call", onBack = { nav.back() })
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
                        if (c.scam) Pill("Marked as a scam", p.danger)
                        if (c.evidence) Pill("Kept as evidence", p.gold)
                    }
                }
            }
            Gap(18.dp)
            Player(c, platform, seek) { if (!c.heard) store.updateCall(c.id) { it.copy(heard = true) } }
            WarningCard(c, s)

            SectionLabel("Mark this call")
            BigToggle(Icons.Outlined.Report, "This was a scam", "Marks it in red and keeps it safe from deleting by mistake.", c.scam, p.danger) { on ->
                store.updateCall(c.id) { it.copy(scam = on, evidence = it.evidence || on) }
            }
            Gap(10.dp)
            BigToggle(Icons.Outlined.Gavel, "Keep as evidence", "Shows it on the Evidence list. Deleting it needs an extra check.", c.evidence, p.gold) { on ->
                store.updateCall(c.id) { it.copy(evidence = on) }
            }

            TranscriptCard(c, s, platform) { ms -> seek.longValue = ms }

            SectionLabel("Your note")
            OutlinedTextField(
                value = note, onValueChange = { note = it; store.updateCall(c.id) { r -> r.copy(note = it) } },
                modifier = Modifier.fillMaxWidth().testTag("note"), minLines = 3,
                placeholder = { Text("What did they say? Who did they claim to be? Did they ask for money?", style = Type.body, color = p.inkFaint) },
                textStyle = Type.body.copy(color = p.ink), shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.line, focusedContainerColor = p.surface, unfocusedContainerColor = p.surface),
            )

            ActSection(c, s, platform, nav)

            SectionLabel("Proof it hasn't been changed")
            CalmCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Fingerprint, null, tint = p.accent, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Fingerprint (SHA-256)", style = Type.bodyMedium, color = p.ink)
                }
                Gap(8.dp)
                Text(Format.fingerprint(c.sha256), style = Type.mono, color = p.inkSoft, modifier = Modifier.testTag("sha"))
                Gap(8.dp)
                Text("Taken when the call was kept. If even one second of the recording were changed, this would be completely different.", style = Type.small, color = p.inkFaint)
                Gap(14.dp)
                when (verify) {
                    true -> ResultBanner(true, "Unchanged since it was kept")
                    false -> ResultBanner(false, "This recording doesn't match its fingerprint")
                    null -> SecondaryButton(if (checking) "Checking…" else "Check it now", Modifier.fillMaxWidth(), icon = Icons.Outlined.CheckCircle) {
                        if (!checking) { checking = true; platform.verify(c) { verify = it ?: false; checking = false } }
                    }
                }
            }

            SectionLabel("Details")
            CalmCard(Modifier.fillMaxWidth()) {
                Fact("Call started", Format.exact(c.time))
                Fact("Length", Format.duration(c.durationMs))
                Fact("Number", c.number.ifBlank { "Hidden" })
                Fact("Saved contact", if (c.known) "Yes" else "No")
                Fact("Recorded by", c.source.label + if (c.capture.isNotBlank() && c.capture != c.source.label) " (${c.capture})" else "")
                Fact("Kept on", Format.exact(c.addedAt))
                if (c.original.isNotBlank()) Fact("Original file", c.original)
                Fact("Size", Format.size(c.size), last = true)
            }

            if (c.number.isNotBlank() && !c.known) {
                Gap(18.dp)
                Text("Don't ring this number back. If you need to check, call the organisation on a number you trust, like the one on your bank card.", style = Type.small, color = p.inkSoft)
            }
            Gap(22.dp)
            TextButtonCalm("Delete this recording", Modifier.fillMaxWidth().testTag("delete"), color = p.danger) {
                askDelete = if (c.evidence || c.scam) 1 else if (s.hasPin) 2 else 3
            }
            Gap(18.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }

    val gone = { platform.deleteCall(c); askDelete = 0; nav.back(); platform.toast("Recording deleted") }
    when (askDelete) {
        1 -> AlertDialog(
            onDismissRequest = { askDelete = 0 }, containerColor = p.surface,
            title = { Text("This is evidence", style = Type.heading, color = p.ink) },
            text = { Text("You marked this call as a scam or as evidence. Once it's deleted it can't be got back, and the police or your bank won't be able to hear it.", style = Type.body, color = p.inkSoft) },
            confirmButton = { TextButtonCalm("Delete anyway", color = p.danger) { askDelete = if (s.hasPin) 2 else 3 } },
            dismissButton = { TextButtonCalm("Keep it", color = p.ink) { askDelete = 0 } },
        )
        2 -> PinConfirmDialog(s.pinLength, check = { Pin.check(it, s.pinSalt, s.pinHash) }, onCancel = { askDelete = 0 }, onOk = gone)
        3 -> AlertDialog(
            onDismissRequest = { askDelete = 0 }, containerColor = p.surface,
            title = { Text("Delete this recording?", style = Type.heading, color = p.ink) },
            text = { Text("It can't be got back afterwards.", style = Type.body, color = p.inkSoft) },
            confirmButton = { TextButtonCalm("Delete", color = p.danger) { gone() } },
            dismissButton = { TextButtonCalm("Keep it", color = p.ink) { askDelete = 0 } },
        )
    }
}

@Composable
private fun Fact(label: String, value: String, last: Boolean = false) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().padding(bottom = if (last) 0.dp else 12.dp)) {
        Text(label.uppercase(), style = Type.label.copy(fontSize = Type.label.fontSize * 0.92f), color = p.inkFaint)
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
            if (path == null) { platform.toast("Couldn't open this recording"); return@audioFor }
            runCatching {
                mp.setDataSource(path); mp.prepare()
                length = mp.duration.takeIf { it > 0 } ?: length
                mp.setOnCompletionListener { playing = false; pos = 0 }
                seek?.let { if (it.longValue >= 0) { mp.seekTo(it.longValue.toInt()); pos = it.longValue.toInt(); it.longValue = -1 } }
                ready = true; mp.start(); playing = true; onPlayed()
            }.onFailure { platform.toast("Couldn't play this recording") }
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
            RoundKey(Icons.Outlined.Replay10, "Back 10 seconds", 60.dp) { if (ready) runCatching { mp.seekTo((mp.currentPosition - 10_000).coerceAtLeast(0)); pos = mp.currentPosition } }
            Box(
                Modifier.size(84.dp).clip(CircleShape).background(p.accent).testTag("play")
                    .clickable { if (playing) { runCatching { mp.pause() }; playing = false } else play() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play", tint = p.onInk.takeIf { !p.dark } ?: Color(0xFF0C1220), modifier = Modifier.size(46.dp))
            }
            RoundKey(Icons.Outlined.Forward10, "Forward 10 seconds", 60.dp) { if (ready) runCatching { mp.seekTo((mp.currentPosition + 10_000).coerceAtMost(length)); pos = mp.currentPosition } }
        }
        if (loading) { Gap(8.dp); Text("Unlocking…", style = Type.small, color = p.inkFaint, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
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
        title = { Text("Enter your PIN to delete", style = Type.heading, color = p.ink) },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (wrong) "That PIN isn't right. Try again." else "This keeps recordings safe from being deleted by someone else.", style = Type.small, color = if (wrong) p.danger else p.inkSoft, textAlign = TextAlign.Center)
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
        confirmButton = { TextButtonCalm("Cancel", color = p.ink, onClick = onCancel) },
    )
}
