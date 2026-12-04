package com.lucent.assistant.core.live

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LiveStatus { IDLE, CONNECTING, CONNECTED, ERROR, STOPPED }

data class LiveSessionState(
    val status: LiveStatus = LiveStatus.IDLE,
    val message: String = "Not connected",
    val microphoneActive: Boolean = false
)

data class LiveLine(
    val id: Long = System.nanoTime(),
    val text: String,
    val fromUser: Boolean = false
)

/**
 * In-memory Live transport bus. Transcripts are deliberately not persisted;
 * closing the session removes them from the app process.
 */
object LiveSessionBus {
    private val _state = MutableStateFlow(LiveSessionState())
    val state: StateFlow<LiveSessionState> = _state.asStateFlow()

    private val _lines = MutableStateFlow<List<LiveLine>>(emptyList())
    val lines: StateFlow<List<LiveLine>> = _lines.asStateFlow()

    fun update(state: LiveSessionState) {
        _state.value = state
    }

    fun addLine(text: String, fromUser: Boolean = false) {
        if (text.isBlank()) return
        _lines.value = (_lines.value + LiveLine(text = text.take(500), fromUser = fromUser)).takeLast(24)
    }

    fun reset() {
        _state.value = LiveSessionState()
        _lines.value = emptyList()
    }
}
