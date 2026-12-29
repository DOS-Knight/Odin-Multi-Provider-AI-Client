package com.aura.ai.core.ocr

/**
 * Pure OCR planning logic (no Android, no ML Kit, no Tesseract), so it can be unit tested.
 *
 * Two offline engines are used, and each language is routed to the one that can really read it:
 *  - ML Kit (models bundled in the APK): Latin script (English, French, …) and Chinese. It cannot read Arabic script or Cyrillic.
 *  - Tesseract (Tesseract4Android): Persian, Arabic and Russian, using `<code>.traineddata` files that the user imports.
 *    The language data is NOT bundled (keeps the APK small) and the app never downloads it; without the file the language is
 *    reported as "needs language data", never silently attempted.
 */
enum class OcrEngineKind { MLKIT, TESSERACT }

enum class OcrScript(val engine: OcrEngineKind, val tag: String, val tessCode: String?) {
    LATIN(OcrEngineKind.MLKIT, "en", null),
    CHINESE(OcrEngineKind.MLKIT, "zh", null),
    PERSIAN(OcrEngineKind.TESSERACT, "fa", "fas"),
    ARABIC(OcrEngineKind.TESSERACT, "ar", "ara"),
    RUSSIAN(OcrEngineKind.TESSERACT, "ru", "rus"),
}

/** What the app can do for a script right now. */
sealed interface OcrReadiness {
    data object Ready : OcrReadiness
    /** Tesseract script whose `<code>.traineddata` has not been imported yet. */
    data class NeedsLanguageData(val fileName: String) : OcrReadiness
}

object OcrPlan {
    const val MAX_PAGES = 20
    const val MAX_PAGE_SIDE_PX = 2000
    const val MAX_IMAGE_BYTES = 25L * 1024 * 1024
    const val MAX_PDF_BYTES = 50L * 1024 * 1024
    const val MAX_TEXT_CHARS = 200_000

    /** Script for a BCP-47 tag of the text *in the image*, or null if no engine in this app handles it. */
    fun scriptFor(languageTag: String): OcrScript? = when (languageTag.lowercase().substringBefore('-').substringBefore('_')) {
        "en", "fr", "de", "es", "it", "pt", "nl", "sv", "da", "no", "nb", "fi", "pl", "cs", "tr", "ro", "hu", "id", "ms", "vi" -> OcrScript.LATIN
        "zh" -> OcrScript.CHINESE
        "fa" -> OcrScript.PERSIAN
        "ar" -> OcrScript.ARABIC
        "ru" -> OcrScript.RUSSIAN
        else -> null
    }

    /** Scripts shown in the OCR picker, ML Kit ones first. */
    val offered: List<OcrScript> = listOf(OcrScript.LATIN, OcrScript.CHINESE, OcrScript.PERSIAN, OcrScript.ARABIC, OcrScript.RUSSIAN)

    fun traineddataName(script: OcrScript): String? = script.tessCode?.let { "$it.traineddata" }

    /** [installedFiles]: file names present in the app's tessdata directory. */
    fun readiness(script: OcrScript, installedFiles: Collection<String>): OcrReadiness {
        val need = traineddataName(script) ?: return OcrReadiness.Ready
        return if (need in installedFiles) OcrReadiness.Ready else OcrReadiness.NeedsLanguageData(need)
    }

    /** Default script for the UI language; falls back to Latin. */
    fun defaultScript(uiLanguage: String): OcrScript = scriptFor(uiLanguage) ?: OcrScript.LATIN

    const val MAX_TRAINEDDATA_BYTES = 150L * 1024 * 1024

    /** Which script an imported file belongs to, judged by its file name (`fas.traineddata`), or null if it is not one we can use. */
    fun scriptForTraineddata(fileName: String): OcrScript? {
        val name = fileName.substringAfterLast('/').substringAfterLast('\\')
        if (!name.endsWith(".traineddata")) return null
        val code = name.removeSuffix(".traineddata")
        return OcrScript.entries.firstOrNull { it.tessCode == code }
    }

    /** Validates an import before it is copied: right name, plausible size. Returns an error key or null. */
    fun validateTraineddata(fileName: String, sizeBytes: Long): String? = when {
        scriptForTraineddata(fileName) == null -> "name"
        sizeBytes <= 0L -> "empty"
        sizeBytes > MAX_TRAINEDDATA_BYTES -> "size"
        else -> null
    }

    /** Normalises recognizer output: unify newlines, strip trailing spaces, collapse 3+ blank lines, trim, cap length. */
    fun clean(raw: String): String {
        val t = raw.replace("\r\n", "\n").replace('\r', '\n').lines().joinToString("\n") { it.trimEnd() }
            .replace(Regex("\n{3,}"), "\n\n").trim()
        return if (t.length > MAX_TEXT_CHARS) t.take(MAX_TEXT_CHARS) else t
    }

    /** Joins per-page text. A single page is returned as is; several pages get "[Page n]" markers; blank pages are skipped. */
    fun assemble(pages: List<String>): String {
        val cleaned = pages.map { clean(it) }
        if (cleaned.size == 1) return cleaned[0]
        return cleaned.withIndex().filter { it.value.isNotEmpty() }.joinToString("\n\n") { "[Page ${it.index + 1}]\n${it.value}" }
    }

    /** Pages to process: all of them up to [MAX_PAGES]. [truncated] tells the UI to warn the user. */
    fun pagesToProcess(total: Int): Int = total.coerceIn(0, MAX_PAGES)
    fun truncated(total: Int): Boolean = total > MAX_PAGES

    /** Render size for a PDF page of [wPt] x [hPt] points: long side capped at [MAX_PAGE_SIDE_PX], short side at least 1px; at most 3x the 72dpi size (about 216 dpi). */
    fun renderSize(wPt: Int, hPt: Int): Pair<Int, Int> {
        if (wPt <= 0 || hPt <= 0) return 0 to 0
        val long = maxOf(wPt, hPt).toDouble()
        val f = minOf(MAX_PAGE_SIDE_PX / long, 3.0)
        return maxOf(1, Math.round(wPt * f).toInt()) to maxOf(1, Math.round(hPt * f).toInt())
    }

    /** True when nothing readable came out; callers show "no text found" instead of an empty editor. */
    fun isEmptyResult(text: String): Boolean = text.none { it.isLetterOrDigit() }
}
