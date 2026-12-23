package com.lucent.assistant.ui.assistant

import android.net.Uri

/**
 * Host services the overlay presentation cannot get from an Activity: the
 * system photo picker, runtime permission prompts and deep links all need a
 * real activity token. The in-app sheet uses activity result launchers instead.
 */
interface AssistantOverlayHost {
    fun pickImage(onResult: (Uri?) -> Unit)
    fun requestMicPermission(onResult: (Boolean) -> Unit)
    fun requestNotificationPermission(onResult: (Boolean) -> Unit)
    fun openScreenSettings()
    fun openAppSettings()
    fun openLucent()
}
