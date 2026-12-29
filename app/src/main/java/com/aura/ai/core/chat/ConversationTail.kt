package com.aura.ai.core.chat

/** Pure rules for which messages a (re)generation replaces. Kept free of Android/Room so they are unit-tested. */
object ConversationTail {
    data class Msg(val id: String, val role: String, val complete: Boolean)

    /**
     * Index where the stale tail starts: trailing assistant messages that are not complete (error / interrupted streaming).
     * Returns list.size when there is nothing stale. A complete assistant reply, or any user message, ends the scan.
     */
    fun staleTailStart(list: List<Msg>): Int {
        var i = list.size
        while (i > 0 && list[i - 1].role == "assistant" && !list[i - 1].complete) i--
        return i
    }

    /** Index from which a regenerate of [assistantId] drops messages; null when the id is unknown or not an assistant message. */
    fun regenerateFrom(list: List<Msg>, assistantId: String): Int? =
        list.indexOfFirst { it.id == assistantId }.takeIf { it >= 0 && list[it].role == "assistant" }
}
