package com.aura.ai

import com.aura.ai.core.error.AuraException
import com.aura.ai.core.error.ErrorKind
import com.aura.ai.data.remote.*
import com.aura.ai.domain.model.*
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

/** NOTE: written against okhttp/kotlinx-serialization; NOT executed in the authoring environment (no Maven access). */

private fun cfg(type: ProviderType, base: String = "https://example.test/v1", key: String = "sk-test-123456") =
    ProviderConfig("id", "p", type, base, key, "m1", mapOf("X-Org" to "acme"))

private fun body(req: okhttp3.Request): JsonObject {
    val b = Buffer(); req.body!!.writeTo(b); return Json.parseToJsonElement(b.readUtf8()).jsonObject
}

private val simpleReq = ChatRequest(
    "m1", "be brief",
    listOf(ChatTurn(ChatTurn.Role.USER, "سلام"), ChatTurn(ChatTurn.Role.USER, "hi"), ChatTurn(ChatTurn.Role.ASSISTANT, "yo"), ChatTurn(ChatTurn.Role.USER, "again")),
    stream = true, temperature = 0.5, maxTokens = 100,
)

class OpenAiAdapterTest {
    private val a = OpenAiCompatAdapter()
    @Test fun requestShape() {
        val r = a.chatRequest(cfg(ProviderType.OPENAI_COMPATIBLE), simpleReq)
        assertEquals("https://example.test/v1/chat/completions", r.url.toString())
        assertEquals("Bearer sk-test-123456", r.header("Authorization"))
        assertEquals("acme", r.header("X-Org"))
        val b = body(r)
        assertEquals("system", b["messages"]!!.jsonArray[0].jsonObject["role"]!!.jsonPrimitive.content)
        assertEquals(3, b["messages"]!!.jsonArray.size - 1) // consecutive user turns merged: user, assistant, user
        assertTrue(b["stream"]!!.jsonPrimitive.boolean)
    }
    @Test fun imagesUseDataUri() {
        val req = simpleReq.copy(turns = listOf(ChatTurn(ChatTurn.Role.USER, "what?", listOf(ImagePart("image/png", "QUJD")))))
        val s = body(a.chatRequest(cfg(ProviderType.OPENAI_COMPATIBLE), req)).toString()
        assertTrue(s.contains("data:image/png;base64,QUJD"))
    }
    @Test fun parsesNonStreaming() = assertEquals("سلام", a.parseChat("""{"choices":[{"message":{"content":"سلام"}}]}"""))
    @Test fun streamDeltaAndDone() {
        assertEquals(StreamEvent.Delta("x"), a.parseStreamData(null, """{"choices":[{"delta":{"content":"x"}}]}"""))
        assertEquals(StreamEvent.Done, a.parseStreamData(null, "[DONE]"))
        assertNull(a.parseStreamData(null, """{"choices":[{"delta":{"role":"assistant"}}]}"""))
    }
    @Test fun streamErrorThrows() {
        try { a.parseStreamData(null, """{"error":{"message":"boom"}}"""); fail() } catch (e: AuraException) { assertEquals(ErrorKind.SERVER, e.kind) }
    }
    @Test fun parsesOpenRouterModelsWithPricing() {
        val m = a.parseModels("""{"data":[{"id":"a/b:free","name":"AB","context_length":8192,
            "pricing":{"prompt":"0","completion":"0"},"architecture":{"input_modalities":["text","image"],"output_modalities":["text"]}},
            {"id":"c/d","pricing":{"prompt":"0.000003","completion":"0.000015"}},{"id":"plain"}]}""")
        assertTrue(m[0].isFreeConfirmed); assertEquals(true, m[0].acceptsImagesKnown); assertEquals(8192, m[0].contextLength)
        assertFalse(m[1].isFreeConfirmed); assertTrue(m[1].pricingKnown)
        assertFalse(m[2].pricingKnown) // unknown, never assumed free
    }
}

class AnthropicAdapterTest {
    private val a = AnthropicAdapter()
    @Test fun requestShape() {
        val r = a.chatRequest(cfg(ProviderType.ANTHROPIC, "https://api.anthropic.com/v1"), simpleReq)
        assertEquals("https://api.anthropic.com/v1/messages", r.url.toString())
        assertEquals("sk-test-123456", r.header("x-api-key")); assertEquals("2023-06-01", r.header("anthropic-version"))
        assertNull(r.header("Authorization"))
        val b = body(r)
        assertEquals("be brief", b["system"]!!.jsonPrimitive.content)
        assertEquals(100, b["max_tokens"]!!.jsonPrimitive.int)
        assertEquals("user", b["messages"]!!.jsonArray[0].jsonObject["role"]!!.jsonPrimitive.content)
    }
    @Test fun maxTokensDefaultsBecauseApiRequiresIt() =
        assertTrue(body(a.chatRequest(cfg(ProviderType.ANTHROPIC), simpleReq.copy(maxTokens = null))).containsKey("max_tokens"))
    @Test fun parsesStream() {
        assertEquals(StreamEvent.Delta("hi"), a.parseStreamData("content_block_delta", """{"type":"content_block_delta","delta":{"type":"text_delta","text":"hi"}}"""))
        assertEquals(StreamEvent.Done, a.parseStreamData("message_stop", """{"type":"message_stop"}"""))
        assertNull(a.parseStreamData("ping", """{"type":"ping"}"""))
    }
    @Test fun parsesResponse() = assertEquals("ab", a.parseChat("""{"content":[{"type":"text","text":"a"},{"type":"text","text":"b"}]}"""))
}

class GeminiAdapterTest {
    private val a = GeminiAdapter()
    @Test fun urlsAndRoles() {
        val base = "https://generativelanguage.googleapis.com/v1beta"
        val s = a.chatRequest(cfg(ProviderType.GEMINI, base), simpleReq.copy(model = "models/gemini-x"))
        assertEquals("$base/models/gemini-x:streamGenerateContent?alt=sse", s.url.toString())
        assertEquals("sk-test-123456", s.header("x-goog-api-key"))
        val n = a.chatRequest(cfg(ProviderType.GEMINI, base), simpleReq.copy(stream = false))
        assertTrue(n.url.toString().endsWith("/models/m1:generateContent"))
        assertEquals("model", body(n)["contents"]!!.jsonArray[1].jsonObject["role"]!!.jsonPrimitive.content)
        assertTrue(body(n).containsKey("systemInstruction"))
    }
    @Test fun parsesAndBlocks() {
        assertEquals("ab", a.parseChat("""{"candidates":[{"content":{"parts":[{"text":"a"},{"text":"b"}]}}]}"""))
        try { a.parseChat("""{"promptFeedback":{"blockReason":"SAFETY"}}"""); fail() } catch (e: AuraException) { assertEquals(ErrorKind.BAD_REQUEST, e.kind) }
    }
    @Test fun modelsFilteredToGenerateContent() {
        val m = a.parseModels("""{"models":[{"name":"models/g1","displayName":"G1","supportedGenerationMethods":["generateContent"],"inputTokenLimit":1000},
            {"name":"models/emb","supportedGenerationMethods":["embedContent"]}]}""")
        assertEquals(listOf("g1"), m.map { it.id })
    }
}

class OllamaAdapterTest {
    private val a = OllamaAdapter()
    @Test fun requestAndNdjson() {
        val r = a.chatRequest(cfg(ProviderType.OLLAMA, "http://192.168.1.10:11434", key = ""), simpleReq)
        assertEquals("http://192.168.1.10:11434/api/chat", r.url.toString()); assertNull(r.header("Authorization"))
        assertEquals(100, body(r)["options"]!!.jsonObject["num_predict"]!!.jsonPrimitive.int)
        assertEquals(StreamEvent.Delta("a"), a.parseStreamData(null, """{"message":{"content":"a"},"done":false}"""))
        assertEquals(StreamEvent.Done, a.parseStreamData(null, """{"message":{"content":""},"done":true}"""))
    }
    @Test fun parsesTags() = assertEquals(listOf("llama3:8b"), a.parseModels("""{"models":[{"name":"llama3:8b"}]}""").map { it.id })
}

class ChatClientMockServerTest {
    private fun sse(vararg events: String) = events.joinToString("") { "data: $it\n\n" }

    @Test fun streamsOpenAiSse() = runBlocking {
        MockWebServer().use { srv ->
            srv.enqueue(MockResponse().setHeader("Content-Type", "text/event-stream").setBody(sse(
                """{"choices":[{"delta":{"content":"سلا"}}]}""", """{"choices":[{"delta":{"content":"م"}}]}""", "[DONE]")))
            val cfg = cfg(ProviderType.OPENAI_COMPATIBLE, srv.url("/v1").toString().trimEnd('/'))
            val ev = ChatClient(OkHttpClient()).stream(cfg, simpleReq).toList()
            assertEquals("سلام", ev.filterIsInstance<StreamEvent.Delta>().joinToString("") { it.text })
            assertEquals(StreamEvent.Done, ev.last())
            assertEquals("Bearer sk-test-123456", srv.takeRequest().getHeader("Authorization"))
        }
    }
    @Test fun mapsHttp401() = runBlocking {
        MockWebServer().use { srv ->
            srv.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":{"message":"bad key"}}"""))
            val cfg = cfg(ProviderType.OPENAI_COMPATIBLE, srv.url("/v1").toString().trimEnd('/'))
            try { ChatClient(OkHttpClient()).stream(cfg, simpleReq).toList(); fail() }
            catch (e: AuraException) { assertEquals(ErrorKind.AUTH, e.kind); assertEquals("bad key", e.detail) }
        }
    }
    @Test fun emptyStreamIsAnError() = runBlocking {
        MockWebServer().use { srv ->
            srv.enqueue(MockResponse().setBody(sse("[DONE]")))
            val cfg = cfg(ProviderType.OPENAI_COMPATIBLE, srv.url("/v1").toString().trimEnd('/'))
            try { ChatClient(OkHttpClient()).stream(cfg, simpleReq).toList(); fail() }
            catch (e: AuraException) { assertEquals(ErrorKind.EMPTY_RESPONSE, e.kind) }
        }
    }
}
