package com.aura.ai.data.repo

import com.aura.ai.core.security.CryptoManager
import com.aura.ai.data.local.ProviderDao
import com.aura.ai.data.local.ProviderEntity
import com.aura.ai.domain.model.ProviderConfig
import com.aura.ai.domain.model.ProviderType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

fun parseHeaders(text: String): Map<String, String> = text.lines().mapNotNull { l ->
    val i = l.indexOf(':'); if (i <= 0) null else l.substring(0, i).trim() to l.substring(i + 1).trim()
}.toMap()

@Singleton
class ProviderRepository @Inject constructor(private val dao: ProviderDao, private val crypto: CryptoManager) {

    private fun ProviderEntity.toConfig() = ProviderConfig(
        id = id, name = name, type = ProviderType.fromId(type), baseUrl = baseUrl,
        apiKey = crypto.decrypt(apiKeyEnc), model = model, headers = parseHeaders(headers),
        timeoutSec = timeoutSec, temperature = temperature, maxTokens = maxTokens,
        enabled = enabled, isDefault = isDefault, authMode = authMode, authHeader = authHeader, extra = extra,
    )

    val providers: Flow<List<ProviderConfig>> = dao.observe().map { l -> l.map { it.toConfig() } }

    suspend fun get(id: String): ProviderConfig? = if (id.isBlank()) null else dao.get(id)?.toConfig()
    suspend fun enabled(): List<ProviderConfig> = dao.all().filter { it.enabled }.map { it.toConfig() }
    suspend fun clearAllKeys() = dao.clearAllKeys()

    /** The provider for a conversation: its own if enabled, else the default, else the first enabled. */
    suspend fun resolve(preferredId: String?): ProviderConfig? {
        val all = dao.all().filter { it.enabled }
        return (all.firstOrNull { it.id == preferredId } ?: all.firstOrNull { it.isDefault } ?: all.firstOrNull())?.toConfig()
    }

    /** Header text is kept verbatim for editing; the api key is encrypted before it touches Room. */
    suspend fun save(cfg: ProviderConfig, headersText: String): String {
        val id = cfg.id.ifBlank { UUID.randomUUID().toString() }
        val existing = dao.get(id)
        val isFirst = dao.all().isEmpty()
        dao.upsert(
            ProviderEntity(
                id = id, name = cfg.name.trim(), type = cfg.type.id, baseUrl = cfg.baseUrl.trim(),
                apiKeyEnc = crypto.encrypt(cfg.apiKey.trim()), model = cfg.model.trim(), headers = headersText,
                timeoutSec = cfg.timeoutSec, temperature = cfg.temperature, maxTokens = cfg.maxTokens,
                enabled = cfg.enabled, isDefault = existing?.isDefault ?: isFirst,
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                authMode = cfg.authMode, authHeader = cfg.authHeader.trim(), extra = cfg.extra,
            )
        )
        return id
    }

    suspend fun rawHeaders(id: String): String = dao.get(id)?.headers.orEmpty()
    suspend fun delete(id: String) {
        val wasDefault = dao.get(id)?.isDefault == true
        dao.delete(id)
        if (wasDefault) dao.all().firstOrNull()?.let { dao.setDefault(it.id) }
    }
    suspend fun duplicate(id: String) {
        val e = dao.get(id) ?: return
        dao.upsert(e.copy(id = UUID.randomUUID().toString(), name = e.name + " (copy)", isDefault = false, createdAt = System.currentTimeMillis()))
    }
    suspend fun setDefault(id: String) = dao.setDefault(id)
    suspend fun setEnabled(id: String, v: Boolean) = dao.setEnabled(id, v)
    suspend fun setModel(id: String, model: String) = dao.setModel(id, model)
}
