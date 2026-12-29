package com.aura.ai.presentation.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.ai.R
import com.aura.ai.data.local.ConversationEntity
import com.aura.ai.data.local.FolderEntity
import com.aura.ai.design.*
import com.aura.ai.presentation.providers.ScreenScaffold
import com.aura.ai.presentation.settings.Choice
import java.util.Calendar

private sealed interface HistoryFilter {
    data object All : HistoryFilter
    data object Favorites : HistoryFilter
    data object Archived : HistoryFilter
    data class Folder(val id: String) : HistoryFilter
}

private enum class DateGroup(val label: Int) { TODAY(R.string.history_today), YESTERDAY(R.string.history_yesterday), WEEK(R.string.history_week), OLDER(R.string.history_older) }

private fun groupOf(t: Long, now: Long = System.currentTimeMillis()): DateGroup {
    fun startOfDay(ms: Long) = Calendar.getInstance().apply { timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    val today = startOfDay(now)
    val day = 24L * 60 * 60 * 1000
    return when {
        t >= today -> DateGroup.TODAY
        t >= today - day -> DateGroup.YESTERDAY
        t >= today - 6 * day -> DateGroup.WEEK
        else -> DateGroup.OLDER
    }
}

private data class FolderDialog(val folder: FolderEntity?)

/** Conversation management: search, folders, archive, favourites, rename, delete. Rows are grouped by date (except in the archive and while searching). */
@Composable
fun HistoryScreen(onBack: () -> Unit, vm: ChatViewModel) {
    val active by vm.conversations.collectAsStateWithLifecycle()
    val archivedList by vm.archivedChats.collectAsStateWithLifecycle()
    val folders by vm.folders.collectAsStateWithLifecycle()
    val query by vm.query.collectAsStateWithLifecycle()
    val previews by vm.previews.collectAsStateWithLifecycle()
    val currentId by vm.currentConversationId.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf<HistoryFilter>(HistoryFilter.All) }
    var deleting by remember { mutableStateOf<ConversationEntity?>(null) }
    var renaming by remember { mutableStateOf<ConversationEntity?>(null) }
    var moving by remember { mutableStateOf<ConversationEntity?>(null) }
    var folderDialog by remember { mutableStateOf<FolderDialog?>(null) }
    var deletingFolder by remember { mutableStateOf<FolderEntity?>(null) }
    val c = Aura
    val folderIds = remember(folders) { folders.map { it.id }.toSet() }
    // a folder that no longer exists falls back to "All"
    val effective = (filter as? HistoryFilter.Folder)?.takeIf { it.id !in folderIds }?.let { HistoryFilter.All } ?: filter
    val inArchive = effective == HistoryFilter.Archived
    val shown = when (effective) {
        HistoryFilter.All -> active
        HistoryFilter.Favorites -> active.filter { it.favorite }
        HistoryFilter.Archived -> archivedList
        is HistoryFilter.Folder -> active.filter { it.folderId == effective.id }
    }
    val selectedFolder = (effective as? HistoryFilter.Folder)?.let { f -> folders.firstOrNull { it.id == f.id } }
    val searching = query.isNotBlank()
    // Date groups: newest first inside each group; favourites keep their order from the query when not grouped.
    val grouped = remember(shown, searching, inArchive) {
        if (searching || inArchive) null else shown.sortedByDescending { it.updatedAt }.groupBy { groupOf(it.updatedAt) }
    }

    ScreenScaffold(
        stringResource(R.string.history), onBack,
        actions = { AuraIconButton(Icons.Default.CreateNewFolder, stringResource(R.string.folder_new), { folderDialog = FolderDialog(null) }, tint = c.accent) },
    ) {
        Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            AuraTextField(
                query, vm::setQuery, stringResource(R.string.search_chats), placeholder = stringResource(R.string.search_chats_hint),
                trailing = if (searching) ({ AuraIconButton(Icons.Default.Close, stringResource(R.string.clear_search), { vm.setQuery("") }, tint = c.textMuted, compact = true) }) else null,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                item { Choice(stringResource(R.string.filter_all), effective == HistoryFilter.All) { filter = HistoryFilter.All } }
                item { Choice(stringResource(R.string.favorite), effective == HistoryFilter.Favorites) { filter = HistoryFilter.Favorites } }
                items(folders, key = { it.id }) { f -> Choice(f.name, effective == HistoryFilter.Folder(f.id)) { filter = HistoryFilter.Folder(f.id) } }
                item { Choice(stringResource(R.string.archived), inArchive) { filter = HistoryFilter.Archived } }
            }
            if (selectedFolder != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Folder, null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(Space.sm))
                    Text(selectedFolder.name, color = c.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton({ folderDialog = FolderDialog(selectedFolder) }, modifier = Modifier.heightIn(min = Dimens.touch)) { Text(stringResource(R.string.rename), color = c.accent) }
                    TextButton({ deletingFolder = selectedFolder }, modifier = Modifier.heightIn(min = Dimens.touch)) { Text(stringResource(R.string.folder_delete), color = c.danger) }
                }
            } else if (searching) {
                Text(stringResource(R.string.history_results, shown.size), color = c.textMuted, style = MaterialTheme.typography.labelMedium)
            } else if (inArchive && shown.isNotEmpty()) {
                Text(stringResource(R.string.history_archive_note), color = c.textMuted, style = MaterialTheme.typography.labelMedium)
            }
        }
        if (shown.isEmpty()) EmptyState(
            when { searching -> Icons.Default.SearchOff; inArchive -> Icons.Default.Archive; selectedFolder != null -> Icons.Default.Folder; else -> Icons.Default.ChatBubbleOutline },
            stringResource(when { searching -> R.string.no_results; inArchive -> R.string.archived; selectedFolder != null -> R.string.folders; else -> R.string.history }),
            stringResource(when { searching -> R.string.history_no_match; inArchive -> R.string.no_archived; selectedFolder != null -> R.string.no_chats_in_folder; else -> R.string.no_chats }),
            Modifier.weight(1f),
        ) else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            grouped?.let { g ->
                DateGroup.values().forEach { grp ->
                    val list = g[grp].orEmpty()
                    if (list.isNotEmpty()) {
                        item(key = "h-$grp") { Text(stringResource(grp.label).uppercase(), color = c.accent, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 4.dp, top = Space.sm)) }
                        items(list, key = { it.id }) { conv -> ConversationCard(conv, vm, folders, previews[conv.id], conv.id == currentId, inArchive, onBack, { renaming = conv }, { moving = conv }, { deleting = conv }, Modifier.animateItem()) }
                    }
                }
            } ?: items(shown, key = { it.id }) { conv ->
                ConversationCard(conv, vm, folders, previews[conv.id], conv.id == currentId, inArchive, onBack, { renaming = conv }, { moving = conv }, { deleting = conv }, Modifier.animateItem())
            }
        }
    }

    deleting?.let { conv ->
        AuraDialog(stringResource(R.string.delete_confirm_title), { deleting = null }, stringResource(R.string.delete), { vm.delete(conv.id); deleting = null }, stringResource(R.string.cancel), destructive = true) {
            Text(conv.title, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.delete_chat_msg), color = c.textMuted)
        }
    }
    renaming?.let { conv ->
        var name by remember(conv.id) { mutableStateOf(conv.title) }
        AuraDialog(stringResource(R.string.rename), { renaming = null }, stringResource(R.string.save), { vm.rename(conv.id, name); renaming = null }, stringResource(R.string.cancel), confirmEnabled = name.isNotBlank()) {
            AuraTextField(name, { name = it.take(120) }, stringResource(R.string.chat_title), singleLine = true)
        }
    }
    deletingFolder?.let { f ->
        AuraDialog(stringResource(R.string.folder_delete), { deletingFolder = null }, stringResource(R.string.delete), { vm.deleteFolder(f.id); deletingFolder = null }, stringResource(R.string.cancel), destructive = true) {
            Text(stringResource(R.string.folder_delete_msg), color = c.textMuted)
        }
    }
    folderDialog?.let { d ->
        var name by remember(d) { mutableStateOf(d.folder?.name.orEmpty()) }
        AuraDialog(
            stringResource(if (d.folder == null) R.string.folder_new else R.string.folder_rename), { folderDialog = null },
            stringResource(if (d.folder == null) R.string.create else R.string.save),
            { if (d.folder == null) vm.createFolder(name) else vm.renameFolder(d.folder.id, name); folderDialog = null },
            stringResource(R.string.cancel), confirmEnabled = name.isNotBlank(),
        ) { AuraTextField(name, { name = it.take(60) }, stringResource(R.string.folder_name), singleLine = true) }
    }
    moving?.let { conv ->
        AuraDialog(stringResource(R.string.move_to_folder), { moving = null }, "", {}, stringResource(R.string.cancel), confirmEnabled = false) {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                item { FolderChoice(stringResource(R.string.folder_none), conv.folderId == null || conv.folderId !in folderIds) { vm.moveToFolder(conv.id, null); moving = null } }
                items(folders, key = { it.id }) { f -> FolderChoice(f.name, conv.folderId == f.id) { vm.moveToFolder(conv.id, f.id); moving = null } }
            }
        }
    }
}

@Composable
private fun ConversationCard(
    conv: ConversationEntity, vm: ChatViewModel, folders: List<FolderEntity>, preview: String?, current: Boolean, inArchive: Boolean,
    onOpened: () -> Unit, onRename: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit, modifier: Modifier,
) {
    val c = Aura
    GlassCard(modifier.fillMaxWidth(), strong = current, onClick = { vm.select(conv.id); onOpened() }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(3.dp).height(44.dp).clip(CircleShape).background(if (current) c.accent else c.borderLo))
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AuraText(conv.title, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    if (current) { Spacer(Modifier.width(Space.sm)); StatusChip(stringResource(R.string.history_current)) }
                }
                val text = preview?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
                if (text.isNotEmpty()) AuraText(text, style = MaterialTheme.typography.bodySmall, color = c.textMuted, maxLines = 2)
                val folderName = conv.folderId?.let { id -> folders.firstOrNull { it.id == id }?.name }
                val meta = listOfNotNull(
                    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(conv.updatedAt)),
                    folderName, conv.model,
                ).joinToString(" · ")
                Text(meta, color = c.textMuted.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (!inArchive) AuraIconButton(if (conv.favorite) Icons.Default.Star else Icons.Default.StarBorder, stringResource(R.string.favorite), { vm.toggleFavorite(conv.id) }, tint = if (conv.favorite) c.accent else c.textMuted, compact = true)
            var menu by remember { mutableStateOf(false) }
            Box {
                AuraIconButton(Icons.Default.MoreVert, stringResource(R.string.more_actions), { menu = true }, tint = c.textMuted, compact = true)
                AuraMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text(stringResource(R.string.rename)) }, { menu = false; onRename() }, leadingIcon = { Icon(Icons.Default.Edit, null) })
                    if (!inArchive) DropdownMenuItem({ Text(stringResource(R.string.move_to_folder)) }, { menu = false; onMove() }, leadingIcon = { Icon(Icons.Default.Folder, null) })
                    if (inArchive) DropdownMenuItem({ Text(stringResource(R.string.restore)) }, { menu = false; vm.setArchived(conv.id, false) }, leadingIcon = { Icon(Icons.Default.Unarchive, null) })
                    else DropdownMenuItem({ Text(stringResource(R.string.archive)) }, { menu = false; vm.setArchived(conv.id, true) }, leadingIcon = { Icon(Icons.Default.Archive, null) })
                    DropdownMenuItem({ Text(stringResource(R.string.delete), color = c.danger) }, { menu = false; onDelete() }, leadingIcon = { Icon(Icons.Default.Delete, null, tint = c.danger) })
                }
            }
        }
    }
}

@Composable
private fun FolderChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dimens.touch).clip(Radius.md).selectable(selected = selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, null)
        Spacer(Modifier.width(Space.sm))
        Text(label, maxLines = 1)
    }
}
