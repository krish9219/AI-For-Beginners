package com.pocketreo.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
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
    ink = Color(0xFF2E1F33), ink2 = Color(0xFF6E5A73), ink3 = Color(0xFF7A687F),
    pink = Color(0xFFFF7EA1), pinkDeep = Color(0xFFDB4C79), pinkSoft = Color(0xFFFFD3DE), plum = Color(0xFF4B2E55),
    cream = Color(0xFFFFE9D6), mint = Color(0xFF3FC9A6), peach = Color(0xFFFFA97A), sky = Color(0xFF6CA8FF), gold = Color(0xFFE7B354),
    danger = Color(0xFFE5484D), line = Color(0x1A2E1F33), shell = Color(0xFFF6B3C1), shellShade = Color(0xFFE897AA),
    earDark = Color(0xFF2E2A33), oledOn = Color(0xFFE9F3FF), dark = false,
)

val DarkReo = ReoColors(
    bg = Color(0xFF160F19), bg2 = Color(0xFF1E1522), card = Color(0xFF251B2A), cardHi = Color(0xFF2F2235),
    ink = Color(0xFFFBEFF5), ink2 = Color(0xFFC6B3CC), ink3 = Color(0xFFA38FA9),
    pink = Color(0xFFFF8DAE), pinkDeep = Color(0xFFFF6B95), pinkSoft = Color(0xFF4A2737), plum = Color(0xFFE6C6F0),
    cream = Color(0xFF3B2B26), mint = Color(0xFF52DDB8), peach = Color(0xFFFFB48C), sky = Color(0xFF86B8FF), gold = Color(0xFFF2C46A),
    danger = Color(0xFFFF6B6E), line = Color(0x1FFFFFFF), shell = Color(0xFFF2A9B9), shellShade = Color(0xFFD98DA0),
    earDark = Color(0xFF2E2A33), oledOn = Color(0xFFE9F3FF), dark = true,
)

val LocalReo = staticCompositionLocalOf { LightReo }

// ---------------------------------------------------------------- palettes derived from the pet's colour

private fun mix(a: Color, b: Color, t: Float) = Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t, 1f)
private fun lum(c: Color): Double {
    fun f(v: Float) = if (v <= 0.03928f) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
    return 0.2126 * f(c.red) + 0.7152 * f(c.green) + 0.0722 * f(c.blue)
}
private fun contrast(a: Color, b: Color): Double { val x = lum(a); val y = lum(b); return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05) }
/** Darkens until white text on it reaches [target] contrast (keeps buttons readable for every pet colour). */
private fun deepen(c: Color, target: Double): Color { var x = c; var i = 0; while (contrast(x, Color.White) < target && i < 40) { x = mix(x, Color.Black, 0.04f); i++ }; return x }
/** Lightens until it reaches [target] contrast on a dark background. */
private fun brighten(c: Color, bg: Color, target: Double): Color { var x = c; var i = 0; while (contrast(x, bg) < target && i < 40) { x = mix(x, Color.White, 0.05f); i++ }; return x }

/** The app's colours for a pet colour (or the phone's wallpaper colours on Android 12+). */
fun reoColors(dark: Boolean, shellSeed: Color, accentSeed: Color): ReoColors {
    val base = if (dark) DarkReo else LightReo
    val shellShade = mix(shellSeed, Color.Black, 0.10f)
    return if (!dark) base.copy(
        bg = mix(Color.White, shellSeed, 0.075f), bg2 = mix(Color.White, shellSeed, 0.16f), cardHi = mix(Color.White, accentSeed, 0.08f),
        pink = accentSeed, pinkDeep = deepen(accentSeed, 3.6), pinkSoft = mix(accentSeed, Color.White, 0.72f),
        shell = shellSeed, shellShade = shellShade,
    ) else {
        val bg = mix(Color(0xFF120E14), accentSeed, 0.05f)
        base.copy(
            bg = bg, bg2 = mix(Color(0xFF19131C), accentSeed, 0.08f), card = mix(Color(0xFF221A26), accentSeed, 0.05f),
            cardHi = mix(Color(0xFF2B2131), accentSeed, 0.10f),
            pink = brighten(accentSeed, bg, 5.0), pinkDeep = deepen(accentSeed, 3.6), pinkSoft = mix(accentSeed, bg, 0.7f),
            shell = shellSeed, shellShade = shellShade,
        )
    }
}

object Reo {
    val c: ReoColors @Composable get() = LocalReo.current
}

private fun pair(r400: Int, r700: Int) = FontFamily(Font(r400, FontWeight.Normal), Font(r400, FontWeight.SemiBold),
    Font(r700, FontWeight.Bold), Font(r700, FontWeight.ExtraBold), Font(r700, FontWeight.Black))

/** One font per script so every language renders with correct shaping (Noto; Nastaliq for Urdu). */
private val scriptFonts: Map<String, FontFamily> by lazy {
    mapOf(
        "hi" to pair(R.font.noto_deva_400, R.font.noto_deva_700), "mr" to pair(R.font.noto_deva_400, R.font.noto_deva_700),
        "te" to pair(R.font.noto_telu_400, R.font.noto_telu_700), "ta" to pair(R.font.noto_taml_400, R.font.noto_taml_700),
        "kn" to pair(R.font.noto_knda_400, R.font.noto_knda_700), "ml" to pair(R.font.noto_mlym_400, R.font.noto_mlym_700),
        "gu" to pair(R.font.noto_gujr_400, R.font.noto_gujr_700), "bn" to pair(R.font.noto_beng_400, R.font.noto_beng_700),
        "pa" to pair(R.font.noto_guru_400, R.font.noto_guru_700), "ur" to pair(R.font.noto_urdu_400, R.font.noto_urdu_700),
    )
}

/**
 * Typography for a language. Latin uses Nunito. Indic scripts get taller lines for their marks above and below the line;
 * Urdu (Nastaliq) gets the tallest lines. Letter spacing is always 0 outside Latin: spacing breaks joined scripts.
 */
fun reoType(lang: String): Typography {
    val fam = scriptFonts[lang] ?: Nunito
    val latin = fam === Nunito
    val lh = when { latin -> 1.3; lang == "ur" -> 1.95; else -> 1.5 }
    val shrink = if (lang == "ur") 0.94 else 1.0
    fun t(size: Int, w: FontWeight, ls: Double = 0.0) = TextStyle(fontFamily = fam, fontSize = (size * shrink).sp, fontWeight = w,
        lineHeight = (size * shrink * lh).sp, letterSpacing = (if (latin) ls else 0.0).sp)
    return Typography(
        displayLarge = t(40, FontWeight.Black, -0.5), displayMedium = t(34, FontWeight.Black, -0.4),
        headlineLarge = t(30, FontWeight.ExtraBold, -0.3), headlineMedium = t(25, FontWeight.ExtraBold, -0.2),
        headlineSmall = t(21, FontWeight.ExtraBold), titleLarge = t(19, FontWeight.ExtraBold),
        titleMedium = t(16, FontWeight.Bold), titleSmall = t(14, FontWeight.Bold),
        bodyLarge = t(16, FontWeight.SemiBold), bodyMedium = t(14, FontWeight.SemiBold), bodySmall = t(12, FontWeight.SemiBold),
        labelLarge = t(15, FontWeight.ExtraBold, 0.1), labelMedium = t(12, FontWeight.Bold, 0.3), labelSmall = t(11, FontWeight.Bold, 0.4),
    )
}

val ReoType = reoType("en")

@Composable
fun ReoTheme(mode: Int, shellSeed: Color = LightReo.shell, accentSeed: Color = Color(0xFFFF7EA1), content: @Composable () -> Unit) {
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    // Colours glide to the new palette when the pet colour or theme changes.
    val spec = androidx.compose.animation.core.tween<Color>(650)
    val shell by androidx.compose.animation.animateColorAsState(shellSeed, spec, label = "shell")
    val accent by androidx.compose.animation.animateColorAsState(accentSeed, spec, label = "accent")
    val c = reoColors(dark, shell, accent)
    val scheme = if (dark) darkColorScheme(primary = c.pink, onPrimary = Color.White, secondary = c.mint, background = c.bg, surface = c.card,
        onBackground = c.ink, onSurface = c.ink, surfaceVariant = c.cardHi, onSurfaceVariant = c.ink2, outline = c.line, error = c.danger)
    else lightColorScheme(primary = c.pinkDeep, onPrimary = Color.White, secondary = c.mint, background = c.bg, surface = c.card,
        onBackground = c.ink, onSurface = c.ink, surfaceVariant = c.cardHi, onSurfaceVariant = c.ink2, outline = c.line, error = c.danger)
    val lang = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    val type = androidx.compose.runtime.remember(lang) { reoType(lang) }
    CompositionLocalProvider(LocalReo provides c) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}
