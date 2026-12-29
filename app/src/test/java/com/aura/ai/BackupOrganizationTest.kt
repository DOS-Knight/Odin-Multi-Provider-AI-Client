package com.aura.ai

import com.aura.ai.data.backup.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

/** Folders, archive state and bookmarks in backups, including restoring into an installation that already has data. */
class BackupOrganizationTest {
    private fun conv(id: String, folder: String? = null, archived: Boolean = false) =
        BConversation(id, "t-$id", 1, 2, null, null, null, null, false, archived, folder)
    private fun msg(id: String, cid: String) = BMessage(id, cid, "user", "hi $id", 1, null)
    private fun backup(
        convs: List<BConversation> = listOf(conv("c1", "f1", true)), msgs: List<BMessage> = listOf(msg("m1", "c1")),
        folders: List<BFolder> = listOf(BFolder("f1", "Work", 5)), bookmarks: List<BBookmark> = listOf(BBookmark("m1", "c1", 9)),
    ) = Backup(1, convs, msgs, folders = folders, bookmarks = bookmarks)
    private fun ids(
        convs: Set<String> = emptySet(), msgs: Set<String> = emptySet(), folders: Set<String> = emptySet(), bookmarks: Set<String> = emptySet(),
    ) = ExistingIds(convs, msgs, emptySet(), emptySet(), emptySet(), emptySet(), emptySet(), folders, bookmarks)
    private fun counter(): () -> String { var n = 0; return { "new${n++}" } }

    @Test fun roundTripKeepsFoldersArchiveAndBookmarks() {
        val b = backup()
        val r = BackupCodec.decode(BackupCodec.encode(b))
        assertEquals(b, r.backup); assertEquals(0, r.droppedInvalid)
        assertTrue(r.backup.conversations[0].archived); assertEquals("f1", r.backup.conversations[0].folderId)
    }

    @Test fun version1FilesStillDecode() {
        val v1 = "{\"format\":\"aura-ai-backup\",\"version\":1,\"exportedAt\":1,\"conversations\":[{\"id\":\"c\",\"title\":\"x\",\"favorite\":true}],\"messages\":[]}"
        val r = BackupCodec.decode(v1)
        assertEquals(1, r.backup.conversations.size)
        assertFalse(r.backup.conversations[0].archived); assertNull(r.backup.conversations[0].folderId)
        assertTrue(r.backup.folders.isEmpty()); assertTrue(r.backup.bookmarks.isEmpty())
    }

    @Test fun cleanImportRestoresEverything() {
        val p = ImportPlanner.plan(backup(), ids(), DuplicateMode.SKIP, counter())
        assertEquals(1, p.backup.folders.size); assertEquals("f1", p.backup.conversations[0].folderId)
        assertTrue(p.backup.conversations[0].archived)
        assertEquals(listOf(BBookmark("m1", "c1", 9)), p.backup.bookmarks)
        assertEquals(0, p.skipped)
    }

    @Test fun skipModeKeepsExistingFolderAndNeverOverwrites() {
        val p = ImportPlanner.plan(backup(), ids(folders = setOf("f1")), DuplicateMode.SKIP, counter())
        assertTrue(p.backup.folders.isEmpty())                       // existing folder untouched
        assertEquals("f1", p.backup.conversations[0].folderId)       // conversation still points at it
    }

    @Test fun copyModeRemapsFolderConversationMessageAndBookmark() {
        val p = ImportPlanner.plan(backup(), ids(convs = setOf("c1"), msgs = setOf("m1"), folders = setOf("f1")), DuplicateMode.COPY, counter())
        val f = p.backup.folders.single(); val c = p.backup.conversations.single(); val m = p.backup.messages.single(); val bm = p.backup.bookmarks.single()
        assertTrue(f.id != "f1" && c.id != "c1" && m.id != "m1")
        assertEquals(f.id, c.folderId); assertEquals(c.id, m.conversationId)
        assertEquals(m.id, bm.messageId); assertEquals(c.id, bm.conversationId)
    }

    @Test fun danglingFolderReferenceIsDropped() {
        val p = ImportPlanner.plan(backup(convs = listOf(conv("c1", "ghost")), folders = emptyList()), ids(), DuplicateMode.SKIP, counter())
        assertNull(p.backup.conversations[0].folderId)
    }

    @Test fun bookmarkOfExistingMessageSurvivesWhenConversationIsSkipped() {
        val p = ImportPlanner.plan(backup(), ids(convs = setOf("c1"), msgs = setOf("m1")), DuplicateMode.SKIP, counter())
        assertTrue(p.backup.conversations.isEmpty())
        assertEquals("m1", p.backup.bookmarks.single().messageId)
    }

    @Test fun bookmarkWithoutAnyMessageIsDroppedAndCounted() {
        val p = ImportPlanner.plan(backup(msgs = emptyList(), convs = listOf(conv("c1"))), ids(), DuplicateMode.SKIP, counter())
        assertTrue(p.backup.bookmarks.isEmpty()); assertTrue(p.skipped >= 1)
    }

    @Test fun alreadyBookmarkedMessageIsNotDuplicated() {
        val p = ImportPlanner.plan(backup(), ids(convs = setOf("c1"), msgs = setOf("m1"), bookmarks = setOf("m1")), DuplicateMode.SKIP, counter())
        assertTrue(p.backup.bookmarks.isEmpty())
    }

    @Test fun backupStillContainsNoSecrets() {
        val text = BackupCodec.encode(backup())
        assertFalse(text.contains("apiKey", ignoreCase = true)); assertFalse(text.contains("secret", ignoreCase = true))
    }
}
