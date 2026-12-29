package com.aura.ai.core.img

object ImageMath {
    /** Largest power-of-two sample size that keeps both sides >= maxSide (for BitmapFactory.inSampleSize). */
    fun sampleSize(w: Int, h: Int, maxSide: Int): Int {
        var s = 1
        while (w / (s * 2) >= maxSide && h / (s * 2) >= maxSide) s *= 2
        return s
    }
    /** Target size with the long side <= maxSide, never upscaling. */
    fun fit(w: Int, h: Int, maxSide: Int): Pair<Int, Int> {
        val long = maxOf(w, h)
        if (long <= maxSide || w <= 0 || h <= 0) return w to h
        val f = maxSide.toDouble() / long
        return maxOf(1, Math.round(w * f).toInt()) to maxOf(1, Math.round(h * f).toInt())
    }
}
