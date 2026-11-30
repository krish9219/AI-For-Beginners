package com.pocketreo.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pocketreo.app.R

val Nunito = FontFamily(
    Font(R.font.nunito_400, FontWeight.Normal), Font(R.font.nunito_600, FontWeight.SemiBold),
    Font(R.font.nunito_700, FontWeight.Bold), Font(R.font.nunito_800, FontWeight.ExtraBold), Font(R.font.nunito_900, FontWeight.Black),
)

/** Brand colours taken from the Pocket Reo shell: blush pink body, cream ears, plum ink, mint and peach accents. */
@Immutable
data class ReoColors(
    val bg: Color, val bg2: Color, val card: Color, val cardHi: Color, val ink: Color, val ink2: Color, val ink3: Color,
    val pink: Color, val pinkDeep: Color, val pinkSoft: Color, val plum: Color, val cream: Color, val mint: Color, val peach: Color,
    val sky: Color, val gold: Color, val danger: Color, val line: Color, val shell: Color, val shellShade: Color, val earDark: Color,
    val oledOn: Color, val dark: Boolean,
)

val LightReo = ReoColors(
    bg = Color(0xFFFFF6F1), bg2 = Color(0xFFFFEDE6), card = Color(0xFFFFFFFF), cardHi = Color(0xFFFFF0F3),
    ink = Color(0xFF2E1F33), ink2 = Color(0xFF6E5A73), ink3 = Color(0xFFA796AA),
    pink = Color(0xFFFF7EA1), pinkDeep = Color(0xFFE95A84), pinkSoft = Color(0xFFFFD3DE), plum = Color(0xFF4B2E55),
    cream = Color(0xFFFFE9D6), mint = Color(0xFF3FC9A6), peach = Color(0xFFFFA97A), sky = Color(0xFF6CA8FF), gold = Color(0xFFE7B354),
    danger = Color(0xFFE5484D), line = Color(0x1A2E1F33), shell = Color(0xFFF6B3C1), shellShade = Color(0xFFE897AA),
    earDark = Color(0xFF2E2A33), oledOn = Color(0xFFE9F3FF), dark = false,
)

val DarkReo = ReoColors(
    bg = Color(0xFF160F19), bg2 = Color(0xFF1E1522), card = Color(0xFF251B2A), cardHi = Color(0xFF2F2235),
    ink = Color(0xFFFBEFF5), ink2 = Color(0xFFC6B3CC), ink3 = Color(0xFF8B7891),
    pink = Color(0xFFFF8DAE), pinkDeep = Color(0xFFFF6B95), pinkSoft = Color(0xFF4A2737), plum = Color(0xFFE6C6F0),
    cream = Color(0xFF3B2B26), mint = Color(0xFF52DDB8), peach = Color(0xFFFFB48C), sky = Color(0xFF86B8FF), gold = Color(0xFFF2C46A),
    danger = Color(0xFFFF6B6E), line = Color(0x1FFFFFFF), shell = Color(0xFFF2A9B9), shellShade = Color(0xFFD98DA0),
    earDark = Color(0xFF2E2A33), oledOn = Color(0xFFE9F3FF), dark = true,
)

val LocalReo = staticCompositionLocalOf { LightReo }

object Reo {
    val c: ReoColors @Composable get() = LocalReo.current
}

private fun t(size: Int, w: FontWeight, lh: Int = (size * 1.3).toInt(), ls: Double = 0.0) =
    TextStyle(fontFamily = Nunito, fontSize = size.sp, fontWeight = w, lineHeight = lh.sp, letterSpacing = ls.sp)

val ReoType = Typography(
    displayLarge = t(40, FontWeight.Black, 44, -0.5), displayMedium = t(34, FontWeight.Black, 40, -0.4),
    headlineLarge = t(30, FontWeight.ExtraBold, 36, -0.3), headlineMedium = t(25, FontWeight.ExtraBold, 31, -0.2),
    headlineSmall = t(21, FontWeight.ExtraBold, 27), titleLarge = t(19, FontWeight.ExtraBold, 25),
    titleMedium = t(16, FontWeight.Bold, 22), titleSmall = t(14, FontWeight.Bold, 19),
    bodyLarge = t(16, FontWeight.SemiBold, 23), bodyMedium = t(14, FontWeight.SemiBold, 20), bodySmall = t(12, FontWeight.SemiBold, 17),
    labelLarge = t(15, FontWeight.ExtraBold, 20, 0.1), labelMedium = t(12, FontWeight.Bold, 16, 0.3), labelSmall = t(11, FontWeight.Bold, 14, 0.4),
)

@Composable
fun ReoTheme(mode: Int, content: @Composable () -> Unit) {
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val c = if (dark) DarkReo else LightReo
    val scheme = if (dark) darkColorScheme(primary = c.pink, onPrimary = Color.White, secondary = c.mint, background = c.bg, surface = c.card,
        onBackground = c.ink, onSurface = c.ink, surfaceVariant = c.cardHi, onSurfaceVariant = c.ink2, outline = c.line, error = c.danger)
    else lightColorScheme(primary = c.pinkDeep, onPrimary = Color.White, secondary = c.mint, background = c.bg, surface = c.card,
        onBackground = c.ink, onSurface = c.ink, surfaceVariant = c.cardHi, onSurfaceVariant = c.ink2, outline = c.line, error = c.danger)
    CompositionLocalProvider(LocalReo provides c) {
        MaterialTheme(colorScheme = scheme, typography = ReoType, content = content)
    }
}
