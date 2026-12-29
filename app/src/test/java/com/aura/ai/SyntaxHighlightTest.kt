package com.aura.ai

import com.aura.ai.core.text.SyntaxHighlight
import com.aura.ai.core.text.SyntaxHighlight.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyntaxHighlightTest {
    private fun kinds(lang: String, code: String) =
        SyntaxHighlight.tokenize(lang, code).map { code.substring(it.start, it.end) to it.kind }

    private fun assertCovers(lang: String, code: String) {
        val t = SyntaxHighlight.tokenize(lang, code)
        var pos = 0
        for (x in t) { assertEquals(pos, x.start); pos = x.end }
        assertEquals(code.length, pos)
    }

    @Test fun kotlinBasics() {
        val k = kinds("kotlin", "val x = \"hi\" // note\nfun Foo() = 42")
        assertTrue(k.contains("val" to Kind.KEYWORD))
        assertTrue(k.contains("\"hi\"" to Kind.STRING))
        assertTrue(k.contains("// note" to Kind.COMMENT))
        assertTrue(k.contains("Foo" to Kind.TYPE))
        assertTrue(k.contains("42" to Kind.NUMBER))
    }

    @Test fun pythonHashAndTriple() {
        val k = kinds("python", "def f(): # c\n    \"\"\"doc\nmore\"\"\"\n    return None")
        assertTrue(k.contains("# c" to Kind.COMMENT))
        assertTrue(k.contains("\"\"\"doc\nmore\"\"\"" to Kind.STRING))
        assertTrue(k.contains("def" to Kind.KEYWORD))
        assertTrue(k.contains("None" to Kind.KEYWORD))
    }

    @Test fun sqlIsCaseInsensitive() {
        val k = kinds("sql", "SELECT a FROM t -- x")
        assertTrue(k.contains("SELECT" to Kind.KEYWORD))
        assertTrue(k.contains("-- x" to Kind.COMMENT))
    }

    @Test fun jsonLiterals() {
        val k = kinds("json", "{\"a\": true, \"b\": 1.5}")
        assertTrue(k.contains("true" to Kind.KEYWORD))
        assertTrue(k.contains("1.5" to Kind.NUMBER))
        assertTrue(k.contains("\"a\"" to Kind.STRING))
    }

    @Test fun markupTagsAttrs() {
        val k = kinds("html", "<div class=\"a\">x</div><!-- c -->")
        assertTrue(k.contains("<div" to Kind.TAG))
        assertTrue(k.contains("class" to Kind.ATTR))
        assertTrue(k.contains("\"a\"" to Kind.STRING))
        assertTrue(k.contains("<!-- c -->" to Kind.COMMENT))
    }

    @Test fun neverCrashesAndAlwaysCovers() {
        val samples = listOf("", "\"unterminated", "/* open", "'''x", "<a href=\"x", "```", "a1b2 3.4.5 .5", "\u0627\u0644 text // \u0639")
        for (lang in listOf("kotlin", "python", "sql", "json", "html", "css", "weird", ""))
            for (s in samples) assertCovers(lang, s)
    }

    @Test fun commentMarkerInsideStringIsNotComment() {
        val k = kinds("js", "var u = \"http://x\"; // real")
        assertTrue(k.contains("\"http://x\"" to Kind.STRING))
        assertTrue(k.contains("// real" to Kind.COMMENT))
    }
}
