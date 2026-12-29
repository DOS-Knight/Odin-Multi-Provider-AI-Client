package com.aura.ai.data.backup

import com.aura.ai.core.json.MiniJson

class BackupException(val reason: String) : Exception(reason)

data class BConversation(val id: String, val title: String, val createdAt: Long, val updatedAt: Long, val providerId: String?, val model: String?,
                         val systemPrompt: String?, val assistantId: String?, val favorite: Boolean,
                         val archived: Boolean = false, val folderId: String? = null)
data class BMessage(val id: String, val conversationId: String, val role: String, val content: String, val createdAt: Long, val model: String?)
/** API keys are deliberately NOT part of a backup. */
data class BProvider(val id: String, val name: String, val type: String, val baseUrl: String, val model: String, val headers: String, val timeoutSec: Int,
                     val temperature: Double?, val maxTokens: Int?, val enabled: Boolean, val isDefault: Boolean, val authMode: String, val authHeader: String, val extra: String)
data class BAssistant(val id: String, val name: String, val description: String, val systemPrompt: String, val providerId: String?, val model: String?,
                      val temperature: Double?, val maxTokens: Int?, val icon: String, val isDefault: Boolean, val builtIn: Boolean)
data class BFolder(val id: String, val name: String, val createdAt: Long)
/** References a message by id; restored only when that message exists after the import. */
data class BBookmark(val messageId: String, val conversationId: String, val createdAt: Long)
data class BMemory(val id: String, val text: String, val enabled: Boolean, val createdAt: Long)
data class BPrompt(val id: String, val title: String, val description: String, val body: String, val category: String, val favorite: Boolean)
/** Metadata only; attachment files are not included in v1 backups. */
data class BAttachment(val id: String, val messageId: String, val kind: String, val name: String, val mime: String, val sizeBytes: Long, val pages: Int?)

data class Backup(
    val exportedAt: Long, val conversations: List<BConversation> = emptyList(), val messages: List<BMessage> = emptyList(),
    val providers: List<BProvider> = emptyList(), val assistants: List<BAssistant> = emptyList(), val memories: List<BMemory> = emptyList(),
    val prompts: List<BPrompt> = emptyList(), val attachments: List<BAttachment> = emptyList(),
    val folders: List<BFolder> = emptyList(), val bookmarks: List<BBookmark> = emptyList(),
)

data class DecodeResult(val backup: Backup, val droppedInvalid: Int)

object BackupCodec {
    const val FORMAT = "aura-ai-backup"
    /** 2 adds folders, archive state and bookmarks. Version-1 files are still read (those fields default to empty). */
    const val VERSION = 2

    fun encode(b: Backup): String = MiniJson.stringify(linkedMapOf(
        "format" to FORMAT, "version" to VERSION, "exportedAt" to b.exportedAt,
        "conversations" to b.conversations.map { linkedMapOf("id" to it.id, "title" to it.title, "createdAt" to it.createdAt, "updatedAt" to it.updatedAt,
            "providerId" to it.providerId, "model" to it.model, "systemPrompt" to it.systemPrompt, "assistantId" to it.assistantId, "favorite" to it.favorite,
            "archived" to it.archived, "folderId" to it.folderId) },
        "messages" to b.messages.map { linkedMapOf("id" to it.id, "conversationId" to it.conversationId, "role" to it.role, "content" to it.content, "createdAt" to it.createdAt, "model" to it.model) },
        "providers" to b.providers.map { linkedMapOf("id" to it.id, "name" to it.name, "type" to it.type, "baseUrl" to it.baseUrl, "model" to it.model, "headers" to it.headers,
            "timeoutSec" to it.timeoutSec, "temperature" to it.temperature, "maxTokens" to it.maxTokens, "enabled" to it.enabled, "isDefault" to it.isDefault,
            "authMode" to it.authMode, "authHeader" to it.authHeader, "extra" to it.extra) },
        "assistants" to b.assistants.map { linkedMapOf("id" to it.id, "name" to it.name, "description" to it.description, "systemPrompt" to it.systemPrompt, "providerId" to it.providerId,
            "model" to it.model, "temperature" to it.temperature, "maxTokens" to it.maxTokens, "icon" to it.icon, "isDefault" to it.isDefault, "builtIn" to it.builtIn) },
        "memories" to b.memories.map { linkedMapOf("id" to it.id, "text" to it.text, "enabled" to it.enabled, "createdAt" to it.createdAt) },
        "prompts" to b.prompts.map { linkedMapOf("id" to it.id, "title" to it.title, "description" to it.description, "body" to it.body, "category" to it.category, "favorite" to it.favorite) },
        "attachments" to b.attachments.map { linkedMapOf("id" to it.id, "messageId" to it.messageId, "kind" to it.kind, "name" to it.name, "mime" to it.mime, "sizeBytes" to it.sizeBytes, "pages" to it.pages) },
        "folders" to b.folders.map { linkedMapOf("id" to it.id, "name" to it.name, "createdAt" to it.createdAt) },
        "bookmarks" to b.bookmarks.map { linkedMapOf("messageId" to it.messageId, "conversationId" to it.conversationId, "createdAt" to it.createdAt) },
    ), pretty = true)

    private fun Map<*, *>.s(k: String): String? = this[k] as? String
    private fun Map<*, *>.l(k: String): Long? = (this[k] as? Number)?.toLong()
    private fun Map<*, *>.d(k: String): Double? = (this[k] as? Number)?.toDouble()
    private fun Map<*, *>.b(k: String, def: Boolean = false): Boolean = this[k] as? Boolean ?: def
    private fun Map<*, *>.list(k: String): List<Map<*, *>> = (this[k] as? List<*>)?.filterIsInstance<Map<*, *>>().orEmpty()

    /** Validates structure. Rows with missing required fields are dropped and counted; wrong format/version throws. */
    fun decode(text: String): DecodeResult {
        val root = try { MiniJson.parse(text) as? Map<*, *> } catch (e: IllegalArgumentException) { throw BackupException("not valid JSON") }
            ?: throw BackupException("root is not an object")
        if (root.s("format") != FORMAT) throw BackupException("not an Odin backup")
        val v = root.l("version") ?: throw BackupException("missing version")
        if (v > VERSION) throw BackupException("backup version $v is newer than this app supports ($VERSION)")
        var dropped = 0
        fun <T> rows(key: String, f: (Map<*, *>) -> T?): List<T> = root.list(key).mapNotNull { m -> f(m).also { if (it == null) dropped++ } }
        val convs = rows("conversations") { m ->
            val id = m.s("id")?.takeIf { it.isNotBlank() } ?: return@rows null
            BConversation(id, m.s("title") ?: "", m.l("createdAt") ?: 0, m.l("updatedAt") ?: 0, m.s("providerId"), m.s("model"), m.s("systemPrompt"), m.s("assistantId"), m.b("favorite"),
                m.b("archived"), m.s("folderId")?.takeIf { it.isNotBlank() })
        }
        val convIds = convs.map { it.id }.toSet()
        val msgs = rows("messages") { m ->
            val id = m.s("id")?.takeIf { it.isNotBlank() } ?: return@rows null
            val cid = m.s("conversationId")?.takeIf { it in convIds } ?: return@rows null
            val role = m.s("role")?.takeIf { it == "user" || it == "assistant" } ?: return@rows null
            BMessage(id, cid, role, m.s("content") ?: return@rows null, m.l("createdAt") ?: 0, m.s("model"))
        }
        val msgIds = msgs.map { it.id }.toSet()
        val provs = rows("providers") { m ->
            val id = m.s("id")?.takeIf { it.isNotBlank() } ?: return@rows null
            BProvider(id, m.s("name") ?: return@rows null, m.s("type") ?: return@rows null, m.s("baseUrl") ?: return@rows null, m.s("model") ?: "", m.s("headers") ?: "",
                m.l("timeoutSec")?.toInt() ?: 60, m.d("temperature"), m.l("maxTokens")?.toInt(), m.b("enabled", true), m.b("isDefault"), m.s("authMode") ?: "default", m.s("authHeader") ?: "", m.s("extra") ?: "")
        }
        val asst = rows("assistants") { m ->
            val id = m.s("id")?.takeIf { it.isNotBlank() } ?: return@rows null
            BAssistant(id, m.s("name") ?: return@rows null, m.s("description") ?: "", m.s("systemPrompt") ?: "", m.s("providerId"), m.s("model"), m.d("temperature"),
                m.l("maxTokens")?.toInt(), m.s("icon") ?: "sparkle", m.b("isDefault"), m.b("builtIn"))
        }
        val mems = rows("memories") { m -> BMemory(m.s("id")?.takeIf { it.isNotBlank() } ?: return@rows null, m.s("text") ?: return@rows null, m.b("enabled", true), m.l("createdAt") ?: 0) }
        val prompts = rows("prompts") { m ->
            BPrompt(m.s("id")?.takeIf { it.isNotBlank() } ?: return@rows null, m.s("title") ?: return@rows null, m.s("description") ?: "", m.s("body") ?: return@rows null, m.s("category") ?: "", m.b("favorite"))
        }
        val atts = rows("attachments") { m ->
            BAttachment(m.s("id")?.takeIf { it.isNotBlank() } ?: return@rows null, m.s("messageId")?.takeIf { it in msgIds } ?: return@rows null, m.s("kind") ?: "file",
                m.s("name") ?: "", m.s("mime") ?: "", m.l("sizeBytes") ?: 0, m.l("pages")?.toInt())
        }
        val folders = rows("folders") { m -> BFolder(m.s("id")?.takeIf { it.isNotBlank() } ?: return@rows null, m.s("name")?.takeIf { it.isNotBlank() } ?: return@rows null, m.l("createdAt") ?: 0) }
        val bookmarks = rows("bookmarks") { m ->
            BBookmark(m.s("messageId")?.takeIf { it.isNotBlank() } ?: return@rows null, m.s("conversationId")?.takeIf { it.isNotBlank() } ?: return@rows null, m.l("createdAt") ?: 0)
        }
        return DecodeResult(Backup(root.l("exportedAt") ?: 0, convs, msgs, provs, asst, mems, prompts, atts, folders, bookmarks), dropped)
    }
}

enum class DuplicateMode { SKIP, COPY }
data class ExistingIds(val conversations: Set<String>, val messages: Set<String>, val providers: Set<String>, val assistants: Set<String>,
                       val memories: Set<String>, val prompts: Set<String>, val attachments: Set<String>,
                       val folders: Set<String> = emptySet(), val bookmarks: Set<String> = emptySet())
data class ImportPlan(val backup: Backup, val skipped: Int, val added: Int)

object ImportPlanner {
    /**
     * SKIP: rows whose id already exists are left untouched (and so are messages/attachments of skipped conversations).
     * COPY: rows with a colliding id are inserted under a fresh id and all references are remapped.
     * Built-in assistants are never imported twice.
     */
    fun plan(b: Backup, existing: ExistingIds, mode: DuplicateMode, newId: () -> String): ImportPlan {
        var skipped = 0
        fun remap(ids: Collection<String>, taken: Set<String>): Map<String, String?> =
            ids.associateWith { id -> if (id !in taken) id else if (mode == DuplicateMode.COPY) newId() else null }

        val convMap = remap(b.conversations.map { it.id }, existing.conversations)
        val provMap = remap(b.providers.map { it.id }, existing.providers)
        val asstMap = remap(b.assistants.map { it.id }, existing.assistants)
        val msgMap = remap(b.messages.map { it.id }, existing.messages)

        val folderMap = remap(b.folders.map { it.id }, existing.folders)
        val folders = b.folders.mapNotNull { f -> (folderMap[f.id] ?: run { skipped++; null })?.let { f.copy(id = it) } }
        val knownFolders = existing.folders + folders.map { it.id }
        val convs = b.conversations.mapNotNull { c ->
            val nid = convMap[c.id] ?: run { skipped++; return@mapNotNull null }
            // a folder that was skipped as a duplicate keeps its id (it already exists); an unknown folder id is dropped, never left dangling
            val fid = c.folderId?.let { folderMap[it] ?: it }?.takeIf { it in knownFolders }
            c.copy(id = nid, providerId = c.providerId?.let { provMap[it] ?: it }, assistantId = c.assistantId?.let { asstMap[it] ?: it }, folderId = fid)
        }
        val keptConv = convs.map { it.id }.toSet()
        val msgs = b.messages.mapNotNull { m ->
            val ncid = convMap[m.conversationId]
            val nid = msgMap[m.id]
            if (ncid == null || ncid !in keptConv || nid == null) { skipped++; return@mapNotNull null }
            m.copy(id = nid, conversationId = ncid)
        }
        val keptMsg = msgs.map { it.id }.toSet()
        val attMap = remap(b.attachments.map { it.id }, existing.attachments)
        val atts = b.attachments.mapNotNull { a ->
            val nmid = msgMap[a.messageId]; val nid = attMap[a.id]
            if (nmid == null || nmid !in keptMsg || nid == null) { skipped++; return@mapNotNull null }
            a.copy(id = nid, messageId = nmid)
        }
        val provs = b.providers.mapNotNull { p -> (provMap[p.id] ?: run { skipped++; null })?.let { p.copy(id = it, isDefault = false) } }
        val asst = b.assistants.mapNotNull { a ->
            if (a.builtIn) { skipped++; return@mapNotNull null }
            (asstMap[a.id] ?: run { skipped++; null })?.let { a.copy(id = it, isDefault = false, providerId = a.providerId?.let { x -> provMap[x] ?: x }) }
        }
        val memMap = remap(b.memories.map { it.id }, existing.memories)
        val mems = b.memories.mapNotNull { m -> (memMap[m.id] ?: run { skipped++; null })?.let { m.copy(id = it) } }
        val prMap = remap(b.prompts.map { it.id }, existing.prompts)
        val prompts = b.prompts.mapNotNull { p -> (prMap[p.id] ?: run { skipped++; null })?.let { p.copy(id = it) } }
        val bookmarks = b.bookmarks.mapNotNull { bm ->
            // new message id when the message was imported; otherwise the original id if that message already exists locally
            val mid = msgMap[bm.messageId]?.takeIf { it in keptMsg } ?: bm.messageId.takeIf { it in existing.messages }
            if (mid == null || mid in existing.bookmarks) { skipped++; return@mapNotNull null }
            val cid = convMap[bm.conversationId]?.takeIf { it in keptConv } ?: bm.conversationId
            bm.copy(messageId = mid, conversationId = cid)
        }
        val out = Backup(b.exportedAt, convs, msgs, provs, asst, mems, prompts, atts, folders, bookmarks)
        val added = convs.size + msgs.size + provs.size + asst.size + mems.size + prompts.size + atts.size + folders.size + bookmarks.size
        return ImportPlan(out, skipped, added)
    }
}
