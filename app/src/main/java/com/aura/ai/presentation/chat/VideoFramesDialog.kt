package com.aura.ai.presentation.chat

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aura.ai.R
import com.aura.ai.core.video.FramePlan
import com.aura.ai.design.*
import com.aura.ai.media.VideoFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Preview and selection of extracted video frames. Selected frames become ordinary image attachments. */
@Composable
fun VideoFramesDialog(state: VideoState, onCount: (Int) -> Unit, onToggle: (Int) -> Unit, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val c = Aura
    AlertDialog(
        onDismissRequest = onCancel, containerColor = c.surface, shape = Radius.xl, titleContentColor = c.text, textContentColor = c.textMuted,
        title = { Text(state.info?.name ?: stringResource(R.string.video_title), maxLines = 1) },
        text = {
            Column(Modifier.widthIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text(stringResource(R.string.video_hint), color = c.textMuted, style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.video_frame_count), color = c.text, style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    listOf(3, 6, 9, 12).forEach { n ->
                        FilterChip(state.count == n, { onCount(n) }, { Text("$n") }, enabled = !state.busy, modifier = Modifier.minimumInteractiveComponentSize())
                    }
                }
                if (state.busy) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, strokeWidth = 2.dp)
                    Text(stringResource(R.string.video_extracting), color = c.textMuted, style = MaterialTheme.typography.bodySmall)
                }
                LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.heightIn(max = 320.dp), horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    items(state.frames, key = { it.index }) { f -> FrameTile(f, f.index in state.selected) { onToggle(f.index) } }
                }
            }
        },
        confirmButton = { TextButton(onConfirm, enabled = !state.busy && state.selected.isNotEmpty()) { Text(stringResource(R.string.video_add_frames, state.selected.size)) } },
        dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun FrameTile(f: VideoFrame, selected: Boolean, onToggle: () -> Unit) {
    val c = Aura
    val bmp by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, f.file) {
        // Thumbnails are decoded at reduced size off the main thread; the full-size JPEG stays on disk.
        value = withContext(Dispatchers.IO) {
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.file.path, b)
            val o = BitmapFactory.Options().apply { inSampleSize = com.aura.ai.core.img.ImageMath.sampleSize(b.outWidth, b.outHeight, 256) }
            BitmapFactory.decodeFile(f.file.path, o)?.asImageBitmap()
        }
    }
    val label = FramePlan.label(f.timeUs)
    val desc = stringResource(if (selected) R.string.video_frame_selected else R.string.video_frame_unselected, label)
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(Radius.md)
            .border(BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c.accent else c.borderLo), Radius.md)
            .toggleable(selected, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { contentDescription = desc },
    ) {
        bmp?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Text(label, color = c.text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.BottomStart).padding(4.dp).clip(RoundedCornerShape(6.dp)).background(c.glassStrong).padding(horizontal = 4.dp))
        if (selected) Icon(Icons.Default.CheckCircle, null, tint = c.accent, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp))
    }
}
