package com.aura.ai.core.io

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Thrown the moment more than the allowed number of bytes has been read. */
class SizeLimitExceededException(val limit: Long) : IOException("size limit $limit exceeded")

object BoundedCopy {
    /**
     * Streams [input] to [output] in small chunks, counting the real bytes (a content provider's reported size can be
     * missing or wrong). Stops immediately with [SizeLimitExceededException] once [maxBytes] is exceeded. [checkCancelled]
     * runs between chunks and may throw (e.g. `ensureActive()`). Never buffers the whole stream. Returns bytes copied.
     * The caller owns both streams and any partial output (delete it on failure).
     */
    fun copy(input: InputStream, output: OutputStream, maxBytes: Long, checkCancelled: () -> Unit = {}): Long {
        require(maxBytes >= 0)
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            checkCancelled()
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > maxBytes) throw SizeLimitExceededException(maxBytes)
            output.write(buf, 0, n)
        }
        return total
    }
}
