package com.aura.ai.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.exifinterface.media.ExifInterface
import com.aura.ai.core.doc.DocExtract
import com.aura.ai.core.doc.UnsupportedDocException
import com.aura.ai.core.error.AuraException
import com.aura.ai.core.error.ErrorKind
import com.aura.ai.core.img.ImageMath
import com.aura.ai.core.json.MiniJson
import com.aura.ai.data.local.AttachmentDao
import com.aura.ai.data.local.AttachmentEntity
import com.aura.ai.data.prefs.SettingsStore
import com.aura.ai.data.repo.ProviderRepository
import com.aura.ai.domain.model.ImagePart
import com.aura.ai.domain.model.ProviderType
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okio.BufferedSink
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

/** A processed, not-yet-sent attachment. Files live in cacheDir/drafts until the message is sent. */
data class DraftAttachment(
    val id: String, val kind: String, val name: String, val mime: String, val sizeBytes: Long,
    val file: File, val textFile: File?, val pages: Int?, val note: String?,
)

data class StorageStats(val attachmentsBytes: Long, val cacheBytes: Long, val recordingsBytes: Long, val databaseBytes: Long)

@Singleton
class AttachmentRepository @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val dao: AttachmentDao,
    private val http: OkHttpClient,
    private val providers: ProviderRepository,
    private val settings: SettingsStore,
) {
    companion object {
        const val MAX_IMAGE_SIDE = 1280
        const val MAX_TEXT_BYTES = 10L * 1024 * 1024
        const val MAX_OFFICE_BYTES = 25L * 1024 * 1024
        const val MAX_PDF_BYTES = 25L * 1024 * 1024
        const val MAX_AUDIO_BYTES = 25L * 1024 * 1024 // common provider upload limit
    }

    private val drafts get() = File(ctx.cacheDir, "drafts").apply { mkdirs() }
    fun draftsDir(): File = drafts

    /** Wraps an already-written JPEG frame (see [VideoFrames]) as an image draft, so it goes through the normal send/commit path. */
    fun frameDraft(file: File, name: String, note: String): DraftAttachment =
        DraftAttachment(UUID.randomUUID().toString(), "image", name, "image/jpeg", file.length(), file, null, null, note)

    private data class Meta(val name: String, val mime: String, val size: Long)

    private fun meta(uri: Uri): Meta {
        var name = uri.lastPathSegment ?: "file"; var size = -1L
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) ?: name }
                    c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { size = c.getLong(it) }
                }
            }
        }
        val ext = DocExtract.extensionOf(name)
        val mime = ctx.contentResolver.getType(uri)?.takeIf { it != "application/octet-stream" }
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        return Meta(name, mime, size)
    }

    private suspend fun readBytes(uri: Uri, limit: Long, onProgress: (Float?) -> Unit, total: Long): ByteArray = withContext(Dispatchers.IO) {
        if (total > limit) throw AuraException(ErrorKind.FILE_TOO_LARGE, "${limit / 1024 / 1024} MB")
        val input = try { ctx.contentResolver.openInputStream(uri) } catch (e: SecurityException) { throw AuraException(ErrorKind.PERMISSION_DENIED) }
            ?: throw AuraException(ErrorKind.FILE_READ_FAILED)
        input.use {
            val out = ByteArrayOutputStream(); val buf = ByteArray(64 * 1024); var n: Int; var sum = 0L
            while (true) {
                coroutineContext.ensureActive() // cancellation point
                n = try { it.read(buf) } catch (e: IOException) { throw AuraException(ErrorKind.FILE_READ_FAILED, e.message?.take(100)) }
                if (n < 0) break
                sum += n; if (sum > limit) throw AuraException(ErrorKind.FILE_TOO_LARGE, "${limit / 1024 / 1024} MB")
                out.write(buf, 0, n); if (total > 0) onProgress(sum.toFloat() / total)
            }
            out.toByteArray()
        }
    }

    /** Dispatches by MIME type / extension. Throws [AuraException] with a specific kind; honours coroutine cancellation. */
    suspend fun process(uri: Uri, onProgress: (Float?) -> Unit): DraftAttachment {
        val m = meta(uri); val ext = DocExtract.extensionOf(m.name)
        return when {
            m.mime.startsWith("image/") -> processImage(uri, m)
            m.mime == "application/pdf" || ext == "pdf" -> processPdf(uri, m, onProgress)
            m.mime.startsWith("audio/") || ext in setOf("m4a", "mp3", "wav", "ogg", "opus", "flac", "aac", "webm") -> processAudio(uri, m, onProgress)
            m.mime.startsWith("video/") -> throw AuraException(ErrorKind.UNSUPPORTED_FILE, "video")
            else -> processDocument(uri, m, onProgress)
        }
    }

    private suspend fun processImage(uri: Uri, m: Meta): DraftAttachment = withContext(Dispatchers.IO) {
        fun open() = ctx.contentResolver.openInputStream(uri) ?: throw AuraException(ErrorKind.FILE_READ_FAILED)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) throw AuraException(ErrorKind.UNSUPPORTED_FILE, "image")
        coroutineContext.ensureActive()
        val opts = BitmapFactory.Options().apply { inSampleSize = ImageMath.sampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_SIDE) }
        var bmp = open().use { BitmapFactory.decodeStream(it, null, opts) } ?: throw AuraException(ErrorKind.UNSUPPORTED_FILE, "image")
        val rotation = runCatching { open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) } }.getOrDefault(1)
        val deg = when (rotation) { ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f; ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f }
        if (deg != 0f) bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
        val (w, h) = ImageMath.fit(bmp.width, bmp.height, MAX_IMAGE_SIDE)
        if (w != bmp.width) bmp = Bitmap.createScaledBitmap(bmp, w, h, true)
        coroutineContext.ensureActive()
        val id = UUID.randomUUID().toString(); val out = File(drafts, "$id.jpg")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        DraftAttachment(id, "image", m.name, "image/jpeg", out.length(), out, null, null, "${bmp.width}×${bmp.height}")
    }

    private suspend fun processPdf(uri: Uri, m: Meta, onProgress: (Float?) -> Unit): DraftAttachment {
        val bytes = readBytes(uri, MAX_PDF_BYTES, { onProgress(it?.times(0.3f)) }, m.size)
        return withContext(Dispatchers.IO) {
            PDFBoxResourceLoader.init(ctx)
            val pages = ArrayList<String>()
            try {
                PDDocument.load(bytes.inputStream()).use { doc ->
                    val n = doc.numberOfPages; val stripper = PDFTextStripper()
                    for (i in 1..n) {
                        coroutineContext.ensureActive()
                        stripper.startPage = i; stripper.endPage = i
                        pages.add(stripper.getText(doc).trim()); onProgress(0.3f + 0.7f * i / n)
                    }
                }
            } catch (e: IOException) { throw AuraException(ErrorKind.UNSUPPORTED_FILE, "pdf (${e.message?.take(80)})") }
            if (pages.none { it.isNotBlank() }) throw AuraException(ErrorKind.UNSUPPORTED_FILE, "pdf has no extractable text (scanned?)")
            val id = UUID.randomUUID().toString()
            val raw = File(drafts, "$id.pdf").apply { writeBytes(bytes) }
            // page text is stored with form-feed separators so page references survive persistence
            val txt = File(drafts, "$id.txt").apply { writeText(pages.joinToString("\u000C")) }
            DraftAttachment(id, "pdf", m.name, "application/pdf", bytes.size.toLong(), raw, txt, pages.size, null)
        }
    }

    private suspend fun processDocument(uri: Uri, m: Meta, onProgress: (Float?) -> Unit): DraftAttachment {
        val ext = DocExtract.extensionOf(m.name)
        val office = ext == "docx" || ext == "xlsx"
        val bytes = readBytes(uri, if (office) MAX_OFFICE_BYTES else MAX_TEXT_BYTES, onProgress, m.size)
        val doc = try { withContext(Dispatchers.Default) { DocExtract.extract(m.name, bytes) } } catch (e: UnsupportedDocException) {
            throw AuraException(ErrorKind.UNSUPPORTED_FILE, e.message)
        }
        if (doc.text.isBlank()) throw AuraException(ErrorKind.UNSUPPORTED_FILE, "no text found")
        return withContext(Dispatchers.IO) {
            val id = UUID.randomUUID().toString()
            val raw = File(drafts, "$id.${ext.ifEmpty { "bin" }}").apply { writeBytes(bytes) }
            val txt = File(drafts, "$id.txt").apply { writeText(doc.text) }
            DraftAttachment(id, if (office) "office" else "text", m.name, m.mime, bytes.size.toLong(), raw, txt, null, null)
        }
    }

    private suspend fun processAudio(uri: Uri, m: Meta, onProgress: (Float?) -> Unit): DraftAttachment {
        val s = settings.settings.first()
        val cfg = providers.get(s.transcribeProviderId)?.takeIf { it.enabled && (it.type == ProviderType.OPENAI_COMPATIBLE || it.type == ProviderType.OPENAI_RESPONSES) }
        if (cfg == null || s.transcribeModel.isBlank()) throw AuraException(ErrorKind.TRANSCRIBE_NOT_CONFIGURED)
        val bytes = readBytes(uri, MAX_AUDIO_BYTES, { onProgress(it?.times(0.2f)) }, m.size)
        val id = UUID.randomUUID().toString()
        val raw = withContext(Dispatchers.IO) { File(drafts, "$id.${DocExtract.extensionOf(m.name).ifEmpty { "m4a" }}").apply { writeBytes(bytes) } }
        val text = transcribe(raw, m.name, m.mime.takeIf { it.startsWith("audio/") } ?: "audio/mpeg", cfg.baseUrl, cfg.apiKey, cfg.authMode, cfg.authHeader, s.transcribeModel, cfg.timeoutSec) { onProgress(0.2f + 0.8f * it) }
        val txt = withContext(Dispatchers.IO) { File(drafts, "$id.txt").apply { writeText(text) } }
        return DraftAttachment(id, "audio", m.name, m.mime, bytes.size.toLong(), raw, txt, null, null)
    }

    /** Transcribes a local audio file through an OpenAI-style `/audio/transcriptions` endpoint, reporting real upload progress. */
    suspend fun transcribe(file: File, name: String, mime: String, baseUrl: String, key: String, authMode: String, authHeader: String, model: String, timeoutSec: Int, onProgress: (Float) -> Unit): String {
        val total = file.length()
        val fileBody = object : RequestBody() {
            override fun contentType() = mime.toMediaType()
            override fun contentLength() = total
            override fun writeTo(sink: BufferedSink) {
                file.inputStream().use { input ->
                    val buf = ByteArray(32 * 1024); var sent = 0L; var n: Int
                    while (input.read(buf).also { n = it } >= 0) { sink.write(buf, 0, n); sent += n; onProgress(sent.toFloat() / total) }
                }
            }
        }
        val body = MultipartBody.Builder().setType(MultipartBody.FORM).addFormDataPart("model", model).addFormDataPart("file", name, fileBody).build()
        val rb = Request.Builder().url(baseUrl.trimEnd('/') + "/audio/transcriptions").post(body)
        if (key.isNotBlank()) when (authMode) { "none" -> Unit; "header" -> rb.header(authHeader.ifBlank { "Authorization" }, key); else -> rb.header("Authorization", "Bearer $key") }
        val client = http.newBuilder().readTimeout(timeoutSec.toLong(), TimeUnit.SECONDS).writeTimeout(timeoutSec.toLong(), TimeUnit.SECONDS).build()
        return withContext(Dispatchers.IO) {
            val call = client.newCall(rb.build())
            val job = coroutineContext[kotlinx.coroutines.Job]!!
            job.invokeOnCompletion { if (it != null) call.cancel() }
            try {
                call.execute().use { r ->
                    val text = r.body?.string().orEmpty()
                    if (!r.isSuccessful) throw com.aura.ai.core.error.HttpErrorMapper.map(r.code, text, r.header("Retry-After"))
                    (MiniJson.parse(text) as? Map<*, *>)?.get("text") as? String ?: throw AuraException(ErrorKind.EMPTY_RESPONSE)
                }
            } catch (e: IOException) { throw AuraException(ErrorKind.NETWORK, e.message?.take(120)) }
        }
    }

    /** Moves drafts into permanent storage and records metadata rows (no binary data in Room). */
    suspend fun commit(conversationId: String, messageId: String, list: List<DraftAttachment>) = withContext(Dispatchers.IO) {
        if (list.isEmpty()) return@withContext
        val dir = File(ctx.filesDir, "attachments/$conversationId").apply { mkdirs() }
        dao.insertAll(list.map { d ->
            val f = File(dir, d.file.name); d.file.copyTo(f, overwrite = true); d.file.delete()
            val t = d.textFile?.let { tf -> File(dir, tf.name).also { tf.copyTo(it, overwrite = true); tf.delete() } }
            AttachmentEntity(d.id, messageId, conversationId, d.kind, d.name, d.mime, d.sizeBytes, f.relativeTo(ctx.filesDir).path, t?.relativeTo(ctx.filesDir)?.path, d.pages, d.note)
        })
    }

    fun discard(d: DraftAttachment) { d.file.delete(); d.textFile?.delete() }
    suspend fun forMessage(id: String) = dao.forMessage(id)
    suspend fun forConversation(cid: String) = dao.forConversation(cid)
    fun observeForConversation(cid: String) = dao.observeForConversation(cid)

    fun file(rel: String) = File(ctx.filesDir, rel)
    suspend fun imagePart(a: AttachmentEntity): ImagePart? = withContext(Dispatchers.IO) {
        file(a.path).takeIf { it.exists() }?.let { ImagePart("image/jpeg", Base64.encodeToString(it.readBytes(), Base64.NO_WRAP)) }
    }
    suspend fun text(a: AttachmentEntity): String? = withContext(Dispatchers.IO) { a.textPath?.let { file(it) }?.takeIf { it.exists() }?.readText() }

    /** Deletes files belonging to a conversation (rows go away by cascade when the conversation is deleted). */
    suspend fun deleteFilesForConversation(cid: String) = withContext(Dispatchers.IO) { File(ctx.filesDir, "attachments/$cid").deleteRecursively() }
    suspend fun deleteFilesForMessage(mid: String) = withContext(Dispatchers.IO) {
        dao.forMessage(mid).forEach { file(it.path).delete(); it.textPath?.let { t -> file(t).delete() } }
    }
    /** Deletes the files of already-loaded rows. Call it AFTER the rows are gone, so a failed row delete never leaves rows pointing at missing files. */
    suspend fun deleteFiles(list: List<AttachmentEntity>) = withContext(Dispatchers.IO) {
        list.forEach { file(it.path).delete(); it.textPath?.let { t -> file(t).delete() } }
    }

    private fun size(f: File): Long = if (!f.exists()) 0 else if (f.isFile) f.length() else f.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    suspend fun stats() = withContext(Dispatchers.IO) {
        StorageStats(size(File(ctx.filesDir, "attachments")), size(ctx.cacheDir), size(File(ctx.filesDir, "recordings")), size(ctx.getDatabasePath("aura.db")))
    }
    suspend fun clearCache() = withContext(Dispatchers.IO) { ctx.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
    suspend fun deleteAllAttachments() = withContext(Dispatchers.IO) { dao.deleteAll(); File(ctx.filesDir, "attachments").deleteRecursively() }
}
