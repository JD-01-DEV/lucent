package com.lucent.assistant.core.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Shared phases for the hands-free Live and Digital Assistant surfaces. */
enum class VoicePhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    AWAITING_CONSENT,
    AWAITING_ACTION,
    PAUSED,
    ENDED,
    ERROR
}

data class VoiceSessionState(
    val active: Boolean = false,
    val phase: VoicePhase = VoicePhase.IDLE,
    /** "live" or "assistant"; useful for in-app indicators. */
    val source: String? = null,
    val detail: String? = null
)

/**
 * In-memory status for whichever hands-free surface is running. Speech and
 * transcripts stay in the owning ViewModel; this bus only powers indicators.
 */
object VoiceSessionBus {
    private val _state = MutableStateFlow(VoiceSessionState())
    val state: StateFlow<VoiceSessionState> = _state.asStateFlow()

    fun update(state: VoiceSessionState) {
        _state.value = state
    }

    fun clear(source: String? = null) {
        if (source == null || _state.value.source == source) {
            _state.value = VoiceSessionState()
        }
    }
}
