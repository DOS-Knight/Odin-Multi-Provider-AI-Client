package com.aura.ai.core.text

/**
 * Picks a text-to-speech language per paragraph from the text itself (script first, then Persian/Arabic and
 * French/English markers). Pure and deterministic; it never claims a voice exists - the caller checks availability.
 */
object SpeechLang {
    data class Segment(val tag: String, val text: String)

    private const val PERSIAN_ONLY = "پچژگکیۀ۰۱۲۳۴۵۶۷۸۹"
    private const val ARABIC_ONLY = "يكةىأإؤئء"
    private val FR_MARKS = "éèêàçùûôîâëïœ"
    private val FR_WORDS = setOf("le", "la", "les", "des", "est", "une", "et", "un", "du", "que", "pas", "pour", "dans", "avec", "sur", "qui")
    private val EN_WORDS = setOf("the", "and", "is", "of", "to", "in", "that", "it", "for", "with", "are", "this", "you")

    /** Tag for the interface language, used when the text has no letters to judge by. */
    fun forUi(languageCode: String): String = when (languageCode.substringBefore('-').lowercase()) {
        "fa" -> "fa-IR"; "ar" -> "ar"; "ru" -> "ru-RU"; "zh" -> "zh-CN"; "fr" -> "fr-FR"; else -> "en-US"
    }

    private fun isArabicScript(c: Char) = c in '\u0600'..'\u06FF' || c in '\u0750'..'\u077F' || c in '\uFB50'..'\uFDFF' || c in '\uFE70'..'\uFEFF'
    private fun isHan(c: Char) = c in '\u4E00'..'\u9FFF' || c in '\u3400'..'\u4DBF'
    private fun isCyrillic(c: Char) = c in '\u0400'..'\u04FF'

    fun detect(text: String, uiLanguage: String = "en"): String {
        var arabic = 0; var han = 0; var cyr = 0; var latin = 0
        for (c in text) when {
            isArabicScript(c) && (c.isLetter()) -> arabic++
            isHan(c) -> han++
            isCyrillic(c) && c.isLetter() -> cyr++
            c.isLetter() && c.code < 0x250 -> latin++
        }
        val total = arabic + han + cyr + latin
        if (total == 0) return forUi(uiLanguage)
        return when (maxOf(arabic, han, cyr, latin)) {
            han -> "zh-CN"
            cyr -> "ru-RU"
            arabic -> {
                val fa = text.count { it in PERSIAN_ONLY }; val ar = text.count { it in ARABIC_ONLY }
                when { fa > ar -> "fa-IR"; ar > fa -> "ar"; uiLanguage.startsWith("fa") -> "fa-IR"; else -> "ar" }
            }
            else -> latinTag(text)
        }
    }

    private fun latinTag(text: String): String {
        val lower = text.lowercase()
        val words = lower.split(Regex("[^\\p{L}']+")).filter { it.isNotEmpty() }
        val fr = lower.count { it in FR_MARKS } + 2 * words.count { it in FR_WORDS }
        val en = 2 * words.count { it in EN_WORDS }
        return if (fr > en) "fr-FR" else "en-US"
    }

    /** Splits into paragraphs, detects each paragraph's language and merges neighbours that share one. */
    fun segments(text: String, uiLanguage: String = "en"): List<Segment> {
        val out = ArrayList<Segment>()
        for (p in text.split(Regex("\\n\\s*\\n|\\n")).map { it.trim() }.filter { it.isNotEmpty() }) {
            val tag = detect(p, uiLanguage)
            val last = out.lastOrNull()
            if (last != null && last.tag == tag) out[out.lastIndex] = Segment(tag, last.text + "\n\n" + p) else out.add(Segment(tag, p))
        }
        return out
    }
}
