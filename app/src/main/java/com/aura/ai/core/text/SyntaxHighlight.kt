package com.aura.ai.core.text

/**
 * Dependency-free lexical highlighter. It is a tokenizer (strings, comments, numbers, keywords, types), not a
 * full parser: it never fails and always returns tokens that exactly cover the input, so partially
 * streamed code is safe. Unknown languages get generic C-like rules.
 */
object SyntaxHighlight {
    enum class Kind { PLAIN, KEYWORD, STRING, COMMENT, NUMBER, TYPE, TAG, ATTR }

    data class Token(val kind: Kind, val start: Int, val end: Int)

    private enum class Family { C_LIKE, HASH, SQL, JSON, MARKUP, CSS }

    private val C_KEYWORDS = setOf(
        "if", "else", "for", "while", "do", "switch", "case", "default", "break", "continue", "return", "fun", "function",
        "val", "var", "let", "const", "class", "interface", "object", "enum", "struct", "impl", "trait", "fn", "func",
        "import", "package", "from", "export", "new", "this", "super", "null", "nil", "undefined", "true", "false",
        "try", "catch", "finally", "throw", "throws", "public", "private", "protected", "internal", "static", "final",
        "override", "abstract", "open", "sealed", "data", "suspend", "async", "await", "in", "is", "as", "when", "where",
        "typeof", "instanceof", "void", "int", "long", "double", "float", "boolean", "char", "string", "bool", "mut",
        "use", "mod", "pub", "match", "self", "extends", "implements", "namespace", "using", "defer", "go", "chan",
        "type", "typealias", "init", "lateinit", "by", "lazy", "yield", "with", "delete", "echo", "foreach",
    )
    private val HASH_KEYWORDS = setOf(
        "def", "class", "if", "elif", "else", "for", "while", "return", "import", "from", "as", "with", "try", "except",
        "finally", "raise", "lambda", "pass", "break", "continue", "in", "is", "not", "and", "or", "None", "True",
        "False", "async", "await", "yield", "global", "nonlocal", "assert", "del", "end", "do", "then", "fi", "done",
        "esac", "case", "function", "echo", "export", "local", "begin", "module", "require", "puts", "unless", "nil",
    )
    private val SQL_KEYWORDS = setOf(
        "select", "from", "where", "insert", "into", "values", "update", "set", "delete", "create", "table", "drop",
        "alter", "add", "join", "left", "right", "inner", "outer", "on", "group", "by", "order", "having", "limit",
        "offset", "and", "or", "not", "null", "is", "in", "like", "as", "distinct", "union", "all", "primary", "key",
        "foreign", "references", "index", "unique", "default", "case", "when", "then", "else", "end", "count", "sum",
        "avg", "min", "max", "between", "exists", "view", "begin", "commit", "rollback", "true", "false",
    )
    private val JSON_LITERALS = setOf("true", "false", "null")

    private fun family(lang: String): Family = when (lang.trim().lowercase().substringBefore(' ')) {
        "python", "py", "bash", "sh", "shell", "zsh", "yaml", "yml", "ruby", "rb", "toml", "dockerfile", "r", "makefile", "perl" -> Family.HASH
        "sql", "mysql", "postgresql", "postgres", "sqlite", "plsql" -> Family.SQL
        "json", "jsonc", "json5" -> Family.JSON
        "html", "xml", "svg", "xhtml", "vue" -> Family.MARKUP
        "css", "scss", "less" -> Family.CSS
        else -> Family.C_LIKE
    }

    fun tokenize(lang: String, code: String): List<Token> {
        val out = ArrayList<Token>()
        val fam = family(lang)
        if (fam == Family.MARKUP) markup(code, out) else generic(fam, code, out)
        return merge(out, code.length)
    }

    private fun merge(raw: List<Token>, len: Int): List<Token> {
        val out = ArrayList<Token>()
        var pos = 0
        for (t in raw.sortedBy { it.start }) {
            if (t.start < pos || t.end <= t.start) continue
            if (t.start > pos) out.add(Token(Kind.PLAIN, pos, t.start))
            out.add(t); pos = t.end
        }
        if (pos < len) out.add(Token(Kind.PLAIN, pos, len))
        // join adjacent same-kind tokens
        val joined = ArrayList<Token>()
        for (t in out) {
            val last = joined.lastOrNull()
            if (last != null && last.kind == t.kind && last.end == t.start) joined[joined.lastIndex] = Token(t.kind, last.start, t.end)
            else joined.add(t)
        }
        return joined
    }

    private fun isIdStart(c: Char) = c.isLetter() || c == '_' || c == '$'
    private fun isId(c: Char) = c.isLetterOrDigit() || c == '_' || c == '$'

    private fun generic(fam: Family, s: String, out: MutableList<Token>) {
        val keywords = when (fam) { Family.HASH -> HASH_KEYWORDS; Family.SQL -> SQL_KEYWORDS; Family.JSON -> JSON_LITERALS; else -> C_KEYWORDS }
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                // comments
                fam == Family.C_LIKE && s.startsWith("//", i) || fam == Family.CSS && s.startsWith("//", i) -> {
                    val e = s.indexOf('\n', i).let { if (it < 0) s.length else it }
                    out.add(Token(Kind.COMMENT, i, e)); i = e
                }
                (fam == Family.C_LIKE || fam == Family.CSS || fam == Family.SQL && s.startsWith("/*", i)) && s.startsWith("/*", i) -> {
                    val e = s.indexOf("*/", i + 2).let { if (it < 0) s.length else it + 2 }
                    out.add(Token(Kind.COMMENT, i, e)); i = e
                }
                fam == Family.SQL && s.startsWith("--", i) || fam == Family.HASH && c == '#' -> {
                    val e = s.indexOf('\n', i).let { if (it < 0) s.length else it }
                    out.add(Token(Kind.COMMENT, i, e)); i = e
                }
                // strings
                c == '"' || c == '\'' || c == '`' && fam != Family.JSON && fam != Family.SQL -> {
                    // python triple quotes
                    val triple = fam == Family.HASH && (s.startsWith("\"\"\"", i) || s.startsWith("'''", i))
                    if (triple) {
                        val q = s.substring(i, i + 3)
                        val e = s.indexOf(q, i + 3).let { if (it < 0) s.length else it + 3 }
                        out.add(Token(Kind.STRING, i, e)); i = e
                    } else {
                        var j = i + 1
                        while (j < s.length && s[j] != c && (s[j] != '\n' || c == '`')) { if (s[j] == '\\' && j + 1 < s.length) j++; j++ }
                        val e = if (j < s.length && s[j] == c) j + 1 else minOf(j, s.length)
                        out.add(Token(Kind.STRING, i, e)); i = e
                    }
                }
                c.isDigit() || c == '.' && i + 1 < s.length && s[i + 1].isDigit() && (i == 0 || !isId(s[i - 1])) -> {
                    if (i > 0 && isId(s[i - 1])) { i++ } else {
                        var j = i + 1
                        while (j < s.length && (s[j].isLetterOrDigit() || s[j] == '.' || s[j] == '_')) j++
                        out.add(Token(Kind.NUMBER, i, j)); i = j
                    }
                }
                isIdStart(c) -> {
                    var j = i + 1
                    while (j < s.length && isId(s[j])) j++
                    val w = s.substring(i, j)
                    val key = if (fam == Family.SQL) w.lowercase() else w
                    when {
                        key in keywords -> out.add(Token(Kind.KEYWORD, i, j))
                        fam != Family.JSON && fam != Family.SQL && w[0].isUpperCase() && w.length > 1 -> out.add(Token(Kind.TYPE, i, j))
                    }
                    i = j
                }
                else -> i++
            }
        }
    }

    private fun markup(s: String, out: MutableList<Token>) {
        var i = 0
        while (i < s.length) {
            if (s.startsWith("<!--", i)) {
                val e = s.indexOf("-->", i + 4).let { if (it < 0) s.length else it + 3 }
                out.add(Token(Kind.COMMENT, i, e)); i = e
            } else if (s[i] == '<' && i + 1 < s.length && (s[i + 1].isLetter() || s[i + 1] == '/' || s[i + 1] == '!' || s[i + 1] == '?')) {
                var j = i + 1
                while (j < s.length && s[j] != '>' && s[j] != ' ' && s[j] != '\n' && s[j] != '\t') j++
                out.add(Token(Kind.TAG, i, j))
                // attributes up to '>'
                var k = j
                while (k < s.length && s[k] != '>') {
                    if (s[k] == '"' || s[k] == '\'') {
                        val q = s[k]; var m = k + 1
                        while (m < s.length && s[m] != q) m++
                        val e = if (m < s.length) m + 1 else s.length
                        out.add(Token(Kind.STRING, k, e)); k = e
                    } else if (isIdStart(s[k])) {
                        var m = k + 1
                        while (m < s.length && (isId(s[m]) || s[m] == '-' || s[m] == ':')) m++
                        out.add(Token(Kind.ATTR, k, m)); k = m
                    } else k++
                }
                if (k < s.length) { out.add(Token(Kind.TAG, k, k + 1)); k++ }
                i = k
            } else i++
        }
    }
}
