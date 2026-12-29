package com.aura.ai

import com.aura.ai.core.chat.StreamOverlay.shouldOverlay
import org.junit.Assert.assertEquals
import org.junit.Test

class StreamOverlayTest {
    @Test fun overlaysTheStreamingMessageWithNewerText() = assertEquals(true, shouldOverlay("a", true, "Hel", "a", "Hello"))
    @Test fun noDraftMeansPersistedTextIsShown() = assertEquals(false, shouldOverlay("a", true, "Hel", null, null))
    @Test fun finishedRowIsNeverOverlaidByAStaleDraft() = assertEquals(false, shouldOverlay("a", false, "Hello world", "a", "Hello"))
    @Test fun draftOfAnotherMessageIsIgnored() = assertEquals(false, shouldOverlay("b", true, "x", "a", "Hello"))
    @Test fun identicalTextNeedsNoCopy() = assertEquals(false, shouldOverlay("a", true, "Hello", "a", "Hello"))
    @Test fun emptyConversationIsSafe() = assertEquals(false, shouldOverlay(null, false, null, "a", "Hello"))
}
