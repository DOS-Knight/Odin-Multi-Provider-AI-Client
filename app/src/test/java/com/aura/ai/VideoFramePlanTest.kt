package com.aura.ai

import com.aura.ai.core.video.FramePlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoFramePlanTest {
    @Test fun timestampsAreMidSegmentAndIncreasing() {
        val t = FramePlan.timestampsUs(60_000, 4)
        assertEquals(listOf(7_500_000L, 22_500_000L, 37_500_000L, 52_500_000L), t)
    }
    @Test fun shortClipsGetFewerFrames() {
        assertEquals(1, FramePlan.frameCount(400, 6)); assertEquals(2, FramePlan.frameCount(1_000, 6))
        assertEquals(0, FramePlan.frameCount(0, 6))
    }
    @Test fun requestedCountIsClamped() {
        assertEquals(FramePlan.MAX_FRAMES, FramePlan.frameCount(3_600_000, 99)); assertEquals(1, FramePlan.frameCount(60_000, -3))
    }
    @Test fun timestampsStayInsideDuration() {
        val d = 12_345L
        assertTrue(FramePlan.timestampsUs(d, 12).all { it in 1 until d * 1000 })
    }
    @Test fun validationRules() {
        assertTrue(FramePlan.validate("video/mp4", 1000, 5000) is FramePlan.Check.Ok)
        assertTrue(FramePlan.validate("image/png", 1000, 5000) is FramePlan.Check.NotVideo)
        assertTrue(FramePlan.validate("video/mp4", 0, 5000) is FramePlan.Check.Empty)
        assertTrue(FramePlan.validate("video/mp4", FramePlan.MAX_VIDEO_BYTES + 1, 5000) is FramePlan.Check.TooLarge)
        assertTrue(FramePlan.validate("video/mp4", 10, FramePlan.MAX_DURATION_MS + 1) is FramePlan.Check.TooLong)
        assertTrue(FramePlan.validate("video/mp4", 10, 0) is FramePlan.Check.NoDuration)
    }
    @Test fun outputSizeHonoursRotationAndNeverUpscales() {
        assertEquals(1024 to 576, FramePlan.outputSize(1920, 1080, 0))
        assertEquals(576 to 1024, FramePlan.outputSize(1920, 1080, 90))
        assertEquals(640 to 360, FramePlan.outputSize(640, 360, 0))
        assertEquals(0 to 0, FramePlan.outputSize(0, 10, 0))
    }
    @Test fun labels() {
        assertEquals("0:07", FramePlan.label(7_500_000)); assertEquals("1:05:09", FramePlan.label(3_909_000_000L))
    }
}
