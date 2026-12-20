// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import uk.jj.callguard.data.Settings
import uk.jj.callguard.logic.Pin

@Composable
fun PinDots(filled: Int, total: Int) {
    val p = LocalPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(total) { i ->
            Box(Modifier.size(16.dp).clip(CircleShape).background(if (i < filled) p.ink else p.bg).border(2.dp, p.ink.copy(alpha = if (i < filled) 1f else 0.35f), CircleShape))
        }
    }
}

@Composable
fun PinPad(onDigit: (String) -> Unit, onBack: () -> Unit, extra: (@Composable () -> Unit)? = null) {
    val p = LocalPalette.current
    val keys = listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "x", "0", "<")
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        keys.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                row.forEach { k ->
                    Box(
                        Modifier.size(72.dp).clip(CircleShape)
                            .then(if (k.length == 1 && k[0].isDigit()) Modifier.background(p.surface).border(1.dp, p.line, CircleShape) else Modifier)
                            .clickable(enabled = k != "x" || extra != null) { when (k) { "<" -> onBack(); "x" -> {}; else -> onDigit(k) } },
                        contentAlignment = Alignment.Center,
                    ) {
                        when (k) {
                            "<" -> Icon(Icons.AutoMirrored.Outlined.Backspace, "Delete", tint = p.ink)
                            "x" -> extra?.invoke()
                            else -> Text(k, style = Type.title, color = p.ink)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LockScreen(settings: Settings, platform: Platform, onUnlock: () -> Unit) {
    val p = LocalPalette.current
    var entry by remember { mutableStateOf("") }
    var wrong by remember { mutableIntStateOf(0) }
    var waitUntil by remember { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(platform.now()) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { if (settings.lockBiometric && platform.canUseBiometric()) platform.askBiometric(onUnlock) }
    LaunchedEffect(waitUntil) { while (platform.now() < waitUntil) { now = platform.now(); delay(500) }; now = platform.now() }
    val waiting = now < waitUntil
    var forgot by remember { mutableStateOf(false) }
    if (forgot) androidx.compose.material3.AlertDialog(
        onDismissRequest = { forgot = false }, containerColor = p.surface,
        title = { Text("Forgotten your PIN?", style = Type.heading, color = p.ink) },
        text = {
            Text(
                "To keep your recordings private, there's no way round the PIN, not even for the developer. " +
                    "If you can't remember it, you can clear this app's storage in your phone's Settings, under Apps. That deletes everything in it, " +
                    "and you can start again.",
                style = Type.body, color = p.inkSoft,
            )
        },
        confirmButton = { TextButtonCalm("OK", color = p.ink) { forgot = false } },
    )
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        LauncherIconPreview(settings.launcherIcon, 64.dp)
        Gap(18.dp)
        Text(settings.appTitle, style = Type.title, color = p.ink)
        Gap(6.dp)
        Text(
            if (waiting) "Too many tries. Try again in ${((waitUntil - now) / 1000) + 1}s." else "Enter your PIN",
            style = Type.body, color = if (waiting) p.danger else p.inkSoft, textAlign = TextAlign.Center,
        )
        Gap(24.dp)
        Box(Modifier.offset(x = shake.value.dp)) { PinDots(entry.length, settings.pinLength) }
        Gap(32.dp)
        PinPad(
            onDigit = { d ->
                if (waiting) return@PinPad
                if (entry.length >= settings.pinLength) return@PinPad
                entry += d
                if (entry.length < settings.pinLength) return@PinPad
                if (Pin.check(entry, settings.pinSalt, settings.pinHash)) { onUnlock(); return@PinPad }
                run {
                    wrong++
                    entry = ""
                    if (wrong % 5 == 0) waitUntil = platform.now() + 30_000
                    scope.launch { for (x in listOf(14f, -12f, 9f, -6f, 3f, 0f)) shake.animateTo(x, spring(stiffness = 4000f)) }
                }
            },
            onBack = { entry = entry.dropLast(1) },
            extra = if (settings.lockBiometric && platform.canUseBiometric()) ({
                Box(Modifier.size(72.dp).clip(CircleShape).clickable { platform.askBiometric(onUnlock) }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Fingerprint, "Use fingerprint", tint = p.ink)
                }
            }) else null,
        )
        Gap(12.dp)
        TextButtonCalm("Forgotten your PIN?", color = p.inkSoft) { forgot = true }
    }
}
