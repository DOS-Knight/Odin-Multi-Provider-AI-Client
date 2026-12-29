package com.aura.ai.presentation.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.aura.ai.R
import com.aura.ai.design.*
import com.aura.ai.media.TtsController

/**
 * Mini-player shown above the composer while a message is being read aloud. Controls the real [TtsController]
 * (pause/resume, previous/next paragraph, speed, pitch, voice). It lives with the chat screen; it is not a
 * background service, so playback stops when the app is closed (documented limitation).
 */
@Composable
fun SpeechPlayer(tts: TtsController, modifier: Modifier = Modifier) {
    val pb by tts.playback.collectAsState()
    val p = pb ?: return
    val c = Aura
    var open by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.xs).glass(Radius.xl).padding(horizontal = Space.sm, vertical = Space.xs)) {
        // Media transport controls keep their conventional left-to-right order in every UI language.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Row(verticalAlignment = Alignment.CenterVertically) {
            AuraIconButton(Icons.Default.SkipPrevious, stringResource(R.string.speech_prev), tts::previous, tint = c.text, compact = true)
            AuraIconButton(
                if (p.paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                stringResource(if (p.paused) R.string.speech_play else R.string.speech_pause),
                { if (p.paused) tts.resume() else tts.pause() }, tint = c.accent, compact = true)
            AuraIconButton(Icons.Default.SkipNext, stringResource(R.string.speech_next), tts::next, tint = c.text, compact = true)
            Column(Modifier.weight(1f).padding(horizontal = Space.sm)) {
                Text(stringResource(R.string.speech_progress, p.index + 1, p.total), color = c.textMuted, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                // current paragraph indication (in-app only; the notification deliberately never shows message text)
                if (p.preview.isNotBlank()) Text(p.preview, color = c.text, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                LinearProgressIndicator(
                    progress = { (p.index + 1f) / p.total.coerceAtLeast(1) }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    color = c.accent, trackColor = c.glassStrong,
                )
            }
            AuraIconButton(if (open) Icons.Default.ExpandLess else Icons.Default.Tune, stringResource(R.string.speech_options), { open = !open }, tint = c.textMuted, compact = true)
            AuraIconButton(Icons.Default.Close, stringResource(R.string.stop_speaking), tts::stop, tint = c.textMuted, compact = true)
        } }
        AnimatedVisibility(open) {
            Column(Modifier.padding(horizontal = Space.sm, vertical = Space.xs)) {
                Text("${stringResource(R.string.speech_speed)}: ${"%.2f".format(p.rate)}×", color = c.textMuted, style = MaterialTheme.typography.labelMedium)
                var rate by remember(p.rate) { mutableFloatStateOf(p.rate) }
                Slider(rate, { rate = it }, valueRange = 0.5f..2f, onValueChangeFinished = { tts.setRate(rate) })
                Text("${stringResource(R.string.speech_pitch)}: ${"%.2f".format(p.pitch)}", color = c.textMuted, style = MaterialTheme.typography.labelMedium)
                var pitch by remember(p.pitch) { mutableFloatStateOf(p.pitch) }
                Slider(pitch, { pitch = it }, valueRange = 0.5f..2f, onValueChangeFinished = { tts.setPitch(pitch) })
                var menu by remember { mutableStateOf(false) }
                Box {
                    TextButton({ menu = true }, modifier = Modifier.heightIn(min = Dimens.touch)) {
                        Icon(Icons.Default.RecordVoiceOver, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                        Text("${stringResource(R.string.speech_voice)}: ${p.voice ?: stringResource(R.string.speech_voice_default)}", maxLines = 1)
                    }
                    AuraMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text(stringResource(R.string.speech_voice_default)) }, { menu = false; tts.setVoice(null) })
                        tts.voices().forEach { v -> DropdownMenuItem({ Text(v, maxLines = 1) }, { menu = false; tts.setVoice(v) }) }
                    }
                }
            }
        }
    }
}
