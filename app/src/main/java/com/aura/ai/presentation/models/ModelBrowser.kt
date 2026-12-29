@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.aura.ai.presentation.models

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.aura.ai.R
import com.aura.ai.core.error.AuraException
import com.aura.ai.data.prefs.SettingsStore
import com.aura.ai.data.repo.ChatRepository
import com.aura.ai.data.repo.ModelPrefRepository
import com.aura.ai.data.repo.ModelRepository
import com.aura.ai.data.repo.ProviderRepository
import com.aura.ai.design.*
import com.aura.ai.domain.model.FreePolicy
import com.aura.ai.domain.model.ModelInfo
import com.aura.ai.domain.model.ProviderConfig
import com.aura.ai.presentation.common.errorMessage
import com.aura.ai.presentation.providers.Badge
import com.aura.ai.presentation.providers.ScreenScaffold
import com.aura.ai.presentation.settings.Choice
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ModelBrowserState(
    val provider: ProviderConfig? = null, val models: List<ModelInfo> = emptyList(),
    val loading: Boolean = false, val error: AuraException? = null, val query: String = "", val done: Boolean = false,
    val freeOnly: Boolean = false, val imagesOnly: Boolean = false, val favOnly: Boolean = false, val recentOnly: Boolean = false,
)

@HiltViewModel
class ModelBrowserViewModel @Inject constructor(
    handle: SavedStateHandle, private val providers: ProviderRepository, private val modelRepo: ModelRepository,
    private val chats: ChatRepository, private val settings: SettingsStore, private val prefRepo: ModelPrefRepository,
) : ViewModel() {
    private val providerId: String = handle["providerId"] ?: ""
    private val _s = MutableStateFlow(ModelBrowserState())
    val state: StateFlow<ModelBrowserState> = _s
    val prefs = prefRepo.prefs.map { l -> l.filter { it.providerId == providerId }.associateBy { it.modelId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
    fun toggleFree() = _s.update { it.copy(freeOnly = !it.freeOnly) }
    fun toggleImages() = _s.update { it.copy(imagesOnly = !it.imagesOnly) }
    fun toggleFav() = _s.update { it.copy(favOnly = !it.favOnly) }
    fun toggleRecent() = _s.update { it.copy(recentOnly = !it.recentOnly) }
    fun favorite(modelId: String) = viewModelScope.launch { prefRepo.toggleFavorite(providerId, modelId) }

    init {
        viewModelScope.launch {
            val p = providers.get(providerId)
            _s.update { it.copy(provider = p, models = modelRepo.cached(providerId).orEmpty()) }
            if (p != null && modelRepo.cached(providerId) == null) refresh()
        }
    }

    fun setQuery(q: String) = _s.update { it.copy(query = q) }

    fun refresh() {
        val p = _s.value.provider ?: return
        _s.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val list = modelRepo.refresh(p)
                _s.update { it.copy(models = list, loading = false) }
            } catch (e: CancellationException) { throw e }
            catch (e: AuraException) { _s.update { it.copy(loading = false, error = e) } }
        }
    }

    /** Applies to the open conversation if there is one, otherwise becomes the provider's default model. */
    fun select(modelId: String) = viewModelScope.launch {
        val id = modelId.trim().ifEmpty { return@launch }
        val convId = settings.settings.first().lastConversationId
        if (convId != null) chats.setModel(convId, providerId, id) else providers.setModel(providerId, id)
        _s.update { it.copy(done = true) }
    }
}

@Composable
fun ModelBrowserScreen(onBack: () -> Unit, openDetail: (String, String) -> Unit, vm: ModelBrowserViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    var manual by remember { mutableStateOf("") }
    val c = Aura
    LaunchedEffect(s.done) { if (s.done) onBack() }
    val shown = remember(s.models, s.query, s.freeOnly, s.imagesOnly, s.favOnly, s.recentOnly, prefs, s.provider) {
        val q = s.query.trim().lowercase()
        val p = s.provider
        val local = p != null && (p.type == com.aura.ai.domain.model.ProviderType.OLLAMA || FreePolicy.isLocalHost(p.baseUrl))
        s.models.filter { m ->
            (q.isEmpty() || m.id.lowercase().contains(q) || m.name.lowercase().contains(q)) &&
                (!s.freeOnly || m.isFreeConfirmed || local) && (!s.imagesOnly || m.acceptsImagesKnown == true) &&
                (!s.favOnly || prefs[m.id]?.favorite == true) && (!s.recentOnly || (prefs[m.id]?.lastUsedAt ?: 0L) > 0L)
        }.let { l -> if (s.recentOnly) l.sortedByDescending { prefs[it.id]?.lastUsedAt ?: 0L } else l.sortedByDescending { prefs[it.id]?.favorite == true } }
    }
    ScreenScaffold(stringResource(R.string.models), onBack, actions = {
        AuraIconButton(Icons.Default.Refresh, stringResource(R.string.refresh), vm::refresh, tint = c.accent, enabled = !s.loading)
    }) {
        Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            AuraText(s.provider?.name.orEmpty(), style = MaterialTheme.typography.titleMedium, color = c.accent)
            AuraTextField(s.query, vm::setQuery, stringResource(R.string.search_models))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                AuraTextField(manual, { manual = it }, stringResource(R.string.manual_model), Modifier.weight(1f))
                AuraButton(stringResource(R.string.use_model), { vm.select(manual) }, enabled = manual.isNotBlank())
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Choice(stringResource(R.string.filter_free), s.freeOnly, vm::toggleFree)
                Choice(stringResource(R.string.filter_images), s.imagesOnly, vm::toggleImages)
                Choice(stringResource(R.string.favorites), s.favOnly, vm::toggleFav)
                Choice(stringResource(R.string.filter_recent), s.recentOnly, vm::toggleRecent)
            }
            s.error?.let { ErrorBanner(errorMessage(it.kind.name, it.detail), actionLabel = stringResource(R.string.retry), onAction = vm::refresh) }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                s.loading -> LoadingState(Modifier.align(Alignment.Center))
                shown.isEmpty() -> EmptyState(Icons.Default.SearchOff, stringResource(R.string.models), stringResource(R.string.models_empty), Modifier.align(Alignment.Center))
                else -> LazyColumn(contentPadding = PaddingValues(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    items(shown, key = { it.id }) { m ->
                        ModelRow(m, s.provider, prefs[m.id]?.favorite == true, { vm.favorite(m.id) }, { vm.select(m.id) }) { s.provider?.let { p -> openDetail(p.id, m.id) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelRow(m: ModelInfo, p: ProviderConfig?, fav: Boolean, onFav: () -> Unit, onUse: () -> Unit, onDetails: () -> Unit) {
    val c = Aura
    val local = p != null && (p.type == com.aura.ai.domain.model.ProviderType.OLLAMA || FreePolicy.isLocalHost(p.baseUrl))
    GlassCard(Modifier.fillMaxWidth(), onClick = onDetails) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AuraText(m.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1)
            AuraIconButton(if (fav) Icons.Default.Star else Icons.Default.StarBorder, stringResource(R.string.favorites), onFav, tint = if (fav) c.accent else c.textMuted, compact = true)
            AuraGhostButton(stringResource(R.string.use_model), onUse)
        }
        if (m.name != m.id) Text(m.id, color = c.textMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        m.description?.takeIf { it.isNotBlank() }?.let { AuraText(it, style = MaterialTheme.typography.bodyMedium, color = c.textMuted, maxLines = 2) }
        Spacer(Modifier.height(Space.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
            when {
                m.isFreeConfirmed || local -> StatusChip(stringResource(R.string.free_badge), tone = c.success)
                m.pricingKnown -> Badge("$" + perMillion(m.promptPrice!!) + " / $" + perMillion(m.completionPrice!!) + " " + stringResource(R.string.per_million), muted = true)
                else -> Badge(stringResource(R.string.price_unknown), muted = true)
            }
            m.contextLength?.let { Badge(stringResource(R.string.context_tokens, "%,d".format(it)), muted = true) }
            if (m.acceptsImagesKnown == true) Badge(stringResource(R.string.images_listed), muted = true)
        }
    }
}

private fun perMillion(perToken: Double): String = "%.2f".format(java.util.Locale.US, perToken * 1_000_000)
