@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package com.aura.ai.presentation.library

import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.aura.ai.R
import com.aura.ai.data.local.MemoryEntity
import com.aura.ai.data.local.PromptEntity
import com.aura.ai.data.prefs.SettingsStore
import com.aura.ai.data.repo.ComposerInbox
import com.aura.ai.data.repo.MemoryRepository
import com.aura.ai.data.repo.PromptRepository
import com.aura.ai.design.*
import com.aura.ai.domain.model.PromptTemplate
import com.aura.ai.presentation.providers.ScreenScaffold
import com.aura.ai.presentation.settings.Choice
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

// ── Memory ─────────────────────────────────────────────────────────────
@HiltViewModel
class MemoryViewModel @Inject constructor(private val repo: MemoryRepository, private val store: SettingsStore) : ViewModel() {
    val memories = repo.memories.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<MemoryEntity>())
    val enabled = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, com.aura.ai.data.prefs.AppSettings())
    fun add(t: String) = viewModelScope.launch { repo.add(t) }
    fun update(m: MemoryEntity, t: String) = viewModelScope.launch { repo.update(m, t) }
    fun toggle(m: MemoryEntity, v: Boolean) = viewModelScope.launch { repo.setEnabled(m, v) }
    fun delete(id: String) = viewModelScope.launch { repo.delete(id) }
    fun clear() = viewModelScope.launch { repo.clear() }
    fun master(v: Boolean) = viewModelScope.launch { store.setMemoryEnabled(v) }
}

@Composable
fun MemoryScreen(onBack: () -> Unit, vm: MemoryViewModel = hiltViewModel()) {
    val list by vm.memories.collectAsStateWithLifecycle()
    val s by vm.enabled.collectAsStateWithLifecycle()
    val c = Aura
    var editing by remember { mutableStateOf<MemoryEntity?>(null) }
    var adding by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<MemoryEntity?>(null) }
    val df = remember { java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM) }
    ScreenScaffold(stringResource(R.string.memory), onBack, actions = {
        AuraIconButton(Icons.Default.Add, stringResource(R.string.add_memory), { adding = true }, tint = c.accent)
        if (list.isNotEmpty()) AuraIconButton(Icons.Default.DeleteSweep, stringResource(R.string.clear_all), { confirmClear = true }, tint = c.textMuted)
    }) {
        LazyColumn(Modifier.weight(1f).padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm), contentPadding = PaddingValues(top = Space.sm, bottom = Space.xxl)) {
            item {
                // overview: master switch, counts and an explanation of what memory does to AI requests
                GlassCard(Modifier.fillMaxWidth(), strong = true) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                        IconTile(Icons.Default.Psychology, tint = if (s.memoryEnabled) c.accent else c.disabled)
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.memory_use), color = c.text, style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(R.string.memory_stats, list.size, list.count { it.enabled }), color = c.textMuted, style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(s.memoryEnabled, vm::master, colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent))
                    }
                    Spacer(Modifier.height(Space.md))
                    Text(stringResource(R.string.memory_how_t), color = c.text, style = MaterialTheme.typography.labelLarge)
                    listOf(R.string.memory_how_1, R.string.memory_how_2, R.string.memory_how_3).forEach { r ->
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            Icon(Icons.Default.Check, null, tint = c.accent, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                            Text(stringResource(r), color = c.textMuted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (!s.memoryEnabled && list.isNotEmpty()) item { Text(stringResource(R.string.memory_off_note), color = c.warning, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = Space.xs)) }
            if (list.isEmpty()) item {
                EmptyState(Icons.Default.Psychology, stringResource(R.string.memory_empty_t), stringResource(R.string.memory_empty_b), action = { AuraButton(stringResource(R.string.add_memory), { adding = true }, icon = Icons.Default.Add) })
            }
            items(list, key = { it.id }) { m ->
                val active = m.enabled && s.memoryEnabled
                GlassCard(Modifier.fillMaxWidth().animateItem()) {
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                        // state bar: lit when this memory will really be sent
                        Box(Modifier.padding(top = 2.dp).width(4.dp).height(40.dp).clip(Radius.pill).background(if (active) c.accent else c.borderLo))
                        Column(Modifier.weight(1f).clickable(role = androidx.compose.ui.semantics.Role.Button) { editing = m }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            AuraText(m.text, color = if (m.enabled) c.text else c.textMuted, maxLines = 6)
                            Text(stringResource(R.string.memory_added_on, df.format(java.util.Date(m.createdAt))), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                        Switch(m.enabled, { vm.toggle(m, it) }, colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent), modifier = Modifier.padding(end = Space.sm))
                        AuraIconButton(Icons.Default.Edit, stringResource(R.string.edit), { editing = m }, tint = c.textMuted, compact = true)
                        AuraIconButton(Icons.Default.Delete, stringResource(R.string.delete), { deleting = m }, tint = c.textMuted, compact = true)
                    }
                }
            }
        }
    }
    if (adding || editing != null) {
        var text by remember(editing) { mutableStateOf(editing?.text ?: "") }
        AuraDialog(
            title = stringResource(if (editing == null) R.string.add_memory else R.string.edit), onDismiss = { adding = false; editing = null }, dismissText = stringResource(R.string.cancel),
            confirmText = stringResource(R.string.save), confirmEnabled = text.isNotBlank(),
            onConfirm = { val e = editing; if (e == null) vm.add(text) else vm.update(e, text); adding = false; editing = null },
        ) {
            AuraTextField(text, { text = it }, stringResource(R.string.memory_text), singleLine = false, minLines = 3, supporting = stringResource(R.string.char_count, text.length))
            Text(stringResource(R.string.memory_how_2), color = c.textMuted, style = MaterialTheme.typography.bodySmall)
        }
    }
    deleting?.let { m ->
        AuraDialog(
            title = stringResource(R.string.delete_confirm_title), onDismiss = { deleting = null }, dismissText = stringResource(R.string.cancel),
            confirmText = stringResource(R.string.delete), onConfirm = { vm.delete(m.id); deleting = null }, destructive = true,
        ) { AuraText(m.text, color = c.textMuted, maxLines = 4); Text(stringResource(R.string.delete_memory_msg)) }
    }
    if (confirmClear) AuraDialog(
        title = stringResource(R.string.are_you_sure), onDismiss = { confirmClear = false }, dismissText = stringResource(R.string.cancel),
        confirmText = stringResource(R.string.confirm), onConfirm = { vm.clear(); confirmClear = false }, destructive = true,
    ) { Text(stringResource(R.string.confirm_clear_memory)) }
}

// ── Prompt library ─────────────────────────────────────────────────────
@HiltViewModel
class PromptsViewModel @Inject constructor(private val repo: PromptRepository, private val inbox: ComposerInbox) : ViewModel() {
    val prompts = repo.prompts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<PromptEntity>())
    fun save(p: PromptEntity) = viewModelScope.launch { repo.save(p) }
    fun favorite(p: PromptEntity) = viewModelScope.launch { repo.toggleFavorite(p) }
    fun delete(id: String) = viewModelScope.launch { repo.delete(id) }
    fun insert(text: String) = inbox.put(text)
}

/** Deterministic category colour from the app's own accent palette, so categories stay visually distinct without adding new colours. */
@Composable
private fun categoryColor(category: String): androidx.compose.ui.graphics.Color =
    if (category.isBlank()) Aura.textMuted else Accent.entries[(category.lowercase().hashCode() and 0x7fffffff) % Accent.entries.size].primary

@Composable
fun PromptsScreen(onBack: () -> Unit, onInserted: () -> Unit, vm: PromptsViewModel = hiltViewModel()) {
    val all by vm.prompts.collectAsStateWithLifecycle()
    val c = Aura
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }   // null = all
    var favOnly by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PromptEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var filling by remember { mutableStateOf<PromptEntity?>(null) }
    var previewing by remember { mutableStateOf<PromptEntity?>(null) }
    var deleting by remember { mutableStateOf<PromptEntity?>(null) }
    val categories = remember(all) { all.map { it.category }.filter { it.isNotBlank() }.distinct().sorted() }
    val shown = remember(all, query, category, favOnly) {
        val q = query.trim()
        all.filter { (category == null || it.category == category) && (!favOnly || it.favorite) &&
            (q.isEmpty() || it.title.contains(q, true) || it.body.contains(q, true) || it.category.contains(q, true) || it.description.contains(q, true)) }
    }
    val showSections = query.isBlank() && category == null && !favOnly && shown.any { it.favorite }
    fun use(p: PromptEntity) { if (PromptTemplate.variables(p.body).isEmpty()) { vm.insert(p.body); onInserted() } else filling = p }

    @Composable fun card(p: PromptEntity, modifier: Modifier) {
        val tone = categoryColor(p.category)
        val nVars = remember(p.body) { PromptTemplate.variables(p.body).size }
        var menu by remember { mutableStateOf(false) }
        GlassCard(modifier.fillMaxWidth(), onClick = { previewing = p }) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Box(Modifier.size(40.dp).clip(Radius.sm).background(tone.copy(0.16f)), contentAlignment = Alignment.Center) {
                    Text((p.title.firstOrNull() ?: '#').uppercase(), color = tone, style = MaterialTheme.typography.titleMedium)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    AuraText(p.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    AuraText(p.body, style = MaterialTheme.typography.bodyMedium, color = c.textMuted, maxLines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) {
                        if (p.category.isNotBlank()) StatusChip(p.category, tone = tone)
                        if (nVars > 0) StatusChip(stringResource(R.string.prompt_vars_count, nVars), tone = c.textMuted)
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AuraIconButton(if (p.favorite) Icons.Default.Star else Icons.Default.StarBorder, stringResource(R.string.favorites), { vm.favorite(p) }, tint = if (p.favorite) c.accent else c.textMuted, compact = true)
                    Box {
                        AuraIconButton(Icons.Default.MoreVert, stringResource(R.string.more_actions), { menu = true }, tint = c.textMuted, compact = true)
                        AuraMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text(stringResource(R.string.prompt_use)) }, { menu = false; use(p) }, leadingIcon = { Icon(Icons.Default.PlayArrow, null) })
                            DropdownMenuItem({ Text(stringResource(R.string.edit)) }, { menu = false; editing = p }, leadingIcon = { Icon(Icons.Default.Edit, null) })
                            DropdownMenuItem({ Text(stringResource(R.string.delete), color = c.danger) }, { menu = false; deleting = p }, leadingIcon = { Icon(Icons.Default.Delete, null, tint = c.danger) })
                        }
                    }
                }
            }
        }
    }

    ScreenScaffold(stringResource(R.string.prompt_library), onBack, actions = {
        AuraIconButton(Icons.Default.Add, stringResource(R.string.new_prompt), { creating = true }, tint = c.accent)
    }) {
        Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Spacer(Modifier.height(Space.xs))
            AuraTextField(query, { query = it }, stringResource(R.string.search), placeholder = stringResource(R.string.search_prompts_hint),
                trailing = if (query.isNotEmpty()) ({ Icon(Icons.Default.Close, stringResource(R.string.cancel), tint = c.textMuted, modifier = Modifier.size(18.dp).clickable { query = "" }) }) else null)
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                item { Choice(stringResource(R.string.filter_all), category == null && !favOnly, { category = null; favOnly = false }) }
                item { Choice(stringResource(R.string.favorites), favOnly, { favOnly = !favOnly }) }
                items(categories) { cat -> Choice(cat, category == cat, { category = if (category == cat) null else cat }) }
            }
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm), contentPadding = PaddingValues(top = Space.sm, bottom = Space.xxl)) {
            if (shown.isEmpty()) item {
                EmptyState(Icons.Default.LibraryBooks, stringResource(R.string.no_results), stringResource(R.string.prompts_empty_b), action = { AuraButton(stringResource(R.string.new_prompt), { creating = true }, icon = Icons.Default.Add) })
            }
            if (showSections) {
                item { SectionHeader(stringResource(R.string.prompts_favorites)) }
                items(shown.filter { it.favorite }, key = { "f" + it.id }) { p -> card(p, Modifier.animateItem()) }
                item { SectionHeader(stringResource(R.string.prompts_all)) }
                items(shown.filterNot { it.favorite }, key = { it.id }) { p -> card(p, Modifier.animateItem()) }
            } else items(shown, key = { it.id }) { p -> card(p, Modifier.animateItem()) }
        }
    }

    // ── preview: the whole prompt, then use / edit ──
    previewing?.let { p ->
        AuraDialog(
            title = p.title, onDismiss = { previewing = null }, dismissText = stringResource(R.string.cancel),
            confirmText = stringResource(R.string.prompt_use), onConfirm = { previewing = null; use(p) },
        ) {
            if (p.category.isNotBlank()) StatusChip(p.category, tone = categoryColor(p.category))
            Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState())) { AuraText(p.body, color = c.text, style = MaterialTheme.typography.bodyMedium) }
            val vars = PromptTemplate.variables(p.body)
            if (vars.isNotEmpty()) Text(stringResource(R.string.prompt_detected, vars.joinToString(", ")), color = c.textMuted, style = MaterialTheme.typography.bodySmall)
            AuraGhostButton(stringResource(R.string.edit), { previewing = null; editing = p })
        }
    }

    // ── create / edit ──
    if (creating || editing != null) {
        val e = editing
        var title by remember(e) { mutableStateOf(e?.title ?: "") }
        var cat by remember(e) { mutableStateOf(e?.category ?: "") }
        var body by remember(e) { mutableStateOf(e?.body ?: "") }
        val detected = remember(body) { PromptTemplate.variables(body) }
        AuraDialog(
            title = stringResource(if (e == null) R.string.new_prompt else R.string.edit), onDismiss = { creating = false; editing = null }, dismissText = stringResource(R.string.cancel),
            confirmText = stringResource(R.string.save), confirmEnabled = title.isNotBlank() && body.isNotBlank(),
            onConfirm = { vm.save((e ?: PromptEntity("", "", "", "", "", false, 0L)).copy(title = title.trim(), category = cat.trim(), body = body.trim())); creating = false; editing = null },
        ) {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                AuraTextField(title, { title = it }, stringResource(R.string.title))
                AuraTextField(cat, { cat = it }, stringResource(R.string.category))
                if (categories.isNotEmpty()) androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    items(categories) { k -> Box(Modifier.clip(Radius.pill).clickable(role = androidx.compose.ui.semantics.Role.Button) { cat = k }.minimumInteractiveComponentSize()) { StatusChip(k, tone = categoryColor(k)) } }
                }
                AuraTextField(body, { body = it }, stringResource(R.string.prompt_body), singleLine = false, minLines = 5, supporting = stringResource(R.string.prompt_vars_hint))
                if (detected.isNotEmpty()) Text(stringResource(R.string.prompt_detected, detected.joinToString(", ")), color = c.accent, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    // ── fill template variables, with a live preview of the final text ──
    filling?.let { p ->
        val vars = remember(p) { PromptTemplate.variables(p.body) }
        val values = remember(p) { mutableStateMapOf<String, String>() }
        AuraDialog(
            title = stringResource(R.string.fill_variables), onDismiss = { filling = null }, dismissText = stringResource(R.string.cancel),
            confirmText = stringResource(R.string.insert), onConfirm = { vm.insert(PromptTemplate.fill(p.body, values.toMap())); filling = null; onInserted() },
        ) {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                vars.forEach { v -> AuraTextField(values[v] ?: "", { values[v] = it }, v, singleLine = false) }
                Text(stringResource(R.string.prompt_result_preview), color = c.textMuted, style = MaterialTheme.typography.labelMedium)
                Box(Modifier.fillMaxWidth().clip(Radius.md).background(c.glass).padding(Space.md)) { AuraText(PromptTemplate.fill(p.body, values.toMap()), style = MaterialTheme.typography.bodySmall, color = c.text) }
            }
        }
    }
    deleting?.let { p ->
        AuraDialog(
            title = stringResource(R.string.delete_prompt_q), onDismiss = { deleting = null }, dismissText = stringResource(R.string.cancel),
            confirmText = stringResource(R.string.delete), onConfirm = { vm.delete(p.id); deleting = null }, destructive = true,
        ) { AuraText(p.title, color = c.textMuted) }
    }
}
