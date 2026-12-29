package com.aura.ai.data.repo

import android.content.Context
import com.aura.ai.R
import com.aura.ai.data.local.*
import com.aura.ai.data.prefs.SettingsStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AssistantRepository @Inject constructor(private val dao: AssistantDao) {
    val assistants: Flow<List<AssistantEntity>> = dao.observe()
    suspend fun get(id: String) = dao.get(id)
    suspend fun default() = dao.getDefaultAssistant()
    suspend fun save(a: AssistantEntity): String {
        val id = a.id.ifBlank { UUID.randomUUID().toString() }
        val old = dao.get(id)
        dao.upsert(a.copy(id = id, createdAt = old?.createdAt ?: System.currentTimeMillis(), builtIn = old?.builtIn ?: false, isDefault = old?.isDefault ?: a.isDefault))
        if (a.isDefault) dao.setDefault(id)
        return id
    }
    /** Built-in assistants cannot be deleted (the SQL enforces it); the default falls back to the first built-in. */
    suspend fun delete(id: String) {
        val wasDefault = dao.get(id)?.isDefault == true
        dao.deleteCustom(id)
        if (wasDefault && dao.get(id) == null) dao.all().firstOrNull { it.builtIn }?.let { dao.setDefault(it.id) }
    }
    suspend fun setDefault(id: String) = dao.setDefault(id)
}

@Singleton
class MemoryRepository @Inject constructor(private val dao: MemoryDao) {
    val memories: Flow<List<MemoryEntity>> = dao.observe()
    suspend fun add(text: String) { if (text.isNotBlank()) dao.upsert(MemoryEntity(UUID.randomUUID().toString(), text.trim(), true, System.currentTimeMillis())) }
    suspend fun update(m: MemoryEntity, text: String) = dao.upsert(m.copy(text = text.trim()))
    suspend fun setEnabled(m: MemoryEntity, v: Boolean) = dao.upsert(m.copy(enabled = v))
    suspend fun delete(id: String) = dao.delete(id)
    suspend fun clear() = dao.clear()
}

@Singleton
class PromptRepository @Inject constructor(private val dao: PromptDao) {
    val prompts: Flow<List<PromptEntity>> = dao.observe()
    suspend fun save(p: PromptEntity) = dao.upsert(p.copy(id = p.id.ifBlank { UUID.randomUUID().toString() }, createdAt = if (p.createdAt == 0L) System.currentTimeMillis() else p.createdAt))
    suspend fun toggleFavorite(p: PromptEntity) = dao.upsert(p.copy(favorite = !p.favorite))
    suspend fun delete(id: String) = dao.delete(id)
}

/** Favorites, recent use and measured latency per (provider, model). Latency is only ever a real measurement. */
@Singleton
class ModelPrefRepository @Inject constructor(private val dao: ModelPrefDao) {
    val prefs: Flow<List<ModelPrefEntity>> = dao.observeAll()
    suspend fun all() = dao.all()
    suspend fun toggleFavorite(p: String, m: String) {
        val e = dao.get(p, m) ?: ModelPrefEntity(p, m, false, 0, 0, 0)
        dao.upsert(e.copy(favorite = !e.favorite))
    }
    suspend fun recordUse(p: String, m: String, firstTokenMs: Long?) {
        val e = dao.get(p, m) ?: ModelPrefEntity(p, m, false, 0, 0, 0)
        val (avg, n) = if (firstTokenMs == null) e.avgLatencyMs to e.samples
        else ((e.avgLatencyMs * e.samples + firstTokenMs) / (e.samples + 1)) to (e.samples + 1)
        dao.upsert(e.copy(lastUsedAt = System.currentTimeMillis(), avgLatencyMs = avg, samples = n))
    }
}

/** One-time creation of the predefined assistants and starter prompts (in the language active at first launch). */
@Singleton
class Seeder @Inject constructor(
    @ApplicationContext private val ctx: Context, private val assistants: AssistantDao, private val prompts: PromptDao, private val settings: SettingsStore,
) {
    suspend fun seedIfNeeded() {
        if (settings.settings.first().seeded) return
        val now = System.currentTimeMillis()
        // The application context may not yet follow a per-app language chosen a moment ago, so resolve it explicitly.
        val tags = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales().toLanguageTags()
        val lang = com.aura.ai.core.i18n.AppLanguages.resolve(tags, java.util.Locale.getDefault().language)
        val cfg = android.content.res.Configuration(ctx.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(lang.tag)) }
        val lctx = ctx.createConfigurationContext(cfg)
        fun a(id: String, name: Int, desc: Int, sys: Int, icon: String, def: Boolean = false, order: Long) =
            AssistantEntity("builtin_$id", lctx.getString(name), lctx.getString(desc), lctx.getString(sys), icon = icon, isDefault = def, builtIn = true, createdAt = now + order)
        assistants.insertAll(listOf(
            a("general", R.string.as_general, R.string.as_general_d, R.string.as_general_s, "sparkle", true, 0),
            a("code", R.string.as_code, R.string.as_code_d, R.string.as_code_s, "code", order = 1),
            a("writing", R.string.as_writing, R.string.as_writing_d, R.string.as_writing_s, "pen", order = 2),
            a("translator", R.string.as_translator, R.string.as_translator_d, R.string.as_translator_s, "translate", order = 3),
            a("tutor", R.string.as_tutor, R.string.as_tutor_d, R.string.as_tutor_s, "school", order = 4),
            a("research", R.string.as_research, R.string.as_research_d, R.string.as_research_s, "search", order = 5),
            a("docs", R.string.as_docs, R.string.as_docs_d, R.string.as_docs_s, "doc", order = 6),
        ))
        fun p(id: String, title: Int, cat: Int, body: Int) =
            PromptEntity("seed_$id", lctx.getString(title), "", lctx.getString(body), lctx.getString(cat), false, now)
        prompts.insertAll(listOf(
            p("summarize", R.string.pr_summarize, R.string.cat_writing, R.string.pr_summarize_b),
            p("translate", R.string.pr_translate, R.string.cat_language, R.string.pr_translate_b),
            p("explain", R.string.pr_explain, R.string.cat_learning, R.string.pr_explain_b),
            p("review", R.string.pr_review, R.string.cat_code, R.string.pr_review_b),
            p("email", R.string.pr_email, R.string.cat_writing, R.string.pr_email_b),
        ))
        settings.setSeeded()
    }
}
