package com.aura.ai

import com.aura.ai.core.chat.Throttle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThrottleTest {
    @Test fun firstCallAlwaysFires() = assertTrue(Throttle(2000).tryFire(0))
    @Test fun callsInsideTheIntervalAreSuppressed() {
        val t = Throttle(100); assertTrue(t.tryFire(1000)); assertFalse(t.tryFire(1050)); assertFalse(t.tryFire(1099))
    }
    @Test fun firesAgainAtTheBoundary() {
        val t = Throttle(100); t.tryFire(1000); assertTrue(t.tryFire(1100))
    }
    @Test fun writeCountIsBoundedForAFastStream() {
        // 10 minutes of 5 ms token arrivals: the checkpoint throttle must keep durable writes near duration/interval.
        val t = Throttle(2000); var fired = 0
        var now = 0L
        while (now < 60_000) { if (t.tryFire(now)) fired++; now += 5 }
        assertEquals(30, fired)
    }
}
