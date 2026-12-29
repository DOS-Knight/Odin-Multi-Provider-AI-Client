package com.aura.ai.data.repo

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** One-shot channel for text that other screens (prompt library, voice transcripts) want placed into the chat composer. */
@Singleton
class ComposerInbox @Inject constructor() {
    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending
    fun put(text: String) { _pending.value = text }
    fun consume() { _pending.value = null }
}
