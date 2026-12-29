package com.aura.ai

import com.aura.ai.core.chat.ConversationTail
import com.aura.ai.core.chat.ConversationTail.Msg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConversationTailTest {
    private fun u(id: String) = Msg(id, "user", true)
    private fun a(id: String, ok: Boolean = true) = Msg(id, "assistant", ok)

    @Test fun nothingStaleWhenLastReplyIsComplete() = assertEquals(2, ConversationTail.staleTailStart(listOf(u("1"), a("2"))))
    @Test fun trailingErrorIsStale() = assertEquals(1, ConversationTail.staleTailStart(listOf(u("1"), a("2", false))))
    @Test fun repeatedTrailingErrorsAreAllStale() = assertEquals(1, ConversationTail.staleTailStart(listOf(u("1"), a("2", false), a("3", false))))
    @Test fun completeReplyBeforeErrorIsKept() = assertEquals(3, ConversationTail.staleTailStart(listOf(u("1"), a("2"), u("3"), a("4", false)).dropLast(1)))
    @Test fun validHistoryBeforeAFailedTurnSurvives() {
        val l = listOf(u("1"), a("2"), u("3"), a("4", false))
        assertEquals(3, ConversationTail.staleTailStart(l))
    }
    @Test fun userMessageIsNeverStale() = assertEquals(1, ConversationTail.staleTailStart(listOf(u("1"))))
    @Test fun emptyListHasNoTail() = assertEquals(0, ConversationTail.staleTailStart(emptyList()))
    @Test fun regenerateDropsFromTheAssistantMessage() = assertEquals(3, ConversationTail.regenerateFrom(listOf(u("1"), a("2"), u("3"), a("4")), "4"))
    @Test fun regenerateRefusesUserMessages() = assertNull(ConversationTail.regenerateFrom(listOf(u("1"), a("2")), "1"))
    @Test fun regenerateRefusesUnknownIds() = assertNull(ConversationTail.regenerateFrom(listOf(u("1"), a("2")), "zzz"))
}
