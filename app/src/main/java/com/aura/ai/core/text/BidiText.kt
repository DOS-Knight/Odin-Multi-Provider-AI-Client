package com.aura.ai.core.text

/**
 * Pure (Android-free) helpers for Persian/English mixed text.
 * Strings are NEVER reversed. Direction is handled by (a) per-paragraph
 * first-strong detection, (b) Unicode isolates around technical LTR tokens,
 * and (c) script-run splitting so the UI can apply Dana to Arabic-script runs.
 */
object BidiText {
    const val LRI = '\u2066'
    const val PDI = '\u2069'

    data class Run(val text: String, val arabicScript: Boolean)

    fun isArabicScript(cp: Int): Boolean =
        cp in 0x0600..0x06FF || cp in 0x0750..0x077F || cp in 0x08A0..0x08FF ||
            cp in 0xFB50..0xFDFF || cp in 0xFE70..0xFEFF

    /** Unicode first-strong rule. Paragraph with no strong character is LTR. */
    fun isRtlParagraph(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            when (Character.getDirectionality(cp)) {
                Character.DIRECTIONALITY_RIGHT_TO_LEFT,
                Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true
                Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false
                else -> Unit
            }
            i += Character.charCount(cp)
        }
        return false
    }

    /** Splits into runs of Arabic-script vs. other text. Neutral characters join the current run. */
    fun splitRuns(text: String): List<Run> {
        if (text.isEmpty()) return emptyList()
        val runs = ArrayList<Run>()
        val buf = StringBuilder()
        var current: Boolean? = null
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val n = Character.charCount(cp)
            val strong: Boolean? = when {
                isArabicScript(cp) && !isArabicPunctuationOrMark(cp) -> true
                Character.isLetter(cp) -> false
                else -> null // neutral: digits, spaces, punctuation, marks
            }
            if (strong != null) {
                if (current != null && current != strong) {
                    runs.add(Run(buf.toString(), current)); buf.setLength(0)
                }
                current = strong
            }
            buf.appendCodePoint(cp)
            i += n
        }
        runs.add(Run(buf.toString(), current ?: false))
        return runs
    }

    private fun isArabicPunctuationOrMark(cp: Int) =
        cp == 0x060C || cp == 0x061B || cp == 0x061F || cp == 0x066A || cp == 0x066B || cp == 0x066C

    private val URL = Regex("""https?://[A-Za-z0-9\-._~:/?#\[\]@!${'$'}&'()*+,;=%]+""")
    private val EMAIL = Regex("""[A-Za-z0-9._+\-]+@[A-Za-z0-9\-]+(?:\.[A-Za-z0-9\-]+)+""")
    private val TECH = Regex("""[A-Za-z0-9_]+(?:[\-./:@+][A-Za-z0-9_]+)+""")
    private val TOKEN = Regex("${URL.pattern}|${EMAIL.pattern}|${TECH.pattern}")
    private const val TRAILING = ".,;:!?)]}\u00BB"

    /** Wraps URLs, e-mails, paths, API endpoints and model ids in LRI..PDI so they stay LTR inside RTL text. */
    fun isolateLtrTokens(text: String): String {
        if (text.isEmpty()) return text
        val sb = StringBuilder()
        var last = 0
        for (m in TOKEN.findAll(text)) {
            var token = m.value
            while (token.isNotEmpty() && token.last() in TRAILING && !token.endsWithBalancedParen()) {
                token = token.dropLast(1)
            }
            if (token.isEmpty()) continue
            sb.append(text, last, m.range.first)
            sb.append(LRI).append(token).append(PDI)
            last = m.range.first + token.length
        }
        sb.append(text, last, text.length)
        return sb.toString()
    }

    private fun String.endsWithBalancedParen(): Boolean =
        last() == ')' && count { it == '(' } >= count { it == ')' }
}
