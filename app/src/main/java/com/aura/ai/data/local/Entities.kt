package com.aura.ai.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val providerId: String? = null,
    val model: String? = null,
    val systemPrompt: String? = null,
    val favorite: Boolean = false,
    val titleIsDefault: Boolean = true,
    val assistantId: String? = null,
    /** Archived chats are hidden from the drawer and History until restored; they are never deleted by archiving. */
    val archived: Boolean = false,
    /** Plain reference to [FolderEntity.id] (no foreign key); a dangling id is treated as "no folder". */
    val folderId: String? = null,
)

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
)

object MessageStatus { const val COMPLETE = "complete"; const val STREAMING = "streaming"; const val ERROR = "error" }

@Entity(
    tableName = "messages",
    foreignKeys = [ForeignKey(ConversationEntity::class, ["id"], ["conversationId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("conversationId")],
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String,            // "user" | "assistant"
    val content: String,
    val createdAt: Long,
    val status: String = MessageStatus.COMPLETE,
    val errorKind: String? = null,
    val errorDetail: String? = null,
    val model: String? = null,
)

/** A bookmarked message. A separate table (not a column) so message upserts can never clear a bookmark; deleted with its message. */
@Entity(
    tableName = "bookmarks",
    foreignKeys = [ForeignKey(MessageEntity::class, ["id"], ["messageId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("conversationId")],
)
data class BookmarkEntity(
    @PrimaryKey val messageId: String,
    val conversationId: String,
    val createdAt: Long,
)

/** Read model for the Bookmarks screen. */
data class BookmarkRow(
    @Embedded val message: MessageEntity,
    val conversationTitle: String,
)

@Entity(tableName = "providers")
data class ProviderEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: String,
    val baseUrl: String,
    /** AES-GCM ciphertext (Android Keystore key); never plaintext. */
    val apiKeyEnc: String,
    val model: String,
    /** One "Name: value" per line. */
    val headers: String = "",
    val timeoutSec: Int = 60,
    val temperature: Double? = null,
    val maxTokens: Int? = null,
    val enabled: Boolean = true,
    val isDefault: Boolean = false,
    val createdAt: Long,
    @ColumnInfo(defaultValue = "'default'") val authMode: String = "default",
    @ColumnInfo(defaultValue = "''") val authHeader: String = "",
    @ColumnInfo(defaultValue = "''") val extra: String = "",
)

/** Attachment metadata only. Binary content lives in app storage (path / textPath), never in the database. */
@Entity(
    tableName = "attachments",
    foreignKeys = [ForeignKey(MessageEntity::class, ["id"], ["messageId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("messageId"), Index("conversationId")],
)
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val messageId: String,
    val conversationId: String,
    val kind: String,          // image | pdf | text | office | audio
    val name: String,
    val mime: String,
    val sizeBytes: Long,
    val path: String,          // file relative to filesDir
    val textPath: String? = null, // extracted text / transcript, relative to filesDir
    val pages: Int? = null,
    val note: String? = null,
)

@Entity(tableName = "assistants")
data class AssistantEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val systemPrompt: String,
    val providerId: String? = null,
    val model: String? = null,
    val temperature: Double? = null,
    val maxTokens: Int? = null,
    val icon: String = "sparkle",
    val isDefault: Boolean = false,
    val builtIn: Boolean = false,
    val createdAt: Long,
)

@Entity(tableName = "memories")
data class MemoryEntity(@PrimaryKey val id: String, val text: String, val enabled: Boolean, val createdAt: Long)

@Entity(tableName = "prompts")
data class PromptEntity(
    @PrimaryKey val id: String, val title: String, val description: String, val body: String,
    val category: String, val favorite: Boolean, val createdAt: Long,
)

@Entity(tableName = "model_prefs", primaryKeys = ["providerId", "modelId"])
data class ModelPrefEntity(
    val providerId: String, val modelId: String, val favorite: Boolean, val lastUsedAt: Long,
    /** Running mean of measured time-to-first-token; 0 until sampled. */
    val avgLatencyMs: Long, val samples: Int,
)

/** Read model: latest message text of a conversation. */
data class ConversationPreview(val conversationId: String, val content: String)
