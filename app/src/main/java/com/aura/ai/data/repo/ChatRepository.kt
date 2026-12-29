package com.aura.ai.data.repo

import com.aura.ai.core.chat.ConversationTail
import com.aura.ai.core.chat.Throttle
import com.aura.ai.core.doc.DocPacker
import com.aura.ai.core.doc.ExtractedDoc
import com.aura.ai.core.error.AuraException
import com.aura.ai.core.error.ErrorKind
import com.aura.ai.data.local.*
import com.aura.ai.data.prefs.SettingsStore
import com.aura.ai.data.remote.ChatClient
import com.aura.ai.media.AttachmentRepository
import com.aura.ai.media.DraftAttachment
import com.aura.ai.domain.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ChatRepository @Inject constructor(
    private val convs: ConversationDao,
    private val msgs: MessageDao,
    private val providers: ProviderRepository,
    private val models: ModelRepository,
    private val client: ChatClient,
    private val settings: SettingsStore,
    private val assistantDao: AssistantDao,
    private val memoryDao: MemoryDao,
    private val attachments: AttachmentRepository,
    private val modelPrefs: ModelPrefRepository,
    private val folderDao: FolderDao,
) {
    companion object {
        const val DOC_BUDGET_CHARS = 60_000; const val MAX_IMAGES_IN_CONTEXT = 8
        /** The visible streaming text refreshes about 12 times a second, straight from memory (no database round trip). */
        const val UI_INTERVAL_MS = 80L
        /** Durable checkpoint while streaming: bounds what a process kill can lose to ~2 s of text, with ~8x fewer writes than before. */
        const val CHECKPOINT_INTERVAL_MS = 2_000L
    }

    /** In-memory text of the assistant message currently streaming. The database is only checkpointed (see [CHECKPOINT_INTERVAL_MS]). */
    data class StreamDraft(val messageId: String, val text: String)
    private val _draft = MutableStateFlow<StreamDraft?>(null)
    val draft: StateFlow<StreamDraft?> = _draft

    fun conversations(query: String): Flow<List<ConversationEntity>> = convs.observe(query.trim())
    fun archivedConversations(query: String): Flow<List<ConversationEntity>> = convs.observeArchived(query.trim())
    val folders: Flow<List<FolderEntity>> = folderDao.observe()
    fun previews(): Flow<Map<String, String>> = msgs.observePreviews().map { l -> l.associate { it.conversationId to it.content } }
    fun conversation(id: String): Flow<ConversationEntity?> = convs.observeOne(id)

    // ── organisation: archive and folders (all persisted in Room) ──
    suspend fun setArchived(id: String, archived: Boolean) = convs.setArchived(id, archived)
    suspend fun moveToFolder(id: String, folderId: String?) = convs.setFolder(id, folderId)
    suspend fun createFolder(name: String): String? {
        val n = name.trim().take(60).ifBlank { return null }
        val id = UUID.randomUUID().toString()
        folderDao.upsert(FolderEntity(id, n, System.currentTimeMillis()))
        return id
    }
    suspend fun renameFolder(id: String, name: String) {
        val n = name.trim().take(60).ifBlank { return }
        folderDao.all().firstOrNull { it.id == id }?.let { folderDao.upsert(it.copy(name = n)) }
    }
    /** Conversations in the folder are kept (they become unfiled). */
    suspend fun deleteFolder(id: String) = folderDao.deleteKeepingConversations(id)
    fun messages(id: String): Flow<List<MessageEntity>> = msgs.observe(id)
    fun attachmentsFor(id: String) = attachments.observeForConversation(id)
    suspend fun recoverInterrupted() = msgs.markInterrupted()

    suspend fun newConversation(defaultTitle: String, assistantId: String? = null): String {
        val now = System.currentTimeMillis()
        val aid = assistantId ?: assistantDao.getDefaultAssistant()?.id
        val c = ConversationEntity(UUID.randomUUID().toString(), defaultTitle, now, now, assistantId = aid)
        convs.upsert(c)
        return c.id
    }

    suspend fun rename(id: String, title: String) = convs.get(id)?.let { convs.upsert(it.copy(title = title.trim().ifBlank { it.title }, titleIsDefault = false)) }
    suspend fun toggleFavorite(id: String) = convs.get(id)?.let { convs.upsert(it.copy(favorite = !it.favorite)) }
    suspend fun delete(id: String) { attachments.deleteFilesForConversation(id); convs.delete(id) }
    suspend fun setSystemPrompt(id: String, prompt: String?) = convs.get(id)?.let { convs.upsert(it.copy(systemPrompt = prompt?.ifBlank { null })) }
    suspend fun setModel(id: String, providerId: String, model: String) = convs.get(id)?.let { convs.upsert(it.copy(providerId = providerId, model = model)) }
    suspend fun setAssistant(id: String, assistantId: String?) = convs.get(id)?.let { convs.upsert(it.copy(assistantId = assistantId)) }

    /** Persists the user message (and moves its attachment files into permanent storage) BEFORE any network call. */
    suspend fun addUserMessage(cid: String, text: String, drafts: List<DraftAttachment> = emptyList()): String {
        val now = System.currentTimeMillis()
        val m = MessageEntity(UUID.randomUUID().toString(), cid, "user", text, now)
        msgs.upsert(m)
        attachments.commit(cid, m.id, drafts)
        convs.get(cid)?.let {
            val basis = text.trim().lines().firstOrNull().orEmpty().ifBlank { drafts.firstOrNull()?.name.orEmpty() }
            val title = if (it.titleIsDefault) basis.take(40) else it.title
            convs.upsert(it.copy(title = title.ifBlank { it.title }, updatedAt = now))
        }
        return m.id
    }

    suspend fun deleteMessage(id: String) = removeMessages(listOf(id))

    /** Removes the rows first and the files of exactly those rows afterwards, so a failure can never leave a row without its file. */
    private suspend fun removeMessages(ids: List<String>) {
        val atts = ids.flatMap { attachments.forMessage(it) }
        ids.forEach { msgs.delete(it) }
        attachments.deleteFiles(atts)
    }

    suspend fun editUserMessage(id: String, newText: String) {
        val m = msgs.get(id) ?: return
        val all = msgs.all(m.conversationId)
        val later = all.drop(all.indexOfFirst { it.id == id } + 1).map { it.id }
        removeMessages(later)
        msgs.update(id, newText, MessageStatus.COMPLETE)
    }

    /**
     * Removes an assistant reply (and anything after it) so it can be regenerated. Works by position in the conversation, not by
     * timestamp, so messages that share a createdAt millisecond are never dropped by accident. A user message is never dropped here.
     */
    suspend fun dropFrom(assistantMessageId: String) {
        val m = msgs.get(assistantMessageId) ?: return
        if (m.role != "assistant") return
        val all = msgs.all(m.conversationId)
        val from = ConversationTail.regenerateFrom(all.map { it.toTailMsg() }, assistantMessageId) ?: return
        removeMessages(all.subList(from, all.size).map { it.id })
    }

    /**
     * A failed or interrupted assistant reply left at the end of the conversation (nothing user-authored after it) is replaced by the
     * next request, so an old error can never sit next to the new answer. Valid (COMPLETE) replies are never touched.
     */
    private suspend fun discardStaleTail(cid: String) {
        val all = msgs.all(cid)
        val i = ConversationTail.staleTailStart(all.map { it.toTailMsg() })
        removeMessages(all.subList(i, all.size).map { it.id })
    }

    private fun MessageEntity.toTailMsg() = ConversationTail.Msg(id, role, status == MessageStatus.COMPLETE)

    private data class History(val turns: List<ChatTurn>, val latestHasImages: Boolean, val chars: Int)

    private suspend fun buildHistory(cid: String): History {
        val atts = attachments.forConversation(cid).groupBy { it.messageId }
        val usable = msgs.all(cid).filter { it.status == MessageStatus.COMPLETE && (it.content.isNotBlank() || atts[it.id].orEmpty().isNotEmpty()) }
        var imageBudget = MAX_IMAGES_IN_CONTEXT; var docBudget = DOC_BUDGET_CHARS
        val rev = ArrayList<ChatTurn>()
        var latestImages = false; var chars = 0
        for ((idx, m) in usable.asReversed().withIndex()) {
            if (m.role != "user") { rev.add(ChatTurn(ChatTurn.Role.ASSISTANT, m.content)); chars += m.content.length; continue }
            val list = atts[m.id].orEmpty()
            val images = ArrayList<ImagePart>()
            for (a in list.filter { it.kind == "image" }) { if (imageBudget <= 0) break; attachments.imagePart(a)?.let { images.add(it); imageBudget-- } }
            val docs = list.filter { it.kind != "image" }.mapNotNull { a ->
                val t = attachments.text(a) ?: return@mapNotNull null
                ExtractedDoc(if (a.kind == "audio") "${a.name} (audio transcript)" else a.name, t, if (a.kind == "pdf") t.split('\u000C') else null)
            }
            val packed = DocPacker.pack(docs, docBudget); docBudget = (docBudget - packed.text.length).coerceAtLeast(0)
            val text = (if (packed.text.isNotBlank()) packed.text + "\n\n" else "") + m.content
            if (idx == 0 && images.isNotEmpty()) latestImages = true
            rev.add(ChatTurn(ChatTurn.Role.USER, text.trim(), images)); chars += text.length
        }
        return History(rev.asReversed(), latestImages, chars)
    }

    /**
     * Streams a response into a persisted placeholder. Throws [AuraException] only for pre-flight problems.
     * Request failures are stored on the assistant message; earlier history is never touched.
     */
    suspend fun generate(cid: String) {
        val conv = convs.get(cid) ?: return
        val s = settings.settings.first()
        val assistant = conv.assistantId?.let { assistantDao.get(it) }
        discardStaleTail(cid)
        val hist = buildHistory(cid)
        if (hist.turns.isEmpty() || hist.turns.last().role != ChatTurn.Role.USER) return

        // ── provider + model: auto mode, else chat choice, else assistant choice, else default provider ──
        var cfg: ProviderConfig
        var modelId: String
        if (s.autoModel) {
            val enabled = providers.enabled()
            val prefs = modelPrefs.all()
            val cands = enabled.flatMap { p ->
                val list = models.cached(p.id) ?: runCatching { models.refresh(p) }.getOrDefault(emptyList())
                list.map { AutoCandidate(p.id, p.type, p.baseUrl, it) }
            }
            val choice = AutoModel.choose(
                cands, AutoNeeds(hist.latestHasImages, hist.chars / 3),
                AutoPrefs(s.freeOnly, s.costPref, prefs.filter { it.favorite }.map { "${it.providerId}|${it.modelId}" }.toSet(),
                    prefs.filter { it.samples > 0 }.associate { "${it.providerId}|${it.modelId}" to it.avgLatencyMs }),
            )
            when (choice) {
                is AutoResult.None -> throw AuraException(ErrorKind.AUTO_NO_MODEL, choice.reason.name)
                is AutoResult.Chosen -> { cfg = providers.get(choice.candidate.providerId) ?: throw AuraException(ErrorKind.NO_PROVIDER); modelId = choice.candidate.model.id }
            }
        } else {
            cfg = providers.resolve(conv.providerId ?: assistant?.providerId) ?: throw AuraException(ErrorKind.NO_PROVIDER)
            modelId = when {
                conv.providerId == cfg.id && !conv.model.isNullOrBlank() -> conv.model
                assistant?.providerId == cfg.id && !assistant.model.isNullOrBlank() -> assistant.model
                else -> cfg.model
            }.trim()
            if (modelId.isEmpty()) throw AuraException(ErrorKind.MODEL_NOT_FOUND, "no model selected")
        }

        val local = cfg.type == ProviderType.OLLAMA || FreePolicy.isLocalHost(cfg.baseUrl)
        val needInfo = (s.freeOnly && !local) || hist.latestHasImages
        val info = if (needInfo && cfg.type != ProviderType.CUSTOM) models.info(cfg, modelId) else null
        if (s.freeOnly && FreePolicy.evaluate(cfg.type, cfg.baseUrl, modelId, info) != FreeDecision.Allowed) throw AuraException(ErrorKind.FREE_ONLY_BLOCKED, modelId)
        if (hist.latestHasImages && ModelCompat.images(info) == Compat.NO) throw AuraException(ErrorKind.UNSUPPORTED_MODALITY, modelId)

        val system = PromptComposer.compose(assistant?.systemPrompt, conv.systemPrompt, memoryDao.enabledTexts(), s.memoryEnabled)
        val placeholder = MessageEntity(UUID.randomUUID().toString(), cid, "assistant", "", System.currentTimeMillis(), MessageStatus.STREAMING, model = modelId)
        msgs.upsert(placeholder)
        val sb = StringBuilder()
        val uiTick = Throttle(UI_INTERVAL_MS); val checkpoint = Throttle(CHECKPOINT_INTERVAL_MS)
        checkpoint.tryFire(System.currentTimeMillis()) // the placeholder row was just written; first checkpoint is one interval away
        val t0 = System.currentTimeMillis(); var firstToken: Long? = null
        var ok = false
        try {
            client.stream(cfg, ChatRequest(modelId, system, hist.turns, true, assistant?.temperature ?: cfg.temperature, assistant?.maxTokens ?: cfg.maxTokens)).collect { ev ->
                if (ev is StreamEvent.Delta) {
                    if (firstToken == null) firstToken = System.currentTimeMillis() - t0
                    sb.append(ev.text)
                    val now = System.currentTimeMillis()
                    if (uiTick.tryFire(now)) _draft.value = StreamDraft(placeholder.id, sb.toString())
                    if (checkpoint.tryFire(now)) msgs.update(placeholder.id, sb.toString(), MessageStatus.STREAMING)
                }
            }
            msgs.update(placeholder.id, sb.toString(), MessageStatus.COMPLETE); ok = true
        } catch (e: CancellationException) {
            withContext(NonCancellable) { if (sb.isEmpty()) msgs.delete(placeholder.id) else msgs.update(placeholder.id, sb.toString(), MessageStatus.COMPLETE) }
            throw e
        } catch (e: AuraException) {
            msgs.update(placeholder.id, sb.toString(), MessageStatus.ERROR, e.kind.name, e.detail)
        } catch (e: Throwable) {
            msgs.update(placeholder.id, sb.toString(), MessageStatus.ERROR, ErrorKind.UNKNOWN.name, null)
        } finally {
            withContext(NonCancellable) {
                // The final state is already in the database (complete / error / partial); only now drop the in-memory draft,
                // so the UI never flickers back to an older checkpoint.
                _draft.value = null
                convs.touch(cid, System.currentTimeMillis())
                modelPrefs.recordUse(cfg.id, modelId, if (ok) firstToken else null)
            }
        }
    }

    suspend fun exportMarkdown(cid: String): String {
        val c = convs.get(cid) ?: return ""
        return buildString {
            append("# ").append(c.title).append("\n\n")
            msgs.all(cid).filter { it.content.isNotBlank() }.forEach {
                append(if (it.role == "user") "**You:**\n" else "**AI${it.model?.let { m -> " ($m)" } ?: ""}:**\n").append(it.content).append("\n\n")
            }
        }
    }
}
