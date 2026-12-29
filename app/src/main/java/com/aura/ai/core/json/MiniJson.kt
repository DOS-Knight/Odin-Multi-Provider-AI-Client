package com.aura.ai.core.json

/**
 * Tiny dependency-free JSON reader/writer. Objects -> LinkedHashMap<String, Any?>, arrays -> List<Any?>,
 * numbers -> Long (integers) or Double. Used for the custom REST engine and the backup format so that
 * logic is verifiable without Android/Maven dependencies.
 */
object MiniJson {
    fun parse(src: String): Any? {
        val p = Reader(src)
        p.ws()
        val v = p.value(0)
        p.ws()
        if (p.i != src.length) p.fail("trailing characters")
        return v
    }

    fun quote(s: String): String {
        val sb = StringBuilder(s.length + 2).append('"')
        for (c in s) when {
            c == '"' -> sb.append("\\\"")
            c == '\\' -> sb.append("\\\\")
            c == '\n' -> sb.append("\\n")
            c == '\r' -> sb.append("\\r")
            c == '\t' -> sb.append("\\t")
            c == '\b' -> sb.append("\\b")
            c == '\u000C' -> sb.append("\\f")
            c < ' ' -> sb.append("\\u").append(c.code.toString(16).padStart(4, '0'))
            else -> sb.append(c)
        }
        return sb.append('"').toString()
    }

    fun stringify(v: Any?, pretty: Boolean = false): String = StringBuilder().also { write(it, v, if (pretty) 0 else -1) }.toString()

    private fun write(sb: StringBuilder, v: Any?, level: Int) {
        fun nl(l: Int) { if (level >= 0) sb.append('\n').append("  ".repeat(l)) }
        when (v) {
            null -> sb.append("null")
            is String -> sb.append(quote(v))
            is Boolean -> sb.append(v)
            is Int, is Long, is Short, is Byte -> sb.append(v.toString())
            is Double -> sb.append(if (v.isNaN() || v.isInfinite()) "null" else v.toString())
            is Float -> sb.append(if (v.isNaN() || v.isInfinite()) "null" else v.toString())
            is Map<*, *> -> {
                if (v.isEmpty()) { sb.append("{}"); return }
                sb.append('{'); var first = true
                for ((k, x) in v) {
                    if (!first) sb.append(','); first = false
                    if (level >= 0) nl(level + 1)
                    sb.append(quote(k.toString())).append(':'); if (level >= 0) sb.append(' ')
                    write(sb, x, if (level >= 0) level + 1 else -1)
                }
                if (level >= 0) nl(level); sb.append('}')
            }
            is Iterable<*> -> {
                val l = v.toList()
                if (l.isEmpty()) { sb.append("[]"); return }
                sb.append('['); var first = true
                for (x in l) {
                    if (!first) sb.append(','); first = false
                    if (level >= 0) nl(level + 1)
                    write(sb, x, if (level >= 0) level + 1 else -1)
                }
                if (level >= 0) nl(level); sb.append(']')
            }
            else -> sb.append(quote(v.toString()))
        }
    }

    /** Path like `choices[0].message.content` or `$.a.b[2]`. Returns null if any step is missing. */
    fun extract(root: Any?, path: String): Any? {
        var p = path.trim()
        if (p.startsWith("$")) p = p.removePrefix("$").removePrefix(".")
        var cur: Any? = root
        var i = 0
        while (i < p.length && cur != null) {
            when (p[i]) {
                '.' -> i++
                '[' -> {
                    val end = p.indexOf(']', i); if (end < 0) return null
                    val idx = p.substring(i + 1, end).trim().toIntOrNull() ?: return null
                    cur = (cur as? List<*>)?.getOrNull(idx); i = end + 1
                }
                else -> {
                    var j = i
                    while (j < p.length && p[j] != '.' && p[j] != '[') j++
                    cur = (cur as? Map<*, *>)?.get(p.substring(i, j)); i = j
                }
            }
        }
        return cur
    }

    /** Text view of a JSON value: strings as-is, numbers/booleans stringified, arrays concatenated; objects -> null. */
    fun asText(v: Any?): String? = when (v) {
        null -> null
        is String -> v
        is Number, is Boolean -> v.toString()
        is List<*> -> v.mapNotNull { asText(it) }.joinToString("").ifEmpty { null }
        is Map<*, *> -> (v["text"] as? String)
        else -> null
    }

    private class Reader(val s: String) {
        var i = 0
        fun fail(m: String): Nothing = throw IllegalArgumentException("Invalid JSON: $m at $i")
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(depth: Int): Any? {
            if (depth > 200) fail("too deeply nested")
            ws(); if (i >= s.length) fail("unexpected end")
            return when (val c = s[i]) {
                '{' -> obj(depth); '[' -> arr(depth); '"' -> str()
                't' -> lit("true", true); 'f' -> lit("false", false); 'n' -> lit("null", null)
                else -> if (c == '-' || c.isDigit()) num() else fail("unexpected '$c'")
            }
        }
        fun lit(w: String, v: Any?): Any? { if (!s.startsWith(w, i)) fail("bad literal"); i += w.length; return v }
        fun num(): Any {
            val st = i
            while (i < s.length && s[i] in "+-0123456789.eE") i++
            val t = s.substring(st, i)
            return if (t.any { it == '.' || it == 'e' || it == 'E' }) t.toDoubleOrNull() ?: fail("bad number")
            else t.toLongOrNull() ?: t.toDoubleOrNull() ?: fail("bad number")
        }
        fun str(): String {
            i++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (i >= s.length) fail("unterminated string")
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (i >= s.length) fail("bad escape")
                        when (val e = s[i++]) {
                            '"' -> sb.append('"'); '\\' -> sb.append('\\'); '/' -> sb.append('/')
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000C'); 'n' -> sb.append('\n')
                            'r' -> sb.append('\r'); 't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) fail("bad unicode escape")
                                sb.append(s.substring(i, i + 4).toIntOrNull(16)?.toChar() ?: fail("bad unicode escape")); i += 4
                            }
                            else -> fail("bad escape '\\$e'")
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }
        fun arr(depth: Int): List<Any?> {
            i++; val out = ArrayList<Any?>(); ws()
            if (i < s.length && s[i] == ']') { i++; return out }
            while (true) {
                out.add(value(depth + 1)); ws()
                if (i >= s.length) fail("unterminated array")
                when (s[i++]) { ',' -> Unit; ']' -> return out; else -> fail("expected , or ]") }
            }
        }
        fun obj(depth: Int): Map<String, Any?> {
            i++; val out = LinkedHashMap<String, Any?>(); ws()
            if (i < s.length && s[i] == '}') { i++; return out }
            while (true) {
                ws(); if (i >= s.length || s[i] != '"') fail("expected key")
                val k = str(); ws()
                if (i >= s.length || s[i++] != ':') fail("expected :")
                out[k] = value(depth + 1); ws()
                if (i >= s.length) fail("unterminated object")
                when (s[i++]) { ',' -> Unit; '}' -> return out; else -> fail("expected , or }") }
            }
        }
    }
}
