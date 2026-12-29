package com.aura.ai.data.remote

import com.aura.ai.core.error.AuraException
import com.aura.ai.core.error.ErrorKind
import com.aura.ai.domain.model.*
import kotlinx.serialization.json.*
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

// ───────────────────────── OpenAI Responses API ─────────────────────────
class OpenAiResponsesAdapter : ProviderAdapter {
    override val streamFormat = StreamFormat.SSE
    private val models = OpenAiCompatAdapter()

    override fun chatRequest(cfg: ProviderConfig, req: ChatRequest): Request {
        val input = buildJsonArray {
            mergeConsecutive(req.turns.filter { it.role != ChatTurn.Role.SYSTEM }).forEach { t ->
                add(buildJsonObject {
                    put("role", t.role.id)
                    put("content", buildJsonArray {
                        val textType = if (t.role == ChatTurn.Role.ASSISTANT) "output_text" else "input_text"
                        if (t.text.isNotBlank()) add(buildJsonObject { put("type", textType); put("text", t.text) })
                        t.images.forEach { img ->
                            add(buildJsonObject { put("type", "input_image"); put("image_url", "data:${img.mime};base64,${img.base64}") })
                        }
                    })
                })
            }
        }
        val body = buildJsonObject {
            put("model", req.model); put("input", input); put("stream", req.stream)
            req.system?.takeIf { it.isNotBlank() }?.let { put("instructions", it) }
            req.temperature?.let { put("temperature", it) }
            req.maxTokens?.let { put("max_output_tokens", it) }
        }
        val b = Request.Builder().url(cfg.baseUrl.trimEnd('/') + "/responses").auth(cfg, "Authorization", "Bearer ")
        return b.custom(cfg).post(body.toBody()).build()
    }

    override fun parseChat(body: String): String {
        val root = JSON.parseToJsonElement(body).jsonObject
        root["error"]?.takeIf { it !is JsonNull }?.let { throw AuraException(ErrorKind.SERVER, it.errorMessage()?.take(300)) }
        return root["output"]?.jsonArray?.mapNotNull { item ->
            val o = item as? JsonObject ?: return@mapNotNull null
            if (o["type"].text() != "message") null
            else (o["content"] as? JsonArray)?.mapNotNull { c -> (c as? JsonObject)?.takeIf { it["type"].text() == "output_text" }?.get("text").text() }?.joinToString("")
        }?.joinToString("").orEmpty()
    }

    override fun parseStreamData(event: String?, data: String): StreamEvent? {
        val root = JSON.parseToJsonElement(data).jsonObject
        return when (root["type"].text() ?: event) {
            "response.output_text.delta" -> root["delta"].text()?.takeIf { it.isNotEmpty() }?.let { StreamEvent.Delta(it) }
            "response.completed" -> StreamEvent.Done
            "response.failed" -> throw AuraException(ErrorKind.SERVER, root["response"]?.jsonObject?.get("error").errorMessage()?.take(300))
            "error" -> throw AuraException(ErrorKind.SERVER, (root["message"].text() ?: root["error"].errorMessage())?.take(300))
            else -> null
        }
    }

    override fun modelsRequest(cfg: ProviderConfig) = models.modelsRequest(cfg)
    override fun parseModels(body: String) = models.parseModels(body)
}

// ───────────────────────── Custom REST ─────────────────────────
class CustomRestAdapter : ProviderAdapter {
    override val streamFormat = StreamFormat.SSE
    private fun conf(cfg: ProviderConfig) = CustomRestConfig.fromJson(cfg.extra)

    override fun streamFormatFor(cfg: ProviderConfig) = if (conf(cfg).streamFormat == "ndjson") StreamFormat.NDJSON else StreamFormat.SSE
    override fun supportsStreaming(cfg: ProviderConfig) = conf(cfg).streamPath.isNotBlank()

    override fun chatRequest(cfg: ProviderConfig, req: ChatRequest): Request {
        val c = conf(cfg)
        if (c.endpoint.isBlank() && cfg.baseUrl.isBlank()) throw AuraException(ErrorKind.CONFIG_INVALID, "endpoint")
        val url = try { CustomRestEngine.resolveUrl(cfg.baseUrl, c, cfg.apiKey) } catch (e: Exception) { throw AuraException(ErrorKind.CONFIG_INVALID, "endpoint") }
        val b = Request.Builder().url(url)
        when (c.authType) {
            "bearer" -> if (cfg.apiKey.isNotBlank()) b.header("Authorization", "Bearer ${cfg.apiKey}")
            "header" -> if (cfg.apiKey.isNotBlank()) b.header(c.authName.ifBlank { "Authorization" }, cfg.apiKey)
        }
        b.custom(cfg)
        val method = c.method.uppercase()
        if (method == "GET") return b.get().build()
        val turns = req.turns.filter { it.role != ChatTurn.Role.SYSTEM }.map { it.role.id to it.text }
        val body = try {
            CustomRestEngine.renderBody(c.bodyTemplate.ifBlank { """{"prompt":"{{prompt}}"}""" }, req.model, req.system, turns, req.temperature, req.maxTokens, req.stream)
        } catch (e: IllegalArgumentException) { throw AuraException(ErrorKind.CONFIG_INVALID, e.message) }
        return b.method(method, body.toRequestBody(JSON_MEDIA)).build()
    }

    override fun parseChat(body: String): String = error("custom REST needs its configuration: use parseChat(cfg, body)")

    override fun parseChat(cfg: ProviderConfig, body: String): String {
        val c = conf(cfg)
        CustomRestEngine.extractText(body, c.responsePath)?.takeIf { it.isNotBlank() }?.let { return it }
        CustomRestEngine.errorMessage(body, c.errorPath)?.let { throw AuraException(ErrorKind.SERVER, it.take(300)) }
        throw AuraException(ErrorKind.EMPTY_RESPONSE, "responsePath '${c.responsePath}' matched nothing")
    }

    override fun parseStreamData(cfg: ProviderConfig, event: String?, data: String): StreamEvent? {
        val c = conf(cfg)
        CustomRestEngine.parseStreamData(data, c)?.let { return it }
        CustomRestEngine.errorMessage(data, c.errorPath)?.let { throw AuraException(ErrorKind.SERVER, it.take(300)) }
        return null
    }

    override fun parseStreamData(event: String?, data: String): StreamEvent? = error("custom REST needs its configuration: use parseStreamData(cfg, event, data)")
    override fun modelsRequest(cfg: ProviderConfig): Request? = null // no discovery endpoint for arbitrary APIs
    override fun parseModels(body: String): List<ModelInfo> = emptyList()
}
