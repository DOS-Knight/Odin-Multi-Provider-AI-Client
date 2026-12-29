package com.aura.ai.presentation.data

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.aura.ai.R
import com.aura.ai.core.error.AuraException
import com.aura.ai.data.backup.BackupRepository
import com.aura.ai.data.backup.DuplicateMode
import com.aura.ai.data.backup.ImportReport
import com.aura.ai.data.local.ConversationEntity
import com.aura.ai.data.repo.ChatRepository
import com.aura.ai.data.repo.ProviderRepository
import com.aura.ai.design.*
import com.aura.ai.media.AttachmentRepository
import com.aura.ai.media.StorageStats
import com.aura.ai.presentation.common.errorMessage
import com.aura.ai.presentation.providers.ScreenScaffold
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface DataMsg {
    data class Exported(val what: Int) : DataMsg
    data class Imported(val r: ImportReport) : DataMsg
    data class Failed(val kind: String, val detail: String?) : DataMsg
    data object Done : DataMsg
}

@HiltViewModel
class DataViewModel @Inject constructor(
    private val backup: BackupRepository, private val attachments: AttachmentRepository,
    private val providers: ProviderRepository, private val chats: ChatRepository,
) : ViewModel() {
    val conversations = chats.conversations("").stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList<ConversationEntity>())
    private val _stats = MutableStateFlow<StorageStats?>(null); val stats: StateFlow<StorageStats?> = _stats.asStateFlow()
    private val _msg = MutableStateFlow<DataMsg?>(null); val msg: StateFlow<DataMsg?> = _msg.asStateFlow()
    private val _busy = MutableStateFlow(false); val busy: StateFlow<Boolean> = _busy.asStateFlow()
    fun clearMsg() { _msg.value = null }
    init { refreshStats() }
    fun refreshStats() { viewModelScope.launch { _stats.value = attachments.stats() } }

    private fun run(block: suspend () -> DataMsg) = viewModelScope.launch {
        _busy.value = true
        _msg.value = try { block() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: AuraException) { DataMsg.Failed(e.kind.name, e.detail) } catch (e: Exception) { DataMsg.Failed("UNKNOWN", e.message?.take(120)) }
        _busy.value = false; refreshStats()
    }
    fun exportAll(uri: Uri) = run { backup.write(uri, backup.exportAll()); DataMsg.Exported(R.string.export_all) }
    fun exportConversation(id: String, uri: Uri) = run { backup.write(uri, backup.exportConversation(id)); DataMsg.Exported(R.string.export_conversation) }
    fun exportMarkdown(id: String, uri: Uri) = run { backup.write(uri, chats.exportMarkdown(id)); DataMsg.Exported(R.string.export_markdown) }
    fun import(uri: Uri, mode: DuplicateMode) = run { DataMsg.Imported(backup.import(backup.read(uri), mode)) }
    fun clearCache() = run { attachments.clearCache(); DataMsg.Done }
    fun deleteAttachments() = run { attachments.deleteAllAttachments(); DataMsg.Done }
    fun clearKeys() = run { providers.clearAllKeys(); DataMsg.Done }
}

private fun fmt(b: Long) = when {
    b < 1024 -> "$b B"; b < 1024 * 1024 -> "${b / 1024} KB"; else -> "%.1f MB".format(b / 1048576.0)
}

@Composable
fun DataScreen(onBack: () -> Unit, vm: DataViewModel = hiltViewModel()) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val msg by vm.msg.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val convs by vm.conversations.collectAsStateWithLifecycle()
    val c = Aura
    var pickConversation by remember { mutableStateOf<String?>(null) }   // "json" | "md"
    var chosenConversation by remember { mutableStateOf<String?>(null) }
    var importUri by remember { mutableStateOf<Uri?>(null) }
    var pending by remember { mutableStateOf<Cleanup?>(null) }
    var exportKind by remember { mutableStateOf("json") }

    val exportAllLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(vm::exportAll) }
    val exportConvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u ->
        val id = chosenConversation; if (u != null && id != null) vm.exportConversation(id, u)
    }
    val exportMdLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { u ->
        val id = chosenConversation; if (u != null && id != null) vm.exportMarkdown(id, u)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { importUri = it }


    ScreenScaffold(stringResource(R.string.data_privacy), onBack) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Space.lg)) {
            if (busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = Space.sm).semantics { liveRegion = LiveRegionMode.Polite }, color = c.accent)
                Text(stringResource(R.string.data_working), color = c.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
            }
            msg?.let { m ->
                Spacer(Modifier.height(Space.md))
                when (m) {
                    is DataMsg.Failed -> ErrorBanner(errorMessage(m.kind, m.detail), actionLabel = stringResource(R.string.dismiss), onAction = vm::clearMsg)
                    is DataMsg.Exported -> ResultCard(stringResource(R.string.export_done, stringResource(m.what)), null, vm::clearMsg)
                    is DataMsg.Imported -> ResultCard(
                        stringResource(R.string.import_done, m.r.added, m.r.skipped, m.r.dropped),
                        if (m.r.attachmentsNotRestored > 0) stringResource(R.string.import_att_note, m.r.attachmentsNotRestored) else null, vm::clearMsg,
                    )
                    DataMsg.Done -> ResultCard(stringResource(R.string.done), null, vm::clearMsg)
                }
            }

            // ── Storage overview ──
            SectionHeader(stringResource(R.string.storage))
            GlassCard(Modifier.fillMaxWidth(), strong = true) {
                val st = stats
                if (st == null) LinearProgressIndicator(Modifier.fillMaxWidth(), color = c.accent) else {
                    val parts = listOf(
                        Triple(R.string.stor_attachments, st.attachmentsBytes, c.accent),
                        Triple(R.string.stor_recordings, st.recordingsBytes, c.accent2),
                        Triple(R.string.stor_cache, st.cacheBytes, c.warning),
                        Triple(R.string.stor_database, st.databaseBytes, c.success),
                    )
                    val total = parts.sumOf { it.second }
                    Text(stringResource(R.string.stor_total, fmt(total)), color = c.text, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(Space.md))
                    Row(Modifier.fillMaxWidth().height(10.dp).clip(Radius.pill).background(c.text.copy(0.08f))) {
                        if (total > 0) parts.filter { it.second > 0 }.forEach { (_, v, col) -> Box(Modifier.weight(v.toFloat()).fillMaxHeight().background(col)) }
                    }
                    Spacer(Modifier.height(Space.md))
                    parts.forEach { (l, v, col) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(col))
                            Spacer(Modifier.width(Space.sm))
                            Text(stringResource(l), Modifier.weight(1f), color = c.textMuted, style = MaterialTheme.typography.bodyMedium)
                            Text(fmt(v), color = c.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            // ── Backup ──
            SectionHeader(stringResource(R.string.export))
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Filled.Upload)
                    Spacer(Modifier.width(Space.md))
                    Text(stringResource(R.string.export_note), color = c.textMuted, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(Space.md))
                AuraButton(stringResource(R.string.export_all), { exportAllLauncher.launch("aura-backup-${java.time.LocalDate.now()}.json") }, enabled = !busy)
                Spacer(Modifier.height(Space.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    AuraGhostButton(stringResource(R.string.export_conversation), { exportKind = "json"; pickConversation = "json" }, enabled = !busy && convs.isNotEmpty())
                    AuraGhostButton(stringResource(R.string.export_markdown), { exportKind = "md"; pickConversation = "md" }, enabled = !busy && convs.isNotEmpty())
                }
            }

            SectionHeader(stringResource(R.string.import_title))
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Filled.Download)
                    Spacer(Modifier.width(Space.md))
                    Text(stringResource(R.string.import_note), color = c.textMuted, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(Space.md))
                AuraButton(stringResource(R.string.import_choose), { importLauncher.launch(arrayOf("application/json", "text/*", "*/*")) }, enabled = !busy)
            }

            // ── Three separate clean-up actions ──
            SectionHeader(stringResource(R.string.cleanup))
            CleanupCard(Icons.Filled.CleaningServices, R.string.clear_cache, R.string.cache_desc, c.warning, !busy) { pending = Cleanup.CACHE }
            Spacer(Modifier.height(Space.sm))
            CleanupCard(Icons.Filled.AttachFile, R.string.delete_attachments, R.string.att_desc, c.danger, !busy) { pending = Cleanup.ATTACHMENTS }
            Spacer(Modifier.height(Space.sm))
            CleanupCard(Icons.Filled.VpnKey, R.string.clear_keys, R.string.keys_desc, c.danger, !busy) { pending = Cleanup.KEYS }

            SectionHeader(stringResource(R.string.privacy))
            GlassCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Top) {
                    IconTile(Icons.Filled.Lock)
                    Spacer(Modifier.width(Space.md))
                    Text(stringResource(R.string.privacy_body), color = c.textMuted, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Spacer(Modifier.height(Space.xxl))
        }
    }

    // conversation picker
    pickConversation?.let {
        AuraDialog(stringResource(R.string.choose_conversation), { pickConversation = null }, confirmText = "", onConfirm = {}, dismissText = stringResource(R.string.cancel), confirmEnabled = false) {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(convs, key = { it.id }) { cv ->
                    TextButton({
                        chosenConversation = cv.id; pickConversation = null
                        val base = cv.title.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").trim().ifBlank { "chat" }
                        if (exportKind == "md") exportMdLauncher.launch("$base.md") else exportConvLauncher.launch("$base.json")
                    }, Modifier.fillMaxWidth().heightIn(min = Dimens.touch)) { AuraText(cv.title, maxLines = 1) }
                }
            }
        }
    }
    // import duplicate-handling dialog
    importUri?.let { u ->
        AuraDialog(stringResource(R.string.import_title), { importUri = null }, confirmText = stringResource(R.string.import_skip),
            onConfirm = { importUri = null; vm.import(u, DuplicateMode.SKIP) }, dismissText = stringResource(R.string.cancel)) {
            Text(stringResource(R.string.import_dup_question), color = c.textMuted)
            Spacer(Modifier.height(Space.sm))
            AuraGhostButton(stringResource(R.string.import_copy), { importUri = null; vm.import(u, DuplicateMode.COPY) })
        }
    }
    pending?.let { p ->
        AuraDialog(stringResource(p.title), { pending = null }, confirmText = stringResource(R.string.confirm), destructive = p != Cleanup.CACHE,
            onConfirm = { pending = null; when (p) { Cleanup.CACHE -> vm.clearCache(); Cleanup.ATTACHMENTS -> vm.deleteAttachments(); Cleanup.KEYS -> vm.clearKeys() } },
            dismissText = stringResource(R.string.cancel)) {
            Text(stringResource(p.msg), color = c.textMuted)
        }
    }
}

private enum class Cleanup(val title: Int, val msg: Int) {
    CACHE(R.string.clear_cache, R.string.confirm_clear_cache),
    ATTACHMENTS(R.string.delete_attachments, R.string.confirm_delete_attachments),
    KEYS(R.string.clear_keys, R.string.confirm_clear_keys),
}

@Composable
private fun ResultCard(text: String, note: String?, onDismiss: () -> Unit) {
    val c = Aura
    GlassCard(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }, strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.CheckCircle, null, tint = c.success)
            Spacer(Modifier.width(Space.sm))
            Text(text, Modifier.weight(1f), color = c.text)
        }
        if (note != null) Text(note, color = c.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
        TextButton(onDismiss) { Text(stringResource(R.string.dismiss), color = c.accent) }
    }
}

@Composable
private fun CleanupCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: Int, desc: Int, tone: androidx.compose.ui.graphics.Color, enabled: Boolean, onClick: () -> Unit) {
    val c = Aura
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            IconTile(icon, tint = tone)
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), color = c.text, style = MaterialTheme.typography.titleSmall)
                Text(stringResource(desc), color = c.textMuted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Spacer(Modifier.height(Space.sm))
        AuraGhostButton(stringResource(title), onClick, enabled = enabled)
    }
}
