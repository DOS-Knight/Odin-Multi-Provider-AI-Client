package com.aura.ai.data.remote

import com.aura.ai.core.json.MiniJson
import com.aura.ai.domain.model.StreamEvent
import java.net.URLEncoder

/** User-defined HTTP provider. Stored as JSON in ProviderConfig.extra. */
data class CustomRestConfig(
    val method: String = "POST",
    /** Path appended to the base URL, or a full http(s) URL. */
    val endpoint: String = "",
    /** none | bearer | header | query */
    val authType: String = "bearer",
    /** Header name (authType=header) or query parameter name (authType=query). */
    val authName: String = "",
    /** JSON text with {{variables}}; see [CustomRestEngine.VARIABLES]. */
    val bodyTemplate: String = "",
    /** Path to the reply text in a non-streaming response, e.g. choices[0].message.content */
    val responsePath: String = "",
    /** Path to the text delta inside each stream event. Blank = provider does not stream. */
    val streamPath: String = "",
    /** sse | ndjson */
    val streamFormat: String = "sse",
    val doneMarker: String = "[DONE]",
    /** Path to an error message inside an error body. */
    val errorPath: String = "error.message",
) {
    fun toJson(): String = MiniJson.stringify(linkedMapOf(
        "method" to method, "endpoint" to endpoint, "authType" to authType, "authName" to authName,
        "bodyTemplate" to bodyTemplate, "responsePath" to responsePath, "streamPath" to streamPath,
        "streamFormat" to streamFormat, "doneMarker" to doneMarker, "errorPath" to errorPath,
    ))

    companion object {
        fun fromJson(s: String): CustomRestConfig {
            if (s.isBlank()) return CustomRestConfig()
            val m = runCatching { MiniJson.parse(s) as? Map<*, *> }.getOrNull() ?: return CustomRestConfig()
            fun g(k: String, d: String) = (m[k] as? String) ?: d
            return CustomRestConfig(
                g("method", "POST"), g("endpoint", ""), g("authType", "bearer"), g("authName", ""), g("bodyTemplate", ""),
                g("responsePath", ""), g("streamPath", ""), g("streamFormat", "sse"), g("doneMarker", "[DONE]"), g("errorPath", "error.message"),
            )
        }
    }
}

object CustomRestEngine {
    val VARIABLES = listOf("model", "system", "prompt", "messages_json", "messages_with_system_json", "temperature", "max_tokens", "stream")
    private val VAR = Regex("""\{\{\s*([A-Za-z_]+)\s*\}\}""")

    private fun inner(s: String) = MiniJson.quote(s).let { it.substring(1, it.length - 1) }

    /**
     * String variables (model, system, prompt) are JSON-escaped WITHOUT surrounding quotes: write "{{prompt}}" in the template.
     * messages_json / messages_with_system_json / temperature / max_tokens / stream are inserted as raw JSON.
     */
    fun renderBody(
        template: String, model: String, system: String?, turns: List<Pair<String, String>>,
        temperature: Double?, maxTokens: Int?, stream: Boolean,
    ): String = VAR.replace(template) { m ->
        when (val name = m.groupValues[1]) {
            "model" -> inner(model)
            "system" -> inner(system.orEmpty())
            "prompt" -> inner(turns.lastOrNull { it.first == "user" }?.second.orEmpty())
            "messages_json" -> MiniJson.stringify(turns.map { linkedMapOf("role" to it.first, "content" to it.second) })
            "messages_with_system_json" -> MiniJson.stringify(
                (if (system.isNullOrBlank()) emptyList() else listOf(linkedMapOf("role" to "system", "content" to system))) +
                    turns.map { linkedMapOf("role" to it.first, "content" to it.second) })
            "temperature" -> temperature?.toString() ?: "null"
            "max_tokens" -> maxTokens?.toString() ?: "null"
            "stream" -> stream.toString()
            else -> throw IllegalArgumentException("Unknown template variable {{$name}}")
        }
    }

    fun resolveUrl(baseUrl: String, cfg: CustomRestConfig, apiKey: String): String {
        var url = if (cfg.endpoint.startsWith("http://") || cfg.endpoint.startsWith("https://")) cfg.endpoint
        else baseUrl.trimEnd('/') + (if (cfg.endpoint.isBlank()) "" else "/" + cfg.endpoint.trimStart('/'))
        if (cfg.authType == "query" && apiKey.isNotBlank()) {
            url += (if (url.contains('?')) "&" else "?") + URLEncoder.encode(cfg.authName.ifBlank { "key" }, "UTF-8") + "=" + URLEncoder.encode(apiKey, "UTF-8")
        }
        return url
    }

    fun extractText(body: String, path: String): String? =
        if (path.isBlank()) body else runCatching { MiniJson.asText(MiniJson.extract(MiniJson.parse(body), path)) }.getOrNull()

    fun errorMessage(body: String, path: String): String? =
        runCatching { MiniJson.asText(MiniJson.extract(MiniJson.parse(body), path)) }.getOrNull()

    fun parseStreamData(data: String, cfg: CustomRestConfig): StreamEvent? {
        if (cfg.doneMarker.isNotBlank() && data.trim() == cfg.doneMarker.trim()) return StreamEvent.Done
        val text = extractText(data, cfg.streamPath)
        return if (text.isNullOrEmpty()) null else StreamEvent.Delta(text)
    }
}
