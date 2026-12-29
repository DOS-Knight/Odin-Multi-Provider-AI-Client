package com.aura.ai.core.audio

import kotlin.math.log10

/**
 * Turns real microphone amplitude samples (MediaRecorder.getMaxAmplitude, 0..32767) into a perceptual 0..1 level and keeps a
 * rolling history for drawing. Nothing here is synthesised: silence reads as 0, and an empty history draws nothing.
 */
object LevelMeter {
    const val MAX_AMPLITUDE = 32767
    const val FLOOR_DB = -60.0
    const val DEFAULT_HISTORY = 56

    /** dBFS-based scale: -60 dB (or quieter) -> 0, full scale -> 1. */
    fun level(amplitude: Int): Float {
        if (amplitude <= 0) return 0f
        val db = 20.0 * log10(amplitude.coerceAtMost(MAX_AMPLITUDE).toDouble() / MAX_AMPLITUDE)
        return ((db - FLOOR_DB) / -FLOOR_DB).coerceIn(0.0, 1.0).toFloat()
    }

    fun push(history: List<Float>, value: Float, max: Int = DEFAULT_HISTORY): List<Float> =
        (history + value.coerceIn(0f, 1f)).takeLast(max)
}
