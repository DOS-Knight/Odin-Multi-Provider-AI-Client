package com.aura.ai.presentation.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.aura.ai.R
import com.aura.ai.core.error.AuraException
import com.aura.ai.core.error.ErrorKind
import com.aura.ai.data.prefs.SettingsStore
import com.aura.ai.data.repo.ComposerInbox
import com.aura.ai.data.repo.ProviderRepository
import com.aura.ai.design.*
import com.aura.ai.domain.model.ProviderType
import com.aura.ai.media.AttachmentRepository
import com.aura.ai.media.AudioPlayer
import com.aura.ai.media.AudioRecorder
import com.aura.ai.presentation.common.errorMessage
import com.aura.ai.presentation.providers.ScreenScaffold
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject

data class Transcribing(val path: String, val progress: Float)

@HiltViewModel
class RecorderViewModel @Inject constructor(
    val recorder: AudioRecorder, val player: AudioPlayer, private val attachments: AttachmentRepository,
    private val settings: SettingsStore, private val providers: ProviderRepository, private val inbox: ComposerInbox,
) : ViewModel() {
    private val _files = MutableStateFlow(recorder.recordings()); val files: StateFlow<List<File>> = _files.asStateFlow()
    private val _transcribing = MutableStateFlow<Transcribing?>(null); val transcribing: StateFlow<Transcribing?> = _transcribing.asStateFlow()
    private val _error = MutableStateFlow<Pair<String, String?>?>(null); val error: StateFlow<Pair<String, String?>?> = _error.asStateFlow()
    private var job: Job? = null
    private fun refresh() { _files.value = recorder.recordings() }
    fun clearError() { _error.value = null; recorder.clearError() }

    fun start() { clearError(); player.stop(); recorder.start() }
    fun stop() { recorder.stop(); refresh() }
    fun pause() = recorder.pause()
    fun resume() = recorder.resume()
    /** Discards the current recording without saving it. */
    fun cancelRecording() { recorder.cancel(); refresh() }
    fun delete(f: File) { if (player.state.value.playingPath == f.absolutePath) player.stop(); f.delete(); refresh() }

    /** Transcribes with the provider chosen in Voice settings; the text goes to the chat composer. Cancellable. */
    fun transcribe(f: File, onDone: () -> Unit) {
        job?.cancel(); clearError()
        job = viewModelScope.launch {
            try {
                val s = settings.settings.first()
                val cfg = providers.get(s.transcribeProviderId)?.takeIf { it.enabled && (it.type == ProviderType.OPENAI_COMPATIBLE || it.type == ProviderType.OPENAI_RESPONSES) }
                if (cfg == null || s.transcribeModel.isBlank()) throw AuraException(ErrorKind.TRANSCRIBE_NOT_CONFIGURED)
                _transcribing.value = Transcribing(f.absolutePath, 0f)
                val text = attachments.transcribe(f, f.name, "audio/mp4", cfg.baseUrl, cfg.apiKey, cfg.authMode, cfg.authHeader, s.transcribeModel, cfg.timeoutSec) {
                    _transcribing.value = Transcribing(f.absolutePath, it)
                }
                inbox.put(text.trim()); onDone()
            } catch (e: CancellationException) { throw e
            } catch (e: AuraException) { _error.value = e.kind.name to e.detail
            } catch (e: Exception) { _error.value = "UNKNOWN" to e.message?.take(120)
            } finally { _transcribing.value = null }
        }
    }
    fun cancelTranscribe() { job?.cancel() }
    override fun onCleared() { recorder.cancel(); player.stop(); job?.cancel() }
}

/**
 * Live input level: one bar per recent 100 ms microphone reading (real MediaRecorder amplitude, log-scaled).
 * Nothing is drawn while idle, and bars freeze while paused; there is no decorative animation.
 */
@Composable
private fun LevelBars(levels: List<Float>, paused: Boolean, modifier: Modifier = Modifier) {
    val color = if (paused) Aura.textMuted else Aura.accent
    val track = Aura.glassStrong
    androidx.compose.foundation.Canvas(modifier) {
        val n = com.aura.ai.core.audio.LevelMeter.DEFAULT_HISTORY
        val slot = size.width / n
        val barW = (slot * 0.6f).coerceAtLeast(1f)
        val mid = size.height / 2f
        // faint baseline so the area reads as a meter even when silent
        drawLine(track, androidx.compose.ui.geometry.Offset(0f, mid), androidx.compose.ui.geometry.Offset(size.width, mid), strokeWidth = 1.dp.toPx())
        levels.forEachIndexed { i, v ->
            val x = size.width - (levels.size - i) * slot + slot / 2f
            val half = (v * size.height / 2f).coerceAtLeast(1.dp.toPx())
            drawLine(color, androidx.compose.ui.geometry.Offset(x, mid - half), androidx.compose.ui.geometry.Offset(x, mid + half), strokeWidth = barW, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

private fun mmss(ms: Long): String { val s = ms / 1000; return "%02d:%02d".format(s / 60, s % 60) }

@Composable
fun RecorderScreen(onBack: () -> Unit, onDone: () -> Unit, vm: RecorderViewModel = hiltViewModel()) {
    val ctx = LocalContext.current
    val c = Aura
    val rec by vm.recorder.state.collectAsStateWithLifecycle()
    val play by vm.player.state.collectAsStateWithLifecycle()
    val files by vm.files.collectAsStateWithLifecycle()
    val tr by vm.transcribing.collectAsStateWithLifecycle()
    val err by vm.error.collectAsStateWithLifecycle()
    var denied by remember { mutableStateOf(false) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) { denied = false; vm.start() } else denied = true }
    fun startRecording() {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.start()
        else perm.launch(Manifest.permission.RECORD_AUDIO)
    }
    val df = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    var confirmDiscard by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<File?>(null) }
    val reduce = LocalReduceMotion.current

    ScreenScaffold(stringResource(R.string.voice_recorder), onBack) {
        Column(Modifier.padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            if (denied) ErrorBanner(stringResource(R.string.mic_denied), actionLabel = stringResource(R.string.dismiss), onAction = { denied = false })
            rec.error?.let { ErrorBanner(it, actionLabel = stringResource(R.string.dismiss), onAction = vm::clearError) }
            err?.let { (k, d) -> ErrorBanner(errorMessage(k, d), actionLabel = stringResource(R.string.dismiss), onAction = vm::clearError) }
            // ── recording panel: state chip, timer, live meter, controls ──
            GlassCard(Modifier.fillMaxWidth(), strong = true, liquid = rec.recording && !rec.paused) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    val stateLabel = stringResource(when { rec.recording && rec.paused -> R.string.rec_state_paused; rec.recording -> R.string.rec_state_recording; else -> R.string.rec_state_ready })
                    val tone = when { rec.recording && rec.paused -> c.warning; rec.recording -> c.danger; else -> c.textMuted }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        if (rec.recording && !rec.paused) {
                            val t = rememberInfiniteTransition(label = "rec")
                            val a by if (reduce) remember { mutableStateOf(1f) } else t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "dot")
                            Box(Modifier.size(10.dp).alpha(a).background(c.danger, CircleShape))
                        }
                        StatusChip(stateLabel, tone = tone)
                    }
                    Text(mmss(rec.elapsedMs), color = if (rec.recording) c.text else c.textMuted, style = MaterialTheme.typography.displayLarge, modifier = if (rec.recording) Modifier else Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    LevelBars(rec.levels, rec.paused, Modifier.fillMaxWidth().height(64.dp).clip(Radius.md).background(c.glass).padding(horizontal = Space.sm).semantics { contentDescription = ctx.getString(R.string.input_level) })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        // discard (left) – only while a recording exists
                        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                            if (rec.recording) RoundControl(Icons.Default.Delete, stringResource(R.string.cancel_recording), { confirmDiscard = true }, 52.dp, c.textMuted)
                        }
                        // main control: start / finish
                        if (rec.recording) RoundControl(Icons.Default.Stop, stringResource(R.string.stop_recording), vm::stop, 76.dp, c.onAccent, filled = true)
                        else RoundControl(Icons.Default.Mic, stringResource(R.string.start_recording), ::startRecording, 76.dp, c.onAccent, filled = true)
                        // pause / resume (right)
                        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                            if (rec.recording) RoundControl(
                                if (rec.paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                stringResource(if (rec.paused) R.string.resume_recording else R.string.pause_recording),
                                { if (rec.paused) vm.resume() else vm.pause() }, 52.dp, c.accent,
                            )
                        }
                    }
                    if (!rec.recording) Text(stringResource(R.string.rec_idle_hint), color = c.textMuted, style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            Text(stringResource(R.string.recordings), color = c.accent, style = MaterialTheme.typography.labelMedium)
            if (files.isNotEmpty()) Text(stringResource(R.string.rec_transcribe_note), color = c.textMuted, style = MaterialTheme.typography.bodySmall)
        }
        LazyColumn(Modifier.weight(1f).padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm), contentPadding = PaddingValues(top = Space.sm, bottom = Space.xxl)) {
            if (files.isEmpty()) item { EmptyState(Icons.Default.GraphicEq, stringResource(R.string.recordings_empty_t), stringResource(R.string.recordings_empty_b)) }
            items(files, key = { it.absolutePath }) { f ->
                val playing = play.playingPath == f.absolutePath
                val busy = tr?.path == f.absolutePath
                GlassCard(Modifier.fillMaxWidth().animateItem()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        RoundControl(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, stringResource(if (playing) R.string.stop else R.string.play), { vm.player.toggle(f) }, 44.dp, c.accent)
                        Column(Modifier.weight(1f)) {
                            Text(df.format(Date(f.lastModified())), color = c.text, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text(sizeLabel(f.length()), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
                        }
                        if (busy) AuraIconButton(Icons.Default.Close, stringResource(R.string.cancel), vm::cancelTranscribe, compact = true)
                        else AuraIconButton(Icons.Default.TextSnippet, stringResource(R.string.transcribe), { vm.transcribe(f, onDone) }, enabled = tr == null, tint = c.accent, compact = true)
                        AuraIconButton(Icons.Default.Delete, stringResource(R.string.delete), { deleting = f }, tint = c.textMuted, enabled = !busy, compact = true)
                    }
                    if (playing && play.durationMs > 0) {
                        Slider(play.positionMs.toFloat(), { vm.player.seek(it.toInt()) }, valueRange = 0f..play.durationMs.toFloat(),
                            colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(mmss(play.positionMs.toLong()), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
                            Text(mmss(play.durationMs.toLong()), color = c.textMuted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (busy) {
                        Spacer(Modifier.height(Space.sm))
                        Text(stringResource(R.string.transcribing) + " ${((tr?.progress ?: 0f) * 100).toInt()}%", color = c.textMuted, style = MaterialTheme.typography.labelMedium)
                        LinearProgressIndicator(progress = { tr?.progress ?: 0f }, Modifier.fillMaxWidth().padding(top = 4.dp), color = c.accent)
                        Text(stringResource(R.string.rec_open_chat), color = c.textMuted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
    if (confirmDiscard) AuraDialog(
        title = stringResource(R.string.rec_discard_title), onDismiss = { confirmDiscard = false }, dismissText = stringResource(R.string.cancel),
        confirmText = stringResource(R.string.rec_discard), onConfirm = { confirmDiscard = false; vm.cancelRecording() }, destructive = true,
    ) { Text(stringResource(R.string.rec_discard_msg)) }
    deleting?.let { f ->
        AuraDialog(
            title = stringResource(R.string.delete_confirm_title), onDismiss = { deleting = null }, dismissText = stringResource(R.string.cancel),
            confirmText = stringResource(R.string.delete), onConfirm = { vm.delete(f); deleting = null }, destructive = true,
        ) { Text(stringResource(R.string.rec_delete_msg)) }
    }
}

private fun sizeLabel(bytes: Long): String = if (bytes >= 1024 * 1024) "%.1f MB".format(bytes / 1048576.0) else "${bytes / 1024} KB"

/** Round icon control (>= 48dp touch target): [filled] uses the accent gradient, otherwise a glass disc. */
@Composable
private fun RoundControl(icon: androidx.compose.ui.graphics.vector.ImageVector, description: String, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp, tint: androidx.compose.ui.graphics.Color, filled: Boolean = false) {
    val c = Aura
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val press = rememberPressState(source)
    Box(
        Modifier.size(size).pressScale(press).then(if (filled) Modifier.shadow(10.dp, CircleShape, ambientColor = c.accent.copy(0.4f), spotColor = c.accent.copy(0.45f)) else Modifier)
            .clip(CircleShape)
            .then(if (filled) Modifier.background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(c.accent, c.accent2))) else Modifier.glass(CircleShape))
            .clickable(interactionSource = source, indication = null, role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, description, tint = tint, modifier = Modifier.size(size * 0.42f)) }
}
