package com.aura.ai.data.remote

data class SseEvent(val event: String?, val data: String)

/** Incremental Server-Sent-Events parser. Feed it one line at a time (without line terminator). */
class SseParser {
    private var event: String? = null
    private val data = StringBuilder()
    private var hasData = false

    fun feedLine(line: String): SseEvent? {
        if (line.isEmpty()) return dispatch()
        if (line.startsWith(":")) return null
        val idx = line.indexOf(':')
        val field = if (idx < 0) line else line.substring(0, idx)
        var value = if (idx < 0) "" else line.substring(idx + 1)
        if (value.startsWith(" ")) value = value.substring(1)
        when (field) {
            "event" -> event = value
            "data" -> {
                if (hasData) data.append('\n')
                data.append(value); hasData = true
            }
        }
        return null
    }

    /** Call at end of stream to emit an event that was not terminated by a blank line. */
    fun flush(): SseEvent? = dispatch()

    private fun dispatch(): SseEvent? {
        val e = if (hasData) SseEvent(event, data.toString()) else null
        event = null; data.setLength(0); hasData = false
        return e
    }
}
