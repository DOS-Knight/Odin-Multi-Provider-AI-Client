package com.aura.ai.domain.model

enum class ProviderType(val id: String) {
    OPENAI_COMPATIBLE("openai_compatible"),
    ANTHROPIC("anthropic"),
    GEMINI("gemini"),
    OLLAMA("ollama"),
    OPENAI_RESPONSES("openai_responses"),
    CUSTOM("custom");

    val implemented: Boolean get() = true

    companion object {
        fun fromId(id: String): ProviderType = entries.firstOrNull { it.id == id } ?: OPENAI_COMPATIBLE
    }
}

data class ProviderConfig(
    val id: String,
    val name: String,
    val type: ProviderType,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val headers: Map<String, String> = emptyMap(),
    val timeoutSec: Int = 60,
    val temperature: Double? = null,
    val maxTokens: Int? = null,
    val enabled: Boolean = true,
    val isDefault: Boolean = false,
    /** default | none | bearer | header (see ProviderAdapter.auth) */
    val authMode: String = "default",
    val authHeader: String = "",
    /** Type-specific JSON (custom REST configuration). */
    val extra: String = "",
)

data class ImagePart(val mime: String, val base64: String)

data class ChatTurn(val role: Role, val text: String, val images: List<ImagePart> = emptyList()) {
    enum class Role(val id: String) { USER("user"), ASSISTANT("assistant"), SYSTEM("system") }
}

data class ChatRequest(
    val model: String,
    val system: String?,
    val turns: List<ChatTurn>,
    val stream: Boolean,
    val temperature: Double? = null,
    val maxTokens: Int? = null,
)

data class ModelInfo(
    val id: String,
    val name: String,
    val description: String? = null,
    val contextLength: Int? = null,
    /** USD per token as reported by the provider; null = unknown (never assume free). */
    val promptPrice: Double? = null,
    val completionPrice: Double? = null,
    val inputModalities: List<String> = emptyList(),
    val outputModalities: List<String> = emptyList(),
) {
    val pricingKnown: Boolean get() = promptPrice != null && completionPrice != null
    val isFreeConfirmed: Boolean
        get() = (promptPrice == 0.0 && completionPrice == 0.0) || id.endsWith(":free")
    /** True only if the provider explicitly listed image input. Absent list = unknown, not "no". */
    val acceptsImagesKnown: Boolean? get() =
        if (inputModalities.isEmpty()) null else inputModalities.any { it.equals("image", true) }
}

sealed interface StreamEvent {
    data class Delta(val text: String) : StreamEvent
    data object Done : StreamEvent
}
