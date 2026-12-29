package com.aura.ai

import com.aura.ai.core.audio.LevelMeter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelMeterTest {
    @Test fun silenceIsZeroAndFullScaleIsOne() {
        assertEquals(0f, LevelMeter.level(0)); assertEquals(0f, LevelMeter.level(-5))
        assertEquals(1f, LevelMeter.level(32767)); assertEquals(1f, LevelMeter.level(99999))
    }
    @Test fun scaleIsMonotonicAndPerceptual() {
        var prev = -1f
        for (a in listOf(1, 10, 100, 1000, 10000, 32767)) { val v = LevelMeter.level(a); assertTrue(v >= prev); prev = v }
        // -6 dBFS (half amplitude) sits at 0.9, not 0.5: the scale is logarithmic like hearing
        assertTrue(LevelMeter.level(16384) > 0.89f && LevelMeter.level(16384) < 0.91f)
        assertEquals(0f, LevelMeter.level(20))   // below -60 dBFS
    }
    @Test fun historyIsBoundedAndKeepsNewest() {
        var h = emptyList<Float>()
        for (i in 1..100) h = LevelMeter.push(h, i / 100f, max = 10)
        assertEquals(10, h.size); assertEquals(1f, h.last()); assertEquals(0.91f, h.first())
    }
    @Test fun historyClampsOutOfRangeValues() = assertEquals(listOf(1f, 0f), LevelMeter.push(LevelMeter.push(emptyList(), 5f), -2f))
}
