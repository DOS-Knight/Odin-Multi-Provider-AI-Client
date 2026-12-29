package com.aura.ai.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    /** Active (non-archived) conversations; matches titles and message contents. */
    @Query("""SELECT * FROM conversations
        WHERE archived = 0 AND (:q = '' OR title LIKE '%' || :q || '%'
           OR id IN (SELECT conversationId FROM messages WHERE content LIKE '%' || :q || '%'))
        ORDER BY favorite DESC, updatedAt DESC""")
    fun observe(q: String): Flow<List<ConversationEntity>>

    @Query("""SELECT * FROM conversations
        WHERE archived = 1 AND (:q = '' OR title LIKE '%' || :q || '%'
           OR id IN (SELECT conversationId FROM messages WHERE content LIKE '%' || :q || '%'))
        ORDER BY updatedAt DESC""")
    fun observeArchived(q: String): Flow<List<ConversationEntity>>

    @Query("UPDATE conversations SET archived = :archived WHERE id = :id") suspend fun setArchived(id: String, archived: Boolean)
    @Query("UPDATE conversations SET folderId = :folderId WHERE id = :id") suspend fun setFolder(id: String, folderId: String?)

    @Query("SELECT * FROM conversations") suspend fun all(): List<ConversationEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(l: List<ConversationEntity>)
    @Query("SELECT * FROM conversations WHERE id = :id") suspend fun get(id: String): ConversationEntity?
    @Query("SELECT * FROM conversations WHERE id = :id") fun observeOne(id: String): Flow<ConversationEntity?>
    @Upsert suspend fun upsert(c: ConversationEntity)
    @Query("DELETE FROM conversations WHERE id = :id") suspend fun delete(id: String)
    @Query("UPDATE conversations SET updatedAt = :t WHERE id = :id") suspend fun touch(id: String, t: Long)
}

@Dao
interface MessageDao {
    /** Newest message text per conversation (for History previews). */
    @Query("SELECT conversationId, content FROM messages m WHERE rowid = (SELECT MAX(rowid) FROM messages WHERE conversationId = m.conversationId)")
    fun observePreviews(): Flow<List<ConversationPreview>>
    @Query("SELECT * FROM messages WHERE conversationId = :cid ORDER BY createdAt, rowid") fun observe(cid: String): Flow<List<MessageEntity>>
    @Query("SELECT * FROM messages WHERE conversationId = :cid ORDER BY createdAt, rowid") suspend fun all(cid: String): List<MessageEntity>
    @Query("SELECT * FROM messages ORDER BY createdAt, rowid") suspend fun everything(): List<MessageEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(l: List<MessageEntity>)
    @Query("SELECT id FROM messages WHERE conversationId = :cid") suspend fun idsFor(cid: String): List<String>
    @Query("SELECT * FROM messages WHERE id = :id") suspend fun get(id: String): MessageEntity?
    @Upsert suspend fun upsert(m: MessageEntity)
    @Query("DELETE FROM messages WHERE id = :id") suspend fun delete(id: String)
    @Query("DELETE FROM messages WHERE conversationId = :cid AND createdAt > :t") suspend fun deleteAfter(cid: String, t: Long)
    @Query("UPDATE messages SET content = :content, status = :status, errorKind = :kind, errorDetail = :detail WHERE id = :id")
    suspend fun update(id: String, content: String, status: String, kind: String? = null, detail: String? = null)
    /** Messages left in STREAMING by process death become visible errors, never silent loss. */
    @Query("UPDATE messages SET status = 'error', errorKind = 'INTERRUPTED' WHERE status = 'streaming'")
    suspend fun markInterrupted()
}

@Dao
abstract class FolderDao {
    @Query("SELECT * FROM folders ORDER BY name COLLATE NOCASE") abstract fun observe(): Flow<List<FolderEntity>>
    @Query("SELECT * FROM folders") abstract suspend fun all(): List<FolderEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) abstract suspend fun insertAll(l: List<FolderEntity>)
    @Upsert abstract suspend fun upsert(f: FolderEntity)
    @Query("UPDATE conversations SET folderId = NULL WHERE folderId = :id") abstract suspend fun detachConversations(id: String)
    @Query("DELETE FROM folders WHERE id = :id") abstract suspend fun deleteRow(id: String)

    /** Deletes the folder only. Its conversations are kept and simply become unfiled (atomic). */
    @Transaction open suspend fun deleteKeepingConversations(id: String) { detachConversations(id); deleteRow(id) }
}

@Dao
interface BookmarkDao {
    @Query("SELECT messageId FROM bookmarks") fun observeIds(): Flow<List<String>>
    @Query("""SELECT m.*, c.title AS conversationTitle FROM bookmarks b
        JOIN messages m ON m.id = b.messageId
        JOIN conversations c ON c.id = m.conversationId
        ORDER BY b.createdAt DESC""")
    fun observeRows(): Flow<List<BookmarkRow>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun add(b: BookmarkEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(l: List<BookmarkEntity>)
    @Query("SELECT * FROM bookmarks") suspend fun all(): List<BookmarkEntity>
    @Query("DELETE FROM bookmarks WHERE messageId = :messageId") suspend fun remove(messageId: String)
}

@Dao
interface ProviderDao {
    @Query("SELECT * FROM providers ORDER BY isDefault DESC, createdAt") fun observe(): Flow<List<ProviderEntity>>
    @Query("SELECT * FROM providers ORDER BY isDefault DESC, createdAt") suspend fun all(): List<ProviderEntity>
    @Query("SELECT * FROM providers WHERE id = :id") suspend fun get(id: String): ProviderEntity?
    @Upsert suspend fun upsert(p: ProviderEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(l: List<ProviderEntity>)
    @Query("UPDATE providers SET apiKeyEnc = ''") suspend fun clearAllKeys()
    @Query("DELETE FROM providers WHERE id = :id") suspend fun delete(id: String)
    @Query("UPDATE providers SET isDefault = (id = :id)") suspend fun setDefault(id: String)
    @Query("UPDATE providers SET enabled = :enabled WHERE id = :id") suspend fun setEnabled(id: String, enabled: Boolean)
    @Query("UPDATE providers SET model = :model WHERE id = :id") suspend fun setModel(id: String, model: String)
}

@Dao
interface AttachmentDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(l: List<AttachmentEntity>)
    @Query("SELECT * FROM attachments WHERE messageId = :mid") suspend fun forMessage(mid: String): List<AttachmentEntity>
    @Query("SELECT * FROM attachments WHERE conversationId = :cid") suspend fun forConversation(cid: String): List<AttachmentEntity>
    @Query("SELECT * FROM attachments WHERE conversationId = :cid") fun observeForConversation(cid: String): Flow<List<AttachmentEntity>>
    @Query("SELECT * FROM attachments") suspend fun all(): List<AttachmentEntity>
    @Query("DELETE FROM attachments") suspend fun deleteAll()
}

@Dao
interface AssistantDao {
    @Query("SELECT * FROM assistants ORDER BY isDefault DESC, builtIn DESC, createdAt") fun observe(): Flow<List<AssistantEntity>>
    @Query("SELECT * FROM assistants") suspend fun all(): List<AssistantEntity>
    @Query("SELECT * FROM assistants WHERE id = :id") suspend fun get(id: String): AssistantEntity?
    @Query("SELECT * FROM assistants WHERE isDefault = 1 LIMIT 1") suspend fun getDefaultAssistant(): AssistantEntity?
    @Upsert suspend fun upsert(a: AssistantEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(l: List<AssistantEntity>)
    @Query("DELETE FROM assistants WHERE id = :id AND builtIn = 0") suspend fun deleteCustom(id: String)
    @Query("UPDATE assistants SET isDefault = (id = :id)") suspend fun setDefault(id: String)
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories ORDER BY createdAt DESC") fun observe(): Flow<List<MemoryEntity>>
    @Query("SELECT * FROM memories") suspend fun all(): List<MemoryEntity>
    @Query("SELECT text FROM memories WHERE enabled = 1 ORDER BY createdAt") suspend fun enabledTexts(): List<String>
    @Upsert suspend fun upsert(m: MemoryEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(l: List<MemoryEntity>)
    @Query("DELETE FROM memories WHERE id = :id") suspend fun delete(id: String)
    @Query("DELETE FROM memories") suspend fun clear()
}

@Dao
interface PromptDao {
    @Query("SELECT * FROM prompts ORDER BY favorite DESC, category, title") fun observe(): Flow<List<PromptEntity>>
    @Query("SELECT * FROM prompts") suspend fun all(): List<PromptEntity>
    @Upsert suspend fun upsert(p: PromptEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertAll(l: List<PromptEntity>)
    @Query("DELETE FROM prompts WHERE id = :id") suspend fun delete(id: String)
}

@Dao
interface ModelPrefDao {
    @Query("SELECT * FROM model_prefs") fun observeAll(): Flow<List<ModelPrefEntity>>
    @Query("SELECT * FROM model_prefs") suspend fun all(): List<ModelPrefEntity>
    @Query("SELECT * FROM model_prefs WHERE providerId = :p AND modelId = :m") suspend fun get(p: String, m: String): ModelPrefEntity?
    @Upsert suspend fun upsert(e: ModelPrefEntity)
    @Query("DELETE FROM model_prefs WHERE providerId = :p") suspend fun deleteForProvider(p: String)
}
