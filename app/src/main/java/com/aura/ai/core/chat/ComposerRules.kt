package com.aura.ai.core.chat

/** Interaction rules of the chat composer, kept pure so they are unit-tested. */
object ComposerRules {
    /** Send needs text or at least one attachment, and no attachment may still be processing. */
    fun canSend(text: String, drafts: Int, processing: Int): Boolean = (text.isNotBlank() || drafts > 0) && processing == 0

    /** While a reply is generating the button is Stop (always enabled); otherwise it is Send. */
    fun primaryAction(generating: Boolean, canSend: Boolean): Action = when {
        generating -> Action.STOP
        canSend -> Action.SEND
        else -> Action.DISABLED
    }

    enum class Action { SEND, STOP, DISABLED }
}
