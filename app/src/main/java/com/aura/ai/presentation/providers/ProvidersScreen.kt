package com.aura.ai.presentation.providers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.ai.R
import com.aura.ai.core.net.UrlPolicy
import com.aura.ai.design.*
import com.aura.ai.data.remote.CustomRestConfig
import com.aura.ai.data.remote.CustomRestEngine
import com.aura.ai.domain.model.ProviderType
import com.aura.ai.presentation.common.errorMessage

@Composable
fun ScreenScaffold(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val c = Aura
    AuraBackground {
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = maxContentWidth()).fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(
                Modifier.fillMaxWidth().glassHeader()
                    .padding(horizontal = Space.sm, vertical = Space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AuraIconButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onBack)
                // heading semantics help screen-reader navigation; AuraText keeps mixed-script titles in the right font
                AuraText(title, Modifier.weight(1f).padding(horizontal = Space.sm).semantics { heading() }, MaterialTheme.typography.titleLarge, maxLines = 1)
                actions()
            }
            content()
        }
      }
    }
}

@Composable
fun ProvidersScreen(onBack: () -> Unit, onEdit: (String) -> Unit, onModels: (String) -> Unit, vm: ProvidersViewModel = hiltViewModel()) {
    val list by vm.providers.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<String?>(null) }
    val c = Aura
    ScreenScaffold(stringResource(R.string.providers), onBack, actions = {
        AuraIconButton(Icons.Default.Add, stringResource(R.string.provider_add), { onEdit("new") }, tint = c.accent)
    }) {
        if (list.isEmpty()) {
            EmptyState(Icons.Default.Hub, stringResource(R.string.no_providers_title), stringResource(R.string.no_providers_body), Modifier.weight(1f)) {
                AuraButton(stringResource(R.string.provider_add), { onEdit("new") }, icon = Icons.Default.Add)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                items(list, key = { it.id }) { p ->
                    var menu by remember { mutableStateOf(false) }
                    GlassCard(Modifier.fillMaxWidth(), onClick = { onEdit(p.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                            IconTile(Icons.Default.Hub, tint = if (p.enabled) c.accent else c.disabled)
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                                    AuraText(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                    if (p.isDefault) Badge(stringResource(R.string.default_badge))
                                    if (!p.enabled) Badge(stringResource(R.string.disabled_badge), muted = true)
                                }
                                Text(p.baseUrl, color = c.textMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                Text(
                                    p.model.ifBlank { stringResource(R.string.choose_model) } + " · " + p.type.id + if (!p.type.implemented) " (${stringResource(R.string.not_impl_protocol)})" else "",
                                    color = c.accent, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                                )
                            }
                            Switch(p.enabled, { vm.setEnabled(p.id, it) }, colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent))
                            Box {
                                AuraIconButton(Icons.Default.MoreVert, stringResource(R.string.menu), { menu = true }, tint = c.textMuted, compact = true)
                                AuraMenu(menu, { menu = false }) {
                                    DropdownMenuItem({ Text(stringResource(R.string.browse_models)) }, { menu = false; onModels(p.id) })
                                    DropdownMenuItem({ Text(stringResource(R.string.set_default)) }, { menu = false; vm.setDefault(p.id) })
                                    DropdownMenuItem({ Text(stringResource(R.string.duplicate)) }, { menu = false; vm.duplicate(p.id) })
                                    DropdownMenuItem({ Text(stringResource(R.string.delete), color = c.danger) }, { menu = false; deleting = p.id })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null }, containerColor = c.surface, shape = Radius.xl, titleContentColor = c.text, textContentColor = c.textMuted,
            title = { Text(stringResource(R.string.delete_confirm_title)) }, text = { Text(stringResource(R.string.delete_provider_msg)) },
            confirmButton = { TextButton({ vm.delete(id); deleting = null }) { Text(stringResource(R.string.delete), color = c.danger) } },
            dismissButton = { TextButton({ deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
fun Badge(text: String, muted: Boolean = false) {
    val c = Aura
    Text(
        text, color = if (muted) c.textMuted else c.accent, style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.clip(Radius.pill).background((if (muted) c.textMuted else c.accent).copy(0.14f)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProviderEditScreen(onBack: () -> Unit, onBrowseModels: (String) -> Unit, vm: ProviderEditViewModel = hiltViewModel()) {
    val f by vm.form.collectAsStateWithLifecycle()
    val test by vm.test.collectAsStateWithLifecycle()
    val saved by vm.saved.collectAsStateWithLifecycle()
    val invalid by vm.invalid.collectAsStateWithLifecycle()
    var showKey by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }
    val c = Aura
    LaunchedEffect(saved) { if (saved) onBack() }

    ScreenScaffold(stringResource(if (vm.isNew) R.string.provider_add else R.string.provider_edit), onBack) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            if (vm.isNew) {
                SectionHeader(stringResource(R.string.presets))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    ProviderPresets.forEach { p -> AuraGhostButton(p.name, { vm.applyPreset(p) }) }
                }
            }
            SectionHeader(stringResource(R.string.section_connection))
            GlassCard(Modifier.fillMaxWidth()) { Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
            AuraTextField(f.name, { v -> vm.update { it.copy(name = v) } }, stringResource(R.string.provider_name), error = if (invalid && f.name.isBlank()) stringResource(R.string.fill_required) else null)
            Text(stringResource(R.string.provider_type), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                ProviderType.entries.forEach { t ->
                    FilterChip(
                        selected = f.type == t, onClick = { if (t.implemented) vm.update { it.copy(type = t) } }, enabled = t.implemented,
                        label = { Text(t.id, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = c.accent.copy(0.25f), selectedLabelColor = c.text, labelColor = c.textMuted, disabledLabelColor = c.textMuted.copy(0.5f)),
                    )
                }
            }
            AuraTextField(f.baseUrl, { v -> vm.update { it.copy(baseUrl = v) } }, stringResource(R.string.base_url), keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri),
                error = if (invalid && f.baseUrl.isBlank()) stringResource(R.string.fill_required) else null)
            AuraTextField(
                f.apiKey, { v -> vm.update { it.copy(apiKey = v) } }, stringResource(R.string.api_key),
                visual = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.api_key_note), Modifier.weight(1f), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
                AuraIconButton(if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility, stringResource(R.string.api_key), { showKey = !showKey }, tint = c.textMuted, compact = true)
            }
            } }
            SectionHeader(stringResource(R.string.section_model))
            GlassCard(Modifier.fillMaxWidth()) { Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
            AuraTextField(f.model, { v -> vm.update { it.copy(model = v) } }, stringResource(R.string.default_model))
            AuraGhostButton(stringResource(R.string.browse_models), { onBrowseModels(f.id) }, enabled = f.id.isNotBlank())
            if (f.id.isBlank()) Text(stringResource(R.string.save_first_to_browse), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
            } }
            if (f.type == ProviderType.CUSTOM) { GlassCard(Modifier.fillMaxWidth()) { Column(verticalArrangement = Arrangement.spacedBy(Space.md)) { CustomRestFields(f.custom, vm::updateCustom) } } }
            AuraGhostButton(stringResource(if (advanced) R.string.advanced_hide else R.string.advanced_show), { advanced = !advanced }, Modifier.fillMaxWidth())
            if (advanced) GlassCard(Modifier.fillMaxWidth()) { Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
            if (f.type != ProviderType.CUSTOM) {
                Text(stringResource(R.string.auth_mode), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    listOf("default" to R.string.auth_default, "bearer" to R.string.auth_bearer, "header" to R.string.auth_header, "none" to R.string.auth_none).forEach { (m, label) ->
                        FilterChip(
                            selected = f.authMode == m, onClick = { vm.update { it.copy(authMode = m) } }, label = { Text(stringResource(label), style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = c.accent.copy(0.25f), selectedLabelColor = c.text, labelColor = c.textMuted),
                        )
                    }
                }
                if (f.authMode == "header") AuraTextField(f.authHeader, { v -> vm.update { it.copy(authHeader = v) } }, stringResource(R.string.auth_header_name), placeholder = "x-api-key")
            }
            AuraTextField(f.headers, { v -> vm.update { it.copy(headers = v) } }, stringResource(R.string.custom_headers), singleLine = false, minLines = 2)
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                AuraTextField(f.timeout, { v -> vm.update { it.copy(timeout = v.filter(Char::isDigit)) } }, stringResource(R.string.timeout_sec), Modifier.weight(1f), keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                AuraTextField(f.temperature, { v -> vm.update { it.copy(temperature = v) } }, stringResource(R.string.temperature), Modifier.weight(1f), keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
            AuraTextField(f.maxTokens, { v -> vm.update { it.copy(maxTokens = v.filter(Char::isDigit)) } }, stringResource(R.string.max_tokens), keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
            } }
            AuraSwitchRow(stringResource(R.string.enabled), checked = f.enabled, onChange = { v -> vm.update { it.copy(enabled = v) } })

            if (invalid) ErrorBanner(stringResource(R.string.fill_required))
            if (f.baseUrl.isNotBlank()) {
                val hasCreds = f.apiKey.isNotBlank() || f.headers.isNotBlank()
                when {
                    UrlPolicy.blocksCredentials(f.baseUrl, hasCreds) -> ErrorBanner(stringResource(R.string.err_insecure_http))
                    hasCreds && UrlPolicy.check(f.baseUrl) == UrlPolicy.Verdict.LOCAL_HTTP ->
                        Text(stringResource(R.string.warn_http_local), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
                }
            }
            when (val t = test) {
                TestState.Idle -> Unit
                TestState.Running -> LoadingState(Modifier, stringResource(R.string.testing))
                is TestState.Ok -> StatusChip(if (t.models >= 0) stringResource(R.string.test_ok, t.models) else stringResource(R.string.test_ok_chat), tone = c.success)
                is TestState.Fail -> ErrorBanner(errorMessage(t.error.kind.name, t.error.detail))
            }
            Spacer(Modifier.height(Space.sm))
        }
        Row(Modifier.fillMaxWidth().padding(Space.lg), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            AuraGhostButton(stringResource(R.string.test_connection), vm::testConnection, Modifier.weight(1f), enabled = test != TestState.Running)
            AuraButton(stringResource(R.string.save), vm::save, Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomRestFields(cfg: CustomRestConfig, update: ((CustomRestConfig) -> CustomRestConfig) -> Unit) {
    val c = Aura
    Text(stringResource(R.string.custom_rest), color = c.text, style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.custom_rest_intro), color = c.textMuted, style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.http_method), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        listOf("POST", "PUT", "GET").forEach { m -> FilterChip(cfg.method == m, { update { it.copy(method = m) } }, { Text(m, style = MaterialTheme.typography.labelSmall) },
            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = c.accent.copy(0.25f), selectedLabelColor = c.text, labelColor = c.textMuted)) }
    }
    AuraTextField(cfg.endpoint, { v -> update { it.copy(endpoint = v) } }, stringResource(R.string.endpoint_path), placeholder = "/chat  |  https://host/path")
    Text(stringResource(R.string.auth_mode), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        listOf("bearer" to R.string.auth_bearer, "header" to R.string.auth_header, "query" to R.string.auth_query, "none" to R.string.auth_none).forEach { (m, label) ->
            FilterChip(cfg.authType == m, { update { it.copy(authType = m) } }, { Text(stringResource(label), style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = c.accent.copy(0.25f), selectedLabelColor = c.text, labelColor = c.textMuted))
        }
    }
    if (cfg.authType == "header" || cfg.authType == "query") AuraTextField(cfg.authName, { v -> update { it.copy(authName = v) } }, stringResource(R.string.auth_name))
    AuraTextField(cfg.bodyTemplate, { v -> update { it.copy(bodyTemplate = v) } }, stringResource(R.string.body_template), singleLine = false, minLines = 6)
    Text(stringResource(R.string.template_vars, CustomRestEngine.VARIABLES.joinToString(" ") { "{{$it}}" }), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
    AuraTextField(cfg.responsePath, { v -> update { it.copy(responsePath = v) } }, stringResource(R.string.response_path), placeholder = "choices[0].message.content")
    AuraTextField(cfg.errorPath, { v -> update { it.copy(errorPath = v) } }, stringResource(R.string.error_path))
    AuraTextField(cfg.streamPath, { v -> update { it.copy(streamPath = v) } }, stringResource(R.string.stream_path), placeholder = "choices[0].delta.content")
    if (cfg.streamPath.isNotBlank()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            listOf("sse", "ndjson").forEach { m -> FilterChip(cfg.streamFormat == m, { update { it.copy(streamFormat = m) } }, { Text(m, style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = c.accent.copy(0.25f), selectedLabelColor = c.text, labelColor = c.textMuted)) }
        }
        AuraTextField(cfg.doneMarker, { v -> update { it.copy(doneMarker = v) } }, stringResource(R.string.done_marker))
    }
}
