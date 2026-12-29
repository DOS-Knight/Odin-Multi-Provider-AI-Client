package com.aura.ai

import com.aura.ai.core.chat.ComposerRules
import com.aura.ai.core.chat.ComposerRules.Action
import org.junit.Assert.assertEquals
import org.junit.Test

class ComposerRulesTest {
    @Test fun blankTextWithoutAttachmentsCannotSend() = assertEquals(false, ComposerRules.canSend("   ", 0, 0))
    @Test fun textCanSend() = assertEquals(true, ComposerRules.canSend("hi", 0, 0))
    @Test fun attachmentAloneCanSend() = assertEquals(true, ComposerRules.canSend("", 1, 0))
    @Test fun processingAttachmentBlocksSend() = assertEquals(false, ComposerRules.canSend("hi", 1, 1))
    @Test fun generatingShowsStopEvenWithEmptyInput() = assertEquals(Action.STOP, ComposerRules.primaryAction(true, false))
    @Test fun idleWithTextShowsSend() = assertEquals(Action.SEND, ComposerRules.primaryAction(false, true))
    @Test fun idleEmptyIsDisabled() = assertEquals(Action.DISABLED, ComposerRules.primaryAction(false, false))
}
