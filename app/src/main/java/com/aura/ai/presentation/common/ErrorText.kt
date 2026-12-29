package com.aura.ai.presentation.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.aura.ai.R
import com.aura.ai.core.error.ErrorKind

/** Maps a stored/raised error kind to a localized message. Provider detail text is appended verbatim (LTR-safe in AuraText). */
@Composable
fun errorMessage(kind: String?, detail: String?): String {
    val base = when {
        kind == "INTERRUPTED" -> stringResource(R.string.err_interrupted)
        else -> when (runCatching { ErrorKind.valueOf(kind ?: "") }.getOrDefault(ErrorKind.UNKNOWN)) {
            ErrorKind.NETWORK -> stringResource(R.string.err_network)
            ErrorKind.TIMEOUT -> stringResource(R.string.err_timeout)
            ErrorKind.AUTH -> stringResource(R.string.err_auth)
            ErrorKind.RATE_LIMIT -> stringResource(R.string.err_rate)
            ErrorKind.MODEL_NOT_FOUND -> stringResource(R.string.err_model)
            ErrorKind.BAD_REQUEST -> stringResource(R.string.err_bad_request)
            ErrorKind.SERVER -> stringResource(R.string.err_server)
            ErrorKind.EMPTY_RESPONSE -> stringResource(R.string.err_empty)
            ErrorKind.UNSUPPORTED_MODALITY -> stringResource(R.string.err_modality)
            ErrorKind.UNSUPPORTED_PROVIDER -> stringResource(R.string.err_unsupported_provider)
            ErrorKind.FREE_ONLY_BLOCKED -> stringResource(R.string.err_free_only)
            ErrorKind.NO_PROVIDER -> stringResource(R.string.err_no_provider)
            ErrorKind.AUTO_NO_MODEL -> stringResource(when (detail) {
                "NO_FREE_MODEL" -> R.string.err_auto_no_free; "NO_VISION_MODEL" -> R.string.err_auto_no_vision
                "CONTEXT_TOO_SMALL" -> R.string.err_auto_context; else -> R.string.err_auto_none })
            ErrorKind.UNSUPPORTED_FILE -> stringResource(R.string.err_unsupported_file)
            ErrorKind.FILE_TOO_LARGE -> stringResource(R.string.err_file_large)
            ErrorKind.FILE_READ_FAILED -> stringResource(R.string.err_file_read)
            ErrorKind.TRANSCRIBE_NOT_CONFIGURED -> stringResource(R.string.err_transcribe_cfg)
            ErrorKind.PERMISSION_DENIED -> stringResource(R.string.err_permission)
            ErrorKind.CONFIG_INVALID -> stringResource(R.string.err_config_invalid)
            ErrorKind.INSECURE_HTTP -> stringResource(R.string.err_insecure_http)
            ErrorKind.OCR_FAILED -> stringResource(if (detail == "language data unreadable") R.string.err_ocr_data else R.string.err_ocr_failed)
            ErrorKind.UNKNOWN -> stringResource(R.string.err_unknown)
        }
    }
    return if (detail.isNullOrBlank() || kind == "FREE_ONLY_BLOCKED" || kind == "NO_PROVIDER" || kind == "AUTO_NO_MODEL") base else "$base\n$detail"
}
