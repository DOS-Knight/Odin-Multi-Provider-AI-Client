package com.aura.ai.design

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.aura.ai.core.ui.WindowClass
import com.aura.ai.core.ui.WindowSize

/**
 * Size tokens. Spacing lives in [Space], corner radii in [Radius]. Anything tappable is at least [touch] (48dp),
 * the Android accessibility guideline; glyphs inside it stay at the icon sizes below.
 */
object Dimens {
    val touch = 48.dp
    /** Dense rows (message actions, composer toolbar): 44dp targets, still comfortably tappable. */
    val touchCompact = 44.dp
    val button = 48.dp
    val field = 52.dp
    val iconSm = 18.dp
    val icon = 24.dp
    /** Glyph inside a standard 48dp icon button; slightly smaller than [icon] so toolbars feel lighter. */
    val iconButton = 22.dp
    val iconCompact = 20.dp
    val iconLg = 32.dp
    val iconHero = 56.dp
    val logoHero = 96.dp
    val logoMid = 72.dp
    val hairline = 1.dp
    val dialogMaxWidth = 420.dp
}

@Composable
fun windowClass(): WindowClass = WindowSize.classFor(LocalConfiguration.current.screenWidthDp)

@Composable
fun maxContentWidth() = WindowSize.maxContentDp(windowClass()).dp
