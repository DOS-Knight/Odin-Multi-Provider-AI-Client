package com.aura.ai.core.chat

/** Decides whether the in-memory streaming text should be shown over the newest persisted message. */
object StreamOverlay {
    /**
     * Only the message currently being streamed (same id, row still marked streaming) is overlaid. Once the row is complete, errored
     * or cancelled, the persisted content is authoritative, so a stale in-memory draft can never hide the final text.
     */
    fun shouldOverlay(lastId: String?, lastStreaming: Boolean, lastContent: String?, draftId: String?, draftText: String?): Boolean =
        draftId != null && draftText != null && lastId == draftId && lastStreaming && lastContent != draftText
}
