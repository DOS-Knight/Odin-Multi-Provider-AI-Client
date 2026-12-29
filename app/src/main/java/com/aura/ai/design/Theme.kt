package com.aura.ai.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.aura.ai.R
import com.aura.ai.data.prefs.ThemeMode

// ── Tokens ─────────────────────────────────────────────────────────────
object Space { val xs = 4.dp; val sm = 8.dp; val md = 12.dp; val lg = 16.dp; val xl = 24.dp; val xxl = 32.dp }
object Radius {
    val pill = RoundedCornerShape(50)
    val bubble = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 22.dp, bottomEnd = 6.dp)
    val bubbleRtl = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 22.dp)
    val sm = RoundedCornerShape(10.dp); val md = RoundedCornerShape(16.dp)
    val lg = RoundedCornerShape(24.dp); val xl = RoundedCornerShape(32.dp)
    /** Chat composer: a compact rounded rectangle (not a pill, so it stays tidy when the text wraps to several lines). */
    val composer = RoundedCornerShape(26.dp)
}

enum class Accent(val id: String, val primary: Color, val secondary: Color) {
    VIOLET("violet", Color(0xFF8B6CFF), Color(0xFF5B8CFF)),
    BLUE("blue", Color(0xFF4C8DFF), Color(0xFF29C5F6)),
    TEAL("teal", Color(0xFF20C9B0), Color(0xFF4C8DFF)),
    ROSE("rose", Color(0xFFFF6FA5), Color(0xFF9A6CFF)),
    AMBER("amber", Color(0xFFFFB347), Color(0xFFFF7A59));
    companion object { fun fromId(id: String) = entries.firstOrNull { it.id == id } ?: VIOLET }
}

@Immutable
data class AuraColors(
    val dark: Boolean,
    val bgTop: Color, val bgBottom: Color, val glowA: Color, val glowB: Color,
    val glass: Color, val glassStrong: Color, val borderHi: Color, val borderLo: Color,
    val text: Color, val textMuted: Color, val onAccent: Color,
    val danger: Color, val success: Color, val codeBg: Color,
    val accent: Color, val accent2: Color,
    /** Opaque elevated surface for dialogs, menus and sheets: text on these must always be fully legible. */
    val surface: Color, val warning: Color, val sheen: Color, val shadow: Color, val disabled: Color, val scrim: Color,
)

// Premium Dark: deep indigo-black atmosphere, light glass edges.
private fun darkColors(a: Accent) = AuraColors(
    dark = true, bgTop = Color(0xFF0B0A14), bgBottom = Color(0xFF110F24),
    glowA = a.primary.copy(alpha = 0.28f), glowB = a.secondary.copy(alpha = 0.20f),
    glass = Color(0x14FFFFFF), glassStrong = Color(0x26FFFFFF),
    borderHi = Color(0x40FFFFFF), borderLo = Color(0x0DFFFFFF),
    text = Color(0xFFF2F0FF), textMuted = Color(0xFFA7A3C4), onAccent = Color(0xFFFFFFFF),
    danger = Color(0xFFFF6B7A), success = Color(0xFF4CD6A0), codeBg = Color(0xFF0A0916),
    accent = a.primary, accent2 = a.secondary,
    surface = Color(0xFF17142C), warning = Color(0xFFFFC266), sheen = Color(0x22FFFFFF), shadow = Color(0xFF000000),
    disabled = Color(0xFF6B6788), scrim = Color(0x99050410),
)

// Premium Light: warm pearl surfaces, tinted shadows and ink-coloured type (not an inverted dark).
private fun lightColors(a: Accent) = AuraColors(
    dark = false, bgTop = Color(0xFFF7F5FF), bgBottom = Color(0xFFE9EEFF),
    glowA = a.primary.copy(alpha = 0.20f), glowB = a.secondary.copy(alpha = 0.16f),
    glass = Color(0xB3FFFFFF), glassStrong = Color(0xE6FFFFFF),
    borderHi = Color(0xFFFFFFFF), borderLo = Color(0x1A5A4FA8),
    text = Color(0xFF1C1836), textMuted = Color(0xFF6A6590), onAccent = Color(0xFFFFFFFF),
    danger = Color(0xFFD83A52), success = Color(0xFF12915F), codeBg = Color(0xFFEDEAFB),
    accent = a.primary, accent2 = a.secondary,
    surface = Color(0xFFFFFFFF), warning = Color(0xFFB36B00), sheen = Color(0xCCFFFFFF), shadow = Color(0xFF3B2F8F),
    disabled = Color(0xFF9C98B8), scrim = Color(0x66231C52),
)

private val auraShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp), small = RoundedCornerShape(14.dp), medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp),
)

val LocalAura = staticCompositionLocalOf { darkColors(Accent.VIOLET) }
val LocalReduceMotion = staticCompositionLocalOf { false }
val Aura: AuraColors @Composable get() = LocalAura.current

// ── Typography ─────────────────────────────────────────────────────────
/** Dana is the user-supplied Persian font. Only the Regular weight exists; bold is synthesized by Android. */
val DanaFamily = FontFamily(Font(R.font.dana_regular, FontWeight.Normal))
/** NOTE(fonts): Inter and JetBrains Mono are intentionally not bundled (the files were never supplied).
 *  Drop Inter-*.ttf / JetBrainsMono-*.ttf into res/font and swap these two lines. */
val LatinFamily: FontFamily = FontFamily.SansSerif
val CodeFamily: FontFamily = FontFamily.Monospace

/** Complete type scale (every M3 role), so no text silently falls back to a default font. Line heights scale with [k]. */
private fun typography(base: FontFamily, k: Float): Typography {
    fun s(size: Int, line: Int, w: FontWeight = FontWeight.Normal) = TextStyle(fontFamily = base, fontSize = size.sp, lineHeight = (line * k).sp, fontWeight = w)
    return Typography(
        displayLarge = s(44, 52, FontWeight.SemiBold), displayMedium = s(34, 42, FontWeight.SemiBold), displaySmall = s(28, 36, FontWeight.SemiBold),
        headlineLarge = s(30, 38, FontWeight.SemiBold), headlineMedium = s(26, 34, FontWeight.SemiBold), headlineSmall = s(22, 30, FontWeight.SemiBold),
        titleLarge = s(20, 28, FontWeight.SemiBold), titleMedium = s(17, 24, FontWeight.Medium), titleSmall = s(15, 22, FontWeight.Medium),
        bodyLarge = s(16, 26), bodyMedium = s(14, 22), bodySmall = s(12, 18),
        labelLarge = s(14, 20, FontWeight.Medium), labelMedium = s(12, 16, FontWeight.Medium), labelSmall = s(11, 16),
    )
}

@Composable
fun AuraTheme(
    mode: ThemeMode, accentId: String, fontScale: Float, reduceMotion: Boolean, lineSpacing: Float = 1f,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) { ThemeMode.DARK -> true; ThemeMode.LIGHT -> false; ThemeMode.SYSTEM -> isSystemInDarkTheme() }
    val accent = Accent.fromId(accentId)
    val c = remember(dark, accent) { if (dark) darkColors(accent) else lightColors(accent) }
    // In the Persian UI, chrome text uses Dana; mixed message content uses per-script runs (see AuraText).
    val lang = LocalConfiguration.current.locales[0]?.language
    val family = if (lang == "fa" || lang == "ar") DanaFamily else LatinFamily
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = c.accent, onPrimary = c.onAccent, secondary = c.accent2, background = c.bgTop, onBackground = c.text,
        surface = c.bgBottom, onSurface = c.text, onSurfaceVariant = c.textMuted, error = c.danger,
        surfaceVariant = c.glassStrong, outline = c.borderLo, surfaceContainer = c.surface,
        surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surface, scrim = c.scrim,
    )
    val d = LocalDensity.current
    // "Remove animations" in system settings (animator scale 0) counts as reduced motion too; observed live.
    val reduce = reduceMotion || rememberSystemAnimationsOff()
    val lowPower = rememberLowPower()
    val phase = rememberLiquidPhase(enabled = !reduce && !lowPower)
    CompositionLocalProvider(
        LocalAura provides c, LocalReduceMotion provides reduce, LocalLiquidPhase provides phase,
        LocalDensity provides Density(d.density, d.fontScale * fontScale),
    ) { MaterialTheme(colorScheme = scheme, typography = typography(family, lineSpacing), shapes = auraShapes, content = content) }
}
