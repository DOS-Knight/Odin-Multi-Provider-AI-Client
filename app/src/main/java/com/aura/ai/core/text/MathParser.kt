package com.aura.ai.core.text

/**
 * Dependency-free parser for a practical LaTeX math subset. It produces a layout tree ([Node]) that the UI draws
 * with real stacked fractions, scripts, radicals and matrices. Anything it does not understand is reported in
 * [Parsed.errors]; callers must then show the source as code instead of pretending it was typeset.
 *
 * Supported: \frac \dfrac \tfrac, ^ _ (incl. both), \sqrt and \sqrt[n], greek letters, common operators/relations/arrows,
 * \sum \prod \int \lim with limits shown as scripts, \left \right, \text \mathrm \mathbf \mathbb(R,N,Z,Q,C),
 * \hat \bar \vec \tilde \dot on a single letter, spacing commands, and matrix/pmatrix/bmatrix/vmatrix/Vmatrix/cases-less environments.
 */
object MathParser {
    sealed interface Node {
        data class Sym(val text: String, val upright: Boolean = false, val bold: Boolean = false) : Node
        data class Row(val items: List<Node>) : Node
        data class Frac(val num: Node, val den: Node, val bar: Boolean = true) : Node
        data class Sup(val base: Node, val exp: Node) : Node
        data class Sub(val base: Node, val sub: Node) : Node
        data class SubSup(val base: Node, val sub: Node, val exp: Node) : Node
        data class Sqrt(val body: Node, val index: Node?) : Node
        /** [aligns]: one of l/c/r per column ("" = all centred). [pairs]: columns come in right|left pairs (align/aligned), so each pair is tight and pairs are spaced apart. */
        data class Matrix(val rows: List<List<Node>>, val open: String, val close: String, val aligns: String = "", val pairs: Boolean = false) : Node
        /** \left … \right with delimiters that scale to the height of [body]. An empty delimiter string means "\left." (invisible). */
        data class Delim(val open: String, val body: Node, val close: String) : Node
        /** \overline / \underline. */
        data class Line(val body: Node, val over: Boolean) : Node
    }

    data class Parsed(val root: Node, val errors: List<String>) { val ok get() = errors.isEmpty() }

    private val GREEK = mapOf(
        "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ", "epsilon" to "ϵ", "varepsilon" to "ε", "zeta" to "ζ",
        "eta" to "η", "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ", "lambda" to "λ", "mu" to "μ", "nu" to "ν",
        "xi" to "ξ", "pi" to "π", "varpi" to "ϖ", "rho" to "ρ", "varrho" to "ϱ", "sigma" to "σ", "varsigma" to "ς", "tau" to "τ",
        "varkappa" to "ϰ", "upsilon" to "υ", "phi" to "ϕ", "varphi" to "φ", "chi" to "χ", "psi" to "ψ", "omega" to "ω",
        "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ", "Xi" to "Ξ", "Pi" to "Π", "Sigma" to "Σ",
        "Upsilon" to "Υ", "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
    )
    private val SYMBOLS = mapOf(
        "times" to "×", "cdot" to "·", "div" to "÷", "pm" to "±", "mp" to "∓", "ast" to "∗", "star" to "⋆", "circ" to "∘",
        "leq" to "≤", "le" to "≤", "geq" to "≥", "ge" to "≥", "neq" to "≠", "ne" to "≠", "approx" to "≈", "equiv" to "≡",
        "sim" to "∼", "simeq" to "≃", "propto" to "∝", "ll" to "≪", "gg" to "≫",
        "infty" to "∞", "partial" to "∂", "nabla" to "∇", "forall" to "∀", "exists" to "∃", "nexists" to "∄", "emptyset" to "∅",
        "in" to "∈", "notin" to "∉", "ni" to "∋", "subset" to "⊂", "supset" to "⊃", "subseteq" to "⊆", "supseteq" to "⊇",
        "cup" to "∪", "cap" to "∩", "setminus" to "∖", "wedge" to "∧", "vee" to "∨", "neg" to "¬", "land" to "∧", "lor" to "∨",
        "to" to "→", "rightarrow" to "→", "leftarrow" to "←", "leftrightarrow" to "↔", "Rightarrow" to "⇒", "Leftarrow" to "⇐",
        "Leftrightarrow" to "⇔", "implies" to "⟹", "iff" to "⟺", "mapsto" to "↦", "uparrow" to "↑", "downarrow" to "↓",
        "ldots" to "…", "dots" to "…", "cdots" to "⋯", "vdots" to "⋮", "ddots" to "⋱", "angle" to "∠", "perp" to "⊥",
        "parallel" to "∥", "degree" to "°", "prime" to "′", "hbar" to "ℏ", "ell" to "ℓ", "Re" to "ℜ", "Im" to "ℑ", "aleph" to "ℵ",
        "langle" to "⟨", "rangle" to "⟩", "lfloor" to "⌊", "rfloor" to "⌋", "lceil" to "⌈", "rceil" to "⌉",
        "lbrace" to "{", "rbrace" to "}", "vert" to "|", "Vert" to "‖", "mid" to "∣", "therefore" to "∴", "because" to "∵",
        "oplus" to "⊕", "otimes" to "⊗", "dagger" to "†", "square" to "□", "triangle" to "△",
        "ominus" to "⊖", "odot" to "⊙", "bullet" to "•", "cong" to "≅", "doteq" to "≐", "nleq" to "≰", "ngeq" to "≱", "lesssim" to "≲", "gtrsim" to "≳",
        "subsetneq" to "⊊", "supsetneq" to "⊋", "nsubseteq" to "⊈", "top" to "⊤", "bot" to "⊥", "models" to "⊨", "vdash" to "⊢", "dashv" to "⊣", "wp" to "℘",
        "longrightarrow" to "⟶", "longleftarrow" to "⟵", "Longrightarrow" to "⟹", "Longleftarrow" to "⟸", "hookrightarrow" to "↪", "varnothing" to "∅", "lnot" to "¬",
        "nearrow" to "↗", "searrow" to "↘", "leadsto" to "⇝", "surd" to "√", "checkmark" to "✓", "smallsetminus" to "∖",
    )
    private val BIGOPS = mapOf("sum" to "∑", "prod" to "∏", "int" to "∫", "iint" to "∬", "iiint" to "∭", "oint" to "∮", "coprod" to "∐", "bigcup" to "⋃", "bigcap" to "⋂")
    private val FUNCTIONS = setOf(
        "sin", "cos", "tan", "cot", "sec", "csc", "arcsin", "arccos", "arctan", "sinh", "cosh", "tanh",
        "log", "ln", "lg", "exp", "lim", "min", "max", "sup", "inf", "det", "dim", "gcd", "ker", "deg", "arg", "mod", "Pr",
    )
    private val BLACKBOARD = mapOf('R' to "ℝ", 'N' to "ℕ", 'Z' to "ℤ", 'Q' to "ℚ", 'C' to "ℂ", 'P' to "ℙ", 'H' to "ℍ")
    private val ACCENTS = mapOf("hat" to "\u0302", "widehat" to "\u0302", "bar" to "\u0304", "vec" to "\u20D7", "tilde" to "\u0303", "widetilde" to "\u0303", "dot" to "\u0307", "ddot" to "\u0308")
    private val SPACES = setOf(",", ";", ":", "!", " ", "quad", "qquad", "enspace", "thinspace")
    private val ALIGN_ENVS = setOf("align", "align*", "aligned", "split", "eqnarray", "eqnarray*")
    private val GATHER_ENVS = setOf("gather", "gather*", "gathered")
    private val SINGLE_ENVS = setOf("equation", "equation*", "displaymath")
    private val ROW_CLOSERS = listOf("\\\\", "\\end", "\\right")
    private val MATRIX_ENVS = mapOf(
        "matrix" to ("" to ""), "smallmatrix" to ("" to ""), "pmatrix" to ("(" to ")"), "bmatrix" to ("[" to "]"), "Bmatrix" to ("{" to "}"),
        "vmatrix" to ("|" to "|"), "Vmatrix" to ("‖" to "‖"),
    )

    fun parse(src: String): Parsed {
        val p = Impl(src)
        val rows = p.table(null)
        if (p.pos < src.length) {
            p.errors.add(if (src.startsWith("\\right", p.pos)) "\\right without \\left" else if (src.startsWith("\\end", p.pos)) "\\end without \\begin" else "unbalanced }")
        }
        val root: Node = when {
            rows.size <= 1 && (rows.firstOrNull()?.size ?: 1) <= 1 -> rows.firstOrNull()?.firstOrNull() ?: Node.Row(emptyList())
            // top-level "\\" and "&": a multi-line / aligned display equation
            rows.any { it.size > 1 } -> Node.Matrix(rows, "", "", alternating(rows), pairs = true)
            else -> Node.Matrix(rows, "", "", "c")
        }
        return Parsed(root, p.errors.distinct())
    }

    private fun alternating(rows: List<List<Node>>): String = (0 until (rows.maxOfOrNull { it.size } ?: 0)).joinToString("") { if (it % 2 == 0) "r" else "l" }

    private fun row(items: List<Node>): Node = if (items.size == 1) items[0] else Node.Row(items)

    private class Impl(val s: String) {
        var pos = 0
        val errors = ArrayList<String>()

        private fun peek(): Char? = if (pos < s.length) s[pos] else null
        private fun skipSpaces() { while (pos < s.length && s[pos].isWhitespace()) pos++ }
        private fun atRowEnd(): Boolean {
            return ROW_CLOSERS.any { w -> s.startsWith(w, pos) && (w == "\\\\" || s.getOrNull(pos + w.length)?.isLetter() != true) }
        }

        /** Parses items until '}' / '&' / row end / EOF. */
        fun expr(top: Boolean = false): List<Node> {
            val out = ArrayList<Node>()
            while (true) {
                skipSpaces()
                val c = peek() ?: break
                if (c == '}' || c == '&' || atRowEnd()) break
                if (c == '^' || c == '_') { // script with no base
                    out.add(scripts(Node.Sym("")))
                    continue
                }
                out.add(scripts(atom() ?: continue))
            }
            return out
        }

        private fun scripts(base0: Node): Node {
            var base = base0
            var sub: Node? = null
            var sup: Node? = null
            while (true) {
                skipSpaces()
                val c = peek()
                if (c == '^' && sup == null) { pos++; sup = scriptArg() }
                else if (c == '_' && sub == null) { pos++; sub = scriptArg() }
                else break
            }
            base = when {
                sub != null && sup != null -> Node.SubSup(base, sub, sup)
                sup != null -> Node.Sup(base, sup)
                sub != null -> Node.Sub(base, sub)
                else -> base
            }
            return base
        }

        private fun scriptArg(): Node {
            skipSpaces()
            val c = peek() ?: run { errors.add("missing script"); return Node.Sym("") }
            if (c == '{') return group()
            if (c.isDigit()) { pos++; return Node.Sym(c.toString()) } // TeX: only a single digit
            return atom() ?: Node.Sym("")
        }

        private fun group(): Node {
            if (peek() != '{') return atom() ?: Node.Sym("")
            pos++
            val items = expr()
            if (peek() == '}') pos++ else errors.add("missing }")
            return row(items)
        }

        private fun atom(): Node? {
            skipSpaces()
            val c = peek() ?: return null
            when {
                c == '{' -> return group()
                c == '\\' -> return command()
                c.isDigit() || (c == '.' && pos + 1 < s.length && s[pos + 1].isDigit()) -> {
                    val st = pos
                    while (pos < s.length && (s[pos].isDigit() || s[pos] == '.' && pos + 1 < s.length && s[pos + 1].isDigit())) pos++
                    return Node.Sym(s.substring(st, pos), upright = true)
                }
                c.isLetter() -> { pos++; return Node.Sym(c.toString()) }
                c == '-' -> { pos++; return Node.Sym("−", upright = true) }
                c == '\'' -> { pos++; return Node.Sym("′", upright = true) }
                c == '~' -> { pos++; return Node.Sym(" ") }
                c == '$' -> { pos++; return null }
                else -> { pos++; return Node.Sym(c.toString(), upright = true) }
            }
        }

        private fun readName(): String {
            val st = pos
            while (pos < s.length && s[pos].isLetter()) pos++
            return s.substring(st, pos)
        }

        private fun textArg(): String {
            skipSpaces()
            if (peek() != '{') return ""
            pos++
            val st = pos
            var depth = 1
            while (pos < s.length && depth > 0) { if (s[pos] == '{') depth++ else if (s[pos] == '}') depth--; pos++ }
            return s.substring(st, if (depth == 0) pos - 1 else pos)
        }

        private fun command(): Node? {
            pos++ // backslash
            if (pos >= s.length) { errors.add("dangling \\"); return null }
            val first = s[pos]
            if (!first.isLetter()) {
                pos++
                val n = first.toString()
                return when {
                    n in SPACES -> Node.Sym(" ")
                    n == "{" || n == "}" || n == "%" || n == "&" || n == "_" || n == "#" || n == "$" -> Node.Sym(n, upright = true)
                    n == "|" -> Node.Sym("‖", upright = true)
                    n == "\\" -> null
                    else -> { errors.add("\\$n"); Node.Sym("\\$n") }
                }
            }
            val name = readName()
            GREEK[name]?.let { return Node.Sym(it) }
            SYMBOLS[name]?.let { return Node.Sym(it, upright = true) }
            BIGOPS[name]?.let { return Node.Sym(it, upright = true) }
            if (name in FUNCTIONS) return Node.Sym(name, upright = true)
            if (name in SPACES) return Node.Sym(" ")
            when (name) {
                "frac", "dfrac", "tfrac" -> { skipSpaces(); val n = group(); skipSpaces(); val d = group(); return Node.Frac(n, d) }
                "sqrt" -> {
                    skipSpaces()
                    var index: Node? = null
                    if (peek() == '[') {
                        pos++
                        val st = pos
                        while (pos < s.length && s[pos] != ']') pos++
                        index = parse(s.substring(st, pos)).root
                        if (pos < s.length) pos++ else errors.add("missing ]")
                    }
                    skipSpaces()
                    return Node.Sqrt(group(), index)
                }
                "text", "mathrm", "textrm", "operatorname", "mbox" -> return Node.Sym(textArg(), upright = true)
                "textbf", "mathbf", "boldsymbol", "bm" -> { skipSpaces(); return boldOf(group()) }
                "mathit", "mathcal", "mathscr", "mathfrak", "mathsf", "mathtt" -> { skipSpaces(); return group() }
                "mathbb" -> {
                    val t = textArg()
                    val m = t.singleOrNull()?.let { BLACKBOARD[it] }
                    if (m == null) errors.add("\\mathbb{$t}")
                    return Node.Sym(m ?: t, upright = true)
                }
                "left" -> {
                    val open = delimiter()
                    val items = expr()
                    var close = ""
                    if (s.startsWith("\\right", pos) && s.getOrNull(pos + 6)?.isLetter() != true) { pos += 6; close = delimiter() }
                    else errors.add("missing \\right")
                    return Node.Delim(open, row(items), close)
                }
                "right" -> { errors.add("\\right without \\left"); return null }
                "binom", "dbinom", "tbinom" -> { skipSpaces(); val n = group(); skipSpaces(); val k = group(); return Node.Delim("(", Node.Frac(n, k, bar = false), ")") }
                "pmod" -> { skipSpaces(); return Node.Row(listOf(Node.Sym("(mod ", upright = true), group(), Node.Sym(")", upright = true))) }
                "overline" -> { skipSpaces(); return Node.Line(group(), over = true) }
                "underline" -> { skipSpaces(); return Node.Line(group(), over = false) }
                "nonumber", "notag" -> return null
                "label" -> { textArg(); return null }
                "tag" -> return Node.Sym("(" + textArg() + ")", upright = true)
                "big", "Big", "bigg", "Bigg", "bigl", "bigr", "Bigl", "Bigr", "biggl", "biggr", "displaystyle", "textstyle", "scriptstyle", "limits", "nolimits" -> return null
                "begin" -> return environment()
                in ACCENTS.keys -> {
                    skipSpaces()
                    val arg = group()
                    val ch = (arg as? Node.Sym)?.text
                    if (ch != null && ch.length == 1) return Node.Sym(ch + ACCENTS[name])
                    errors.add("\\$name")
                    return arg
                }
            }
            errors.add("\\$name")
            return Node.Sym("\\$name")
        }

        private fun boldOf(n: Node): Node = when (n) {
            is Node.Sym -> n.copy(bold = true)
            is Node.Row -> Node.Row(n.items.map { boldOf(it) })
            else -> n
        }

        /** Reads a delimiter after \\left / \\right: a character, an escaped one (\\{ \\| \\langle …) or "." for none. */
        private fun delimiter(): String {
            skipSpaces()
            val c = peek() ?: run { errors.add("missing delimiter"); return "" }
            if (c == '.') { pos++; return "" }
            if (c == '\\') {
                val n = command()
                val t = (n as? Node.Sym)?.text ?: ""
                return t
            }
            pos++
            return c.toString()
        }

        private fun skipOptionalLength() {
            // "\\[2pt]" – a spacing hint after a line break; harmless, so it is skipped rather than rendered
            val save = pos; skipSpaces()
            if (peek() == '[') { val e = s.indexOf(']', pos); if (e > 0) { pos = e + 1; return } }
            pos = save
        }

        private fun isEmpty(n: Node) = (n is Node.Row && n.items.isEmpty()) || (n is Node.Sym && n.text.isBlank())

        /** Reads rows of cells separated by & and \\. [env] = environment name whose \\end terminates it, or null at top level. */
        fun table(env: String?): List<List<Node>> {
            val rows = ArrayList<List<Node>>()
            var cells = ArrayList<Node>()
            var closed = false
            while (true) {
                cells.add(row(expr()))
                when {
                    s.startsWith("&", pos) -> pos++
                    s.startsWith("\\\\", pos) -> { pos += 2; skipOptionalLength(); rows.add(cells); cells = ArrayList() }
                    env != null && s.startsWith("\\end", pos) && s.getOrNull(pos + 4)?.isLetter() != true -> {
                        pos += 4
                        val e = textArg()
                        if (e != env) errors.add("\\end{$e} does not match \\begin{$env}")
                        closed = true; break
                    }
                    else -> break
                }
            }
            if (env != null && !closed) errors.add("missing \\end{$env}")
            if (cells.isNotEmpty() && !(cells.size == 1 && isEmpty(cells[0]) && rows.isNotEmpty())) rows.add(cells)
            return rows
        }

        private fun environment(): Node {
            val env = textArg()
            MATRIX_ENVS[env]?.let { (open, close) -> return Node.Matrix(table(env), open, close) }
            return when (env) {
                "cases" -> Node.Matrix(table(env), "{", "", "ll")
                "array" -> {
                    val spec = textArg()
                    if (spec.any { it !in "lcr" }) errors.add("array column rules ($spec)") // vertical rules / @{} are not drawn, so do not pretend
                    Node.Matrix(table(env), "", "", spec.filter { it in "lcr" })
                }
                in ALIGN_ENVS -> { val rows = table(env); Node.Matrix(rows, "", "", alternating(rows), pairs = true) }
                in GATHER_ENVS -> Node.Matrix(table(env), "", "", "c")
                in SINGLE_ENVS -> { val rows = table(env); if (rows.size == 1 && rows[0].size == 1) rows[0][0] else Node.Matrix(rows, "", "", "c") }
                else -> { errors.add("\\begin{$env}"); table(env); Node.Sym("") }
            }
        }
    }

    // ---- linear (single-line Unicode) rendering, used for inline math, accessibility and clipboard ----

    private const val SUP_CHARS = "0123456789+-=()niabcdefghjklmoprstuvwxyz"
    private const val SUP_MAP = "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾ⁿⁱᵃᵇᶜᵈᵉᶠᵍʰʲᵏˡᵐᵒᵖʳˢᵗᵘᵛʷˣʸᶻ"
    private const val SUB_CHARS = "0123456789+-=()aehijklmnoprstuvx"
    private const val SUB_MAP = "₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎ₐₑₕᵢⱼₖₗₘₙₒₚᵣₛₜᵤᵥₓ"

    private fun script(s: String, chars: String, map: String): String? {
        val sb = StringBuilder()
        for (ch in s) {
            val i = chars.indexOf(if (ch == '−') '-' else ch)
            if (i < 0 || i >= map.length) return null
            sb.append(map[i])
        }
        return sb.toString()
    }

    fun toLinear(n: Node): String = when (n) {
        is Node.Sym -> n.text
        is Node.Row -> n.items.joinToString("") { toLinear(it) }
        is Node.Frac -> if (n.bar) "${paren(n.num)}/${paren(n.den)}" else "C(${toLinear(n.num)}, ${toLinear(n.den)})"
        is Node.Sup -> toLinear(n.base) + sup(toLinear(n.exp))
        is Node.Sub -> toLinear(n.base) + sub(toLinear(n.sub))
        is Node.SubSup -> toLinear(n.base) + sub(toLinear(n.sub)) + sup(toLinear(n.exp))
        is Node.Sqrt -> (n.index?.let { script(toLinear(it), SUP_CHARS, SUP_MAP) ?: "[${toLinear(it)}]" } ?: "") + "√" + paren(n.body)
        is Node.Matrix -> n.open + n.rows.joinToString("; ") { r -> r.joinToString(if (n.pairs) "" else " ") { toLinear(it) } } + n.close
        is Node.Delim -> n.open + toLinear(n.body) + n.close
        is Node.Line -> toLinear(n.body).map { if (it == ' ') "$it" else it + (if (n.over) "\u0305" else "\u0332") }.joinToString("")
    }

    private fun sup(s: String) = script(s, SUP_CHARS, SUP_MAP) ?: "^($s)"
    private fun sub(s: String) = script(s, SUB_CHARS, SUB_MAP) ?: "_($s)"
    private fun paren(n: Node): String {
        val t = toLinear(n)
        return if (n is Node.Sym || t.length <= 1) t else "($t)"
    }
}
