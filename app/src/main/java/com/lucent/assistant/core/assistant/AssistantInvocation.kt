package com.lucent.assistant.core.assistant

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Intent actions that open the full-screen assistant surface. */
object AssistantEntryPoints {
    const val ACTION_OPEN_ASSISTANT = "com.lucent.assistant.action.OPEN_ASSISTANT"
    /** Extra on [ACTION_OPEN_ASSISTANT] that asks for one on-device-only turn. */
    const val EXTRA_WAKE_LISTEN = "com.lucent.assistant.extra.WAKE_LISTEN"
}

/**
 * A one-way signal used by the activity (assistant role, notification tap, or
 * in-app button) to ask the Compose shell to show the assistant surface. A
 * counter is used instead of a boolean so repeated invocations are not lost.
 */
class AssistantInvocationBus {
    private val _requests = MutableStateFlow(0L)
    val requests: StateFlow<Long> = _requests.asStateFlow()

    private val _wakeRequests = MutableStateFlow(0L)
    val wakeRequests: StateFlow<Long> = _wakeRequests.asStateFlow()

    fun request() {
        _requests.update { it + 1 }
    }

    /** Opens the assistant sheet and asks for an on-device-only listening turn. */
    fun requestWake() {
        _wakeRequests.update { it + 1 }
        _requests.update { it + 1 }
    }
}
