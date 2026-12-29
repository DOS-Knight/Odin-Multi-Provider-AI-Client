@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.aura.ai.presentation.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.aura.ai.BuildConfig
import com.aura.ai.R
import com.aura.ai.core.text.BidiText
import com.aura.ai.data.prefs.AppSettings
import com.aura.ai.data.prefs.SettingsStore
import com.aura.ai.data.prefs.ThemeMode
import com.aura.ai.data.repo.ProviderRepository
import com.aura.ai.design.*
import com.aura.ai.presentation.nav.Routes
import com.aura.ai.domain.model.CostPref
import com.aura.ai.domain.model.ProviderConfig
import com.aura.ai.media.TtsController
import com.aura.ai.presentation.providers.ScreenScaffold
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val store: SettingsStore, providerRepo: ProviderRepository, private val tts: TtsController,
) : ViewModel() {
    val settings = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val providers = providerRepo.providers.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList<ProviderConfig>())
    val ttsError = tts.error
    fun theme(m: ThemeMode) = viewModelScope.launch { store.setTheme(m) }
    fun accent(a: String) = viewModelScope.launch { store.setAccent(a) }
    fun reduceMotion(v: Boolean) = viewModelScope.launch { store.setReduceMotion(v) }
    fun freeOnly(v: Boolean) = viewModelScope.launch { store.setFreeOnly(v) }
    fun fontScale(v: Float) = viewModelScope.launch { store.setFontScale(v) }
    fun lineSpacing(v: Float) = viewModelScope.launch { store.setLineSpacing(v) }
    fun autoModel(v: Boolean) = viewModelScope.launch { store.setAutoModel(v) }
    fun costPref(v: CostPref) = viewModelScope.launch { store.setCostPref(v) }
    fun memory(v: Boolean) = viewModelScope.launch { store.setMemoryEnabled(v) }
    fun autoSpeak(v: Boolean) = viewModelScope.launch { store.setAutoSpeak(v) }
    fun ttsRate(v: Float) = viewModelScope.launch { store.setTtsRate(v) }
    fun sttLanguage(v: String) = viewModelScope.launch { store.setSttLanguage(v) }
    fun transcribe(providerId: String, model: String) = viewModelScope.launch { store.setTranscribe(providerId, model) }
    fun testSpeech(sample: String, codeOmitted: String) = tts.speak("settings-test", sample, settings.value.ttsRate, codeOmitted)
    fun stopSpeech() = tts.stop()
    fun clearTtsError() = tts.clearError()
    /** "" = follow system. Persisted by AppCompat (autoStoreLocales) and recreates the activity. */
    fun language(tag: String) = AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
}

// ── Hub ────────────────────────────────────────────────────────────────
@Composable
fun SettingsHub(onBack: () -> Unit, go: (String) -> Unit) {
    data class Row4(val title: Int, val sub: Int, val route: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)
    val rows = listOf(
        Row4(R.string.appearance, R.string.appearance_sub, Routes.APPEARANCE, Icons.Default.Palette),
        Row4(R.string.typography, R.string.typography_sub, Routes.TYPO_SETTINGS, Icons.Default.TextFields),
        Row4(R.string.language, R.string.language_sub, Routes.LANGUAGE, Icons.Default.Language),
        Row4(R.string.ai, R.string.ai_sub, Routes.AI, Icons.Default.AutoAwesome),
        Row4(R.string.voice, R.string.voice_sub, Routes.VOICE, Icons.Default.RecordVoiceOver),
        Row4(R.string.data_privacy, R.string.data_sub, Routes.DATA, Icons.Default.Shield),
        Row4(R.string.about, R.string.about_sub, Routes.ABOUT, Icons.Default.Info),
    )
    ScreenScaffold(stringResource(R.string.settings), onBack) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Spacer(Modifier.height(Space.sm))
            rows.forEach { r -> NavRow(r.icon, stringResource(r.title), stringResource(r.sub), { go(r.route) }) }
            Spacer(Modifier.height(Space.xxl))
        }
    }
}

@Composable
private fun SettingsPage(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    ScreenScaffold(title, onBack) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg), content = { content(); Spacer(Modifier.height(Space.xxl)) })
    }

// ── Appearance ─────────────────────────────────────────────────────────
@Composable
fun AppearanceScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val c = Aura
    SettingsPage(stringResource(R.string.appearance), onBack) {
        SectionHeader(stringResource(R.string.theme))
        GlassCard(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                listOf(ThemeMode.SYSTEM to R.string.theme_system, ThemeMode.DARK to R.string.theme_dark, ThemeMode.LIGHT to R.string.theme_light).forEach { (m, label) ->
                    Choice(stringResource(label), s.themeMode == m, { vm.theme(m) })
                }
            }
        }
        SectionHeader(stringResource(R.string.accent))
        GlassCard(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Accent.entries.forEach { a ->
                    val name = stringResource(accentName(a))
                    Box(
                        Modifier.size(Dimens.touch).clip(CircleShape).background(Brush.linearGradient(listOf(a.primary, a.secondary)))
                            .then(if (s.accent == a.id) Modifier.border(2.dp, c.text, CircleShape) else Modifier)
                            .clickable(onClickLabel = name) { vm.accent(a.id) },
                        contentAlignment = Alignment.Center,
                    ) { if (s.accent == a.id) Icon(Icons.Default.Check, name, tint = c.onAccent) }
                }
            }
        }
        SectionHeader(stringResource(R.string.motion))
        GlassCard(Modifier.fillMaxWidth()) {
            AuraSwitchRow(stringResource(R.string.reduce_motion), stringResource(R.string.reduce_motion_sub), s.reduceMotion, vm::reduceMotion)
        }
        SectionHeader(stringResource(R.string.preview))
        GlassCard(Modifier.fillMaxWidth(), strong = true) {
            AuraText(stringResource(R.string.preview_text))
        }
    }
}

// ── Typography ─────────────────────────────────────────────────────────
@Composable
fun TypographySettingsScreen(onBack: () -> Unit, openLab: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val c = Aura
    SettingsPage(stringResource(R.string.typography), onBack) {
        SectionHeader(stringResource(R.string.font_size))
        GlassCard(Modifier.fillMaxWidth()) {
            Text("${(s.fontScale * 100).toInt()}%", color = c.textMuted, style = MaterialTheme.typography.labelSmall)
            Slider(s.fontScale, vm::fontScale, valueRange = 0.85f..1.4f, colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent))
        }
        SectionHeader(stringResource(R.string.line_spacing))
        GlassCard(Modifier.fillMaxWidth()) {
            Text("${(s.lineSpacing * 100).toInt()}%", color = c.textMuted, style = MaterialTheme.typography.labelSmall)
            Slider(s.lineSpacing, vm::lineSpacing, valueRange = 0.9f..1.4f, colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent))
        }
        SectionHeader(stringResource(R.string.preview))
        GlassCard(Modifier.fillMaxWidth(), strong = true) {
            AuraText(stringResource(R.string.preview_text_fa))
            Spacer(Modifier.height(Space.sm))
            AuraText(stringResource(R.string.preview_text_en))
        }
        SectionHeader(stringResource(R.string.typography_lab))
        GlassCard(Modifier.fillMaxWidth()) { NavRow(stringResource(R.string.typography_lab), openLab) }
        Text(stringResource(R.string.fonts_note), color = c.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = Space.md))
    }
}

// ── Language ───────────────────────────────────────────────────────────
@Composable
fun LanguageScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val langTag = AppCompatDelegate.getApplicationLocales().toLanguageTags()
    val followSystem = langTag.isEmpty()
    val current = com.aura.ai.core.i18n.AppLanguages.resolve(langTag, java.util.Locale.getDefault().language)
    SettingsPage(stringResource(R.string.language), onBack) {
        SectionHeader(stringResource(R.string.app_language))
        GlassCard(Modifier.fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Choice(stringResource(R.string.lang_system), followSystem, { vm.language("") })
            }
            Text(stringResource(R.string.language_note), color = Aura.textMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = Space.md))
        }
        Spacer(Modifier.height(Space.md))
        com.aura.ai.core.i18n.AppLanguages.all.forEach { l ->
            com.aura.ai.presentation.start.LanguageCard(l, selected = !followSystem && l.code == current.code) { vm.language(l.tag) }
            Spacer(Modifier.height(Space.sm))
        }
    }
}

// ── AI ─────────────────────────────────────────────────────────────────
@Composable
fun AiSettingsScreen(onBack: () -> Unit, go: (String) -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    SettingsPage(stringResource(R.string.ai), onBack) {
        SectionHeader(stringResource(R.string.models))
        GlassCard(Modifier.fillMaxWidth()) {
            AuraSwitchRow(stringResource(R.string.free_only), stringResource(R.string.free_only_sub), s.freeOnly, vm::freeOnly)
            AuraSwitchRow(stringResource(R.string.auto_model), stringResource(R.string.auto_model_sub), s.autoModel, vm::autoModel)
            if (s.autoModel) {
                Text(stringResource(R.string.cost_pref), color = Aura.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = Space.sm))
                Row(Modifier.padding(top = Space.xs), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Choice(stringResource(R.string.cost_cheapest), s.costPref == CostPref.CHEAPEST, { vm.costPref(CostPref.CHEAPEST) })
                    Choice(stringResource(R.string.cost_balanced), s.costPref == CostPref.BALANCED, { vm.costPref(CostPref.BALANCED) })
                    Choice(stringResource(R.string.cost_best), s.costPref == CostPref.BEST_CONTEXT, { vm.costPref(CostPref.BEST_CONTEXT) })
                }
                Text(stringResource(R.string.auto_model_note), color = Aura.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = Space.sm))
            }
        }
        SectionHeader(stringResource(R.string.memory))
        GlassCard(Modifier.fillMaxWidth()) {
            AuraSwitchRow(stringResource(R.string.memory_use), stringResource(R.string.memory_use_sub), s.memoryEnabled, vm::memory)
        }
        SectionHeader(stringResource(R.string.manage))
        GlassCard(Modifier.fillMaxWidth()) {
            NavRow(stringResource(R.string.providers)) { go(Routes.PROVIDERS) }
            NavRow(stringResource(R.string.assistants)) { go(Routes.ASSISTANTS) }
            NavRow(stringResource(R.string.prompt_library)) { go(Routes.PROMPTS) }
            NavRow(stringResource(R.string.memory)) { go(Routes.MEMORY) }
        }
    }
}

// ── Voice ──────────────────────────────────────────────────────────────
@Composable
fun VoiceSettingsScreen(onBack: () -> Unit, openRecorder: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val providers by vm.providers.collectAsStateWithLifecycle()
    val ttsErr by vm.ttsError.collectAsStateWithLifecycle()
    val omitted = stringResource(R.string.tts_code_omitted)
    val sample = stringResource(R.string.tts_sample)
    var model by remember(s.transcribeModel) { mutableStateOf(s.transcribeModel) }
    SettingsPage(stringResource(R.string.voice), onBack) {
        ttsErr?.let {
            Spacer(Modifier.height(Space.md))
            ErrorBanner(stringResource(if (it is TtsController.Error.NoEngine) R.string.tts_no_engine else R.string.tts_missing_lang), actionLabel = stringResource(R.string.dismiss), onAction = vm::clearTtsError)
        }
        SectionHeader(stringResource(R.string.speech_output))
        GlassCard(Modifier.fillMaxWidth()) {
            AuraSwitchRow(stringResource(R.string.auto_speak), stringResource(R.string.auto_speak_sub), s.autoSpeak, vm::autoSpeak)
            Text(stringResource(R.string.speech_rate) + " · ${"%.1f".format(s.ttsRate)}×", color = Aura.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = Space.sm))
            Slider(s.ttsRate, vm::ttsRate, valueRange = 0.5f..2f, colors = SliderDefaults.colors(thumbColor = Aura.accent, activeTrackColor = Aura.accent))
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                AuraGhostButton(stringResource(R.string.test_voice), { vm.testSpeech(sample, omitted) })
                AuraGhostButton(stringResource(R.string.stop_speaking), vm::stopSpeech)
            }
        }
        SectionHeader(stringResource(R.string.speech_input))
        GlassCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.stt_language), color = Aura.textMuted, style = MaterialTheme.typography.labelSmall)
            FlowRow(Modifier.padding(top = Space.xs), horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Choice(stringResource(R.string.lang_system), s.sttLanguage.isEmpty(), { vm.sttLanguage("") })
                // Recognition languages are offered by the six interface languages; whether the device's engine supports one is up to the engine.
                listOf("fa-IR" to "فارسی", "en-US" to "English", "ru-RU" to "Русский", "zh-CN" to "简体中文", "fr-FR" to "Français", "ar" to "العربية").forEach { (tag, label) ->
                    Choice(label, s.sttLanguage == tag, { vm.sttLanguage(tag) })
                }
            }
        }
        SectionHeader(stringResource(R.string.transcription))
        GlassCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.transcription_note), color = Aura.textMuted, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(Space.sm))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Choice(stringResource(R.string.none), s.transcribeProviderId.isEmpty(), { vm.transcribe("", "") ; model = "" })
                providers.filter { it.enabled }.forEach { p -> Choice(p.name, s.transcribeProviderId == p.id, { vm.transcribe(p.id, model.ifBlank { "whisper-1" }) }) }
            }
            if (s.transcribeProviderId.isNotEmpty()) {
                Spacer(Modifier.height(Space.md))
                AuraTextField(model, { model = it; vm.transcribe(s.transcribeProviderId, it) }, stringResource(R.string.transcribe_model), placeholder = "whisper-1")
            }
        }
        SectionHeader(stringResource(R.string.voice_recorder))
        GlassCard(Modifier.fillMaxWidth()) { NavRow(stringResource(R.string.voice_recorder), openRecorder) }
    }
}

// ── About ──────────────────────────────────────────────────────────────
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val c = Aura
    SettingsPage(stringResource(R.string.about), onBack) {
        Spacer(Modifier.height(Space.md))
        GlassCard(Modifier.fillMaxWidth(), strong = true, liquid = true) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                AuraLogo(size = Dimens.logoMid)
                Spacer(Modifier.height(Space.md))
                Text(stringResource(R.string.app_name), color = c.text, style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.version) + " " + BuildConfig.VERSION_NAME, color = c.accent, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(Space.sm))
                Text(stringResource(R.string.about_desc), color = c.textMuted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
        }
        Spacer(Modifier.height(Space.md))
        CreatorCard()
        SectionHeader(stringResource(R.string.about_tech))
        GlassCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.about_tech_body), color = c.textMuted, style = MaterialTheme.typography.bodyMedium)
        }
        SectionHeader(stringResource(R.string.diagnostics))
        GlassCard(Modifier.fillMaxWidth()) {
            listOf(
                stringResource(R.string.version) to BuildConfig.VERSION_NAME,
                "Android" to android.os.Build.VERSION.RELEASE + " (API ${android.os.Build.VERSION.SDK_INT})",
                stringResource(R.string.device) to android.os.Build.MODEL,
            ).forEach { (k, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(k, Modifier.weight(1f), color = c.textMuted, style = MaterialTheme.typography.bodyMedium)
                    Text(v, color = c.text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        SectionHeader(stringResource(R.string.privacy))
        GlassCard(Modifier.fillMaxWidth()) { Text(stringResource(R.string.privacy_body), color = c.textMuted, style = MaterialTheme.typography.bodyMedium) }
        SectionHeader(stringResource(R.string.about_licenses))
        GlassCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.about_licenses_note), color = c.textMuted, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(Space.sm))
            // Component and license names are identifiers, not translated; kept LTR inside RTL layouts.
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                OPEN_SOURCE.forEach { (name, license) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(name, Modifier.weight(1f), color = c.text, style = MaterialTheme.typography.bodyMedium)
                        Text(license, color = c.textMuted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        Spacer(Modifier.height(Space.lg))
        Text(
            stringResource(R.string.creator_copyright), Modifier.fillMaxWidth(), color = c.textMuted,
            style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center,
        )
    }
}

private val OPEN_SOURCE = listOf(
    "Kotlin, kotlinx.coroutines, kotlinx.serialization" to "Apache-2.0",
    "AndroidX: Compose, Room, Navigation, Lifecycle, DataStore, AppCompat" to "Apache-2.0",
    "Material Components and Material Icons" to "Apache-2.0",
    "Dagger and Hilt" to "Apache-2.0",
    "OkHttp" to "Apache-2.0",
    "PdfBox-Android" to "Apache-2.0",
    "ML Kit Text Recognition (Latin, Chinese)" to "ML Kit terms",
    "Tesseract OCR and Tesseract4Android" to "Apache-2.0",
    "Dana (font), © FontIran" to "Separate font license",
)

/**
 * Creator attribution. The wording is deliberately English in every interface language (it is a signature, not UI
 * copy), so it is pinned to left-to-right and the Latin font regardless of the app language.
 */
@Composable
private fun CreatorCard() {
    val c = Aura
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        GlassCard(Modifier.fillMaxWidth(), strong = true, liquid = true) {
            Column(Modifier.fillMaxWidth().padding(vertical = Space.md), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.creator_mark),
                    modifier = Modifier.semantics { contentDescription = "Odin" },
                    style = TextStyle(
                        brush = Brush.linearGradient(listOf(c.accent, c.accent2)), fontFamily = LatinFamily,
                        fontSize = 56.sp, fontWeight = FontWeight.Black, letterSpacing = 8.sp,
                    ),
                )
                Box(Modifier.padding(vertical = Space.sm).width(48.dp).height(2.dp).background(Brush.linearGradient(listOf(c.accent, Color.Transparent)), CircleShape))
                Text(stringResource(R.string.creator_line), color = c.text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Text(stringResource(R.string.creator_tag), color = c.textMuted, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                GitHubLink()
            }
        }
    }
}

/** A pill-shaped, clearly interactive link. The URL is never shown; it opens in the external browser. */
@Composable
private fun GitHubLink() {
    val c = Aura
    val ctx = LocalContext.current
    val label = stringResource(R.string.github_repository)
    val hint = stringResource(R.string.github_repository_desc)
    val noBrowser = stringResource(R.string.no_browser)
    Row(
        Modifier.padding(top = Space.md).clip(Radius.xl).background(c.glassStrong).border(1.dp, c.accent.copy(0.5f), Radius.xl)
            .clickable(role = Role.Button, onClickLabel = hint) {
                try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(com.aura.ai.core.net.Links.REPOSITORY)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                catch (_: android.content.ActivityNotFoundException) { android.widget.Toast.makeText(ctx, noBrowser, android.widget.Toast.LENGTH_SHORT).show() }
            }
            .heightIn(min = Dimens.touch).padding(horizontal = Space.lg).semantics(mergeDescendants = true) { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Icon(GitHubIcon, null, tint = c.accent, modifier = Modifier.size(20.dp))
        Text(label, color = c.accent, style = MaterialTheme.typography.labelLarge)
        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = c.accent.copy(alpha = 0.8f), modifier = Modifier.size(Dimens.iconCompact))
    }
}

internal fun accentName(a: Accent) = when (a) {
    Accent.VIOLET -> R.string.accent_violet; Accent.BLUE -> R.string.accent_blue; Accent.TEAL -> R.string.accent_teal
    Accent.ROSE -> R.string.accent_rose; Accent.AMBER -> R.string.accent_amber
}

@Composable
internal fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = Aura
    Box(
        Modifier.clip(Radius.xl)
            .background(if (selected) Brush.linearGradient(listOf(c.accent, c.accent2)) else Brush.linearGradient(listOf(c.glass, c.glass)))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = Dimens.touch).padding(horizontal = Space.lg),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (selected) c.onAccent else c.text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
internal fun NavRow(label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = Space.md), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = Aura.text, style = MaterialTheme.typography.titleMedium)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Aura.textMuted)
    }
}

/**
 * Typography lab: renders real sample text in each supported script with the app's actual fonts. Arabic-script runs use the
 * bundled Dana font; Latin, Cyrillic and Chinese text use system fonts (Inter and JetBrains Mono are NOT bundled). The size
 * slider here only scales this preview; the app-wide size is set on the Typography page.
 */
@Composable
fun TypographyLabScreen(onBack: () -> Unit) {
    val c = Aura
    var scale by remember { mutableStateOf(1f) }
    val dana = stringResource(R.string.lab_font_dana)
    val sys = stringResource(R.string.lab_font_system)
    // (label, sample, font note). Samples are content in their own language, not UI text.
    val samples = listOf(
        Triple(stringResource(R.string.lab_persian), "سلام! این یک متن فارسی با اعداد ۱۲۳ و علائم نگارشی است، (آزمایش) «نقل‌قول».", dana),
        Triple(stringResource(R.string.lab_english), "Hello! This is English text with numbers 123 and punctuation, (test) “quotes”.", sys),
        Triple(stringResource(R.string.lab_arabic), "مرحباً! هذا نص عربي مع الأرقام ١٢٣ وعلامات الترقيم، (اختبار) «اقتباس».", dana),
        Triple(stringResource(R.string.lab_russian), "Привет! Это русский текст с числами 123 и знаками препинания, (тест) «цитата».", sys),
        Triple(stringResource(R.string.lab_chinese), "你好！这是带有数字 123 和标点符号的中文文本，（测试）“引用”。", sys),
        Triple(stringResource(R.string.lab_mixed), "برای تنظیم مدل gpt-4o را از https://openrouter.ai/api/v1/models انتخاب کنید (۲۰۲۴).", dana),
        Triple(stringResource(R.string.lab_mixed2), "Use the مدل Claude in a ترکیبی sentence; keep user@example.com and v1.2.3 intact.", sys),
        Triple(stringResource(R.string.lab_numbers), "0123456789  ۰۱۲۳۴۵۶۷۸۹  ٠١٢٣٤٥٦٧٨٩  3.14  1,234.56  50%  +98 21 1234 5678", sys),
        Triple(stringResource(R.string.lab_endpoint), "POST /v1/chat/completions  ·  openai/gpt-4o:free  ·  http://192.168.1.10:11434/api/chat", sys),
    )
    val baseStyle = MaterialTheme.typography.bodyLarge
    fun styled() = baseStyle.copy(fontSize = baseStyle.fontSize * scale, lineHeight = baseStyle.lineHeight * scale)
    ScreenScaffold(stringResource(R.string.typography_lab), onBack) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            Text(stringResource(R.string.typo_lab_intro), color = c.textMuted, style = MaterialTheme.typography.bodyMedium)
            GlassCard(Modifier.fillMaxWidth(), strong = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.lab_size), Modifier.weight(1f), color = c.text, style = MaterialTheme.typography.titleSmall)
                    Text("${(scale * 100).toInt()}%", color = c.accent, style = MaterialTheme.typography.labelLarge)
                    if (scale != 1f) TextButton({ scale = 1f }) { Text(stringResource(R.string.lab_reset), color = c.accent) }
                }
                Slider(scale, { scale = (it * 20).toInt() / 20f }, valueRange = 0.8f..1.8f, colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent))
            }
            samples.forEach { (label, text, font) ->
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(1f), color = c.accent, style = MaterialTheme.typography.labelMedium)
                        StatusChip(if (BidiText.isRtlParagraph(text)) "RTL" else "LTR", tone = c.textMuted)
                    }
                    Spacer(Modifier.height(Space.xs))
                    AuraText(text, style = styled())
                    Text(font, color = c.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = Space.xs))
                }
            }
            // direction demonstration: the same mixed sentence laid out automatically, forced LTR and forced RTL
            GlassCard(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.lab_direction), color = c.accent, style = MaterialTheme.typography.labelMedium)
                val demo = "نسخه 2.1 از Aura منتشر شد (۱۴۰۴)."
                listOf(R.string.lab_dir_auto to TextDirection.Content, R.string.lab_dir_ltr to TextDirection.Ltr, R.string.lab_dir_rtl to TextDirection.Rtl).forEach { (l, d) ->
                    Spacer(Modifier.height(Space.sm))
                    Text(stringResource(l), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
                    Text(scriptStyled(demo), Modifier.fillMaxWidth(), color = c.text, style = styled().copy(textDirection = d))
                }
            }
            GlassCard(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.lab_code) + " · LTR", color = c.accent, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(Space.xs))
                Text(
                    "val msg = \"سلام\" // Persian inside code\nfun add(a: Int, b: Int) = a + b",
                    color = c.text, style = androidx.compose.ui.text.TextStyle(fontFamily = CodeFamily, fontSize = 13.sp * scale, textDirection = TextDirection.Ltr),
                )
                Text(stringResource(R.string.lab_font_mono), color = c.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = Space.xs))
            }
            GlassCard(Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.lab_math), color = c.accent, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(Space.xs))
                com.aura.ai.presentation.common.MarkdownView(
                    "مقدار \$x^2 + y^2 = r^2\$ را حساب کنید:\n\n\$\$x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}\$\$\n\nLet \$\\alpha_1 + \\beta^2\$\n\n\$\$\\sum_{i=1}^{n} i = \\frac{n(n+1)}{2}\$\$",
                )
            }
            Text(stringResource(R.string.fonts_note), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(Space.xxl))
        }
    }
}
