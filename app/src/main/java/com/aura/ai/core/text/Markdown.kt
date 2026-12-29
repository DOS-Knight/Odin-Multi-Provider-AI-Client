package com.aura.ai.core.text

/** Small, dependency-free Markdown subset parser used by the chat renderer. Tolerates half-streamed input. */
object Markdown {
    sealed interface Block {
        data class Heading(val level: Int, val text: String) : Block
        data class Paragraph(val text: String) : Block
        data class Code(val lang: String, val code: String) : Block
        data class ListBlock(val ordered: Boolean, val items: List<String>) : Block
        data class Quote(val text: String) : Block
        data class Table(val header: List<String>, val rows: List<List<String>>) : Block
        data class Math(val tex: String) : Block
        data object Rule : Block
    }

    data class Span(
        val text: String, val bold: Boolean = false, val italic: Boolean = false,
        val code: Boolean = false, val link: String? = null, val math: String? = null,
    )

    private val HEADING = Regex("^(#{1,6})\\s+(.*)$")
    private val BULLET = Regex("^\\s*[-*+]\\s+(.*)$")
    private val ORDERED = Regex("^\\s*\\d+[.)]\\s+(.*)$")
    private val TABLE_SEP = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")

    fun parseBlocks(src: String): List<Block> {
        val lines = src.replace("\r\n", "\n").split('\n')
        val out = ArrayList<Block>()
        val para = ArrayList<String>()
        fun flushPara() { if (para.isNotEmpty()) { out.add(Block.Paragraph(para.joinToString("\n"))); para.clear() } }
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            when {
                trimmed.startsWith("```") -> {
                    flushPara()
                    val lang = trimmed.removePrefix("```").trim()
                    val code = ArrayList<String>()
                    i++
                    while (i < lines.size && !lines[i].trim().startsWith("```")) { code.add(lines[i]); i++ }
                    out.add(Block.Code(lang, code.joinToString("\n")))
                }
                trimmed.startsWith("$$") || trimmed.startsWith("\\[") -> {
                    flushPara()
                    val dollar = trimmed.startsWith("$$")
                    val open = if (dollar) "$$" else "\\["
                    val close = if (dollar) "$$" else "\\]"
                    val first = trimmed.removePrefix(open)
                    val buf = StringBuilder()
                    val sameLine = first.indexOf(close)
                    if (sameLine >= 0) buf.append(first.substring(0, sameLine))
                    else {
                        buf.append(first); i++
                        while (i < lines.size) {
                            val ln = lines[i]; val e = ln.indexOf(close)
                            if (e >= 0) { buf.append('\n').append(ln.substring(0, e)); break }
                            buf.append('\n').append(ln); i++
                        }
                    }
                    out.add(Block.Math(buf.toString().trim()))
                }
                trimmed.isEmpty() -> flushPara()
                HEADING.matches(trimmed) -> {
                    flushPara(); val m = HEADING.find(trimmed)!!
                    out.add(Block.Heading(m.groupValues[1].length, m.groupValues[2].trim()))
                }
                trimmed == "---" || trimmed == "***" -> { flushPara(); out.add(Block.Rule) }
                trimmed.contains('|') && i + 1 < lines.size && TABLE_SEP.matches(lines[i + 1]) -> {
                    flushPara()
                    val header = cells(trimmed); i += 2
                    val rows = ArrayList<List<String>>()
                    while (i < lines.size && lines[i].contains('|') && lines[i].isNotBlank()) { rows.add(cells(lines[i])); i++ }
                    i--
                    out.add(Block.Table(header, rows))
                }
                BULLET.matches(line) || ORDERED.matches(line) -> {
                    flushPara()
                    val ordered = ORDERED.matches(line)
                    val items = ArrayList<String>()
                    while (i < lines.size) {
                        val l = lines[i]
                        val m = (if (ordered) ORDERED else BULLET).find(l) ?: break
                        items.add(m.groupValues[1]); i++
                    }
                    i--
                    out.add(Block.ListBlock(ordered, items))
                }
                trimmed.startsWith(">") -> {
                    flushPara()
                    val q = ArrayList<String>()
                    while (i < lines.size && lines[i].trim().startsWith(">")) { q.add(lines[i].trim().removePrefix(">").trim()); i++ }
                    i--
                    out.add(Block.Quote(q.joinToString("\n")))
                }
                else -> para.add(line)
            }
            i++
        }
        flushPara()
        return out
    }

    private fun cells(row: String): List<String> =
        row.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

    fun parseInline(s: String): List<Span> {
        val out = ArrayList<Span>()
        val plain = StringBuilder()
        fun flush() { if (plain.isNotEmpty()) { out.add(Span(plain.toString())); plain.setLength(0) } }
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length && s[i + 1] == '$') { plain.append('$'); i += 2; continue }
            if (c == '\\' && i + 1 < s.length && s[i + 1] == '(') {
                val j = s.indexOf("\\)", i + 2)
                if (j > i + 2) { flush(); out.add(Span(s.substring(i + 2, j), math = s.substring(i + 2, j).trim())); i = j + 2; continue }
            }
            if (c == '$' && i + 1 < s.length && s[i + 1] != '$' && !s[i + 1].isWhitespace()) {
                var j = i + 1
                while (j < s.length && (s[j] != '$' || s[j - 1] == '\\') && s[j] != '\n') j++
                if (j < s.length && s[j] == '$' && !s[j - 1].isWhitespace() && (j + 1 >= s.length || !s[j + 1].isDigit())) {
                    flush(); out.add(Span(s.substring(i + 1, j), math = s.substring(i + 1, j))); i = j + 1; continue
                }
            }
            if (c == '`') {
                val j = s.indexOf('`', i + 1)
                if (j > i + 1) { flush(); out.add(Span(s.substring(i + 1, j), code = true)); i = j + 1; continue }
            }
            if (s.startsWith("**", i)) {
                val j = s.indexOf("**", i + 2)
                if (j > i + 2) { flush(); parseInline(s.substring(i + 2, j)).forEach { out.add(it.copy(bold = true)) }; i = j + 2; continue }
            }
            if (c == '*' && i + 1 < s.length && s[i + 1] != ' ' && s[i + 1] != '*') {
                val j = s.indexOf('*', i + 1)
                if (j > i + 1 && s[j - 1] != ' ') { flush(); parseInline(s.substring(i + 1, j)).forEach { out.add(it.copy(italic = true)) }; i = j + 1; continue }
            }
            if (c == '[') {
                val close = s.indexOf("](", i + 1)
                if (close > 0) {
                    val end = s.indexOf(')', close + 2)
                    if (end > 0) { flush(); out.add(Span(s.substring(i + 1, close), link = s.substring(close + 2, end))); i = end + 1; continue }
                }
            }
            if (s.startsWith("http://", i) || s.startsWith("https://", i)) {
                var j = i
                while (j < s.length && !s[j].isWhitespace()) j++
                while (j > i && s[j - 1] in ".,;:!?)]}") j--
                flush(); val url = s.substring(i, j); out.add(Span(url, link = url)); i = j; continue
            }
            plain.append(c); i++
        }
        flush()
        return out
    }
}
