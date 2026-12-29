package com.aura.ai.core.video

/** Pure planning logic for video frame extraction (no Android dependencies). Video is never sent as video: only extracted still frames. */
object FramePlan {
    const val MAX_FRAMES = 12
    const val DEFAULT_FRAMES = 6
    const val MAX_VIDEO_BYTES = 500L * 1024 * 1024
    const val MAX_DURATION_MS = 60L * 60 * 1000
    const val MIN_SPACING_MS = 500L
    const val FRAME_MAX_SIDE = 1024

    sealed class Check {
        object Ok : Check()
        object NotVideo : Check()
        object Empty : Check()
        object TooLarge : Check()
        object TooLong : Check()
        object NoDuration : Check()
    }

    fun validate(mime: String, sizeBytes: Long, durationMs: Long): Check = when {
        !mime.lowercase().startsWith("video/") -> Check.NotVideo
        sizeBytes <= 0L -> Check.Empty
        sizeBytes > MAX_VIDEO_BYTES -> Check.TooLarge
        durationMs <= 0L -> Check.NoDuration
        durationMs > MAX_DURATION_MS -> Check.TooLong
        else -> Check.Ok
    }

    /** Frames actually worth taking: at most [requested] (clamped to 1..MAX_FRAMES), fewer for short clips so frames stay >= MIN_SPACING_MS apart. */
    fun frameCount(durationMs: Long, requested: Int): Int {
        if (durationMs <= 0L) return 0
        val cap = requested.coerceIn(1, MAX_FRAMES)
        val byLength = (durationMs / MIN_SPACING_MS).toInt().coerceAtLeast(1)
        return minOf(cap, byLength)
    }

    /** Mid-segment timestamps in microseconds: segment i of n covers [i, i+1)/n of the duration; its midpoint avoids black first/last frames. */
    fun timestampsUs(durationMs: Long, count: Int): List<Long> {
        val n = frameCount(durationMs, count)
        return (0 until n).map { i -> (durationMs * 1000L * (2L * i + 1)) / (2L * n) }
    }

    /** Output size after applying display rotation (90/270 swaps sides), long side <= [maxSide], never upscaled. */
    fun outputSize(w: Int, h: Int, rotationDeg: Int, maxSide: Int = FRAME_MAX_SIDE): Pair<Int, Int> {
        if (w <= 0 || h <= 0) return 0 to 0
        val (rw, rh) = if (rotationDeg % 180 != 0) h to w else w to h
        val long = maxOf(rw, rh)
        if (long <= maxSide) return rw to rh
        val f = maxSide.toDouble() / long
        return maxOf(1, Math.round(rw * f).toInt()) to maxOf(1, Math.round(rh * f).toInt())
    }

    /** "m:ss" or "h:mm:ss" label for a timestamp in microseconds. */
    fun label(us: Long): String {
        val s = (us / 1_000_000L).coerceAtLeast(0)
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
    }
}
