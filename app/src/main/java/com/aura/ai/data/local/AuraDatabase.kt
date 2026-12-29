package com.aura.ai.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Schemas are exported to app/schemas. Every version bump MUST add a Migration here;
 * destructive fallback is intentionally NOT enabled so user conversations are never wiped.
 */
@Database(
    entities = [
        ConversationEntity::class, MessageEntity::class, ProviderEntity::class, AttachmentEntity::class,
        AssistantEntity::class, MemoryEntity::class, PromptEntity::class, ModelPrefEntity::class, BookmarkEntity::class, FolderEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class AuraDatabase : RoomDatabase() {
    abstract fun conversations(): ConversationDao
    abstract fun messages(): MessageDao
    abstract fun providers(): ProviderDao
    abstract fun attachments(): AttachmentDao
    abstract fun assistants(): AssistantDao
    abstract fun memories(): MemoryDao
    abstract fun prompts(): PromptDao
    abstract fun modelPrefs(): ModelPrefDao
    abstract fun bookmarks(): BookmarkDao
    abstract fun folders(): FolderDao
}

private fun SupportSQLiteDatabase.hasColumn(table: String, column: String): Boolean =
    query("PRAGMA table_info(`$table`)").use { c ->
        val name = c.getColumnIndex("name")
        var found = false
        while (!found && c.moveToNext()) found = c.getString(name) == column
        found
    }

/** Idempotent: re-running (or a database that already has the column) does not fail with "duplicate column name". */
private fun SupportSQLiteDatabase.addColumnIfMissing(table: String, column: String, definition: String) {
    if (!hasColumn(table, column)) execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $definition")
}

/**
 * LIMITATION: the version-1 schema JSON was never exported (the project has not yet been built), so this migration is
 * written from the entity changes between the two versions and has NOT been verified against a real v1 database.
 * Room validates the result against the v2 schema when the database opens and fails loudly rather than corrupting data.
 * From the first real build on, commit the JSON files in app/schemas and test every future migration with MigrationTestHelper.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumnIfMissing("conversations", "assistantId", "TEXT")
        db.addColumnIfMissing("providers", "authMode", "TEXT NOT NULL DEFAULT 'default'")
        db.addColumnIfMissing("providers", "authHeader", "TEXT NOT NULL DEFAULT ''")
        db.addColumnIfMissing("providers", "extra", "TEXT NOT NULL DEFAULT ''")
        db.execSQL("CREATE TABLE IF NOT EXISTS `attachments` (`id` TEXT NOT NULL, `messageId` TEXT NOT NULL, `conversationId` TEXT NOT NULL, `kind` TEXT NOT NULL, `name` TEXT NOT NULL, `mime` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `path` TEXT NOT NULL, `textPath` TEXT, `pages` INTEGER, `note` TEXT, PRIMARY KEY(`id`), FOREIGN KEY(`messageId`) REFERENCES `messages`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_messageId` ON `attachments` (`messageId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_conversationId` ON `attachments` (`conversationId`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `assistants` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `systemPrompt` TEXT NOT NULL, `providerId` TEXT, `model` TEXT, `temperature` REAL, `maxTokens` INTEGER, `icon` TEXT NOT NULL, `isDefault` INTEGER NOT NULL, `builtIn` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `memories` (`id` TEXT NOT NULL, `text` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `prompts` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `description` TEXT NOT NULL, `body` TEXT NOT NULL, `category` TEXT NOT NULL, `favorite` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE TABLE IF NOT EXISTS `model_prefs` (`providerId` TEXT NOT NULL, `modelId` TEXT NOT NULL, `favorite` INTEGER NOT NULL, `lastUsedAt` INTEGER NOT NULL, `avgLatencyMs` INTEGER NOT NULL, `samples` INTEGER NOT NULL, PRIMARY KEY(`providerId`, `modelId`))")
    }
}

/**
 * v2 -> v3: adds the `bookmarks` table only. No existing table is altered, so no user data can be affected.
 * The statements mirror what Room generates for [BookmarkEntity]; Room re-validates the schema when the database opens.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        BOOKMARKS_MIGRATION_SQL.forEach { db.execSQL(it) }
    }
}

val BOOKMARKS_MIGRATION_SQL = listOf(
    "CREATE TABLE IF NOT EXISTS `bookmarks` (`messageId` TEXT NOT NULL, `conversationId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`messageId`), FOREIGN KEY(`messageId`) REFERENCES `messages`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_bookmarks_conversationId` ON `bookmarks` (`conversationId`)",
)

/**
 * v3 -> v4: conversations gain `archived` (default 0 = active) and `folderId` (default NULL = unfiled); a `folders` table is added.
 * Existing rows keep every value they had, so no conversation changes state or disappears. Idempotent like MIGRATION_1_2.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumnIfMissing("conversations", "archived", "INTEGER NOT NULL DEFAULT 0")
        db.addColumnIfMissing("conversations", "folderId", "TEXT")
        db.execSQL(FOLDERS_TABLE_SQL)
    }
}

const val FOLDERS_TABLE_SQL = "CREATE TABLE IF NOT EXISTS `folders` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
