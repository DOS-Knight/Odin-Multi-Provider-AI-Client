package com.aura.ai

import com.aura.ai.core.io.BoundedCopy
import com.aura.ai.core.io.SizeLimitExceededException
import com.aura.ai.core.ocr.SerialWorker
import com.aura.ai.core.ocr.awaitSettled
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class NativeCallTest {
    @Test fun returnsResultAndPropagatesFailure() = runBlocking {
        val ok = awaitSettled<Int> { done -> done(Result.success(7)) }
        assertEquals(7, ok)
        try { awaitSettled<Int> { done -> done(Result.failure(IllegalStateException("boom"))) }; fail("expected failure") }
        catch (e: IllegalStateException) { assertEquals("boom", e.message) }
    }

    /** The core guarantee: cancelling calls onCancel promptly but the caller is not released until the work has settled. */
    @Test fun cancellationWaitsForWorkToSettleBeforeReleasingCaller() = runBlocking {
        val workStarted = CountDownLatch(1)
        val workMayFinish = CountDownLatch(1)
        val stopCalled = AtomicBoolean(false)
        val workFinished = AtomicBoolean(false)
        val callerReleasedAfterWork = AtomicBoolean(false)
        val job = launch(Dispatchers.Default) {
            try {
                awaitSettled<String>(onCancel = { stopCalled.set(true); workMayFinish.countDown() }) { done ->
                    Thread {
                        workStarted.countDown()
                        workMayFinish.await()            // blocks like a native call until stop() is requested
                        Thread.sleep(50)                  // finishing takes a moment after stop
                        workFinished.set(true)
                        done(Result.success("late"))
                    }.start()
                }
            } finally { callerReleasedAfterWork.set(workFinished.get()) }   // plays the role of bitmap.recycle()
        }
        assertTrue(workStarted.await(2, TimeUnit.SECONDS))
        job.cancelAndJoin()
        assertTrue("onCancel must be invoked", stopCalled.get())
        assertTrue("caller's finally must run only after the work finished", callerReleasedAfterWork.get())
        assertTrue(job.isCancelled)
    }

    @Test fun repeatedCancellationAndDoubleCompleteAreHarmless() = runBlocking {
        val stops = AtomicInteger()
        val job = launch(Dispatchers.Default) {
            awaitSettled<Int>(onCancel = { stops.incrementAndGet() }) { done ->
                Thread { Thread.sleep(80); done(Result.success(1)); done(Result.success(2)) }.start()
            }
        }
        Thread.sleep(10)
        job.cancel(); job.cancel(); job.cancel()
        job.join()
        assertEquals(1, stops.get())
    }

    @Test fun throwingOnCancelDoesNotMaskCancellation() = runBlocking {
        val job = launch(Dispatchers.Default) {
            awaitSettled<Int>(onCancel = { throw RuntimeException("stop failed") }) { done ->
                Thread { Thread.sleep(30); done(Result.success(1)) }.start()
            }
        }
        Thread.sleep(5)
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
    }

    @Test fun workerRunsOffCallerThreadAndSerially() = runBlocking {
        val w = SerialWorker("test-worker")
        val caller = Thread.currentThread()
        val names = w.run { Thread.currentThread() }
        assertTrue(names !== caller)
        val active = AtomicInteger(); val maxActive = AtomicInteger()
        val jobs = (1..5).map { async(Dispatchers.Default) { w.run { val a = active.incrementAndGet(); maxActive.accumulateAndGet(a) { x, y -> maxOf(x, y) }; Thread.sleep(10); active.decrementAndGet() } } }
        jobs.forEach { it.await() }
        assertEquals(1, maxActive.get())
        w.closeAfter()
    }

    /** closeAfter must not destroy the native object while a cancelled call is still running. */
    @Test fun cleanupRunsOnlyAfterInFlightCallEnds() = runBlocking {
        val w = SerialWorker("test-worker-2")
        val inCall = AtomicBoolean(false); val cleanedWhileInCall = AtomicBoolean(false)
        val started = CountDownLatch(1); val release = CountDownLatch(1)
        val job = launch(Dispatchers.Default) {
            try {
                w.run(onCancel = { release.countDown() }) { inCall.set(true); started.countDown(); release.await(); Thread.sleep(40); inCall.set(false) }
            } finally { w.closeAfter { cleanedWhileInCall.set(inCall.get()) } }
        }
        assertTrue(started.await(2, TimeUnit.SECONDS))
        job.cancelAndJoin()
        withTimeout(2000) { while (!w.isShutdown) Thread.sleep(5) }
        Thread.sleep(100)
        assertEquals(false, cleanedWhileInCall.get())
        assertEquals(false, inCall.get())
    }

    @Test fun failureInWorkerBlockIsRethrown() = runBlocking {
        val w = SerialWorker("test-worker-3")
        try { w.run { throw IllegalArgumentException("bad") }; fail("expected") } catch (e: IllegalArgumentException) { assertEquals("bad", e.message) }
        w.closeAfter()
    }
}

class BoundedCopyTest {
    @Test fun copiesWithinLimit() {
        val out = ByteArrayOutputStream()
        val n = BoundedCopy.copy(ByteArrayInputStream(ByteArray(200_000) { 1 }), out, 200_000)
        assertEquals(200_000L, n); assertEquals(200_000, out.size())
    }
    @Test fun stopsImmediatelyWhenLimitExceededEvenIfSizeWasUnknown() {
        val out = ByteArrayOutputStream()
        var chunksRead = 0
        val endless = object : java.io.InputStream() {
            override fun read() = 1
            override fun read(b: ByteArray, off: Int, len: Int): Int { chunksRead++; java.util.Arrays.fill(b, off, off + len, 1); return len }
        }
        try { BoundedCopy.copy(endless, out, 100_000); fail("expected limit") } catch (e: SizeLimitExceededException) { assertEquals(100_000L, e.limit) }
        assertTrue("must not read far beyond the limit", chunksRead <= 3)
        assertTrue("must not write past the limit", out.size() <= 100_000)
    }
    @Test fun exactlyAtLimitIsAllowed() {
        assertEquals(10L, BoundedCopy.copy(ByteArrayInputStream(ByteArray(10)), ByteArrayOutputStream(), 10))
    }
    @Test fun cancellationCheckRunsBetweenChunks() {
        var calls = 0
        try { BoundedCopy.copy(ByteArrayInputStream(ByteArray(300_000)), ByteArrayOutputStream(), 1_000_000) { calls++; if (calls == 2) throw CancellationException("c") }; fail("expected") }
        catch (e: CancellationException) { assertEquals(2, calls) }
    }
    @Test fun emptyInputCopiesZero() {
        assertEquals(0L, BoundedCopy.copy(ByteArrayInputStream(ByteArray(0)), ByteArrayOutputStream(), 5))
    }
}
