// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

import uk.jj.callguard.Str
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import uk.jj.callguard.R
import uk.jj.callguard.data.ThemeMode

@Immutable
data class Palette(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val inset: Color,
    val line: Color,
    val ink: Color,
    val inkSoft: Color,
    val inkFaint: Color,
    val onInk: Color,
    /** Trustworthy deep blue: the CallGuard colour. */
    val accent: Color,
    val accentSoft: Color,
    val safe: Color,
    val warn: Color,
    val danger: Color,
    val gold: Color,
    /** The hero gradient behind the protection status. */
    val heroTop: Color,
    val heroBottom: Color,
)

fun palette(dark: Boolean): Palette = if (!dark) Palette(
    dark = false,
    bg = Color(0xFFF2F4F8), surface = Color(0xFFFFFFFF), inset = Color(0xFFE6EAF2), line = Color(0xFFDCE2EC),
    ink = Color(0xFF14213D), inkSoft = Color(0xFF4D5B75), inkFaint = Color(0xFF8592A8), onInk = Color(0xFFFFFFFF),
    accent = Color(0xFF1F5FBF), accentSoft = Color(0xFF1F5FBF).copy(alpha = 0.10f),
    safe = Color(0xFF1C8656), warn = Color(0xFFB0701A), danger = Color(0xFFC0392B), gold = Color(0xFFC99A2E),
    heroTop = Color(0xFF1D3F7A), heroBottom = Color(0xFF14284F),
) else Palette(
    dark = true,
    bg = Color(0xFF0C1220), surface = Color(0xFF141C2E), inset = Color(0xFF1C2740), line = Color(0xFF27334F),
    ink = Color(0xFFEAF0FA), inkSoft = Color(0xFFA8B4CC), inkFaint = Color(0xFF6E7C96), onInk = Color(0xFF0C1220),
    accent = Color(0xFF86B4FF), accentSoft = Color(0xFF86B4FF).copy(alpha = 0.14f),
    safe = Color(0xFF6FD3A0), warn = Color(0xFFE8B45A), danger = Color(0xFFF08A7E), gold = Color(0xFFE5C07A),
    heroTop = Color(0xFF1B3566), heroBottom = Color(0xFF101E3C),
)

val LocalPalette = staticCompositionLocalOf { palette(false) }
val LocalReduceMotion = staticCompositionLocalOf { false }

val Serif = FontFamily(
    Font(R.font.newsreader_text, FontWeight.Normal),
    Font(R.font.newsreader_medium, FontWeight.Medium),
    Font(R.font.newsreader_semibold, FontWeight.SemiBold),
)
val Sans = FontFamily(
    Font(R.font.dmsans_regular, FontWeight.Normal),
    Font(R.font.dmsans_medium, FontWeight.Medium),
    Font(R.font.dmsans_semibold, FontWeight.SemiBold),
)

object Type {
    /** Hindi letters hang from one line, so they are never spaced apart or pulled together. */
    private val joined get() = Str.locale().language == "hi"

    val display get() = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = if (joined) 0.em else (-0.01).em)
    val title = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Medium, fontSize = 26.sp, lineHeight = 32.sp)
    val heading = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp)
    val bar = TextStyle(fontFamily = Serif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp)
    val body = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp)
    val bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp)
    val small = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp)
    val smallMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp)
    val label get() = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = if (joined) 0.em else 0.14.em)
    val button = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp)
    val counter = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Medium, fontSize = 16.sp, fontFeatureSettings = "tnum")
}

/** [textScale] enlarges every bit of writing on top of the phone's own font size, for easier reading. */
@Composable
fun CallGuardTheme(mode: ThemeMode, textScale: Float, reduceMotion: Boolean, content: @Composable () -> Unit) {
    val dark = when (mode) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }
    val p = palette(dark)
    val scheme = if (dark) darkColorScheme(
        primary = p.ink, onPrimary = p.onInk, background = p.bg, surface = p.surface, onSurface = p.ink,
        onBackground = p.ink, secondary = p.accent, outline = p.line, surfaceVariant = p.inset, onSurfaceVariant = p.inkSoft,
        surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface, surfaceContainer = p.surface,
    ) else lightColorScheme(
        primary = p.ink, onPrimary = p.onInk, background = p.bg, surface = p.surface, onSurface = p.ink,
        onBackground = p.ink, secondary = p.accent, outline = p.line, surfaceVariant = p.inset, onSurfaceVariant = p.inkSoft,
        surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface, surfaceContainer = p.surface,
    )
    val d = LocalDensity.current
    CompositionLocalProvider(
        LocalPalette provides p, LocalReduceMotion provides reduceMotion,
        LocalDensity provides Density(d.density, (d.fontScale * textScale).coerceAtMost(2.2f)),
    ) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
