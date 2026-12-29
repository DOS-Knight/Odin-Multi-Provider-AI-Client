package com.aura.ai.core.chat

/** Fires at most once per [intervalMs]. Time is passed in so the rule is deterministic and unit-testable. */
class Throttle(private val intervalMs: Long) {
    private var last = Long.MIN_VALUE / 2
    fun tryFire(now: Long): Boolean {
        if (now - last < intervalMs) return false
        last = now; return true
    }
}
