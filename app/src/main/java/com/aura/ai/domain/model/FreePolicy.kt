package com.aura.ai.domain.model

sealed interface FreeDecision {
    data object Allowed : FreeDecision
    data object BlockedPaid : FreeDecision
    /** Pricing unknown: strict free-only mode must NOT send. */
    data object BlockedUnknown : FreeDecision
}

object FreePolicy {
    fun isLocalHost(baseUrl: String): Boolean {
        val host = baseUrl.substringAfter("://").substringBefore('/').substringBefore(':').lowercase()
        return host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2" ||
            host.startsWith("192.168.") || host.startsWith("10.") ||
            (host.startsWith("172.") && host.split('.').getOrNull(1)?.toIntOrNull() in 16..31)
    }

    fun evaluate(type: ProviderType, baseUrl: String, modelId: String, info: ModelInfo?): FreeDecision = when {
        type == ProviderType.OLLAMA || isLocalHost(baseUrl) -> FreeDecision.Allowed
        info != null && info.isFreeConfirmed -> FreeDecision.Allowed
        info != null && info.pricingKnown -> FreeDecision.BlockedPaid
        info == null && modelId.endsWith(":free") -> FreeDecision.Allowed
        else -> FreeDecision.BlockedUnknown
    }
}
