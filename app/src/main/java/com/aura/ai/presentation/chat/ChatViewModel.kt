package com.aura.ai.presentation.chat

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aura.ai.R
import com.aura.ai.core.chat.StreamOverlay
import com.aura.ai.core.error.AuraException
import com.aura.ai.core.error.ErrorKind
import com.aura.ai.data.local.AssistantEntity
import com.aura.ai.data.local.AttachmentEntity
import com.aura.ai.data.local.ConversationEntity
import com.aura.ai.data.local.MessageEntity
import com.aura.ai.data.local.MessageStatus
import com.aura.ai.data.prefs.AppSettings
import com.aura.ai.data.prefs.SettingsStore
import com.aura.ai.data.repo.*
import com.aura.ai.domain.model.ProviderConfig
import com.aura.ai.media.AttachmentRepository
import com.aura.ai.media.DraftAttachment
import com.aura.ai.media.TtsController
import com.aura.ai.media.VideoFrame
import com.aura.ai.media.VideoFrames
import com.aura.ai.media.VideoInfo
import com.aura.ai.core.video.FramePlan
import com.aura.ai.core.ocr.OcrPlan
import com.aura.ai.core.ocr.OcrScript
import com.aura.ai.media.OcrEngine
import com.aura.ai.media.TessModels
import com.aura.ai.core.ocr.OcrEngineKind
import com.aura.ai.core.ocr.OcrReadiness
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class ChatUiState(val generating: Boolean = false, val error: AuraException? = null)
/** An attachment being read/extracted/transcribed. progress == null means indeterminate. */
/** State of the video-frame picker. Frames are extracted stills; the video is never sent. */
data class VideoState(val uri: Uri, val info: VideoInfo?, val count: Int, val frames: List<VideoFrame>, val selected: Set<Int>, val busy: Boolean)
/** State of the OCR dialog. [text] is null until recognition finishes; it is edited by the user before being added to the message. */
data class OcrState(val uri: Uri, val script: OcrScript, val text: String?, val progress: Float, val busy: Boolean, val noText: Boolean = false, val pages: Int = 0, val processed: Int = 0, val needsData: String? = null)
data class Processing(val id: String, val name: String, val progress: Float?)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ChatViewModel @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val repo: ChatRepository,
    private val providerRepo: ProviderRepository,
    private val settingsStore: SettingsStore,
    private val attachmentRepo: AttachmentRepository,
    assistantRepo: AssistantRepository,
    val tts: TtsController,
    val inbox: ComposerInbox,
    private val bookmarkDao: com.aura.ai.data.local.BookmarkDao,
    private val videoFrames: VideoFrames,
    private val ocrEngine: OcrEngine,
    private val tessModels: TessModels,
) : ViewModel() {

    private val currentId = MutableStateFlow<String?>(null)
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query
    private val _ui = MutableStateFlow(ChatUiState())
    val ui: StateFlow<ChatUiState> = _ui
    private var job: Job? = null

    val currentConversationId: StateFlow<String?> = currentId
    val conversations: StateFlow<List<ConversationEntity>> =
        _query.flatMapLatest { repo.conversations(it) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val conversation: StateFlow<ConversationEntity?> =
        currentId.flatMapLatest { id -> if (id == null) flowOf(null) else repo.conversation(id) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    /** Persisted messages with the in-memory streaming text laid over the message that is currently streaming. */
    val messages: StateFlow<List<MessageEntity>> =
        currentId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repo.messages(id) }
            .combine(repo.draft) { list, d ->
                val last = list.lastOrNull()
                if (!StreamOverlay.shouldOverlay(last?.id, last?.status == MessageStatus.STREAMING, last?.content, d?.messageId, d?.text)) list
                else list.subList(0, list.size - 1) + last!!.copy(content = d!!.text)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val messageAttachments: StateFlow<Map<String, List<AttachmentEntity>>> =
        currentId.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repo.attachmentsFor(id) }
            .map { l -> l.groupBy { it.messageId } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
    val providers: StateFlow<List<ProviderConfig>> = providerRepo.providers.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val assistants: StateFlow<List<AssistantEntity>> = assistantRepo.assistants.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val settings: StateFlow<AppSettings> = settingsStore.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    // ── bookmarks (persisted in Room) ──
    val bookmarkedIds: StateFlow<Set<String>> = bookmarkDao.observeIds().map { it.toSet() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val bookmarkRows: StateFlow<List<com.aura.ai.data.local.BookmarkRow>> =
        bookmarkDao.observeRows().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _jump = MutableStateFlow<String?>(null)
    /** Message id the chat screen should scroll to once its conversation is loaded (set by [openBookmark]). */
    val jump: StateFlow<String?> = _jump
    fun toggleBookmark(m: MessageEntity) = viewModelScope.launch {
        if (m.id in bookmarkedIds.value) bookmarkDao.remove(m.id)
        else bookmarkDao.add(com.aura.ai.data.local.BookmarkEntity(m.id, m.conversationId, System.currentTimeMillis()))
    }
    fun removeBookmark(messageId: String) = viewModelScope.launch { bookmarkDao.remove(messageId) }
    fun openBookmark(m: MessageEntity) { if (currentId.value != m.conversationId) select(m.conversationId); _jump.value = m.id }
    fun consumeJump() { _jump.value = null }

    private val _drafts = MutableStateFlow<List<DraftAttachment>>(emptyList())
    val drafts: StateFlow<List<DraftAttachment>> = _drafts
    private val _processing = MutableStateFlow<List<Processing>>(emptyList())
    val processing: StateFlow<List<Processing>> = _processing
    private val _attachError = MutableStateFlow<AuraException?>(null)
    val attachError: StateFlow<AuraException?> = _attachError
    private val attachJobs = HashMap<String, Job>()

    init {
        viewModelScope.launch {
            val last = settingsStore.settings.first().lastConversationId
            if (last != null && repo.conversation(last).first() != null) currentId.value = last
        }
    }

    fun setQuery(q: String) { _query.value = q }
    fun select(id: String) { job?.cancel(); currentId.value = id; _ui.value = ChatUiState(); clearDrafts(); viewModelScope.launch { settingsStore.setLastConversation(id) } }
    fun newChat(assistantId: String? = null) {
        job?.cancel(); currentId.value = null; _ui.value = ChatUiState(); clearDrafts()
        viewModelScope.launch { settingsStore.setLastConversation(null); pendingAssistant = assistantId }
    }
    private var pendingAssistant: String? = null

    private suspend fun ensureConversation(defaultTitle: String): String =
        currentId.value ?: repo.newConversation(defaultTitle, pendingAssistant).also { currentId.value = it; pendingAssistant = null; settingsStore.setLastConversation(it) }

    // ── attachments ──────────────────────────────────────────────
    fun attach(uris: List<Uri>) {
        uris.forEach { uri ->
            val jobId = UUID.randomUUID().toString()
            _processing.update { it + Processing(jobId, uri.lastPathSegment ?: "…", null) }
            attachJobs[jobId] = viewModelScope.launch {
                try {
                    val d = attachmentRepo.process(uri) { p -> _processing.update { l -> l.map { if (it.id == jobId) it.copy(progress = p) else it } } }
                    _drafts.update { it + d }
                } catch (e: CancellationException) { throw e }
                catch (e: AuraException) { _attachError.value = e }
                catch (e: Throwable) { _attachError.value = AuraException(ErrorKind.FILE_READ_FAILED, e.message?.take(100)) }
                finally { _processing.update { l -> l.filterNot { it.id == jobId } }; attachJobs.remove(jobId) }
            }
        }
    }
    fun cancelProcessing(id: String) { attachJobs[id]?.cancel() }
    fun removeDraft(d: DraftAttachment) { _drafts.update { it - d }; attachmentRepo.discard(d) }
    private fun clearDrafts() { attachJobs.values.forEach { it.cancel() }; _drafts.value.forEach { attachmentRepo.discard(it) }; _drafts.value = emptyList() }
    // ── video frames ─────────────────────────────────────────────
    private val _video = MutableStateFlow<VideoState?>(null)
    val video: StateFlow<VideoState?> = _video
    private var videoJob: Job? = null

    fun openVideo(uri: Uri) { dropVideoFrames(); _video.value = VideoState(uri, null, FramePlan.DEFAULT_FRAMES, emptyList(), emptySet(), true); runExtraction(uri, null, FramePlan.DEFAULT_FRAMES) }
    fun setVideoCount(n: Int) { val v = _video.value ?: return; if (v.busy) return; runExtraction(v.uri, v.info, n) }
    private fun runExtraction(uri: Uri, known: VideoInfo?, count: Int) {
        videoJob?.cancel()
        _video.update { it?.copy(count = count, frames = emptyList(), selected = emptySet(), busy = true) }
        videoJob = viewModelScope.launch {
            try {
                val info = known ?: videoFrames.inspect(uri)
                _video.update { it?.copy(info = info) }
                val frames = videoFrames.extract(uri, info, count) { f -> _video.update { v -> v?.copy(frames = v.frames + f, selected = v.selected + f.index) } }
                _video.update { it?.copy(frames = frames, selected = frames.map { f -> f.index }.toSet(), busy = false) }
            } catch (e: CancellationException) { throw e }
            catch (e: AuraException) { _video.value = null; _attachError.value = e }
            catch (e: Throwable) { _video.value = null; _attachError.value = AuraException(ErrorKind.FILE_READ_FAILED, e.message?.take(100)) }
        }
    }
    fun toggleFrame(index: Int) = _video.update { v -> v?.copy(selected = if (index in v.selected) v.selected - index else v.selected + index) }
    /** Adds the selected frames as ordinary image drafts and deletes the rest. */
    fun confirmVideo() {
        val v = _video.value ?: return; if (v.busy) return
        val name = v.info?.name ?: "video"
        val (keep, drop) = v.frames.partition { it.index in v.selected }
        videoFrames.discard(drop)
        _drafts.update { it + keep.map { f -> attachmentRepo.frameDraft(f.file, "$name @ ${FramePlan.label(f.timeUs)}.jpg", "${f.width}×${f.height}") } }
        videoJob = null; _video.value = null
    }
    fun cancelVideo() { videoJob?.cancel(); dropVideoFrames(); _video.value = null }
    private fun dropVideoFrames() { _video.value?.let { videoFrames.discard(it.frames) } }

    // ── OCR ──────────────────────────────────────────────────────
    private val _ocr = MutableStateFlow<OcrState?>(null)
    val ocr: StateFlow<OcrState?> = _ocr
    private var ocrJob: Job? = null

    fun openOcr(uri: Uri) {
        val lang = java.util.Locale.getDefault().language
        _ocr.value = OcrState(uri, OcrPlan.defaultScript(lang), null, 0f, true); runOcr()
    }
    fun setOcrScript(s: OcrScript) { val o = _ocr.value ?: return; if (o.busy || o.script == s) return; _ocr.value = o.copy(script = s, text = null, busy = true, noText = false, needsData = null); runOcr() }
    /** Imports a Tesseract `.traineddata` file chosen by the user; re-runs OCR if it belongs to the selected script. */
    fun importOcrData(uri: Uri) {
        viewModelScope.launch {
            try {
                val sc = tessModels.import(uri)
                _ocr.value?.let { o -> if (o.script == sc) { _ocr.value = o.copy(text = null, busy = true, noText = false, needsData = null); runOcr() } }
            } catch (e: CancellationException) { throw e }
            catch (e: AuraException) { _attachError.value = e }
            catch (e: Throwable) { _attachError.value = AuraException(ErrorKind.FILE_READ_FAILED) }
        }
    }
    fun removeOcrData(script: OcrScript) {
        tessModels.delete(script)
        _ocr.value?.let { o -> if (o.script == script) _ocr.value = o.copy(text = null, busy = false, needsData = com.aura.ai.core.ocr.OcrPlan.traineddataName(script)) }
    }
    val ocrInstalled get() = tessModels.installed
    fun editOcrText(t: String) = _ocr.update { it?.copy(text = t) }
    private fun runOcr() {
        val o = _ocr.value ?: return
        ocrJob?.cancel()
        val ready = tessModels.readiness(o.script)
        if (ready is OcrReadiness.NeedsLanguageData) { _ocr.value = o.copy(busy = false, text = null, needsData = ready.fileName); return }
        ocrJob = viewModelScope.launch {
            try {
                val r = ocrEngine.run(o.uri, o.script) { p -> _ocr.update { s -> s?.copy(progress = p) } }
                _ocr.update { it?.copy(text = r.text, busy = false, progress = 1f, noText = OcrPlan.isEmptyResult(r.text), pages = r.pages, processed = r.processedPages) }
            } catch (e: CancellationException) { throw e }
            catch (e: AuraException) { _ocr.value = null; _attachError.value = e }
            catch (e: Throwable) { _ocr.value = null; _attachError.value = AuraException(ErrorKind.OCR_FAILED) }
        }
    }
    /** Appends the (possibly edited) recognized text to the composer. Nothing is attached or sent automatically. */
    fun confirmOcr() { val o = _ocr.value ?: return; val t = o.text?.trim().orEmpty(); if (t.isNotEmpty()) inbox.put(t); cancelOcr() }
    fun cancelOcr() { ocrJob?.cancel(); ocrJob = null; _ocr.value = null }

    fun dismissAttachError() { _attachError.value = null }
    fun reportPermissionDenied() { _attachError.value = AuraException(ErrorKind.PERMISSION_DENIED) }
    suspend fun attachmentText(a: AttachmentEntity): String? = attachmentRepo.text(a)
    fun attachmentFile(a: AttachmentEntity) = attachmentRepo.file(a.path)

    // ── sending ──────────────────────────────────────────────────
    /** Ignored while a request is in flight or an attachment is still being processed. */
    fun send(text: String, defaultTitle: String) {
        if (_ui.value.generating || _processing.value.isNotEmpty()) return
        val toSend = _drafts.value
        if (text.isBlank() && toSend.isEmpty()) return
        startWith(defaultTitle) { cid ->
            repo.addUserMessage(cid, text.trim(), toSend)
            _drafts.update { it - toSend.toSet() }
            repo.generate(cid)
        }
    }
    fun regenerate(messageId: String) = startWith(null) { cid -> repo.dropFrom(messageId); repo.generate(cid) }
    fun editAndResend(messageId: String, text: String) = startWith(null) { cid -> repo.editUserMessage(messageId, text.trim()); repo.generate(cid) }
    fun retry() = startWith(null) { cid -> repo.generate(cid) }

    private fun startWith(defaultTitle: String?, block: suspend (String) -> Unit) {
        if (_ui.value.generating) return
        // Claimed synchronously (before the coroutine starts) so rapid repeated taps can never start a second request.
        _ui.value = ChatUiState(generating = true)
        job = viewModelScope.launch {
            var failed = false
            try {
                val cid = if (defaultTitle != null) ensureConversation(defaultTitle) else currentId.value ?: return@launch
                block(cid)
            } catch (e: CancellationException) { throw e }
            catch (e: AuraException) { failed = true; _ui.update { it.copy(error = e) } }
            finally { _ui.update { it.copy(generating = false) } }
            if (!failed && settingsStore.settings.first().autoSpeak) {
                messages.value.lastOrNull { it.role == "assistant" && it.status == MessageStatus.COMPLETE }?.let { speak(it) }
            }
        }
    }

    fun stop() { job?.cancel() }
    fun dismissError() { _ui.update { it.copy(error = null) } }
    fun deleteMessage(id: String) = viewModelScope.launch { repo.deleteMessage(id) }

    // ── voice out ────────────────────────────────────────────────
    fun speak(m: MessageEntity) {
        if (tts.speakingId.value == m.id) tts.stop()
        else tts.speak(m.id, m.content, settings.value.ttsRate, ctx.getString(R.string.tts_code_omitted))
    }

    // ── conversations ────────────────────────────────────────────
    fun rename(id: String, title: String) = viewModelScope.launch { repo.rename(id, title) }
    fun toggleFavorite(id: String) = viewModelScope.launch { repo.toggleFavorite(id) }
    // ── organisation: archive + folders ──
    val archivedChats: StateFlow<List<ConversationEntity>> =
        _query.flatMapLatest { repo.archivedConversations(it) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val previews: StateFlow<Map<String, String>> =
        repo.previews().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
    val folders: StateFlow<List<com.aura.ai.data.local.FolderEntity>> =
        repo.folders.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    fun setArchived(id: String, archived: Boolean) = viewModelScope.launch {
        if (archived && currentId.value == id) newChat()
        repo.setArchived(id, archived)
    }
    fun moveToFolder(id: String, folderId: String?) = viewModelScope.launch { repo.moveToFolder(id, folderId) }
    fun createFolder(name: String) = viewModelScope.launch { repo.createFolder(name) }
    fun renameFolder(id: String, name: String) = viewModelScope.launch { repo.renameFolder(id, name) }
    /** Deletes only the folder; its conversations are kept. */
    fun deleteFolder(id: String) = viewModelScope.launch { repo.deleteFolder(id) }
    fun delete(id: String) = viewModelScope.launch { if (currentId.value == id) newChat(); repo.delete(id) }
    fun setSystemPrompt(prompt: String) = viewModelScope.launch { currentId.value?.let { repo.setSystemPrompt(it, prompt) } }
    fun selectProvider(p: ProviderConfig, defaultTitle: String) = viewModelScope.launch { repo.setModel(ensureConversation(defaultTitle), p.id, p.model) }
    fun selectAssistant(a: AssistantEntity, defaultTitle: String) = viewModelScope.launch {
        val cid = currentId.value
        if (cid == null) pendingAssistant = a.id else repo.setAssistant(cid, a.id)
    }
    suspend fun exportMarkdown(): String = currentId.value?.let { repo.exportMarkdown(it) }.orEmpty()
    override fun onCleared() { tts.stop(); ocrJob?.cancel(); videoJob?.cancel(); dropVideoFrames(); super.onCleared() }
}
