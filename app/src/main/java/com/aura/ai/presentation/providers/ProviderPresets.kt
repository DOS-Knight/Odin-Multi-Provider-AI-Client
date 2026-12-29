package com.aura.ai.presentation.providers

import com.aura.ai.domain.model.ProviderType

/** Endpoint presets only. Model IDs are deliberately left blank: pick from the live model list instead of guessing. */
data class ProviderPreset(val name: String, val type: ProviderType, val baseUrl: String)

val ProviderPresets = listOf(
    ProviderPreset("OpenRouter", ProviderType.OPENAI_COMPATIBLE, "https://openrouter.ai/api/v1"),
    ProviderPreset("OpenAI", ProviderType.OPENAI_COMPATIBLE, "https://api.openai.com/v1"),
    ProviderPreset("Anthropic", ProviderType.ANTHROPIC, "https://api.anthropic.com/v1"),
    ProviderPreset("Google Gemini", ProviderType.GEMINI, "https://generativelanguage.googleapis.com/v1beta"),
    ProviderPreset("Groq", ProviderType.OPENAI_COMPATIBLE, "https://api.groq.com/openai/v1"),
    ProviderPreset("DeepSeek", ProviderType.OPENAI_COMPATIBLE, "https://api.deepseek.com/v1"),
    ProviderPreset("Mistral", ProviderType.OPENAI_COMPATIBLE, "https://api.mistral.ai/v1"),
    ProviderPreset("Together AI", ProviderType.OPENAI_COMPATIBLE, "https://api.together.xyz/v1"),
    ProviderPreset("Ollama", ProviderType.OLLAMA, "http://192.168.1.10:11434"),
    ProviderPreset("LM Studio", ProviderType.OPENAI_COMPATIBLE, "http://192.168.1.10:1234/v1"),
)
