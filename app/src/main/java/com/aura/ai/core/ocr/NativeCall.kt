package com.aura.ai.core.ocr

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/**
 * Waits for work that cannot be interrupted by coroutine cancellation (a native OCR call, an ML Kit task).
 *
 * Lifecycle guarantees:
 *  - [start] is given a `complete` callback; the first call wins, later calls are ignored (no double resume).
 *  - On cancellation [onCancel] runs once, promptly (e.g. `TessBaseAPI.stop()`), **then this function keeps waiting
 *    until the work has really settled** and only then rethrows the [CancellationException]. The caller's `finally`
 *    (bitmap recycle, recognizer close) therefore never runs while the work still uses those resources.
 *  - Errors from the work are rethrown unchanged; [onCancel] failures are swallowed so they cannot mask the cancellation.
 * The work must always eventually call `complete`; otherwise a cancelled caller waits forever.
 */
suspend fun <T> awaitSettled(onCancel: () -> Unit = {}, start: (complete: (Result<T>) -> Unit) -> Unit): T {
    val settled = CompletableDeferred<Result<T>>()
    start { settled.complete(it) }
    val outcome = try {
        settled.await()
    } catch (e: CancellationException) {
        runCatching(onCancel)
        withContext(NonCancellable) { settled.await() }
        throw e
    }
    return outcome.getOrThrow()
}

/**
 * One dedicated thread that owns a native object for its whole life (create, use, destroy all happen on it), so native
 * calls never touch the main thread, never overlap, and the object cannot be destroyed while a call is running:
 * [closeAfter] queues the clean-up behind every task already submitted.
 */
class SerialWorker(name: String) {
    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, name).apply { isDaemon = true } }

    suspend fun <T> run(onCancel: () -> Unit = {}, block: () -> T): T =
        awaitSettled(onCancel) { complete -> executor.execute { complete(runCatching(block)) } }

    /** Runs [cleanup] after all queued work, then stops the thread. Safe to call once; failures in [cleanup] are ignored. */
    fun closeAfter(cleanup: () -> Unit = {}) {
        runCatching { executor.execute { runCatching(cleanup) } }
        executor.shutdown()
    }

    val isShutdown: Boolean get() = executor.isShutdown
}
