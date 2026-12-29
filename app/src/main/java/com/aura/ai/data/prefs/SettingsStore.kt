package com.aura.ai.data.prefs

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.aura.ai.domain.model.CostPref
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** A corrupted preferences file is replaced by defaults instead of crashing every read (settings only; chats live in Room). */
private val Context.ds by preferencesDataStore("aura_settings", corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() })

enum class ThemeMode { SYSTEM, DARK, LIGHT }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accent: String = "violet",
    val reduceMotion: Boolean = false,
    val freeOnly: Boolean = false,
    val fontScale: Float = 1f,
    val lineSpacing: Float = 1f,
    val lastConversationId: String? = null,
    val onboardingDone: Boolean = false,
    /** False until the first-launch language screen was confirmed. Existing installs (onboarding already done) count as chosen. */
    val languageChosen: Boolean = false,
    val seeded: Boolean = false,
    val autoModel: Boolean = false,
    val costPref: CostPref = CostPref.BALANCED,
    val memoryEnabled: Boolean = true,
    val autoSpeak: Boolean = false,
    val ttsRate: Float = 1f,
    /** BCP-47 tag for speech recognition; "" = device default. */
    val sttLanguage: String = "",
    val transcribeProviderId: String = "",
    val transcribeModel: String = "",
)

@Singleton
class SettingsStore @Inject constructor(@ApplicationContext private val ctx: Context) {
    private object K {
        val theme = stringPreferencesKey("theme"); val accent = stringPreferencesKey("accent")
        val reduce = booleanPreferencesKey("reduce_motion"); val free = booleanPreferencesKey("free_only")
        val scale = floatPreferencesKey("font_scale"); val spacing = floatPreferencesKey("line_spacing")
        val last = stringPreferencesKey("last_conversation"); val onboarding = booleanPreferencesKey("onboarding_done")
        val seeded = booleanPreferencesKey("seeded_v1"); val langChosen = booleanPreferencesKey("language_chosen"); val auto = booleanPreferencesKey("auto_model")
        val cost = stringPreferencesKey("cost_pref"); val memory = booleanPreferencesKey("memory_enabled")
        val speak = booleanPreferencesKey("auto_speak"); val rate = floatPreferencesKey("tts_rate")
        val stt = stringPreferencesKey("stt_lang"); val tProv = stringPreferencesKey("transcribe_provider")
        val tModel = stringPreferencesKey("transcribe_model")
    }

    val settings: Flow<AppSettings> = ctx.ds.data.catch { if (it is java.io.IOException) emit(emptyPreferences()) else throw it }.map { p ->
        AppSettings(
            themeMode = runCatching { ThemeMode.valueOf(p[K.theme] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            accent = p[K.accent] ?: "violet", reduceMotion = p[K.reduce] ?: false, freeOnly = p[K.free] ?: false,
            fontScale = p[K.scale] ?: 1f, lineSpacing = p[K.spacing] ?: 1f, lastConversationId = p[K.last],
            onboardingDone = p[K.onboarding] ?: false, languageChosen = p[K.langChosen] ?: (p[K.onboarding] ?: false), seeded = p[K.seeded] ?: false, autoModel = p[K.auto] ?: false,
            costPref = runCatching { CostPref.valueOf(p[K.cost] ?: "BALANCED") }.getOrDefault(CostPref.BALANCED),
            memoryEnabled = p[K.memory] ?: true, autoSpeak = p[K.speak] ?: false, ttsRate = p[K.rate] ?: 1f,
            sttLanguage = p[K.stt] ?: "", transcribeProviderId = p[K.tProv] ?: "", transcribeModel = p[K.tModel] ?: "",
        )
    }

    suspend fun setTheme(m: ThemeMode) = ctx.ds.edit { it[K.theme] = m.name }
    suspend fun setAccent(a: String) = ctx.ds.edit { it[K.accent] = a }
    suspend fun setReduceMotion(v: Boolean) = ctx.ds.edit { it[K.reduce] = v }
    suspend fun setFreeOnly(v: Boolean) = ctx.ds.edit { it[K.free] = v }
    suspend fun setFontScale(v: Float) = ctx.ds.edit { it[K.scale] = v.coerceIn(0.85f, 1.4f) }
    suspend fun setLineSpacing(v: Float) = ctx.ds.edit { it[K.spacing] = v.coerceIn(0.9f, 1.4f) }
    suspend fun setLastConversation(id: String?) = ctx.ds.edit { if (id == null) it.remove(K.last) else it[K.last] = id }
    suspend fun setOnboardingDone() = ctx.ds.edit { it[K.onboarding] = true }
    suspend fun setLanguageChosen() = ctx.ds.edit { it[K.langChosen] = true }
    suspend fun setSeeded() = ctx.ds.edit { it[K.seeded] = true }
    suspend fun setAutoModel(v: Boolean) = ctx.ds.edit { it[K.auto] = v }
    suspend fun setCostPref(v: CostPref) = ctx.ds.edit { it[K.cost] = v.name }
    suspend fun setMemoryEnabled(v: Boolean) = ctx.ds.edit { it[K.memory] = v }
    suspend fun setAutoSpeak(v: Boolean) = ctx.ds.edit { it[K.speak] = v }
    suspend fun setTtsRate(v: Float) = ctx.ds.edit { it[K.rate] = v.coerceIn(0.5f, 2f) }
    suspend fun setSttLanguage(v: String) = ctx.ds.edit { it[K.stt] = v }
    suspend fun setTranscribe(providerId: String, model: String) = ctx.ds.edit { it[K.tProv] = providerId; it[K.tModel] = model.trim() }
}
