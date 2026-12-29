package com.aura.ai.presentation.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aura.ai.R
import com.aura.ai.data.local.BookmarkRow
import com.aura.ai.design.*
import com.aura.ai.presentation.providers.ScreenScaffold

/**
 * All bookmarked messages, newest bookmark first, filterable by message text or conversation title.
 * Tapping a card opens the conversation scrolled to that message. Bookmarks of deleted messages or conversations are
 * removed by the database (foreign-key cascade), so no row here can point at a missing message.
 */
@Composable
fun BookmarksScreen(onBack: () -> Unit, onOpened: () -> Unit, vm: ChatViewModel) {
    val rows by vm.bookmarkRows.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }
    val c = Aura
    val shown = remember(rows, q) {
        val n = q.trim()
        if (n.isEmpty()) rows else rows.filter { it.message.content.contains(n, ignoreCase = true) || it.conversationTitle.contains(n, ignoreCase = true) }
    }
    ScreenScaffold(stringResource(R.string.bookmarks), onBack) {
        if (rows.isEmpty()) {
            EmptyState(Icons.Default.BookmarkBorder, stringResource(R.string.no_bookmarks), stringResource(R.string.no_bookmarks_body), Modifier.weight(1f))
        } else {
            Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                AuraTextField(
                    q, { q = it }, stringResource(R.string.bookmarks_search),
                    trailing = if (q.isNotEmpty()) ({ AuraIconButton(Icons.Default.Close, stringResource(R.string.clear_search), { q = "" }, tint = c.textMuted, compact = true) }) else null,
                )
                Text(stringResource(R.string.bookmarks_count, shown.size), color = c.textMuted, style = MaterialTheme.typography.labelMedium)
            }
            if (shown.isEmpty()) EmptyState(Icons.Default.SearchOff, stringResource(R.string.no_results), stringResource(R.string.history_no_match), Modifier.weight(1f))
            else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                items(shown, key = { it.message.id }) { row -> BookmarkCard(row, vm, onOpened, Modifier.animateItem()) }
            }
        }
    }
}

@Composable
private fun BookmarkCard(row: BookmarkRow, vm: ChatViewModel, onOpened: () -> Unit, modifier: Modifier) {
    val c = Aura
    val fromUser = row.message.role == "user"
    GlassCard(modifier.fillMaxWidth(), onClick = { vm.openBookmark(row.message); onOpened() }) {
        Row(verticalAlignment = Alignment.Top) {
            Box(Modifier.width(3.dp).height(64.dp).clip(CircleShape).background(accentBrush(c)))
            Spacer(Modifier.width(Space.md))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ChatBubbleOutline, null, tint = c.accent, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(row.conversationTitle, Modifier.weight(1f), color = c.accent, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                AuraText(row.message.content.ifBlank { "…" }, style = MaterialTheme.typography.bodyMedium, maxLines = 4)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    StatusChip(stringResource(if (fromUser) R.string.role_you else R.string.role_assistant), tone = if (fromUser) c.accent2 else c.accent)
                    Text(
                        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(row.message.createdAt)),
                        color = c.textMuted, style = MaterialTheme.typography.labelSmall, maxLines = 1,
                    )
                }
            }
            AuraIconButton(Icons.Default.Bookmark, stringResource(R.string.bookmark_remove), { vm.removeBookmark(row.message.id) }, tint = c.accent, compact = true)
        }
    }
}

private fun accentBrush(c: AuraColors) = androidx.compose.ui.graphics.Brush.verticalGradient(listOf(c.accent, c.accent2))
