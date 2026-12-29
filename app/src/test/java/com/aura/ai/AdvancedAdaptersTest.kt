package com.aura.ai

import com.aura.ai.data.remote.*
import com.aura.ai.domain.model.*
import kotlinx.serialization.json.*
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

/** NOTE: written against okhttp/kotlinx-serialization; NOT executed in the authoring environment (no Maven access). */
private fun base(type: ProviderType, extra: String = "", authMode: String = "default", authHeader: String = "") =
    ProviderConfig("id", "p", type, "https://example.test/v1", "sk-test-123456", "m1", authMode = authMode, authHeader = authHeader, extra = extra)

private fun bodyText(r: okhttp3.Request): String { val b = Buffer(); r.body!!.writeTo(b); return b.readUtf8() }
private val req = ChatRequest("m1", "sys", listOf(ChatTurn(ChatTurn.Role.USER, "hi")), stream = false, temperature = 0.2, maxTokens = 50)

class ResponsesAdapterTest {
    private val a = OpenAiResponsesAdapter()
    @Test fun endpointAndBody() {
        val r = a.chatRequest(base(ProviderType.OPENAI_RESPONSES), req)
        assertEquals("https://example.test/v1/responses", r.url.toString())
        val b = Json.parseToJsonElement(bodyText(r)).jsonObject
        assertEquals("sys", b["instructions"]!!.jsonPrimitive.content)
        assertEquals(50, b["max_output_tokens"]!!.jsonPrimitive.int)
    }
    @Test fun streamDelta() {
        val e = a.parseStreamData("response.output_text.delta", """{"type":"response.output_text.delta","delta":"Hi"}""")
        assertEquals(StreamEvent.Delta("Hi"), e)
    }
}

class AuthModeTest {
    private val a = OpenAiCompatAdapter()
    @Test fun none() = assertNull(a.chatRequest(base(ProviderType.OPENAI_COMPATIBLE, authMode = "none"), req).header("Authorization"))
    @Test fun customHeader() = assertEquals("sk-test-123456", a.chatRequest(base(ProviderType.OPENAI_COMPATIBLE, authMode = "header", authHeader = "x-api-key"), req).header("x-api-key"))
    @Test fun defaultBearer() = assertEquals("Bearer sk-test-123456", a.chatRequest(base(ProviderType.OPENAI_COMPATIBLE), req).header("Authorization"))
}

class CustomRestAdapterTest {
    private val a = CustomRestAdapter()
    private val conf = CustomRestConfig(endpoint = "/chat", bodyTemplate = """{"model":{{model}},"q":{{prompt}}}""", responsePath = "out.text", streamPath = "d.t").toJson()
    @Test fun rendersTemplateAndUrl() {
        val r = a.chatRequest(base(ProviderType.CUSTOM, conf), req)
        assertEquals("https://example.test/v1/chat", r.url.toString())
        assertTrue(bodyText(r).contains("\"q\":\"hi\""))
    }
    @Test fun extractsReply() = assertEquals("yo", a.parseChat(base(ProviderType.CUSTOM, conf), """{"out":{"text":"yo"}}"""))
    @Test fun streamingOnlyWhenConfigured() {
        assertTrue(a.supportsStreaming(base(ProviderType.CUSTOM, conf)))
        assertFalse(a.supportsStreaming(base(ProviderType.CUSTOM, CustomRestConfig(streamPath = "").toJson())))
    }
}
