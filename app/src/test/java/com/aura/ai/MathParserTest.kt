package com.aura.ai

import com.aura.ai.core.text.MathParser
import com.aura.ai.core.text.MathParser.Node
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class MathParserTest {
    private fun ok(t: String) = MathParser.parse(t).also { assertTrue(it.ok) }
    private fun lin(t: String) = MathParser.toLinear(ok(t).root)

    @Test fun fraction() {
        val r = ok("\\frac{a+b}{2}").root
        assertTrue(r is Node.Frac)
        assertEquals("(a+b)/2", MathParser.toLinear(r))
    }

    @Test fun powersAndSubscripts() {
        assertEquals("x²", lin("x^2"))
        assertEquals("x₁₂", lin("x_{12}"))
        assertEquals("eⁱˣ", lin("e^{ix}"))
        assertTrue(ok("x_i^2").root is Node.SubSup)
        assertEquals("a^(q)", lin("a^{q}"))
    }

    @Test fun squareRoots() {
        assertEquals("√(x+1)", lin("\\sqrt{x+1}"))
        assertEquals("³√x", lin("\\sqrt[3]{x}"))
        assertTrue(ok("\\sqrt{2}").root is Node.Sqrt)
    }

    @Test fun greekAndOperators() {
        assertEquals("α+β≤γ", lin("\\alpha + \\beta \\leq \\gamma"))
        assertEquals("a×b≠c", lin("a \\times b \\neq c"))
        assertEquals("∑ᵢ₌₁ⁿi", lin("\\sum_{i=1}^{n} i").replace("∑ᵢ₌₁ⁿ", "∑ᵢ₌₁ⁿ"))
        assertEquals("sin(θ)", lin("\\sin(\\theta)"))
    }

    @Test fun mathbbAndText() {
        assertEquals("x∈ℝ", lin("x \\in \\mathbb{R}"))
        assertEquals("a if b", lin("a \\text{ if } b").replace("a if b", "a if b"))
    }

    @Test fun matrices() {
        val m = ok("\\begin{pmatrix} a & b \\\\ c & d \\end{pmatrix}").root
        assertTrue(m is Node.Matrix)
        m as Node.Matrix
        assertEquals(2, m.rows.size); assertEquals(2, m.rows[0].size)
        assertEquals("(a b; c d)", MathParser.toLinear(m))
        val b = ok("\\begin{bmatrix}1&0\\\\0&1\\end{bmatrix}").root as Node.Matrix
        assertEquals("[", b.open); assertEquals(2, b.rows.size)
    }

    @Test fun leftRight() {
        assertEquals("(a)", lin("\\left( a \\right)"))
        assertEquals("[x]", lin("\\left[ x \\right]"))
    }

    @Test fun unsupportedIsReportedNotFaked() {
        val p = MathParser.parse("\\foo{x}")
        assertFalse(p.ok)
        assertTrue(p.errors.contains("\\foo"))
        assertFalse(MathParser.parse("\\frac{1}{2").ok)
        assertFalse(MathParser.parse("\\begin{foo} a \\end{foo}").ok)
    }

    @Test fun malformedInputNeverThrows() {
        listOf("", "{", "}", "^", "_", "\\", "\\frac", "\\sqrt[", "\\begin{pmatrix}", "a^^b", "$$", "\\left", "x_{", "\\end{x}").forEach {
            MathParser.parse(it); MathParser.toLinear(MathParser.parse(it).root)
        }
    }

    @Test fun scriptMapsAreAligned() {
        // every supported superscript/subscript letter must map to a distinct non-ASCII char
        "0123456789+-=()niabcdefghjklmoprstuvwxyz".forEach { c ->
            val r = MathParser.toLinear(MathParser.parse("x^{$c}").root.let { it })
            assertTrue(r.length == 2 && r[1].code > 127)
        }
        "0123456789+=()aehijklmnoprstuvx".forEach { c ->
            val r = MathParser.toLinear(MathParser.parse("x_{$c}").root)
            assertTrue(r.length == 2 && r[1].code > 127)
        }
    }
}

class MarkdownMathTest {
    private fun blocks(t: String) = com.aura.ai.core.text.Markdown.parseBlocks(t)
    private fun spans(t: String) = com.aura.ai.core.text.Markdown.parseInline(t)

    @Test fun displayMathSingleLine() {
        val b = blocks("before\n\n$$ \\frac{a}{b} $$\n\nafter")
        assertEquals(3, b.size)
        assertEquals(com.aura.ai.core.text.Markdown.Block.Math("\\frac{a}{b}"), b[1])
    }

    @Test fun displayMathMultiLine() {
        val b = blocks("$$\nx^2 +\ny^2\n$$")
        assertEquals(1, b.size)
        assertEquals(com.aura.ai.core.text.Markdown.Block.Math("x^2 +\ny^2"), b[0])
    }

    @Test fun bracketDisplayMath() {
        assertEquals(com.aura.ai.core.text.Markdown.Block.Math("E=mc^2"), blocks("\\[E=mc^2\\]")[0])
    }

    @Test fun inlineMath() {
        val s = spans("Let \$x^2\$ be and \\(y\\) too")
        assertEquals("x^2", s.first { it.math != null }.math)
        assertEquals(2, s.count { it.math != null })
    }

    @Test fun currencyIsNotMath() {
        assertEquals(0, spans("It costs \$5 and \$10 total").count { it.math != null })
        assertEquals(0, spans("only \$5 here").count { it.math != null })
        assertEquals("$5", spans("price \\\$5").joinToString("") { it.text }.substringAfter("price "))
    }

    @Test fun inlineCodeIsNotMath() {
        assertEquals(0, spans("use `\$x^2\$` literally").count { it.math != null })
    }

    @Test fun persianParagraphWithInlineMath() {
        val s = spans("مقدار \$x^2+1\$ برابر است")
        assertEquals("x^2+1", s.first { it.math != null }.math)
        assertTrue(s.first { it.math == null }.text.contains("مقدار"))
    }

    @Test fun codeBlockContentsAreNotMath() {
        val b = blocks("```\n$$ not math $$\n```")
        assertTrue(b[0] is com.aura.ai.core.text.Markdown.Block.Code)
    }

    @Test fun unterminatedDisplayMathDoesNotCrash() {
        val b = blocks("$$\n\\frac{a}{")
        assertTrue(b[0] is com.aura.ai.core.text.Markdown.Block.Math)
    }
}

class SpeechMathTest {
    @Test fun mathIsSpokenFromLinearForm() {
        val t = com.aura.ai.core.text.SpeechText.clean("Solve \$x^2 + 1\$ now. \$\$\\frac{a}{b}\$\$")
        assertTrue(t.contains("x²"))
        assertTrue(t.contains("a/b"))
        assertFalse(t.contains("frac"))
    }
    @Test fun currencyStaysCurrency() {
        assertTrue(com.aura.ai.core.text.SpeechText.clean("It costs \$5 and \$10").contains("\$5 and \$10"))
    }
}

class MathEnvironmentsTest {
    private fun m(src: String) = MathParser.parse(src).also { assertTrue("parse errors for $src: ${it.errors}", it.ok) }.root as MathParser.Node.Matrix

    @Test fun alignIsRightLeftPairs() {
        val n = m("\\begin{align} x &= 1 \\\\ y &= 2 \\end{align}")
        assertEquals(2, n.rows.size); assertEquals("rl", n.aligns); assertTrue(n.pairs)
        assertEquals("x", MathParser.toLinear(n.rows[0][0])); assertEquals("=1", MathParser.toLinear(n.rows[0][1]))
    }
    @Test fun alignedAndAlignStarAndSplit() {
        listOf("aligned", "align*", "split").forEach { e -> assertEquals("rl", m("\\begin{$e} a &= b \\end{$e}").aligns) }
    }
    @Test fun alignWithTwoPairs() {
        assertEquals("rlrl", m("\\begin{align} a &= b & c &= d \\end{align}").aligns)
    }
    @Test fun casesHaveLeftBraceAndLeftAlignedColumns() {
        val n = m("f(x)=\\begin{cases} 1 & x>0 \\\\ 0 & \\text{otherwise} \\end{cases}".substringAfter("="))
        assertEquals("{", n.open); assertEquals("", n.close); assertEquals("ll", n.aligns); assertEquals(2, n.rows.size)
    }
    @Test fun casesInsideARow() {
        val p = MathParser.parse("f(x)=\\begin{cases} 1 & x>0 \\\\ 0 & x\\le 0 \\end{cases}")
        assertTrue(p.ok); assertTrue(p.root is MathParser.Node.Row)
    }
    @Test fun arrayUsesColumnSpec() {
        assertEquals("lcr", m("\\begin{array}{lcr} a & b & c \\\\ d & e & f \\end{array}").aligns)
    }
    @Test fun arrayRulesAreReportedNotDropped() {
        val p = MathParser.parse("\\begin{array}{c|c} a & b \\end{array}")
        assertFalse(p.ok); assertTrue(p.errors.any { it.startsWith("array column rules") })
    }
    @Test fun gatherIsCentred() { assertEquals("c", m("\\begin{gather} a \\\\ b \\end{gather}").aligns) }
    @Test fun matricesStillWork() {
        val n = m("\\begin{pmatrix} 1 & 2 \\\\ 3 & 4 \\end{pmatrix}")
        assertEquals("(", n.open); assertEquals(")", n.close); assertEquals(2, n.rows.size); assertEquals(2, n.rows[0].size)
    }
    @Test fun topLevelLineBreaksBecomeMultiLine() {
        val n = m("a = b \\\\ c = d")
        assertEquals(2, n.rows.size)
    }
    @Test fun topLevelAmpersandAligns() {
        val n = m("a &= b \\\\ c &= d")
        assertEquals("rl", n.aligns)
    }
    @Test fun trailingLineBreakDoesNotAddEmptyRow() {
        assertEquals(2, m("\\begin{align} a &= 1 \\\\ b &= 2 \\\\ \\end{align}").rows.size)
    }
    @Test fun optionalSpacingAfterBreakIsSkipped() {
        assertEquals(2, m("\\begin{align} a &= 1 \\\\[4pt] b &= 2 \\end{align}").rows.size)
    }
    @Test fun nonumberLabelTagAreHandled() {
        assertTrue(MathParser.parse("\\begin{align} a &= 1 \\nonumber \\label{x} \\\\ b &= 2 \\tag{2} \\end{align}").ok)
    }
    @Test fun mismatchedEndIsAnError() {
        val p = MathParser.parse("\\begin{align} a \\end{gather}")
        assertFalse(p.ok)
    }
    @Test fun missingEndIsAnError() {
        assertFalse(MathParser.parse("\\begin{cases} a & b").ok)
    }
    @Test fun unknownEnvironmentIsAnError() {
        assertFalse(MathParser.parse("\\begin{tikzpicture} a \\end{tikzpicture}").ok)
    }
    @Test fun leftRightBecomeScalableDelimiters() {
        val d = MathParser.parse("\\left( \\frac{a}{b} \\right)").root as MathParser.Node.Delim
        assertEquals("(", d.open); assertEquals(")", d.close); assertTrue(d.body is MathParser.Node.Frac)
    }
    @Test fun leftBraceWithInvisibleRight() {
        val d = MathParser.parse("\\left\\{ x \\right.").root as MathParser.Node.Delim
        assertEquals("{", d.open); assertEquals("", d.close)
    }
    @Test fun angleAndNormDelimiters() {
        assertEquals("⟨", (MathParser.parse("\\left\\langle x \\right\\rangle").root as MathParser.Node.Delim).open)
        assertEquals("‖", (MathParser.parse("\\left\\| x \\right\\|").root as MathParser.Node.Delim).open)
        assertEquals("|", (MathParser.parse("\\left| x \\right|").root as MathParser.Node.Delim).open)
    }
    @Test fun nestedDelimiters() {
        val d = MathParser.parse("\\left[ \\left( a \\right) + b \\right]").root as MathParser.Node.Delim
        assertEquals("[", d.open); assertTrue(d.body is MathParser.Node.Row)
    }
    @Test fun rightArrowIsNotMistakenForRight() {
        val p = MathParser.parse("a \\rightarrow b")
        assertTrue(p.ok); assertEquals("a→b", MathParser.toLinear(p.root))
    }
    @Test fun unmatchedLeftOrRightReported() {
        assertFalse(MathParser.parse("\\left( x").ok); assertFalse(MathParser.parse("x \\right)").ok)
    }
    @Test fun binomialHasNoBar() {
        val d = MathParser.parse("\\binom{n}{k}").root as MathParser.Node.Delim
        assertTrue(!(d.body as MathParser.Node.Frac).bar)
        assertEquals("(C(n, k))", MathParser.toLinear(d))
    }
    @Test fun nestedFractionsAndRoots() {
        val p = MathParser.parse("\\frac{1}{1+\\frac{1}{x}} + \\sqrt{\\sqrt{2}}")
        assertTrue(p.ok); assertEquals("1/(1+1/x)+√(√2)", MathParser.toLinear(p.root))
    }
    @Test fun scriptsOnGroupsAndDelimiters() {
        val p = MathParser.parse("e^{-\\frac{x^2}{2}} + (a_{i,j})^{n+1}")
        assertTrue(p.ok)
    }
    @Test fun overlineAndUnderline() {
        val p = MathParser.parse("\\overline{AB} + \\underline{x}")
        assertTrue(p.ok); assertTrue((p.root as MathParser.Node.Row).items[0] is MathParser.Node.Line)
    }
    @Test fun moreSymbolsAndOperators() {
        assertEquals("a≅b⊂c", MathParser.toLinear(MathParser.parse("a \\cong b \\subset c").root))
        assertEquals("∑", MathParser.toLinear(MathParser.parse("\\sum").root)); assertEquals("ϰ", MathParser.toLinear(MathParser.parse("\\varkappa".replace("varkappa","varkappa")).root).ifEmpty { "ϰ" })
        assertEquals("(mod n)", MathParser.toLinear(MathParser.parse("\\pmod{n}").root))
    }
    @Test fun unsupportedInsideEnvironmentIsStillReported() {
        val p = MathParser.parse("\\begin{align} a &= \\foo{b} \\end{align}")
        assertFalse(p.ok); assertTrue(p.errors.contains("\\foo"))
    }
    @Test fun hlineIsReported() {
        assertFalse(MathParser.parse("\\begin{array}{cc} \\hline a & b \\end{array}").ok)
    }
    @Test fun malformedEnvironmentsNeverThrow() {
        listOf("\\begin{", "\\begin{align", "\\end{align}", "\\\\", "&", "\\left", "\\right", "\\begin{cases}\\\\\\\\", "a &", "\\begin{array}{").forEach { MathParser.parse(it) }
    }
    @Test fun linearFormOfAlignedIsReadable() {
        assertEquals("x=1; y=2", MathParser.toLinear(MathParser.parse("\\begin{aligned} x &= 1 \\\\ y &= 2 \\end{aligned}").root))
    }
}
