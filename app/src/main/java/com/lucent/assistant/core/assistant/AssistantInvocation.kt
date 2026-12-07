package com.lucent.assistant.core.assistant

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * A one-way signal used by the activity (assistant role, notification tap, or
 * in-app button) to ask the Compose shell to show the assistant surface. A
 * counter is used instead of a boolean so repeated invocations are not lost.
 */
class AssistantInvocationBus {
    private val _requests = MutableStateFlow(0L)
    val requests: StateFlow<Long> = _requests.asStateFlow()

    fun request() {
        _requests.update { it + 1 }
    }
}
