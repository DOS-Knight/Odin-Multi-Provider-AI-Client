package com.aura.ai.media

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.aura.ai.core.error.AuraException
import com.aura.ai.core.error.ErrorKind
import com.aura.ai.core.io.BoundedCopy
import com.aura.ai.core.io.SizeLimitExceededException
import com.aura.ai.core.ocr.OcrPlan
import com.aura.ai.core.ocr.OcrReadiness
import com.aura.ai.core.ocr.OcrScript
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.coroutines.coroutineContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tesseract language data (`fas|ara|rus.traineddata`) imported by the user. Files live in the app's private storage
 * (`filesDir/tessdata`), are never bundled in the APK and never downloaded by the app. They are not included in backups.
 */
@Singleton
class TessModels @Inject constructor(@ApplicationContext private val ctx: Context) {
    private val dir get() = File(ctx.filesDir, "tessdata").apply { mkdirs() }
    /** Tesseract wants the *parent* of the `tessdata` folder. */
    fun baseDir(): File = ctx.filesDir

    private val _installed = MutableStateFlow(scan())
    val installed: StateFlow<Set<String>> = _installed

    private fun scan(): Set<String> = dir.listFiles()?.filter { it.isFile && it.length() > 0 }?.map { it.name }?.toSet().orEmpty()
    fun readiness(script: OcrScript): OcrReadiness = OcrPlan.readiness(script, _installed.value)

    /** Copies a user-chosen `.traineddata` file after validating its name and size. Throws [AuraException]. */
    suspend fun import(uri: Uri): OcrScript = withContext(Dispatchers.IO) {
        var name = uri.lastPathSegment ?: ""; var size = -1L
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) ?: name }
                    c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { size = c.getLong(it) }
                }
            }
        }
        val script = OcrPlan.scriptForTraineddata(name) ?: throw AuraException(ErrorKind.UNSUPPORTED_FILE, "traineddata")
        when (OcrPlan.validateTraineddata(name, if (size < 0) 1 else size)) {
            "size" -> throw AuraException(ErrorKind.FILE_TOO_LARGE, "traineddata")
            null -> {}
            else -> throw AuraException(ErrorKind.UNSUPPORTED_FILE, "traineddata")
        }
        val target = File(dir, OcrPlan.traineddataName(script) ?: throw AuraException(ErrorKind.UNSUPPORTED_FILE, "traineddata"))
        val tmp = File(dir, target.name + ".part")
        val job = coroutineContext[Job]
        try {
            // Real byte limit while copying (the reported size may be missing), cancellable between chunks.
            (ctx.contentResolver.openInputStream(uri) ?: throw AuraException(ErrorKind.FILE_READ_FAILED)).use { input ->
                tmp.outputStream().use { out -> BoundedCopy.copy(input, out, OcrPlan.MAX_TRAINEDDATA_BYTES) { job?.ensureActive() } }
            }
            if (tmp.length() == 0L) throw AuraException(ErrorKind.UNSUPPORTED_FILE, "traineddata")
            // Atomic replace: readers see either the old complete file or the new complete file, never a partial one.
            try { Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING) }
            catch (e: java.io.IOException) { throw AuraException(ErrorKind.FILE_READ_FAILED) }
        } catch (e: SizeLimitExceededException) { throw AuraException(ErrorKind.FILE_TOO_LARGE, "traineddata") }
        finally { tmp.delete() } // no-op after a successful move; removes a partial file after any failure or cancellation
        _installed.value = scan()
        script
    }

    fun delete(script: OcrScript) {
        OcrPlan.traineddataName(script)?.let { File(dir, it).delete() }
        _installed.value = scan()
    }
}
