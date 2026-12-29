package com.aura.ai.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import com.aura.ai.core.error.AuraException
import com.aura.ai.core.error.ErrorKind
import com.aura.ai.core.video.FramePlan
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

data class VideoInfo(val name: String, val mime: String, val sizeBytes: Long, val durationMs: Long, val width: Int, val height: Int, val rotation: Int, val bitrate: Long?)

/** One extracted still frame. [file] is a JPEG in the drafts cache; the video itself is never copied or loaded into memory. */
data class VideoFrame(val index: Int, val timeUs: Long, val file: File, val width: Int, val height: Int)

/**
 * Extracts still frames from a local video with [MediaMetadataRetriever] (decoded by the platform, one frame at a time).
 * This is frame extraction only: the app does not claim video understanding. Frames are sent to image-capable models as normal images.
 */
@Singleton
class VideoFrames @Inject constructor(@ApplicationContext private val ctx: Context, private val attachments: AttachmentRepository) {

    private fun queryNameSize(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment ?: "video"; var size = -1L
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) ?: name }
                    c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { size = c.getLong(it) }
                }
            }
        }
        return name to size
    }

    private fun retriever(uri: Uri): MediaMetadataRetriever {
        val r = MediaMetadataRetriever()
        try { r.setDataSource(ctx, uri) } catch (e: Exception) { runCatching { r.release() }; throw AuraException(ErrorKind.UNSUPPORTED_FILE, "video") }
        return r
    }

    /** Reads metadata and validates the file. Throws [AuraException] (UNSUPPORTED_FILE / FILE_TOO_LARGE) when it cannot be used. */
    suspend fun inspect(uri: Uri): VideoInfo = withContext(Dispatchers.IO) {
        val (name, size) = queryNameSize(uri)
        val r = retriever(uri)
        try {
            fun s(k: Int) = r.extractMetadata(k)
            val mime = s(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: (ctx.contentResolver.getType(uri) ?: "")
            val dur = s(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val w = s(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val h = s(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = s(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val br = s(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
            when (FramePlan.validate(mime, if (size < 0) 1 else size, dur)) {
                FramePlan.Check.Ok -> {}
                FramePlan.Check.TooLarge -> throw AuraException(ErrorKind.FILE_TOO_LARGE, "video")
                else -> throw AuraException(ErrorKind.UNSUPPORTED_FILE, "video")
            }
            if (w <= 0 || h <= 0) throw AuraException(ErrorKind.UNSUPPORTED_FILE, "video")
            VideoInfo(name, mime, size, dur, w, h, rot, br)
        } finally { runCatching { r.release() } }
    }

    /** Extracts [count] evenly spaced frames. [onFrame] is called as each frame is ready (for incremental UI). Cancellable between frames; partial files are deleted on cancel/failure. */
    suspend fun extract(uri: Uri, info: VideoInfo, count: Int, onFrame: (VideoFrame) -> Unit): List<VideoFrame> = withContext(Dispatchers.IO) {
        val times = FramePlan.timestampsUs(info.durationMs, count)
        val (tw, th) = FramePlan.outputSize(info.width, info.height, info.rotation)
        val out = mutableListOf<VideoFrame>()
        val r = retriever(uri)
        try {
            for ((i, t) in times.withIndex()) {
                coroutineContext.ensureActive()
                var bmp: Bitmap? = null
                try {
                    bmp = if (Build.VERSION.SDK_INT >= 27) {
                        // Platform decodes at the requested size and applies rotation.
                        r.getScaledFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, tw, th)
                    } else {
                        val raw = r.getFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: null
                        raw?.let { scaleAndRotate(it, info.rotation, tw, th) }
                    }
                    if (bmp == null) continue // some frames cannot be decoded; skip rather than fail the whole job
                    val f = File(attachments.draftsDir(), "frame_${UUID.randomUUID()}.jpg")
                    f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                    val fr = VideoFrame(i, t, f, bmp.width, bmp.height)
                    out += fr; onFrame(fr)
                } finally { bmp?.recycle() }
            }
            if (out.isEmpty()) throw AuraException(ErrorKind.UNSUPPORTED_FILE, "video")
            out.toList()
        } catch (e: Throwable) {
            out.forEach { it.file.delete() }; throw e
        } finally { runCatching { r.release() } }
    }

    private fun scaleAndRotate(src: Bitmap, rotation: Int, tw: Int, th: Int): Bitmap {
        // getFrameAtTime on API < 27 does not rotate; apply the container rotation, then scale to the planned size.
        var b = src
        if (rotation % 360 != 0) {
            val rotated = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
            if (rotated !== b) b.recycle(); b = rotated
        }
        if (tw > 0 && th > 0 && (b.width != tw || b.height != th)) {
            val scaled = Bitmap.createScaledBitmap(b, tw, th, true)
            if (scaled !== b) b.recycle(); b = scaled
        }
        return b
    }

    fun discard(frames: Collection<VideoFrame>) { frames.forEach { it.file.delete() } }
}
