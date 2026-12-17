package com.lucent.assistant.core.wake

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

data class WakeWordStatus(
    val enabled: Boolean = false,
    val listening: Boolean = false,
    val pauseReason: WakePauseReason? = WakePauseReason.DISABLED,
    val lockedPrompt: Boolean = false
)

/**
 * Process-wide, in-memory coordination between the wake service, the assistant
 * sheet, notifications and Privacy Hub. It stores no audio and no transcript.
 */
class WakeWordRuntime {
    private val _status = MutableStateFlow(WakeWordStatus())
    val status: StateFlow<WakeWordStatus> = _status.asStateFlow()

    private val _assistantVisible = MutableStateFlow(0)
    val assistantVisible: StateFlow<Int> = _assistantVisible.asStateFlow()

    private val _startAcks = MutableStateFlow(0L)
    val startAcks: StateFlow<Long> = _startAcks.asStateFlow()

    fun setAssistantVisible(visible: Boolean) {
        _assistantVisible.update { current ->
            if (visible) current + 1 else (current - 1).coerceAtLeast(0)
        }
    }

    fun isAssistantVisible(): Boolean = _assistantVisible.value > 0

    fun setStatus(status: WakeWordStatus) {
        _status.value = status
    }

    fun setListening(enabled: Boolean, listening: Boolean, pauseReason: WakePauseReason?) {
        _status.value = _status.value.copy(
            enabled = enabled,
            listening = listening,
            pauseReason = pauseReason
        )
    }

    fun setLockedPrompt(active: Boolean) {
        _status.value = _status.value.copy(lockedPrompt = active)
    }

    fun reset() {
        _assistantVisible.value = 0
        _status.value = WakeWordStatus()
    }

    /** Called by the assistant surface once a wake launch has been handled. */
    fun ackAssistantStart() {
        _startAcks.update { it + 1 }
    }

    suspend fun awaitAssistantStart(after: Long, timeoutMs: Long): Boolean =
        withTimeoutOrNull(timeoutMs) {
            _startAcks.first { it > after }
            true
        } ?: false
}
