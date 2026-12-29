package com.aura.ai.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.aura.ai.core.error.AuraException
import com.aura.ai.core.error.ErrorKind
import com.aura.ai.core.img.ImageMath
import com.aura.ai.core.io.BoundedCopy
import com.aura.ai.core.io.SizeLimitExceededException
import com.aura.ai.core.ocr.OcrPlan
import com.aura.ai.core.ocr.SerialWorker
import com.aura.ai.core.ocr.awaitSettled
import com.aura.ai.core.ocr.OcrEngineKind
import com.aura.ai.core.ocr.OcrReadiness
import com.aura.ai.core.ocr.OcrScript
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Job
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.coroutineContext

data class OcrResult(val text: String, val pages: Int, val processedPages: Int, val truncated: Boolean)

/**
 * On-device OCR. ML Kit's bundled recognizers handle Latin and Chinese; ML Kit cannot read Arabic script or Cyrillic, so
 * Persian, Arabic and Russian use Tesseract with user-imported traineddata (see [TessModels]) and are offered only when
 * that file is installed. Nothing leaves the device.
 * Large inputs are decoded at reduced size / rendered one PDF page at a time and recycled immediately.
 */
@Singleton
class OcrEngine @Inject constructor(@ApplicationContext private val ctx: Context, private val models: TessModels) {

    /**
     * One recognizer for one OCR run. [recognize] returns only after the engine has finished with the bitmap, even when
     * the caller is cancelled (see [awaitSettled]), so the caller may recycle the bitmap right after it returns or throws.
     * [close] must be called exactly once, after the last [recognize] has returned or thrown.
     */
    private interface Rec { suspend fun recognize(bmp: Bitmap): String; fun close() }

    /** One OCR run at a time: a cancelled run has fully released its native resources before the next one starts. */
    private val gate = Mutex()

    private fun mlKit(script: OcrScript): Rec {
        val r: TextRecognizer = when (script) {
            OcrScript.CHINESE -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
            else -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        }
        return object : Rec {
            // An ML Kit Task cannot be cancelled. Waiting for its completion (even after cancellation) keeps the bitmap
            // alive until ML Kit is done with it; the listener only completes a deferred, so it can never resume a cancelled continuation.
            override suspend fun recognize(bmp: Bitmap): String = awaitSettled { done ->
                r.process(InputImage.fromBitmap(bmp, 0)).addOnCompleteListener { t ->
                    done(if (t.isSuccessful) Result.success(t.result.text) else Result.failure(t.exception ?: IllegalStateException("ml kit failed")))
                }
            }
            override fun close() { runCatching { r.close() } }
        }
    }

    /**
     * Tesseract needs `<filesDir>/tessdata/<code>.traineddata` (checked first, so a missing file is a clear message, not a crash).
     * The TessBaseAPI lives on its own thread: created, used and recycled there, never on the main thread, never used
     * concurrently, and recycled only after the last native call has returned. Cancellation calls `stop()` immediately from
     * the caller's side (it is designed to be called from another thread) and then waits for the native call to return.
     * A fresh instance is made per run and never reused after `stop()`.
     */
    private suspend fun tesseract(script: OcrScript): Rec {
        if (models.readiness(script) != OcrReadiness.Ready) throw AuraException(ErrorKind.OCR_FAILED, "language data missing")
        val worker = SerialWorker("aura-tesseract")
        val api: TessBaseAPI = try {
            worker.run {
                val a = TessBaseAPI()
                if (!a.init(models.baseDir().path, script.tessCode!!)) { runCatching { a.recycle() }; throw AuraException(ErrorKind.OCR_FAILED, "language data unreadable") }
                a
            }
        } catch (e: Throwable) { worker.closeAfter(); throw e }
        return object : Rec {
            override suspend fun recognize(bmp: Bitmap): String =
                worker.run(onCancel = { api.stop() }) { api.setImage(bmp); api.utF8Text.orEmpty() }
            override fun close() = worker.closeAfter { api.recycle() }
        }
    }

    private suspend fun recognizerFor(script: OcrScript): Rec = if (script.engine == OcrEngineKind.TESSERACT) tesseract(script) else mlKit(script)

    private fun size(uri: Uri): Long = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c -> if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L }
    }.getOrNull() ?: -1L

    private fun mime(uri: Uri): String = ctx.contentResolver.getType(uri).orEmpty()

    /** Runs OCR on an image or a (scanned) PDF. [onProgress] gets 0..1. Throws [AuraException]; honours cancellation. */
    suspend fun run(uri: Uri, script: OcrScript, onProgress: (Float) -> Unit): OcrResult = gate.withLock {
        withContext(Dispatchers.Default) {
            val type = withContext(Dispatchers.IO) { mime(uri) }
            val isPdf = type == "application/pdf" || uri.lastPathSegment?.endsWith(".pdf", true) == true
            if (!isPdf && !type.startsWith("image/")) throw AuraException(ErrorKind.UNSUPPORTED_FILE, "ocr")
            // The provider's reported size is only a quick pre-check; the real limit is enforced while the bytes are copied.
            val reported = withContext(Dispatchers.IO) { size(uri) }
            val limit = if (isPdf) OcrPlan.MAX_PDF_BYTES else OcrPlan.MAX_IMAGE_BYTES
            if (reported > limit) throw AuraException(ErrorKind.FILE_TOO_LARGE, if (isPdf) "pdf" else "image")
            val staged = stage(uri, limit, if (isPdf) "pdf" else "img", if (isPdf) "pdf" else "image")
            try {
                val r = recognizerFor(script)
                try {
                    if (isPdf) pdf(staged, r, onProgress) else image(staged, r, onProgress)
                } finally { r.close() }
            } catch (e: AuraException) { throw e }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Throwable) { throw AuraException(ErrorKind.OCR_FAILED, e.javaClass.simpleName) } // never include recognized text or paths in errors/logs
            finally { staged.delete() }
        }
    }

    /**
     * Copies the input into a private cache file, counting the real bytes (so an unknown or wrong reported size cannot bypass
     * the limit), stopping at once when the limit is exceeded or the coroutine is cancelled, and deleting the partial file on
     * any failure. Streams are always closed; nothing is held in memory beyond a 64 KB buffer. On success the caller owns the file.
     */
    private suspend fun stage(uri: Uri, maxBytes: Long, ext: String, what: String): File {
        val job = coroutineContext[Job]
        val tmp = File(ctx.cacheDir, "ocr_${UUID.randomUUID()}.$ext")
        try {
            withContext(Dispatchers.IO) {
                (ctx.contentResolver.openInputStream(uri) ?: throw AuraException(ErrorKind.FILE_READ_FAILED)).use { input ->
                    tmp.outputStream().use { out -> BoundedCopy.copy(input, out, maxBytes) { job?.ensureActive() } }
                }
            }
            if (tmp.length() == 0L) throw AuraException(ErrorKind.UNSUPPORTED_FILE, what)
            return tmp
        } catch (e: SizeLimitExceededException) { tmp.delete(); throw AuraException(ErrorKind.FILE_TOO_LARGE, what) }
        catch (e: Throwable) { tmp.delete(); throw e }
    }

    private suspend fun image(file: File, r: Rec, onProgress: (Float) -> Unit): OcrResult {
        val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, b)
        if (b.outWidth <= 0) throw AuraException(ErrorKind.UNSUPPORTED_FILE, "image")
        coroutineContext.ensureActive()
        // OCR benefits from resolution: decode up to ~3000px on the long side, never the full-size bitmap of a huge photo.
        val o = BitmapFactory.Options().apply { inSampleSize = ImageMath.sampleSize(b.outWidth, b.outHeight, 3000) }
        val bmp = BitmapFactory.decodeFile(file.path, o) ?: throw AuraException(ErrorKind.UNSUPPORTED_FILE, "image")
        try {
            onProgress(0.2f)
            val text = OcrPlan.clean(r.recognize(bmp))
            onProgress(1f)
            return OcrResult(text, 1, 1, false)
        } finally { bmp.recycle() } // safe: recognize() has returned or thrown, so the engine no longer uses the bitmap
    }

    private suspend fun pdf(file: File, r: Rec, onProgress: (Float) -> Unit): OcrResult {
        // PdfRenderer needs a seekable descriptor: it reads the staged private copy, one page at a time.
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            val renderer = try { PdfRenderer(pfd) } catch (e: Exception) { throw AuraException(ErrorKind.UNSUPPORTED_FILE, "pdf") }
            return renderer.use {
                val total = it.pageCount; val n = OcrPlan.pagesToProcess(total)
                if (n == 0) throw AuraException(ErrorKind.UNSUPPORTED_FILE, "pdf")
                val pages = ArrayList<String>(n)
                for (i in 0 until n) {
                    coroutineContext.ensureActive()
                    it.openPage(i).use { page ->
                        val (w, h) = OcrPlan.renderSize(page.width, page.height)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        try {
                            bmp.eraseColor(Color.WHITE) // PdfRenderer leaves transparent pixels; OCR needs a white page
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            pages += r.recognize(bmp)
                        } finally { bmp.recycle() }
                    }
                    onProgress((i + 1f) / n)
                }
                OcrResult(OcrPlan.assemble(pages), total, n, OcrPlan.truncated(total))
            }
        }
    }
}
