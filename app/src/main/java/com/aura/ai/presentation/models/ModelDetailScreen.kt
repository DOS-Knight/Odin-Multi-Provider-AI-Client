package com.aura.ai.presentation.models

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.aura.ai.R
import com.aura.ai.data.prefs.SettingsStore
import com.aura.ai.data.repo.ChatRepository
import com.aura.ai.data.repo.ModelPrefRepository
import com.aura.ai.data.repo.ModelRepository
import com.aura.ai.data.repo.ProviderRepository
import com.aura.ai.design.*
import com.aura.ai.domain.model.Compat
import com.aura.ai.domain.model.FreePolicy
import com.aura.ai.domain.model.ModelCompat
import com.aura.ai.domain.model.ModelInfo
import com.aura.ai.domain.model.ProviderConfig
import com.aura.ai.domain.model.ProviderType
import com.aura.ai.presentation.providers.Badge
import com.aura.ai.presentation.providers.ScreenScaffold
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ModelDetailState(val provider: ProviderConfig? = null, val info: ModelInfo? = null, val loading: Boolean = true)

@HiltViewModel
class ModelDetailViewModel @Inject constructor(
    handle: SavedStateHandle, private val providers: ProviderRepository, private val models: ModelRepository,
    private val chats: ChatRepository, private val settings: SettingsStore, private val prefRepo: ModelPrefRepository,
) : ViewModel() {
    private val providerId: String = handle["providerId"] ?: ""
    val modelId: String = handle["modelId"] ?: ""
    private val _s = MutableStateFlow(ModelDetailState()); val state: StateFlow<ModelDetailState> = _s.asStateFlow()
    val pref = prefRepo.prefs.map { l -> l.firstOrNull { it.providerId == providerId && it.modelId == modelId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    init {
        viewModelScope.launch {
            val p = providers.get(providerId)
            _s.value = ModelDetailState(p, p?.let { models.info(it, modelId) }, false)
        }
    }
    fun favorite() = viewModelScope.launch { prefRepo.toggleFavorite(providerId, modelId) }
    fun use(onDone: () -> Unit) = viewModelScope.launch {
        val convId = settings.settings.first().lastConversationId
        if (convId != null) chats.setModel(convId, providerId, modelId) else providers.setModel(providerId, modelId)
        onDone()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModelDetailScreen(onBack: () -> Unit, onUsed: () -> Unit, vm: ModelDetailViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val pref by vm.pref.collectAsStateWithLifecycle()
    val c = Aura
    ScreenScaffold(stringResource(R.string.model_details), onBack, actions = {
        AuraIconButton(if (pref?.favorite == true) Icons.Default.Star else Icons.Default.StarBorder, stringResource(R.string.favorites), vm::favorite, tint = c.accent)
    }) {
        if (s.loading) { LoadingState(Modifier.weight(1f)); return@ScreenScaffold }
        val m = s.info; val p = s.provider
        val local = p != null && (p.type == ProviderType.OLLAMA || FreePolicy.isLocalHost(p.baseUrl))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            // identity
            GlassCard(Modifier.fillMaxWidth(), strong = true, liquid = true) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(56.dp).clip(Radius.md).background(Brush.linearGradient(listOf(c.accent, c.accent2))),
                        contentAlignment = Alignment.Center,
                    ) { Text((m?.name ?: vm.modelId).trim().take(1).uppercase(), color = c.onAccent, style = MaterialTheme.typography.headlineSmall) }
                    Spacer(Modifier.width(Space.md))
                    Column(Modifier.weight(1f)) {
                        AuraText(m?.name ?: vm.modelId, style = MaterialTheme.typography.titleLarge, maxLines = 3)
                        p?.let { Text(it.name, color = c.accent, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
                    }
                }
                Spacer(Modifier.height(Space.md))
                // the identifier is a technical string: always left-to-right, monospace
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        vm.modelId, color = c.textMuted, fontFamily = CodeFamily, style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.fillMaxWidth().clip(Radius.sm).background(c.codeBg).padding(horizontal = Space.md, vertical = Space.sm),
                    )
                }
                m?.description?.takeIf { it.isNotBlank() }?.let { Spacer(Modifier.height(Space.md)); AuraText(it, style = MaterialTheme.typography.bodyMedium, color = c.textMuted) }
                Spacer(Modifier.height(Space.md))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    when {
                        m?.isFreeConfirmed == true || local -> StatusChip(stringResource(R.string.free_badge), tone = c.success)
                        m?.pricingKnown == true -> StatusChip(stringResource(R.string.paid_badge), tone = c.warning)
                        else -> StatusChip(stringResource(R.string.price_unknown), tone = c.textMuted)
                    }
                    if (local) StatusChip(stringResource(R.string.md_local), tone = c.success)
                    if (p != null && p.model == vm.modelId) StatusChip(stringResource(R.string.md_selected_now))
                }
            }
            if (p == null) ErrorBanner(stringResource(R.string.md_provider_missing))
            else if (m == null) ErrorBanner(stringResource(R.string.model_not_in_list))

            // connection / availability (stored settings only; nothing is probed here)
            if (p != null) {
                SectionTitle(R.string.md_section_status)
                GlassCard(Modifier.fillMaxWidth()) {
                    val needsKey = !local && p.authMode != "none"
                    val ready = p.enabled && (!needsKey || p.apiKey.isNotBlank())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (ready) Icons.Default.CheckCircle else Icons.Default.ErrorOutline, null, tint = if (ready) c.success else c.warning)
                        Spacer(Modifier.width(Space.sm))
                        Text(
                            stringResource(when { !p.enabled -> R.string.md_provider_disabled; needsKey && p.apiKey.isBlank() -> R.string.md_no_key; else -> R.string.md_provider_ready }),
                            color = c.text, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    Text(stringResource(R.string.md_status_note), color = c.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = Space.sm))
                }
            }

            // specifications: reported values are visibly different from unknown ones
            SectionTitle(R.string.md_section_specs)
            GlassCard(Modifier.fillMaxWidth()) {
                fun usd(v: Double) = "$" + "%.2f".format(java.util.Locale.US, v * 1_000_000)
                val per = stringResource(R.string.per_million)
                Spec(Icons.Default.Memory, R.string.context_length, m?.contextLength?.let { "%,d".format(it) })
                Spec(Icons.Default.ArrowDownward, R.string.price_input, m?.promptPrice?.let { usd(it) + " " + per })
                Spec(Icons.Default.ArrowUpward, R.string.price_output, m?.completionPrice?.let { usd(it) + " " + per })
                Spec(Icons.Default.Download, R.string.input_modalities, m?.inputModalities?.takeIf { it.isNotEmpty() }?.joinToString(", "))
                Spec(Icons.Default.Upload, R.string.output_modalities, m?.outputModalities?.takeIf { it.isNotEmpty() }?.joinToString(", "))
                pref?.takeIf { it.samples > 0 }?.let { Spec(Icons.Default.Speed, R.string.measured_latency, "${it.avgLatencyMs} ms (${it.samples})") }
            }

            SectionTitle(R.string.md_capabilities)
            GlassCard(Modifier.fillMaxWidth()) {
                val (imgText, imgTone) = when (ModelCompat.images(m)) {
                    Compat.YES -> stringResource(R.string.images_listed) to c.success
                    Compat.NO -> stringResource(R.string.images_not_supported) to c.textMuted
                    Compat.UNKNOWN -> stringResource(R.string.images_unknown) to c.textMuted
                }
                StatusChip(imgText, tone = imgTone)
            }
            Row(verticalAlignment = Alignment.Top) {
                Icon(Icons.Default.Info, null, tint = c.textMuted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(Space.sm))
                Text(stringResource(R.string.model_details_note), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
            }
            AuraButton(stringResource(R.string.use_model), { vm.use(onUsed) }, Modifier.fillMaxWidth(), enabled = p != null)
            Spacer(Modifier.height(Space.xxl))
        }
    }
}

@Composable
private fun SectionTitle(res: Int) = Text(stringResource(res).uppercase(), color = Aura.accent, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 4.dp, top = Space.xs))

/** One specification row. A reported value shows a check; a missing one shows a question mark and dimmed "Not reported". */
@Composable
private fun Spec(icon: ImageVector, label: Int, value: String?) {
    val c = Aura
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = c.textMuted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(Space.sm))
        Text(stringResource(label), Modifier.weight(1f), color = c.textMuted, style = MaterialTheme.typography.bodyMedium)
        if (value != null) {
            Text(value, color = c.text, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.width(Space.sm))
            Icon(Icons.Default.CheckCircle, stringResource(R.string.md_reported), tint = c.success, modifier = Modifier.size(16.dp))
        } else {
            Text(stringResource(R.string.not_reported), color = c.textMuted.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
            Spacer(Modifier.width(Space.sm))
            Icon(Icons.Default.HelpOutline, stringResource(R.string.not_reported), tint = c.textMuted.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
        }
    }
}
