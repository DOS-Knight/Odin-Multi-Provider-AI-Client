package com.aura.ai.data.remote

import com.aura.ai.core.error.AuraException
import com.aura.ai.core.error.ErrorKind
import com.aura.ai.domain.model.*
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

enum class StreamFormat { SSE, NDJSON }

/** One adapter per wire protocol. Pure request-building / parsing: no I/O, fully unit-testable. */
interface ProviderAdapter {
    val streamFormat: StreamFormat
    fun chatRequest(cfg: ProviderConfig, req: ChatRequest): Request
    fun parseChat(body: String): String
    /** null = ignorable event. Throws [AuraException] for in-stream errors. */
    fun parseStreamData(event: String?, data: String): StreamEvent?
    fun modelsRequest(cfg: ProviderConfig): Request?
    fun parseModels(body: String): List<ModelInfo>
    /** Adapters whose provider cannot stream return false; ChatClient then falls back to one non-streaming call. */
    fun supportsStreaming(cfg: ProviderConfig): Boolean = true
    /** Config-aware variants; only adapters driven by user configuration (custom REST) override them. */
    fun parseChat(cfg: ProviderConfig, body: String): String = parseChat(body)
    fun parseStreamData(cfg: ProviderConfig, event: String?, data: String): StreamEvent? = parseStreamData(event, data)
    fun streamFormatFor(cfg: ProviderConfig): StreamFormat = streamFormat
}

internal val JSON = Json { ignoreUnknownKeys = true; isLenient = true }
internal val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

internal fun JsonObject.toBody() = toString().toRequestBody(JSON_MEDIA)

internal fun Request.Builder.custom(cfg: ProviderConfig): Request.Builder {
    cfg.headers.forEach { (k, v) -> if (k.isNotBlank()) header(k.trim(), v.trim()) }
    return this
}

/** Credential header. authMode: default = adapter default, none = send no credential, bearer, header = custom header name. */
internal fun Request.Builder.auth(cfg: ProviderConfig, defaultHeader: String, defaultPrefix: String): Request.Builder {
    if (cfg.apiKey.isBlank()) return this
    when (cfg.authMode) {
        "none" -> Unit
        "bearer" -> header("Authorization", "Bearer ${cfg.apiKey}")
        "header" -> header(cfg.authHeader.ifBlank { defaultHeader }, cfg.apiKey)
        else -> header(defaultHeader, defaultPrefix + cfg.apiKey)
    }
    return this
}

internal fun JsonElement?.text(): String? = when (this) {
    null, JsonNull -> null
    is JsonPrimitive -> contentOrNull
    is JsonArray -> mapNotNull { (it as? JsonObject)?.get("text").text() }.joinToString("").ifEmpty { null }
    else -> null
}

internal fun JsonElement?.errorMessage(): String? = when (this) {
    is JsonObject -> this["message"].text() ?: this["error"].errorMessage()
    is JsonPrimitive -> contentOrNull
    else -> null
}

internal fun inStreamError(root: JsonObject): AuraException? {
    val err = root["error"] ?: return null
    if (err is JsonNull) return null
    return AuraException(ErrorKind.SERVER, err.errorMessage()?.take(300))
}

internal fun mergeConsecutive(turns: List<ChatTurn>): List<ChatTurn> {
    val out = ArrayList<ChatTurn>()
    for (t in turns) {
        val last = out.lastOrNull()
        if (last != null && last.role == t.role) {
            out[out.lastIndex] = last.copy(text = (last.text + "\n\n" + t.text).trim(), images = last.images + t.images)
        } else out.add(t)
    }
    return out
}

object AdapterFactory {
    fun forType(type: ProviderType): ProviderAdapter = when (type) {
        ProviderType.OPENAI_COMPATIBLE -> OpenAiCompatAdapter()
        ProviderType.ANTHROPIC -> AnthropicAdapter()
        ProviderType.GEMINI -> GeminiAdapter()
        ProviderType.OLLAMA -> OllamaAdapter()
        ProviderType.OPENAI_RESPONSES -> OpenAiResponsesAdapter()
        ProviderType.CUSTOM -> CustomRestAdapter()
    }
}

// ───────────────────────── OpenAI-compatible Chat Completions ─────────────────────────
class OpenAiCompatAdapter : ProviderAdapter {
    override val streamFormat = StreamFormat.SSE

    override fun chatRequest(cfg: ProviderConfig, req: ChatRequest): Request {
        val messages = buildJsonArray {
            req.system?.takeIf { it.isNotBlank() }?.let {
                add(buildJsonObject { put("role", "system"); put("content", it) })
            }
            mergeConsecutive(req.turns).forEach { t ->
                add(buildJsonObject {
                    put("role", t.role.id)
                    if (t.images.isEmpty()) put("content", t.text)
                    else put("content", buildJsonArray {
                        if (t.text.isNotBlank()) add(buildJsonObject { put("type", "text"); put("text", t.text) })
                        t.images.forEach { img ->
                            add(buildJsonObject {
                                put("type", "image_url")
                                put("image_url", buildJsonObject { put("url", "data:${img.mime};base64,${img.base64}") })
                            })
                        }
                    })
                })
            }
        }
        val body = buildJsonObject {
            put("model", req.model)
            put("messages", messages)
            put("stream", req.stream)
            req.temperature?.let { put("temperature", it) }
            req.maxTokens?.let { put("max_tokens", it) }
        }
        val b = Request.Builder().url(cfg.baseUrl.trimEnd('/') + "/chat/completions")
        b.auth(cfg, "Authorization", "Bearer ")
        return b.custom(cfg).post(body.toBody()).build()
    }

    override fun parseChat(body: String): String {
        val root = JSON.parseToJsonElement(body).jsonObject
        inStreamError(root)?.let { throw it }
        return root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("message")?.jsonObject?.get("content").text().orEmpty()
    }

    override fun parseStreamData(event: String?, data: String): StreamEvent? {
        if (data.trim() == "[DONE]") return StreamEvent.Done
        val root = JSON.parseToJsonElement(data).jsonObject
        inStreamError(root)?.let { throw it }
        val delta = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("delta")?.jsonObject?.get("content").text()
        return if (delta.isNullOrEmpty()) null else StreamEvent.Delta(delta)
    }

    override fun modelsRequest(cfg: ProviderConfig): Request {
        val b = Request.Builder().url(cfg.baseUrl.trimEnd('/') + "/models").get()
        b.auth(cfg, "Authorization", "Bearer ")
        return b.custom(cfg).build()
    }

    override fun parseModels(body: String): List<ModelInfo> {
        val data = JSON.parseToJsonElement(body).jsonObject["data"]?.jsonArray ?: return emptyList()
        return data.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val id = o["id"].text() ?: return@mapNotNull null
            val pricing = o["pricing"] as? JsonObject
            val arch = o["architecture"] as? JsonObject
            ModelInfo(
                id = id,
                name = o["name"].text() ?: id,
                description = o["description"].text(),
                contextLength = (o["context_length"] as? JsonPrimitive)?.intOrNull,
                promptPrice = pricing?.get("prompt").text()?.toDoubleOrNull(),
                completionPrice = pricing?.get("completion").text()?.toDoubleOrNull(),
                inputModalities = (arch?.get("input_modalities") as? JsonArray)?.mapNotNull { it.text() }.orEmpty(),
                outputModalities = (arch?.get("output_modalities") as? JsonArray)?.mapNotNull { it.text() }.orEmpty(),
            )
        }
    }
}

// ───────────────────────── Anthropic Messages ─────────────────────────
class AnthropicAdapter : ProviderAdapter {
    override val streamFormat = StreamFormat.SSE

    override fun chatRequest(cfg: ProviderConfig, req: ChatRequest): Request {
        val messages = buildJsonArray {
            mergeConsecutive(req.turns.filter { it.role != ChatTurn.Role.SYSTEM }).forEach { t ->
                add(buildJsonObject {
                    put("role", t.role.id)
                    put("content", buildJsonArray {
                        t.images.forEach { img ->
                            add(buildJsonObject {
                                put("type", "image")
                                put("source", buildJsonObject {
                                    put("type", "base64"); put("media_type", img.mime); put("data", img.base64)
                                })
                            })
                        }
                        add(buildJsonObject { put("type", "text"); put("text", t.text.ifBlank { " " }) })
                    })
                })
            }
        }
        val body = buildJsonObject {
            put("model", req.model)
            put("max_tokens", req.maxTokens ?: 4096) // required by the API
            req.system?.takeIf { it.isNotBlank() }?.let { put("system", it) }
            put("messages", messages)
            put("stream", req.stream)
            req.temperature?.let { put("temperature", it) }
        }
        return Request.Builder().url(cfg.baseUrl.trimEnd('/') + "/messages")
            .auth(cfg, "x-api-key", "")
            .header("anthropic-version", "2023-06-01")
            .custom(cfg).post(body.toBody()).build()
    }

    override fun parseChat(body: String): String {
        val root = JSON.parseToJsonElement(body).jsonObject
        if (root["type"].text() == "error") throw AuraException(ErrorKind.SERVER, root["error"].errorMessage())
        return root["content"]?.jsonArray?.mapNotNull { (it as? JsonObject)?.takeIf { o -> o["type"].text() == "text" }?.get("text").text() }
            ?.joinToString("").orEmpty()
    }

    override fun parseStreamData(event: String?, data: String): StreamEvent? {
        val root = JSON.parseToJsonElement(data).jsonObject
        return when (root["type"].text() ?: event) {
            "content_block_delta" -> {
                val d = root["delta"] as? JsonObject
                if (d?.get("type").text() == "text_delta") d?.get("text").text()?.takeIf { it.isNotEmpty() }?.let { StreamEvent.Delta(it) } else null
            }
            "message_stop" -> StreamEvent.Done
            "error" -> throw AuraException(ErrorKind.SERVER, root["error"].errorMessage()?.take(300))
            else -> null
        }
    }

    override fun modelsRequest(cfg: ProviderConfig): Request =
        Request.Builder().url(cfg.baseUrl.trimEnd('/') + "/models?limit=100").get()
            .auth(cfg, "x-api-key", "").header("anthropic-version", "2023-06-01").custom(cfg).build()

    override fun parseModels(body: String): List<ModelInfo> =
        JSON.parseToJsonElement(body).jsonObject["data"]?.jsonArray?.mapNotNull {
            val o = it as? JsonObject ?: return@mapNotNull null
            val id = o["id"].text() ?: return@mapNotNull null
            ModelInfo(id = id, name = o["display_name"].text() ?: id) // Anthropic lists no pricing -> unknown
        }.orEmpty()
}

// ───────────────────────── Google Gemini ─────────────────────────
class GeminiAdapter : ProviderAdapter {
    override val streamFormat = StreamFormat.SSE

    override fun chatRequest(cfg: ProviderConfig, req: ChatRequest): Request {
        val contents = buildJsonArray {
            mergeConsecutive(req.turns.filter { it.role != ChatTurn.Role.SYSTEM }).forEach { t ->
                add(buildJsonObject {
                    put("role", if (t.role == ChatTurn.Role.ASSISTANT) "model" else "user")
                    put("parts", buildJsonArray {
                        t.images.forEach { img ->
                            add(buildJsonObject {
                                put("inlineData", buildJsonObject { put("mimeType", img.mime); put("data", img.base64) })
                            })
                        }
                        add(buildJsonObject { put("text", t.text) })
                    })
                })
            }
        }
        val body = buildJsonObject {
            put("contents", contents)
            req.system?.takeIf { it.isNotBlank() }?.let {
                put("systemInstruction", buildJsonObject { put("parts", buildJsonArray { add(buildJsonObject { put("text", it) }) }) })
            }
            val gen = buildJsonObject {
                req.temperature?.let { put("temperature", it) }
                req.maxTokens?.let { put("maxOutputTokens", it) }
            }
            if (gen.isNotEmpty()) put("generationConfig", gen)
        }
        val model = req.model.removePrefix("models/")
        val url = cfg.baseUrl.trimEnd('/') + "/models/$model:" +
            if (req.stream) "streamGenerateContent?alt=sse" else "generateContent"
        return Request.Builder().url(url).auth(cfg, "x-goog-api-key", "").custom(cfg).post(body.toBody()).build()
    }

    private fun extract(root: JsonObject): String {
        inStreamError(root)?.let { throw it }
        root["promptFeedback"]?.jsonObject?.get("blockReason").text()?.let {
            throw AuraException(ErrorKind.BAD_REQUEST, "blocked: $it")
        }
        return root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray?.mapNotNull { (it as? JsonObject)?.get("text").text() }?.joinToString("").orEmpty()
    }

    override fun parseChat(body: String) = extract(JSON.parseToJsonElement(body).jsonObject)

    override fun parseStreamData(event: String?, data: String): StreamEvent? =
        extract(JSON.parseToJsonElement(data).jsonObject).takeIf { it.isNotEmpty() }?.let { StreamEvent.Delta(it) }

    override fun modelsRequest(cfg: ProviderConfig): Request =
        Request.Builder().url(cfg.baseUrl.trimEnd('/') + "/models?pageSize=200").get()
            .auth(cfg, "x-goog-api-key", "").custom(cfg).build()

    override fun parseModels(body: String): List<ModelInfo> =
        JSON.parseToJsonElement(body).jsonObject["models"]?.jsonArray?.mapNotNull {
            val o = it as? JsonObject ?: return@mapNotNull null
            val methods = (o["supportedGenerationMethods"] as? JsonArray)?.mapNotNull { m -> m.text() }.orEmpty()
            if (methods.isNotEmpty() && "generateContent" !in methods) return@mapNotNull null
            val id = o["name"].text()?.removePrefix("models/") ?: return@mapNotNull null
            ModelInfo(id = id, name = o["displayName"].text() ?: id, description = o["description"].text(),
                contextLength = (o["inputTokenLimit"] as? JsonPrimitive)?.intOrNull) // pricing not exposed -> unknown
        }.orEmpty()
}

// ───────────────────────── Ollama ─────────────────────────
class OllamaAdapter : ProviderAdapter {
    override val streamFormat = StreamFormat.NDJSON

    override fun chatRequest(cfg: ProviderConfig, req: ChatRequest): Request {
        val messages = buildJsonArray {
            req.system?.takeIf { it.isNotBlank() }?.let { add(buildJsonObject { put("role", "system"); put("content", it) }) }
            mergeConsecutive(req.turns).forEach { t ->
                add(buildJsonObject {
                    put("role", t.role.id); put("content", t.text)
                    if (t.images.isNotEmpty()) put("images", buildJsonArray { t.images.forEach { add(JsonPrimitive(it.base64)) } })
                })
            }
        }
        val body = buildJsonObject {
            put("model", req.model); put("messages", messages); put("stream", req.stream)
            val opts = buildJsonObject {
                req.temperature?.let { put("temperature", it) }
                req.maxTokens?.let { put("num_predict", it) }
            }
            if (opts.isNotEmpty()) put("options", opts)
        }
        val b = Request.Builder().url(cfg.baseUrl.trimEnd('/') + "/api/chat")
        b.auth(cfg, "Authorization", "Bearer ")
        return b.custom(cfg).post(body.toBody()).build()
    }

    override fun parseChat(body: String): String {
        val root = JSON.parseToJsonElement(body).jsonObject
        root["error"].text()?.let { throw AuraException(ErrorKind.SERVER, it.take(300)) }
        return root["message"]?.jsonObject?.get("content").text().orEmpty()
    }

    override fun parseStreamData(event: String?, data: String): StreamEvent? {
        val root = JSON.parseToJsonElement(data).jsonObject
        root["error"].text()?.let { throw AuraException(ErrorKind.SERVER, it.take(300)) }
        val text = root["message"]?.jsonObject?.get("content").text()
        if (root["done"].text() == "true") return if (text.isNullOrEmpty()) StreamEvent.Done else StreamEvent.Delta(text)
        return if (text.isNullOrEmpty()) null else StreamEvent.Delta(text)
    }

    override fun modelsRequest(cfg: ProviderConfig): Request {
        val b = Request.Builder().url(cfg.baseUrl.trimEnd('/') + "/api/tags").get()
        b.auth(cfg, "Authorization", "Bearer ")
        return b.custom(cfg).build()
    }

    override fun parseModels(body: String): List<ModelInfo> =
        JSON.parseToJsonElement(body).jsonObject["models"]?.jsonArray?.mapNotNull {
            val name = (it as? JsonObject)?.get("name").text() ?: return@mapNotNull null
            ModelInfo(id = name, name = name) // local model: free by policy, not by pricing data
        }.orEmpty()
}
