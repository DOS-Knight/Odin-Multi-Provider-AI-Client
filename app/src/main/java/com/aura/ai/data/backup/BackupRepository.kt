package com.aura.ai.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.aura.ai.core.error.AuraException
import com.aura.ai.core.error.ErrorKind
import com.aura.ai.data.local.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class ImportReport(val added: Int, val skipped: Int, val dropped: Int, val attachmentsNotRestored: Int)

@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val ctx: Context,
    private val db: AuraDatabase,
) {
    companion object { const val MAX_IMPORT_BYTES = 100L * 1024 * 1024 }

    private suspend fun snapshot(onlyConversation: String? = null): Backup {
        val convs = db.conversations().all().filter { onlyConversation == null || it.id == onlyConversation }
        val ids = convs.map { it.id }.toSet()
        val msgs = db.messages().everything().filter { it.conversationId in ids && it.status == MessageStatus.COMPLETE }
        val mids = msgs.map { it.id }.toSet()
        val atts = db.attachments().all().filter { it.messageId in mids }
        val full = onlyConversation == null
        return Backup(
            System.currentTimeMillis(),
            convs.map { BConversation(it.id, it.title, it.createdAt, it.updatedAt, it.providerId, it.model, it.systemPrompt, it.assistantId, it.favorite, it.archived, it.folderId) },
            msgs.map { BMessage(it.id, it.conversationId, it.role, it.content, it.createdAt, it.model) },
            if (full) db.providers().all().map { BProvider(it.id, it.name, it.type, it.baseUrl, it.model, it.headers, it.timeoutSec, it.temperature, it.maxTokens, it.enabled, it.isDefault, it.authMode, it.authHeader, it.extra) } else emptyList(),
            if (full) db.assistants().all().map { BAssistant(it.id, it.name, it.description, it.systemPrompt, it.providerId, it.model, it.temperature, it.maxTokens, it.icon, it.isDefault, it.builtIn) } else emptyList(),
            if (full) db.memories().all().map { BMemory(it.id, it.text, it.enabled, it.createdAt) } else emptyList(),
            if (full) db.prompts().all().map { BPrompt(it.id, it.title, it.description, it.body, it.category, it.favorite) } else emptyList(),
            atts.map { BAttachment(it.id, it.messageId, it.kind, it.name, it.mime, it.sizeBytes, it.pages) },
            db.folders().all().filter { f -> full || convs.any { it.folderId == f.id } }.map { BFolder(it.id, it.name, it.createdAt) },
            db.bookmarks().all().filter { it.messageId in mids }.map { BBookmark(it.messageId, it.conversationId, it.createdAt) },
        )
    }

    suspend fun exportAll(): String = BackupCodec.encode(snapshot())
    suspend fun exportConversation(id: String): String = BackupCodec.encode(snapshot(id))

    suspend fun write(uri: Uri, text: String) = withContext(Dispatchers.IO) {
        try { ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) } ?: throw AuraException(ErrorKind.FILE_READ_FAILED) }
        catch (e: IOException) { throw AuraException(ErrorKind.FILE_READ_FAILED, e.message?.take(100)) }
    }

    suspend fun read(uri: Uri): String = withContext(Dispatchers.IO) {
        try {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw AuraException(ErrorKind.FILE_READ_FAILED)
            if (bytes.size > MAX_IMPORT_BYTES) throw AuraException(ErrorKind.FILE_TOO_LARGE, "100 MB")
            String(bytes, Charsets.UTF_8)
        } catch (e: IOException) { throw AuraException(ErrorKind.FILE_READ_FAILED, e.message?.take(100)) }
    }

    /**
     * Validates first (nothing is written if the file is invalid), then applies the whole import in ONE transaction:
     * either everything lands or nothing does. Existing rows are never overwritten.
     */
    suspend fun import(text: String, mode: DuplicateMode): ImportReport {
        val decoded = try { BackupCodec.decode(text) } catch (e: BackupException) { throw AuraException(ErrorKind.CONFIG_INVALID, e.reason) }
        return db.withTransaction {
            val existing = ExistingIds(
                db.conversations().all().map { it.id }.toSet(), db.messages().everything().map { it.id }.toSet(), db.providers().all().map { it.id }.toSet(),
                db.assistants().all().map { it.id }.toSet(), db.memories().all().map { it.id }.toSet(), db.prompts().all().map { it.id }.toSet(), db.attachments().all().map { it.id }.toSet(),
                db.folders().all().map { it.id }.toSet(), db.bookmarks().all().map { it.messageId }.toSet(),
            )
            val plan = ImportPlanner.plan(decoded.backup, existing, mode) { UUID.randomUUID().toString() }
            val b = plan.backup; val now = System.currentTimeMillis()
            db.folders().insertAll(b.folders.map { FolderEntity(it.id, it.name, it.createdAt) })
            db.conversations().insertAll(b.conversations.map { ConversationEntity(it.id, it.title, it.createdAt, it.updatedAt, it.providerId, it.model, it.systemPrompt, it.favorite, false, it.assistantId, it.archived, it.folderId) })
            db.messages().insertAll(b.messages.map { MessageEntity(it.id, it.conversationId, it.role, it.content, it.createdAt, MessageStatus.COMPLETE, model = it.model) })
            db.bookmarks().insertAll(b.bookmarks.map { BookmarkEntity(it.messageId, it.conversationId, it.createdAt) })
            db.providers().insertAll(b.providers.map { ProviderEntity(it.id, it.name, it.type, it.baseUrl, "", it.model, it.headers, it.timeoutSec, it.temperature, it.maxTokens, it.enabled, false, now, it.authMode, it.authHeader, it.extra) })
            db.assistants().insertAll(b.assistants.map { AssistantEntity(it.id, it.name, it.description, it.systemPrompt, it.providerId, it.model, it.temperature, it.maxTokens, it.icon, false, false, now) })
            db.memories().insertAll(b.memories.map { MemoryEntity(it.id, it.text, it.enabled, it.createdAt) })
            db.prompts().insertAll(b.prompts.map { PromptEntity(it.id, it.title, it.description, it.body, it.category, it.favorite, now) })
            // attachment FILES are not part of v1 backups, so their rows are not restored (a row without a file would be a lie)
            ImportReport(plan.added - b.attachments.size, plan.skipped, decoded.droppedInvalid, b.attachments.size)
        }
    }
}
