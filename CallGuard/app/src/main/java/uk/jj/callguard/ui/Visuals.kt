// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

import uk.jj.callguard.Str
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import uk.jj.callguard.R
import kotlin.math.PI
import kotlin.math.sin

fun smooth(a: Float, from: Float, to: Float): Float {
    val t = ((a - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/** Draws [path] from its start up to [fraction] of its length. */
fun DrawScope.drawPartial(path: Path, fraction: Float, brush: Brush, width: Float, measure: PathMeasure = PathMeasure()) {
    if (fraction <= 0f) return
    measure.setPath(path, false)
    val out = Path()
    measure.getSegment(0f, measure.length * fraction.coerceIn(0f, 1f), out, true)
    drawPath(out, brush, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** icon key to (foreground drawable, background colours, name). */
val iconRes = mapOf(
    "shield" to Triple(R.drawable.ic_fg_shield, listOf(Color(0xFF06350C), Color(0xFF04290A), Color(0xFF021805)), R.string.icon_shield),
    "wave" to Triple(R.drawable.ic_fg_wave, listOf(Color(0xFF3FB6A8), Color(0xFF2A8E9E), Color(0xFF1E6688)), R.string.icon_wave),
    "notes" to Triple(R.drawable.ic_fg_notes, listOf(Color(0xFFF2C46B), Color(0xFFE3A447), Color(0xFFCC8434)), R.string.icon_notes),
)

/** The CallGuard shield from the app icon (metal shield, green phone and tick), on a see-through background. */
@Composable
fun BrandShield(modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.brand_shield), null, modifier, contentScale = androidx.compose.ui.layout.ContentScale.Fit)
}

/** The whole app icon, as it looks on the home screen. */
@Composable
fun BrandIcon(modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape = androidx.compose.foundation.shape.CircleShape) {
    Image(painterResource(R.drawable.brand_icon), "CallGuard", modifier.clip(shape), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
}

@Composable
fun LauncherIconPreview(icon: String, size: Dp) {
    if (icon !in iconRes.keys || icon == "shield") { BrandIcon(Modifier.size(size), RoundedCornerShape(size * 0.3f)); return }
    val (res, bg, name) = iconRes.getValue(icon)
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(Brush.linearGradient(bg)), contentAlignment = Alignment.Center) {
        Image(painterResource(res), Str.t(name), Modifier.size(size * 1.5f))
    }
}
