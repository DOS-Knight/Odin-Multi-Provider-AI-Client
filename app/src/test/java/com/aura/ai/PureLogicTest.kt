package com.aura.ai

import com.aura.ai.core.error.ErrorKind
import com.aura.ai.core.error.HttpErrorMapper
import com.aura.ai.core.error.Redactor
import com.aura.ai.core.text.BidiText
import com.aura.ai.data.remote.SseParser
import com.aura.ai.domain.model.*
import org.junit.Assert.*
import org.junit.Test

class BidiTextTest {
    @Test fun persianParagraphIsRtl() = assertTrue(BidiText.isRtlParagraph("سلام دنیا"))
    @Test fun englishParagraphIsLtr() = assertFalse(BidiText.isRtlParagraph("Hello دنیا"))
    @Test fun leadingDigitsDoNotDecideDirection() = assertTrue(BidiText.isRtlParagraph("123) سلام"))
    @Test fun emptyIsLtr() = assertFalse(BidiText.isRtlParagraph(""))
    @Test fun neverReversesStrings() {
        val s = "مدل gpt-4o را انتخاب کن (۲۰۲۴)"
        assertEquals(s, BidiText.splitRuns(s).joinToString("") { it.text })
    }
    @Test fun runsSplitByScript() {
        val runs = BidiText.splitRuns("سلام Claude دنیا")
        assertEquals(listOf(true, false, true), runs.map { it.arabicScript })
    }
    @Test fun persianDigitsAreArabicScript() = assertTrue(BidiText.splitRuns("۱۲۳").single().arabicScript)
    @Test fun isolatesModelIdAndUrl() {
        val out = BidiText.isolateLtrTokens("از openai/gpt-4o:free و https://openrouter.ai/api/v1/models. استفاده کن")
        assertTrue(out.contains("\u2066openai/gpt-4o:free\u2069"))
        assertTrue(out.contains("\u2066https://openrouter.ai/api/v1/models\u2069."))
    }
    @Test fun isolatesEmail() =
        assertTrue(BidiText.isolateLtrTokens("ایمیل a.b@example.com است").contains("\u2066a.b@example.com\u2069"))
    @Test fun plainWordsUntouched() = assertEquals("سلام hello دنیا", BidiText.isolateLtrTokens("سلام hello دنیا"))
    @Test fun isolationOnlyAddsControlChars() {
        val s = "endpoint /v1/chat/completions را صدا بزن"
        val out = BidiText.isolateLtrTokens(s).replace("\u2066", "").replace("\u2069", "")
        assertEquals(s, out)
    }
}

class SseParserTest {
    private fun run(vararg lines: String): List<SseEvent2> {
        val p = SseParser(); val out = ArrayList<SseEvent2>()
        lines.forEach { l -> p.feedLine(l)?.let { out.add(SseEvent2(it.event, it.data)) } }
        p.flush()?.let { out.add(SseEvent2(it.event, it.data)) }
        return out
    }
    data class SseEvent2(val event: String?, val data: String)

    @Test fun singleEvent() = assertEquals(listOf(SseEvent2(null, "{\"a\":1}")), run("data: {\"a\":1}", ""))
    @Test fun namedEvent() = assertEquals(listOf(SseEvent2("message_stop", "{}")), run("event: message_stop", "data: {}", ""))
    @Test fun multiLineData() = assertEquals(listOf(SseEvent2(null, "a\nb")), run("data: a", "data: b", ""))
    @Test fun commentsIgnored() = assertEquals(emptyList<SseEvent2>(), run(": keep-alive", ""))
    @Test fun unterminatedEventFlushed() = assertEquals(listOf(SseEvent2(null, "x")), run("data: x"))
    @Test fun doneSentinel() = assertEquals("[DONE]", run("data: [DONE]", "").single().data)
    @Test fun persianPayloadIntact() = assertEquals("{\"t\":\"سلام\"}", run("data: {\"t\":\"سلام\"}", "").single().data)
}

class FreePolicyTest {
    private fun m(p: Double?, c: Double?, id: String = "x/y") = ModelInfo(id, id, promptPrice = p, completionPrice = c)
    @Test fun paidBlocked() = assertEquals(FreeDecision.BlockedPaid,
        FreePolicy.evaluate(ProviderType.OPENAI_COMPATIBLE, "https://openrouter.ai/api/v1", "x/y", m(0.000003, 0.000015)))
    @Test fun zeroPriceAllowed() = assertEquals(FreeDecision.Allowed,
        FreePolicy.evaluate(ProviderType.OPENAI_COMPATIBLE, "https://openrouter.ai/api/v1", "x/y", m(0.0, 0.0)))
    @Test fun unknownPricingBlocked() = assertEquals(FreeDecision.BlockedUnknown,
        FreePolicy.evaluate(ProviderType.OPENAI_COMPATIBLE, "https://api.openai.com/v1", "gpt-4o", null))
    @Test fun partialPricingIsNotFree() = assertEquals(FreeDecision.BlockedUnknown,
        FreePolicy.evaluate(ProviderType.OPENAI_COMPATIBLE, "https://a.b/v1", "m", ModelInfo("m", "m", promptPrice = 0.0)))
    @Test fun freeSuffixAllowedWhenInfoMissing() = assertEquals(FreeDecision.Allowed,
        FreePolicy.evaluate(ProviderType.OPENAI_COMPATIBLE, "https://openrouter.ai/api/v1", "meta/llama:free", null))
    @Test fun ollamaLocalAllowed() = assertEquals(FreeDecision.Allowed,
        FreePolicy.evaluate(ProviderType.OLLAMA, "http://192.168.1.5:11434", "llama3", null))
    @Test fun lanLmStudioAllowed() = assertEquals(FreeDecision.Allowed,
        FreePolicy.evaluate(ProviderType.OPENAI_COMPATIBLE, "http://10.0.2.2:1234/v1", "local", null))
    @Test fun publicHostNotLocal() = assertFalse(FreePolicy.isLocalHost("https://172.15.0.1/v1"))
}

class ErrorMappingTest {
    @Test fun unauthorized() = assertEquals(ErrorKind.AUTH, HttpErrorMapper.map(401, "{}").kind)
    @Test fun rateLimitWithRetryAfter() {
        val e = HttpErrorMapper.map(429, "{\"error\":{\"message\":\"slow down\"}}", "12")
        assertEquals(ErrorKind.RATE_LIMIT, e.kind); assertEquals(12L, e.retryAfterSec); assertEquals("slow down", e.detail)
    }
    @Test fun serverError() = assertEquals(ErrorKind.SERVER, HttpErrorMapper.map(503, null).kind)
    @Test fun notFoundIsModelNotFound() = assertEquals(ErrorKind.MODEL_NOT_FOUND, HttpErrorMapper.map(404, "").kind)
    @Test fun detailTruncated() = assertTrue(HttpErrorMapper.map(500, "z".repeat(2000)).detail!!.length <= 300)
    @Test fun redactsKeys() = assertEquals("Bearer ***", Redactor.redact("Bearer sk-secret-123", "sk-secret-123"))
    @Test fun shortSecretsNotRedacted() = assertEquals("abc", Redactor.redact("abc", "a"))
}

class MarkdownTest {
    @Test fun fencedCodeKeepsContentVerbatim() {
        val b = com.aura.ai.core.text.Markdown.parseBlocks("متن\n```kotlin\nval x = \"سلام\"\n```\nبعد")
        assertEquals(3, b.size)
        assertEquals(com.aura.ai.core.text.Markdown.Block.Code("kotlin", "val x = \"سلام\""), b[1])
    }
    @Test fun unterminatedFenceWhileStreaming() {
        val b = com.aura.ai.core.text.Markdown.parseBlocks("```py\nprint(1)")
        assertEquals(com.aura.ai.core.text.Markdown.Block.Code("py", "print(1)"), b.single())
    }
    @Test fun headingAndList() {
        val b = com.aura.ai.core.text.Markdown.parseBlocks("## عنوان\n- یک\n- two\n\n1. a\n2. b")
        assertEquals(com.aura.ai.core.text.Markdown.Block.Heading(2, "عنوان"), b[0])
        assertEquals(com.aura.ai.core.text.Markdown.Block.ListBlock(false, listOf("یک", "two")), b[1])
        assertEquals(com.aura.ai.core.text.Markdown.Block.ListBlock(true, listOf("a", "b")), b[2])
    }
    @Test fun table() {
        val b = com.aura.ai.core.text.Markdown.parseBlocks("| a | b |\n|---|---|\n| 1 | 2 |\n| 3 | 4 |")
        assertEquals(com.aura.ai.core.text.Markdown.Block.Table(listOf("a", "b"), listOf(listOf("1", "2"), listOf("3", "4"))), b.single())
    }
    @Test fun inlineStyles() {
        val s = com.aura.ai.core.text.Markdown.parseInline("**bold** و *ital* و `code` و [x](https://a.b)")
        assertTrue(s.any { it.bold && it.text == "bold" })
        assertTrue(s.any { it.italic && it.text == "ital" })
        assertTrue(s.any { it.code && it.text == "code" })
        assertTrue(s.any { it.link == "https://a.b" && it.text == "x" })
    }
    @Test fun unclosedBoldStaysPlain() =
        assertEquals("**abc", com.aura.ai.core.text.Markdown.parseInline("**abc").joinToString("") { it.text })
    @Test fun bareUrlLinkedWithoutTrailingPunctuation() {
        val s = com.aura.ai.core.text.Markdown.parseInline("see https://a.com/x.")
        assertEquals("https://a.com/x", s.first { it.link != null }.link)
    }
    @Test fun textNeverLost() {
        val src = "سلام **دنیا** و `a_b` ok"
        assertEquals("سلام دنیا و a_b ok", com.aura.ai.core.text.Markdown.parseInline(src).joinToString("") { it.text })
    }
}

class MiniJsonTest {
    @Test fun roundTripPersianAndEscapes() {
        val v = linkedMapOf("a" to "سلام \"x\"\n\t\\", "n" to listOf(1L, 2.5, true, null), "o" to linkedMapOf("k" to "v"))
        assertEquals(v, com.aura.ai.core.json.MiniJson.parse(com.aura.ai.core.json.MiniJson.stringify(v)))
        assertEquals(v, com.aura.ai.core.json.MiniJson.parse(com.aura.ai.core.json.MiniJson.stringify(v, pretty = true)))
    }
    @Test fun unicodeEscapes() = assertEquals("é😀", com.aura.ai.core.json.MiniJson.parse("\"\\u00e9\\ud83d\\ude00\""))
    @Test fun rejectsGarbage() {
        for (bad in listOf("{", "[1,]", "{\"a\":}", "nul", "\"abc", "1 2")) {
            try { com.aura.ai.core.json.MiniJson.parse(bad); throw AssertionError("accepted: $bad") } catch (e: IllegalArgumentException) { }
        }
    }
    @Test fun extractPaths() {
        val r = com.aura.ai.core.json.MiniJson.parse("""{"choices":[{"message":{"content":"hi"}},{"x":1}],"a":{"b":[10,20]}}""")
        assertEquals("hi", com.aura.ai.core.json.MiniJson.extract(r, "choices[0].message.content"))
        assertEquals(20L, com.aura.ai.core.json.MiniJson.extract(r, "$.a.b[1]"))
        assertEquals(null, com.aura.ai.core.json.MiniJson.extract(r, "choices[5].x"))
    }
    @Test fun deepNestingRejectedNotCrashing() {
        try { com.aura.ai.core.json.MiniJson.parse("[".repeat(500)); throw AssertionError("accepted") } catch (e: IllegalArgumentException) { }
    }
}

class CustomRestTest {
    private val E = com.aura.ai.data.remote.CustomRestEngine
    @Test fun rendersBodyWithEscaping() {
        val body = E.renderBody("""{"m":"{{model}}","p":"{{prompt}}","s":"{{system}}","t":{{temperature}},"n":{{max_tokens}},"h":{{messages_json}}}""",
            "mdl", "sys \"q\"", listOf("user" to "سلام\nhi"), null, 50, false)
        val m = com.aura.ai.core.json.MiniJson.parse(body) as Map<*, *>
        assertEquals("سلام\nhi", m["p"]); assertEquals("sys \"q\"", m["s"]); assertEquals(null, m["t"]); assertEquals(50L, m["n"])
        assertEquals("user", ((m["h"] as List<*>)[0] as Map<*, *>)["role"])
    }
    @Test fun unknownVariableFails() {
        try { E.renderBody("{{nope}}", "m", null, emptyList(), null, null, false); throw AssertionError() } catch (e: IllegalArgumentException) { }
    }
    @Test fun urlResolution() {
        val c = com.aura.ai.data.remote.CustomRestConfig(endpoint = "/gen", authType = "query", authName = "api_key")
        assertEquals("https://h.test/v1/gen?api_key=k%2B1", E.resolveUrl("https://h.test/v1/", c, "k+1"))
        assertEquals("https://x.test/a", E.resolveUrl("https://h.test", c.copy(endpoint = "https://x.test/a", authType = "bearer"), "k"))
    }
    @Test fun responseAndStreamExtraction() {
        assertEquals("ok", E.extractText("""{"r":{"t":"ok"}}""", "r.t"))
        val c = com.aura.ai.data.remote.CustomRestConfig(streamPath = "d.text")
        assertEquals(com.aura.ai.domain.model.StreamEvent.Delta("x"), E.parseStreamData("""{"d":{"text":"x"}}""", c))
        assertEquals(com.aura.ai.domain.model.StreamEvent.Done, E.parseStreamData("[DONE]", c))
        assertEquals(null, E.parseStreamData("""{"d":{}}""", c))
    }
    @Test fun configRoundTrip() {
        val c = com.aura.ai.data.remote.CustomRestConfig(endpoint = "x", bodyTemplate = "{\"a\":\"{{prompt}}\"}", responsePath = "a.b")
        assertEquals(c, com.aura.ai.data.remote.CustomRestConfig.fromJson(c.toJson()))
        assertEquals(com.aura.ai.data.remote.CustomRestConfig(), com.aura.ai.data.remote.CustomRestConfig.fromJson("garbage"))
    }
}
