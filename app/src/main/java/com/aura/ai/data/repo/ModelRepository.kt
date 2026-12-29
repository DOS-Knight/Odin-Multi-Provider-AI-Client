package com.aura.ai.data.repo

import com.aura.ai.data.remote.ChatClient
import com.aura.ai.domain.model.ModelInfo
import com.aura.ai.domain.model.ProviderConfig
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** In-memory model catalogue per provider (session cache; not persisted yet). */
@Singleton
class ModelRepository @Inject constructor(private val client: ChatClient) {
    private val cache = ConcurrentHashMap<String, List<ModelInfo>>()

    fun cached(providerId: String): List<ModelInfo>? = cache[providerId]

    suspend fun refresh(cfg: ProviderConfig): List<ModelInfo> =
        client.listModels(cfg).sortedBy { it.id.lowercase() }.also { cache[cfg.id] = it }

    /** Info for one model, loading the catalogue once if needed. Failures return null (=> pricing unknown). */
    suspend fun info(cfg: ProviderConfig, modelId: String): ModelInfo? {
        val list = cache[cfg.id] ?: runCatching { refresh(cfg) }.getOrNull()
        return list?.firstOrNull { it.id == modelId }
    }
}
