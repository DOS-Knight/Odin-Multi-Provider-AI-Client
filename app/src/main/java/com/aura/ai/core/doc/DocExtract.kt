package com.aura.ai.core.doc

import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream

/** Text pulled out of a file. [pages] is non-null only when real page boundaries exist (PDF). */
data class ExtractedDoc(val name: String, val text: String, val pages: List<String>? = null, val note: String? = null)

class UnsupportedDocException(message: String) : Exception(message)

object DocExtract {
    /** Extensions handled as plain text. */
    val TEXT_EXT = setOf("txt", "md", "csv", "tsv", "json", "xml", "log", "yaml", "yml", "ini", "toml", "kt", "java", "py", "js", "ts", "tsx", "jsx",
        "c", "h", "cpp", "hpp", "cs", "go", "rs", "rb", "php", "swift", "sh", "sql", "gradle", "kts", "css", "dart", "lua")
    val HTML_EXT = setOf("html", "htm")

    fun extensionOf(name: String) = name.substringAfterLast('.', "").lowercase()

    fun decodeText(bytes: ByteArray): String {
        var b = bytes
        if (b.size >= 3 && b[0] == 0xEF.toByte() && b[1] == 0xBB.toByte() && b[2] == 0xBF.toByte()) b = b.copyOfRange(3, b.size)
        return try {
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(b)).toString()
        } catch (e: CharacterCodingException) {
            String(b, Charsets.ISO_8859_1) // last resort; never throws
        }
    }

    /** Dispatch by extension (PDF is handled on Android by PdfExtractor). */
    fun extract(name: String, bytes: ByteArray): ExtractedDoc {
        val ext = extensionOf(name)
        return when {
            ext in HTML_EXT -> ExtractedDoc(name, htmlToText(decodeText(bytes)))
            ext == "docx" -> ExtractedDoc(name, docxText(bytes))
            ext == "xlsx" -> ExtractedDoc(name, xlsxText(bytes))
            ext in TEXT_EXT || ext.isEmpty() -> ExtractedDoc(name, decodeText(bytes))
            else -> throw UnsupportedDocException("Unsupported file type .$ext")
        }
    }

    private val ENTITIES = mapOf("&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&apos;" to "'", "&nbsp;" to " ")
    fun decodeEntities(s: String): String {
        var out = s
        for ((k, v) in ENTITIES) out = out.replace(k, v)
        out = Regex("&#x([0-9a-fA-F]+);").replace(out) { String(Character.toChars(it.groupValues[1].toInt(16))) }
        out = Regex("&#(\\d+);").replace(out) { String(Character.toChars(it.groupValues[1].toInt())) }
        return out
    }

    fun htmlToText(html: String): String {
        var s = Regex("(?is)<(script|style|head)[^>]*>.*?</\\1>").replace(html, "")
        s = Regex("(?i)<br\\s*/?>|</(p|div|li|tr|h[1-6]|table|ul|ol)>").replace(s, "\n")
        s = Regex("(?i)</t[dh]>").replace(s, "\t")
        s = Regex("<[^>]+>").replace(s, "")
        s = decodeEntities(s)
        return s.lines().joinToString("\n") { it.trim() }.replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun unzip(bytes: ByteArray, want: (String) -> Boolean): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    if (!e.isDirectory && want(e.name)) out[e.name] = String(z.readBytes(), Charsets.UTF_8)
                    e = z.nextEntry
                }
            }
        } catch (e: Exception) { throw UnsupportedDocException("Not a valid Office file") }
        return out
    }

    fun docxText(bytes: ByteArray): String {
        val xml = unzip(bytes) { it == "word/document.xml" }["word/document.xml"] ?: throw UnsupportedDocException("word/document.xml missing")
        val sb = StringBuilder()
        Regex("<w:tab/>|<w:br/>|</w:p>|</w:tc>|<w:t(?:\\s[^>]*)?>(.*?)</w:t>", RegexOption.DOT_MATCHES_ALL).findAll(xml).forEach { m ->
            when {
                m.value == "<w:tab/>" || m.value == "</w:tc>" -> sb.append('\t')
                m.value == "<w:br/>" || m.value == "</w:p>" -> sb.append('\n')
                else -> sb.append(decodeEntities(m.groupValues[1]))
            }
        }
        return sb.toString().lines().joinToString("\n") { it.trimEnd() }.replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private fun colIndex(ref: String): Int {
        var n = 0
        for (c in ref) { if (c in 'A'..'Z') n = n * 26 + (c - 'A' + 1) else break }
        return n - 1
    }

    /** Sheets are listed in workbook order; cells are placed by column letter, rows separated by newlines. */
    fun xlsxText(bytes: ByteArray): String {
        val files = unzip(bytes) { it == "xl/sharedStrings.xml" || it == "xl/workbook.xml" || it.startsWith("xl/worksheets/sheet") }
        val shared = files["xl/sharedStrings.xml"]?.let { xml ->
            Regex("<si>(.*?)</si>", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { si ->
                Regex("<t(?:\\s[^>]*)?>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).findAll(si.groupValues[1]).joinToString("") { decodeEntities(it.groupValues[1]) }
            }.toList()
        }.orEmpty()
        val names = files["xl/workbook.xml"]?.let { xml -> Regex("<sheet\\s[^>]*name=\"([^\"]*)\"").findAll(xml).map { decodeEntities(it.groupValues[1]) }.toList() }.orEmpty()
        val sheets = files.filterKeys { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
            .toSortedMap(compareBy { Regex("(\\d+)").find(it)?.value?.toInt() ?: 0 })
        if (sheets.isEmpty()) throw UnsupportedDocException("No worksheets found")
        val out = StringBuilder()
        sheets.values.forEachIndexed { idx, xml ->
            out.append("## ").append(names.getOrNull(idx) ?: "Sheet${idx + 1}").append('\n')
            Regex("<row[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL).findAll(xml).forEach { row ->
                val cells = ArrayList<String>()
                Regex("<c\\s([^>]*?)(?:/>|>(.*?)</c>)", RegexOption.DOT_MATCHES_ALL).findAll(row.groupValues[1]).forEach { c ->
                    val attrs = c.groupValues[1]; val body = c.groupValues[2]
                    val col = colIndex(Regex("r=\"([A-Z]+)\\d+\"").find(attrs)?.groupValues?.get(1).orEmpty())
                    val type = Regex("t=\"(\\w+)\"").find(attrs)?.groupValues?.get(1)
                    val v = Regex("<v>(.*?)</v>", RegexOption.DOT_MATCHES_ALL).find(body)?.groupValues?.get(1)
                    val text = when (type) {
                        "s" -> v?.toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
                        "inlineStr" -> Regex("<t(?:\\s[^>]*)?>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).findAll(body).joinToString("") { decodeEntities(it.groupValues[1]) }
                        else -> decodeEntities(v.orEmpty())
                    }
                    if (col >= 0) { while (cells.size <= col) cells.add(""); cells[col] = text } else cells.add(text)
                }
                out.append(cells.joinToString("\t").trimEnd()).append('\n')
            }
            out.append('\n')
        }
        return out.toString().trim()
    }
}

/** Packs extracted documents into one prompt block within a character budget, keeping page references. */
object DocPacker {
    data class Result(val text: String, val truncated: List<String>)

    fun pack(docs: List<ExtractedDoc>, budgetChars: Int): Result {
        val sb = StringBuilder()
        val truncated = ArrayList<String>()
        var left = budgetChars
        for (d in docs) {
            val pages = d.pages
            val header = "[Attached document: ${d.name}${if (pages != null) " — ${pages.size} pages" else ""}]\n"
            if (left <= header.length + 40) { truncated.add(d.name); continue }
            sb.append(header); left -= header.length
            if (pages != null) {
                var included = 0
                for ((i, p) in pages.withIndex()) {
                    val chunk = "[Page ${i + 1}]\n${p.trim()}\n"
                    if (chunk.length > left) {
                        if (included == 0 && left > 200) { sb.append(chunk.take(left - 1)).append('\n'); left = 0; included = 1 }
                        break
                    }
                    sb.append(chunk); left -= chunk.length; included++
                }
                if (included < pages.size) {
                    truncated.add(d.name)
                    sb.append("[… truncated: pages 1–$included of ${pages.size} included]\n")
                }
            } else {
                val t = d.text.trim()
                if (t.length <= left) { sb.append(t).append('\n'); left -= t.length }
                else {
                    sb.append(t.take(left)).append("\n[… truncated: ${left} of ${t.length} characters included]\n"); left = 0; truncated.add(d.name)
                }
            }
            sb.append("[End of document]\n\n")
        }
        return Result(sb.toString().trim(), truncated)
    }
}
