@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.aura.ai.presentation.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.aura.ai.R
import com.aura.ai.data.local.AssistantEntity
import com.aura.ai.data.repo.AssistantRepository
import com.aura.ai.data.repo.ProviderRepository
import com.aura.ai.design.*
import com.aura.ai.domain.model.ProviderConfig
import com.aura.ai.presentation.chat.ChatViewModel
import com.aura.ai.presentation.providers.ScreenScaffold
import com.aura.ai.presentation.settings.Choice
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

val AssistantIcons: Map<String, ImageVector> = mapOf(
    "sparkle" to Icons.Default.AutoAwesome, "code" to Icons.Default.Code, "pen" to Icons.Default.Edit,
    "translate" to Icons.Default.Translate, "school" to Icons.Default.School, "search" to Icons.Default.Search, "doc" to Icons.Default.Description,
)
fun assistantIcon(name: String): ImageVector = AssistantIcons[name] ?: Icons.Default.AutoAwesome

@HiltViewModel
class AssistantsViewModel @Inject constructor(private val repo: AssistantRepository, providerRepo: ProviderRepository) : ViewModel() {
    val providerNames = providerRepo.providers.map { l -> l.associate { it.id to it.name } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap<String, String>())
    val assistants = repo.assistants.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<AssistantEntity>())
    fun setDefault(id: String) = viewModelScope.launch { repo.setDefault(id) }
    fun delete(id: String) = viewModelScope.launch { repo.delete(id) }
}

@Composable
fun AssistantsScreen(onBack: () -> Unit, edit: (String) -> Unit, chat: ChatViewModel, onStarted: () -> Unit, vm: AssistantsViewModel = hiltViewModel()) {
    val list by vm.assistants.collectAsStateWithLifecycle()
    val names by vm.providerNames.collectAsStateWithLifecycle()
    val c = Aura
    var deleting by remember { mutableStateOf<AssistantEntity?>(null) }
    val builtIn = list.filter { it.builtIn }; val custom = list.filterNot { it.builtIn }
    ScreenScaffold(stringResource(R.string.assistants), onBack, actions = {
        AuraIconButton(Icons.Default.Add, stringResource(R.string.new_assistant), { edit("new") }, tint = c.accent)
    }) {
        LazyColumn(Modifier.weight(1f).padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm), contentPadding = PaddingValues(bottom = Space.xxl)) {
            item { Text(stringResource(R.string.assistants_intro), color = c.textMuted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = Space.sm)) }
            item { SectionHeader(stringResource(R.string.assistants_custom)) }
            if (custom.isEmpty()) item {
                EmptyState(Icons.Default.AutoAwesome, stringResource(R.string.new_assistant), stringResource(R.string.assistants_custom_empty), action = { AuraButton(stringResource(R.string.new_assistant), { edit("new") }, icon = Icons.Default.Add) })
            }
            items(custom, key = { it.id }) { a -> AssistantCard(a, names, Modifier.animateItem(), { chat.newChat(a.id); onStarted() }, { vm.setDefault(a.id) }, { edit(a.id) }, { deleting = a }) }
            item { SectionHeader(stringResource(R.string.assistants_builtin)) }
            items(builtIn, key = { it.id }) { a -> AssistantCard(a, names, Modifier.animateItem(), { chat.newChat(a.id); onStarted() }, { vm.setDefault(a.id) }, { edit(a.id) }, null) }
        }
    }
    deleting?.let { a ->
        AuraDialog(
            title = stringResource(R.string.delete_assistant_q), onDismiss = { deleting = null }, dismissText = stringResource(R.string.cancel),
            confirmText = stringResource(R.string.delete), onConfirm = { vm.delete(a.id); deleting = null }, destructive = true,
        ) { AuraText(a.name, color = c.textMuted) }
    }
}

/** One assistant: gradient icon badge, name + Default chip, description, provider/model line, and a single overflow menu. Tapping starts a chat. */
@Composable
private fun AssistantCard(a: AssistantEntity, providerNames: Map<String, String>, modifier: Modifier, onStart: () -> Unit, onDefault: () -> Unit, onEdit: () -> Unit, onDelete: (() -> Unit)?) {
    val c = Aura
    var menu by remember { mutableStateOf(false) }
    GlassCard(modifier.fillMaxWidth(), strong = a.isDefault, onClick = onStart) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(c.accent, c.accent2))), contentAlignment = Alignment.Center) {
                Icon(assistantIcon(a.icon), null, tint = c.onAccent, modifier = Modifier.size(26.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    AuraText(a.name, Modifier.weight(1f, fill = false), MaterialTheme.typography.titleMedium, maxLines = 1)
                    if (a.isDefault) StatusChip(stringResource(R.string.default_badge))
                }
                if (a.description.isNotBlank()) AuraText(a.description, style = MaterialTheme.typography.bodyMedium, color = c.textMuted, maxLines = 2)
                val model = a.model
                val where = if (model != null) (a.providerId?.let { providerNames[it] }?.let { "$it · " }.orEmpty() + model) else null
                Text(where ?: stringResource(R.string.assistant_default_model), color = if (where != null) c.accent else c.textMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
            Box {
                AuraIconButton(Icons.Default.MoreVert, stringResource(R.string.more_actions), { menu = true }, tint = c.textMuted, compact = true)
                AuraMenu(menu, { menu = false }) {
                    if (!a.isDefault) DropdownMenuItem({ Text(stringResource(R.string.assistant_set_default)) }, { menu = false; onDefault() }, leadingIcon = { Icon(Icons.Default.Star, null) })
                    DropdownMenuItem({ Text(stringResource(R.string.edit)) }, { menu = false; onEdit() }, leadingIcon = { Icon(Icons.Default.Edit, null) })
                    if (onDelete != null) DropdownMenuItem({ Text(stringResource(R.string.delete), color = c.danger) }, { menu = false; onDelete() }, leadingIcon = { Icon(Icons.Default.Delete, null, tint = c.danger) })
                }
            }
        }
    }
}

@HiltViewModel
class AssistantEditViewModel @Inject constructor(state: SavedStateHandle, private val repo: AssistantRepository, providerRepo: ProviderRepository) : ViewModel() {
    private val id: String = state["id"] ?: "new"
    val providers = providerRepo.providers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<ProviderConfig>())
    var loaded by mutableStateOf(id == "new"); private set
    var original by mutableStateOf<AssistantEntity?>(null); private set
    init { if (id != "new") viewModelScope.launch { original = repo.get(id); loaded = true } }
    fun save(a: AssistantEntity, onDone: () -> Unit) = viewModelScope.launch { repo.save(a.copy(id = if (id == "new") "" else id)); onDone() }
}

@Composable
fun AssistantEditScreen(onBack: () -> Unit, vm: AssistantEditViewModel = hiltViewModel()) {
    val providers by vm.providers.collectAsStateWithLifecycle()
    val o = vm.original
    if (!vm.loaded) { ScreenScaffold(stringResource(R.string.edit_assistant), onBack) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(Space.lg)) }; return }
    var name by remember(o) { mutableStateOf(o?.name ?: "") }
    var desc by remember(o) { mutableStateOf(o?.description ?: "") }
    var sys by remember(o) { mutableStateOf(o?.systemPrompt ?: "") }
    var icon by remember(o) { mutableStateOf(o?.icon ?: "sparkle") }
    var providerId by remember(o) { mutableStateOf(o?.providerId ?: "") }
    var model by remember(o) { mutableStateOf(o?.model ?: "") }
    var temp by remember(o) { mutableStateOf(o?.temperature?.toString() ?: "") }
    var maxTok by remember(o) { mutableStateOf(o?.maxTokens?.toString() ?: "") }
    val tempVal = temp.trim().toDoubleOrNull()
    val tempBad = temp.isNotBlank() && (tempVal == null || tempVal !in 0.0..2.0)
    val maxBad = maxTok.isNotBlank() && (maxTok.trim().toIntOrNull()?.let { it < 1 } ?: true)
    val valid = name.isNotBlank() && !tempBad && !maxBad
    var touched by remember { mutableStateOf(false) }
    val c = Aura
    ScreenScaffold(stringResource(if (o == null) R.string.new_assistant else R.string.edit_assistant), onBack) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            SectionHeader(stringResource(R.string.assistant_identity))
            GlassCard(Modifier.fillMaxWidth()) { Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    Box(Modifier.size(56.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(c.accent, c.accent2))), contentAlignment = Alignment.Center) {
                        Icon(assistantIcon(icon), null, tint = c.onAccent, modifier = Modifier.size(30.dp))
                    }
                    AuraTextField(name, { name = it; touched = true }, stringResource(R.string.name), Modifier.weight(1f), error = if (touched && name.isBlank()) stringResource(R.string.name_required) else null)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    AssistantIcons.forEach { (k, v) ->
                        val sel = k == icon
                        Box(
                            Modifier.size(48.dp).clip(Radius.md).background(if (sel) c.accent.copy(0.18f) else c.glass).border(if (sel) 1.5.dp else 1.dp, if (sel) c.accent else c.borderLo, Radius.md)
                                .selectable(sel, role = androidx.compose.ui.semantics.Role.RadioButton, onClick = { icon = k })
                                .semantics { contentDescription = k },
                            contentAlignment = Alignment.Center,
                        ) { Icon(v, null, tint = if (sel) c.accent else c.textMuted) }
                    }
                }
                AuraTextField(desc, { desc = it }, stringResource(R.string.description))
            } }
            SectionHeader(stringResource(R.string.assistant_behavior))
            GlassCard(Modifier.fillMaxWidth()) { Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                AuraTextField(sys, { sys = it }, stringResource(R.string.system_prompt), singleLine = false, minLines = 6, supporting = stringResource(R.string.char_count, sys.length))
            } }
            SectionHeader(stringResource(R.string.assistant_model_section))
            GlassCard(Modifier.fillMaxWidth()) { Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                Text(stringResource(R.string.provider_override), color = c.textMuted, style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Choice(stringResource(R.string.use_default), providerId.isEmpty(), { providerId = ""; model = "" })
                    providers.forEach { p -> Choice(p.name, providerId == p.id, { providerId = p.id; if (model.isBlank()) model = p.model }) }
                }
                if (providerId.isNotEmpty()) AuraTextField(model, { model = it }, stringResource(R.string.model))
                else Text(stringResource(R.string.assistant_default_model), color = c.textMuted, style = MaterialTheme.typography.bodySmall)
            } }
            SectionHeader(stringResource(R.string.assistant_params))
            GlassCard(Modifier.fillMaxWidth()) { Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                AuraSwitchRow(stringResource(R.string.temp_use_default), checked = temp.isBlank(), onChange = { useDefault -> temp = if (useDefault) "" else "0.7" })
                if (temp.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.temperature), color = c.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text("%.1f".format(java.util.Locale.US, tempVal ?: 0.0), color = c.accent, style = MaterialTheme.typography.titleSmall)
                    }
                    Slider((tempVal ?: 0.7).toFloat().coerceIn(0f, 2f), { temp = "%.1f".format(java.util.Locale.US, it) }, valueRange = 0f..2f, steps = 19,
                        colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent))
                    Text(stringResource(R.string.temp_hint), color = c.textMuted, style = MaterialTheme.typography.bodySmall)
                }
                AuraTextField(maxTok, { maxTok = it.filter(Char::isDigit) }, stringResource(R.string.max_tokens), keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
                    error = if (maxBad) stringResource(R.string.invalid_numbers) else null)
            } }
            AuraButton(stringResource(R.string.save), {
                touched = true
                if (valid) vm.save(AssistantEntity(
                    id = "", name = name.trim(), description = desc.trim(), systemPrompt = sys.trim(), icon = icon,
                    providerId = providerId.ifEmpty { null }, model = if (providerId.isEmpty()) null else model.trim().ifBlank { null },
                    temperature = tempVal.takeIf { temp.isNotBlank() && !tempBad }, maxTokens = maxTok.trim().toIntOrNull().takeIf { maxTok.isNotBlank() && !maxBad },
                    isDefault = o?.isDefault ?: false, builtIn = o?.builtIn ?: false, createdAt = o?.createdAt ?: 0L,
                ), onBack)
            }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(Space.xxl))
        }
    }
}
