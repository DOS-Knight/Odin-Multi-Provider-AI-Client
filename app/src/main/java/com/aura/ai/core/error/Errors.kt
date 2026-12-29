package com.aura.ai.core.error

enum class ErrorKind {
    NETWORK, TIMEOUT, AUTH, RATE_LIMIT, MODEL_NOT_FOUND, BAD_REQUEST, SERVER,
    EMPTY_RESPONSE, UNSUPPORTED_MODALITY, UNSUPPORTED_PROVIDER, FREE_ONLY_BLOCKED, NO_PROVIDER, AUTO_NO_MODEL,
    UNSUPPORTED_FILE, FILE_TOO_LARGE, FILE_READ_FAILED, TRANSCRIBE_NOT_CONFIGURED, PERMISSION_DENIED, CONFIG_INVALID, INSECURE_HTTP, OCR_FAILED, UNKNOWN
}

class AuraException(
    val kind: ErrorKind,
    val detail: String? = null,
    val httpCode: Int? = null,
    val retryAfterSec: Long? = null,
) : Exception("${kind.name}${if (httpCode != null) " ($httpCode)" else ""}${if (detail != null) ": $detail" else ""}")

object HttpErrorMapper {
    private val MESSAGE = Regex("\"message\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")

    fun map(code: Int, body: String?, retryAfterHeader: String? = null): AuraException {
        val detail = body?.let { MESSAGE.find(it)?.groupValues?.get(1) ?: it }
            ?.replace("\\n", " ")?.replace("\\\"", "\"")?.trim()?.take(300)?.ifBlank { null }
        val kind = when (code) {
            401, 403 -> ErrorKind.AUTH
            404 -> ErrorKind.MODEL_NOT_FOUND
            408 -> ErrorKind.TIMEOUT
            429 -> ErrorKind.RATE_LIMIT
            400, 413, 422 -> ErrorKind.BAD_REQUEST
            in 500..599 -> ErrorKind.SERVER
            else -> ErrorKind.UNKNOWN
        }
        return AuraException(kind, detail, code, retryAfterHeader?.trim()?.toLongOrNull())
    }
}

object Redactor {
    /** Removes a secret from text before it can reach logs or UI. */
    fun redact(text: String, secret: String?): String =
        if (secret.isNullOrBlank() || secret.length < 6) text else text.replace(secret, "***")
}
