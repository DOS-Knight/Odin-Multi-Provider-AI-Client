package com.aura.ai.core.text

/** Turns Markdown into something sensible to read aloud. Code is announced, not spelled out. */
object SpeechText {
    fun clean(md: String, codeOmitted: String = "code omitted"): String {
        var s = Regex("(?s)```.*?(```|$)").replace(md, " $codeOmitted. ")
        s = speakMath(s)
        s = Regex("`([^`]*)`").replace(s, "$1")
        s = Regex("!?\\[([^\\]]*)\\]\\([^)]*\\)").replace(s, "$1")
        s = Regex("https?://\\S+").replace(s, " ")
        s = Regex("(?m)^\\s{0,3}#{1,6}\\s*").replace(s, "")
        s = Regex("(?m)^\\s*([-*+]|\\d+[.)])\\s+").replace(s, "")
        s = s.replace(Regex("[*_~>|]"), "")
        return s.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(". ").replace(Regex("\\.\\s*\\.+"), ".").trim()
    }
    private val DISPLAY_MATH = Regex("(?s)\\$\\$(.+?)\\$\\$|\\\\\\[(.+?)\\\\\\]")
    private val INLINE_MATH = Regex("(?<!\\\\)\\$([^$\\s][^$\\n]*?)(?<!\\s)\\$(?!\\d)|\\\\\\((.+?)\\\\\\)")

    /** Math is read from its linear Unicode form (e.g. x², (a+b)/2) instead of raw LaTeX; unsupported syntax loses its backslashes. */
    private fun speakMath(text: String): String {
        fun conv(m: MatchResult): String {
            val tex = (m.groups[1]?.value ?: m.groups[2]?.value ?: "").trim()
            val p = MathParser.parse(tex)
            return " " + (if (p.ok) MathParser.toLinear(p.root) else tex.replace("\\", "").replace(Regex("[{}^_]"), " ")) + " "
        }
        return INLINE_MATH.replace(DISPLAY_MATH.replace(text, ::conv), ::conv)
    }

    /** TTS engines reject very long utterances; split on sentence ends. */
    fun chunks(text: String, max: Int = 3500): List<String> {
        if (text.length <= max) return listOf(text).filter { it.isNotBlank() }
        val out = ArrayList<String>(); val cur = StringBuilder()
        for (sentence in Regex("(?<=[.!?؟۔\\n])\\s+").split(text)) {
            if (cur.length + sentence.length + 1 > max && cur.isNotEmpty()) { out.add(cur.toString().trim()); cur.setLength(0) }
            if (sentence.length > max) { sentence.chunked(max).forEach { out.add(it) } } else cur.append(sentence).append(' ')
        }
        if (cur.isNotBlank()) out.add(cur.toString().trim())
        return out
    }
}
