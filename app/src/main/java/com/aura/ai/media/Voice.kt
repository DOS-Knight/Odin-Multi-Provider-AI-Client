package com.aura.ai.media

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.aura.ai.core.audio.LevelMeter
import com.aura.ai.core.text.SpeechLang
import com.aura.ai.core.text.SpeechText
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** [levels] is a rolling history of REAL microphone levels (see LevelMeter); it is empty when nothing is recording. */
data class RecorderState(
    val recording: Boolean = false, val elapsedMs: Long = 0, val level: Float = 0f, val error: String? = null,
    val paused: Boolean = false, val levels: List<Float> = emptyList(),
)

/** Records AAC/MP4 (.m4a) with MediaRecorder into filesDir/recordings. RECORD_AUDIO must already be granted. */
@Singleton
class AudioRecorder @Inject constructor(@ApplicationContext private val ctx: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var ticker: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(RecorderState())
    val state: StateFlow<RecorderState> = _state.asStateFlow()
    val dir get() = File(ctx.filesDir, "recordings").apply { mkdirs() }

    @Suppress("DEPRECATION")
    fun start() {
        if (recorder != null) return
        val f = File(dir, "rec_${System.currentTimeMillis()}.m4a")
        try {
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC); r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC); r.setAudioEncodingBitRate(96_000); r.setAudioSamplingRate(44_100)
            r.setOutputFile(f.absolutePath); r.prepare(); r.start()
            recorder = r; file = f
        } catch (e: Exception) { f.delete(); recorder?.release(); recorder = null; _state.value = RecorderState(error = e.message ?: "record failed"); return }
        val t0 = System.currentTimeMillis()
        pausedTotal = 0L; pausedAt = 0L
        ticker = scope.launch {
            var levels = emptyList<Float>()
            while (isActive) {
                val now = System.currentTimeMillis()
                if (pausedAt != 0L) {
                    // paused: time and levels are frozen, nothing is drawn as "input"
                    _state.value = RecorderState(true, pausedAt - t0 - pausedTotal, 0f, null, paused = true, levels = levels)
                } else {
                    val level = LevelMeter.level(runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0))
                    levels = LevelMeter.push(levels, level)
                    _state.value = RecorderState(true, now - t0 - pausedTotal, level, null, levels = levels)
                }
                delay(100)
            }
        }
    }

    private var pausedAt = 0L
    private var pausedTotal = 0L

    /** MediaRecorder.pause/resume exist from API 24 (minSdk is 26). */
    fun pause() {
        val r = recorder ?: return
        if (pausedAt == 0L && runCatching { r.pause() }.isSuccess) pausedAt = System.currentTimeMillis()
    }
    fun resume() {
        val r = recorder ?: return
        if (pausedAt != 0L && runCatching { r.resume() }.isSuccess) { pausedTotal += System.currentTimeMillis() - pausedAt; pausedAt = 0L }
    }

    /** Returns the finished file, or null if nothing usable was recorded. */
    fun stop(): File? {
        ticker?.cancel(); val r = recorder ?: return null; val f = file
        recorder = null; file = null; pausedAt = 0L
        val ok = runCatching { r.stop() }.isSuccess // throws if stopped immediately: file is invalid then
        r.release(); _state.value = RecorderState()
        return if (ok && f != null && f.length() > 0) f else { f?.delete(); null }
    }

    fun cancel() { stop()?.delete() }
    fun clearError() { _state.value = _state.value.copy(error = null) }
    fun recordings(): List<File> = dir.listFiles { f -> f.extension == "m4a" }?.sortedByDescending { it.lastModified() }.orEmpty()
}

data class PlayerState(val playingPath: String? = null, val positionMs: Int = 0, val durationMs: Int = 0, val error: Boolean = false)

@Singleton
class AudioPlayer @Inject constructor() {
    private var mp: MediaPlayer? = null
    private var ticker: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    fun toggle(file: File) { if (_state.value.playingPath == file.absolutePath) stop() else play(file) }

    fun play(file: File) {
        stop()
        try {
            val p = MediaPlayer().apply { setDataSource(file.absolutePath); prepare(); start(); setOnCompletionListener { this@AudioPlayer.stop() } }
            mp = p; _state.value = PlayerState(file.absolutePath, 0, p.duration)
            ticker = scope.launch { while (isActive) { _state.value = _state.value.copy(positionMs = runCatching { p.currentPosition }.getOrDefault(0)); delay(200) } }
        } catch (e: Exception) { stop(); _state.value = PlayerState(error = true) }
    }

    fun seek(ms: Int) { runCatching { mp?.seekTo(ms) } }
    fun stop() { ticker?.cancel(); runCatching { mp?.stop() }; mp?.release(); mp = null; _state.value = PlayerState() }
}

/** Android's own text-to-speech engine. Fails visibly when the language's voice data is missing. */
@Singleton
class TtsController @Inject constructor(@ApplicationContext private val ctx: Context) {
    sealed interface Error { data object NoEngine : Error; data class MissingLanguage(val tag: String) : Error }
    private var tts: TextToSpeech? = null
    private var ready = false
    private val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val speechAttrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private var focusRequest: AudioFocusRequest? = null
    @Volatile private var pausedByFocus = false

    /** Another app took the audio: a permanent loss stops reading, a transient loss (call, navigation prompt) pauses and resumes on regain. */
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> { pausedByFocus = false; stop() }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                if (job != null && !paused) { pausedByFocus = true; pauseInternal(abandonFocus = false) }
            AudioManager.AUDIOFOCUS_GAIN -> if (pausedByFocus) { pausedByFocus = false; resume() }
        }
    }
    private fun acquireFocus(): Boolean {
        val req = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(speechAttrs).setOnAudioFocusChangeListener(focusListener).setWillPauseWhenDucked(true).build().also { focusRequest = it }
        return audioManager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }
    private fun abandonFocus() { focusRequest?.let { audioManager.abandonAudioFocusRequest(it) } }
    private var pending: (() -> Unit)? = null
    private val _speakingId = MutableStateFlow<String?>(null)
    val speakingId: StateFlow<String?> = _speakingId.asStateFlow()
    private val _error = MutableStateFlow<Error?>(null)
    val error: StateFlow<Error?> = _error.asStateFlow()
    fun clearError() { _error.value = null }

    private fun ensure(then: () -> Unit) {
        if (ready) { then(); return }
        pending = then
        if (tts != null) return
        tts = TextToSpeech(ctx) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ready = true
                tts?.setAudioAttributes(speechAttrs)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    // Each item is its own utterance; onDone advances to the next paragraph (see onItemDone).
                    override fun onDone(id: String?) { onItemDone(id) }
                    @Deprecated("Deprecated in Java") override fun onError(id: String?) { job = null; paused = false; abandonFocus(); publish() }
                })
                pending?.invoke(); pending = null
            } else { _error.value = Error.NoEngine; tts = null }
        }
    }

    /** One spoken unit (a paragraph-sized chunk in a single language). */
    private class Item(val locale: Locale, val text: String)
    private class Job(val id: String, val items: List<Item>)
    @Volatile private var job: Job? = null
    @Volatile private var index = 0
    @Volatile private var generation = 0

    /** Public playback state for the mini-player. [index]/[total] count paragraphs. */
    data class Playback(val id: String, val index: Int, val total: Int, val paused: Boolean, val rate: Float, val pitch: Float, val voice: String?, val preview: String = "")
    private val _playback = MutableStateFlow<Playback?>(null)
    val playback: StateFlow<Playback?> = _playback.asStateFlow()
    private var rate = 1f
    private var pitch = 1f
    private var voiceName: String? = null
    private var paused = false

    private fun publish() {
        val j = job
        _playback.value = if (j == null) null else Playback(j.id, index, j.items.size, paused, rate, pitch, voiceName, j.items.getOrNull(index)?.text?.replace(Regex("\\s+"), " ")?.take(100).orEmpty())
        _speakingId.value = j?.id
    }

    /**
     * [markdown] is cleaned for speech and split per paragraph by detected language ([SpeechLang]); each language is
     * spoken in turn with its own voice. Languages with no installed voice are skipped and reported, never read with a wrong voice.
     */
    fun speak(id: String, markdown: String, rate: Float, codeOmitted: String, uiLanguage: String = Locale.getDefault().language) {
        val text = SpeechText.clean(markdown, codeOmitted)
        if (text.isBlank()) return
        ensure {
            val t = tts ?: return@ensure
            val missing = LinkedHashSet<String>()
            val items = ArrayList<Item>()
            SpeechLang.segments(text, uiLanguage).forEach { seg ->
                val locale = Locale.forLanguageTag(seg.tag)
                if (t.isLanguageAvailable(locale) < TextToSpeech.LANG_AVAILABLE) missing.add(locale.toLanguageTag())
                else SpeechText.chunks(seg.text).forEach { items.add(Item(locale, it)) }
            }
            if (missing.isNotEmpty()) _error.value = Error.MissingLanguage(missing.first())
            if (items.isEmpty()) return@ensure
            this.rate = rate; paused = false
            val fresh = job == null
            job = Job(id, items); index = 0
            play()
            // start the service only AFTER the state is published: onStartCommand reads it and would otherwise stop itself (race when this runs off the main thread)
            if (fresh && job != null) SpeechPlaybackService.start(ctx)
        }
    }

    private fun play() {
        val j = job ?: return; val t = tts ?: return
        val item = j.items[index]
        if (!acquireFocus()) { job = null; paused = false; publish(); return }  // e.g. during a phone call: never talk over it
        val gen = ++generation
        t.setSpeechRate(rate); t.setPitch(pitch)
        val v = voiceName?.let { n -> t.voices?.firstOrNull { it.name == n && it.locale.language == item.locale.language } }
        if (v != null) t.voice = v else t.language = item.locale
        paused = false
        publish()
        t.speak(item.text, TextToSpeech.QUEUE_FLUSH, null, "${j.id}#$index#$gen")
    }

    private fun onItemDone(uid: String?) {
        val j = job ?: return
        val parts = uid?.split('#') ?: return
        if (parts.size < 3 || parts[0] != j.id || parts[1].toIntOrNull() != index || parts[2].toIntOrNull() != generation || paused) return
        if (index + 1 >= j.items.size) { job = null; paused = false; abandonFocus(); publish() } else { index++; play() }
    }

    fun pause() { pausedByFocus = false; pauseInternal(abandonFocus = true) }
    private fun pauseInternal(abandonFocus: Boolean) {
        if (job != null && !paused) { paused = true; generation++; tts?.stop(); if (abandonFocus) abandonFocus(); publish() }
    }
    /** Android's TextToSpeech cannot pause mid-utterance, so resuming restarts the current paragraph. */
    fun resume() { if (job != null && paused) play() }
    fun next() { val j = job ?: return; if (index + 1 < j.items.size) { index++; play() } else stop() }
    fun previous() { if (job != null && index > 0) { index--; play() } else if (job != null) play() }
    fun setRate(r: Float) { rate = r.coerceIn(0.5f, 2f); if (job != null && !paused) play() else publish() }
    fun setPitch(p: Float) { pitch = p.coerceIn(0.5f, 2f); if (job != null && !paused) play() else publish() }

    /** Installed offline-capable voices for the language of the paragraph currently playing (or the device language). */
    fun voices(): List<String> {
        val lang = job?.items?.getOrNull(index)?.locale?.language ?: Locale.getDefault().language
        return tts?.voices.orEmpty().filter { it.locale.language == lang && !it.isNetworkConnectionRequired }.map { it.name }.sorted()
    }
    fun setVoice(name: String?) { voiceName = name; if (job != null && !paused) play() else publish() }

    fun stop() { generation++; job = null; paused = false; pausedByFocus = false; tts?.stop(); abandonFocus(); publish() }
}

/** Live dictation through the platform SpeechRecognizer (on-device or the system's recognition service). */
class SpeechInput(private val ctx: Context, private val onPartial: (String) -> Unit, private val onFinal: (String) -> Unit, private val onError: (Int) -> Unit, private val onState: (Boolean) -> Unit) {
    private var rec: SpeechRecognizer? = null
    fun available() = SpeechRecognizer.isRecognitionAvailable(ctx)

    @SuppressLint("MissingPermission")
    fun start(languageTag: String) {
        stop()
        val r = SpeechRecognizer.createSpeechRecognizer(ctx); rec = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) { onState(true) }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(e: Int) { onState(false); this@SpeechInput.onError(e) }
            override fun onResults(b: Bundle?) { onState(false); b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onFinal) }
            override fun onPartialResults(b: Bundle?) { b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let(onPartial) }
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            if (languageTag.isNotBlank()) putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
        })
    }
    fun stop() { rec?.stopListening(); rec?.destroy(); rec = null; onState(false) }
}
