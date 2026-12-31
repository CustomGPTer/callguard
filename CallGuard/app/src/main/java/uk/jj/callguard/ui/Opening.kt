// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

import uk.jj.callguard.R
import uk.jj.callguard.Str
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** How long the opening screen runs, in milliseconds. */
const val OPENING_MS = 2000

/**
 * The opening screen. A harsh, jagged voice line races across a deep green screen; the CallGuard shield (the app
 * icon's metal shield with its green phone and tick) springs up over the middle of it; the noise fades away behind
 * it, a ring of light spreads out once, and the name rises in. Two seconds; still and shorter with reduce motion on.
 */
@Composable
fun Opening(title: String, onDone: () -> Unit, frame: Float? = null) {
    val reduce = LocalReduceMotion.current
    val a = remember { Animatable(frame ?: if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (frame != null) return@LaunchedEffect
        if (reduce) delay(700) else a.animateTo(1f, tween(OPENING_MS, easing = LinearEasing))
        onDone()
    }
    OpeningFrame(title, a.value)
}

/** Eases out with a small overshoot, for the shield springing into place. */
private fun backOut(t: Float): Float {
    val c = 1.6f; val u = t - 1f
    return 1f + (c + 1f) * u * u * u + c * u * u
}

@Composable
fun OpeningFrame(title: String, a: Float) {
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val boxW = maxWidth; val boxH = maxHeight
        // The shield sits a little above the middle, with the name below it.
        val shieldW = boxW * 0.46f
        val shieldH = shieldW * (979f / 827f)
        val lift = boxH * 0.08f
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            drawRect(Brush.verticalGradient(listOf(Color(0xFF041C07), Color(0xFF0A3A12), Color(0xFF041A07))))
            val c = Offset(w / 2, h * 0.42f)
            // Calm green light grows behind the shield as it arrives.
            val calm = smooth(a, 0.3f, 0.85f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFF6BE03A).copy(alpha = 0.38f * calm), Color.Transparent), c, w * 0.75f), w * 0.75f, c)
            // Faint scattering of light.
            for (i in 0 until 34) {
                val s = (i * 0.618034f) % 1f; val t = (i * 0.414214f + 0.2f) % 1f
                drawCircle(Color.White.copy(alpha = (0.08f + 0.2f * ((i % 4) / 3f)) * (0.4f + 0.6f * smooth(a, 0f, 0.4f))), (0.8f + (i % 3) * 0.5f).dp.toPx(), Offset(w * s, h * t))
            }
            // The jagged scam voice: a noisy line sweeping in from the left, fading once the shield is up.
            val noise = 1f - smooth(a, 0.42f, 0.85f)
            if (noise > 0.01f) {
                val head = smooth(a, 0f, 0.38f)
                val line = Path()
                val steps = 90
                for (k in 0..steps) {
                    val fx = k / steps.toFloat()
                    if (fx > head) break
                    val x = -w * 0.02f + fx * w * 1.04f
                    val jag = sin(fx * 47f + a * 22f) * 0.55f + sin(fx * 113f - a * 31f) * 0.3f + sin(fx * 19f) * 0.15f
                    val env = 0.35f + 0.65f * abs(sin(fx * PI.toFloat() * 3.2f))
                    val y = c.y + jag * env * h * 0.06f
                    if (k == 0) line.moveTo(x, y) else line.lineTo(x, y)
                }
                drawPath(line, Brush.horizontalGradient(listOf(Color(0xFFE8615A).copy(alpha = 0f), Color(0xFFFF8A7A).copy(alpha = 0.9f * noise), Color(0xFFFFC2A8).copy(alpha = 0.7f * noise))),
                    style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            // One protective ring spreads out from the shield.
            val ring = smooth(a, 0.58f, 1f)
            val sw = w * 0.46f
            if (ring > 0f && ring < 1f) {
                drawCircle(Color(0xFFB8F59A).copy(alpha = 0.55f * (1 - ring)), sw * 0.62f + w * 0.42f * ring, c, style = Stroke(2.dp.toPx()))
                drawCircle(Color(0xFFB8F59A).copy(alpha = 0.28f * (1 - ring)), sw * 0.62f + w * 0.24f * ring, c, style = Stroke(1.2.dp.toPx()))
            }
        }
        // The shield springs up and settles.
        val arrive = smooth(a, 0.2f, 0.55f)
        val grow = if (arrive >= 1f) 1f else 0.55f + 0.45f * backOut(((a - 0.2f) / 0.35f).coerceIn(0f, 1f))
        BrandShield(Modifier.size(shieldW, shieldH).offset(y = -lift).alpha(arrive).scale(grow))
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.offset(y = shieldH / 2 - lift + 56.dp)) {
            val pop = smooth(a, 0.52f, 0.72f)
            val tIn = smooth(a, 0.6f, 0.84f)
            Text(title, style = Type.display.copy(fontSize = Type.display.fontSize * 1.3f), color = Color(0xFFF2FFF0), textAlign = TextAlign.Center,
                modifier = Modifier.alpha(tIn).offset(y = (14 * (1 - tIn)).dp).scale(0.96f + 0.04f * pop))
            val sIn = smooth(a, 0.72f, 0.95f)
            Text(Str.t(R.string.every_call_kept_safe), style = Type.body.copy(letterSpacing = Type.label.letterSpacing * 0.3f), color = Color(0xFFCDEFC0), textAlign = TextAlign.Center,
                modifier = Modifier.alpha(sIn).offset(y = (10 * (1 - sIn)).dp))
        }
    }
}
