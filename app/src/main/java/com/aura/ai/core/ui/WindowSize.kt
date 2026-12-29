package com.aura.ai.core.ui

enum class WindowClass { COMPACT, MEDIUM, EXPANDED }

/** Width classes follow the Material window-size breakpoints (600dp and 840dp). */
object WindowSize {
    const val MEDIUM_MIN_DP = 600
    const val EXPANDED_MIN_DP = 840
    fun classFor(widthDp: Int): WindowClass = when {
        widthDp < MEDIUM_MIN_DP -> WindowClass.COMPACT
        widthDp < EXPANDED_MIN_DP -> WindowClass.MEDIUM
        else -> WindowClass.EXPANDED
    }
    /** Screen-edge margin for a width class. */
    fun marginDp(c: WindowClass): Int = when (c) { WindowClass.COMPACT -> 16; WindowClass.MEDIUM -> 24; WindowClass.EXPANDED -> 32 }
    /** Readable column width: content never stretches past this on tablets, foldables or landscape. */
    fun maxContentDp(c: WindowClass): Int = when (c) { WindowClass.COMPACT -> 600; WindowClass.MEDIUM -> 680; WindowClass.EXPANDED -> 760 }
}
