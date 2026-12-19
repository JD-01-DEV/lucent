package com.lucent.assistant.core.screen

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityManager
import com.lucent.assistant.core.media.EncodedImage
import com.lucent.assistant.core.model.RichItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScreenSnapshot(
    val packageName: String,
    val capturedAt: Long,
    val elementCount: Int,
    val truncated: Boolean,
    /**
     * Ephemeral JSON for local inference. Never persisted; sent to cloud only
     * as a bounded text snapshot alongside a one-time approved screenshot.
     */
    val json: String,
    val preview: List<RichItem>,
    /**
     * Optional one-shot screenshot for the explicit cloud-vision consent flow.
     * Held only in memory while the consent card is pending; null when the
     * platform blocks screenshots or the screen is protected.
     */
    val screenshot: EncodedImage? = null,
    /** Why a screenshot was not available, for an honest local fallback. */
    val screenshotNote: String? = null
)

sealed interface ScreenCaptureResult {
    data class Success(val snapshot: ScreenSnapshot) : ScreenCaptureResult
    data class Unavailable(val reason: String) : ScreenCaptureResult
}

interface ScreenContextSource {
    fun isAvailable(): Boolean
    suspend fun capture(): ScreenCaptureResult
}

/**
 * Process-wide, in-memory bridge between the AccessibilityService and the chat
 * orchestrator. It holds no history: one capture exists only while it is being
 * summarised locally.
 */
object ScreenContextProvider : ScreenContextSource {
    @Volatile
    private var captureDelegate: (suspend () -> ScreenCaptureResult)? = null

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _activePackage = MutableStateFlow<String?>(null)
    val activePackage: StateFlow<String?> = _activePackage.asStateFlow()

    /**
     * Optional wrapper around a capture. The over-app overlay uses it to hide
     * its own window for a moment so Android exposes the app underneath to
     * accessibility, then restores the sheet.
     */
    @Volatile
    private var captureWrapper: (suspend (suspend () -> ScreenCaptureResult) -> ScreenCaptureResult)? = null

    fun attach(delegate: suspend () -> ScreenCaptureResult) {
        captureDelegate = delegate
        _connected.value = true
    }

    fun setCaptureWrapper(wrapper: (suspend (suspend () -> ScreenCaptureResult) -> ScreenCaptureResult)?) {
        captureWrapper = wrapper
    }

    fun detach() {
        captureDelegate = null
        _connected.value = false
        _activePackage.value = null
    }

    fun onWindowChanged(packageName: String?) {
        _activePackage.value = packageName
    }

    override fun isAvailable(): Boolean = captureDelegate != null

    override suspend fun capture(): ScreenCaptureResult {
        val delegate = captureDelegate ?: return ScreenCaptureResult.Unavailable(
            "Screen context is off. Enable Lucent screen context in Android Accessibility settings, then return here."
        )
        return captureWrapper?.invoke(delegate) ?: delegate()
    }
}

object ScreenAccess {
    fun isEnabled(context: Context): Boolean {
        val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { info ->
                val serviceInfo = info.resolveInfo?.serviceInfo
                serviceInfo?.packageName == context.packageName &&
                    serviceInfo.name?.contains("ScreenContextService") == true
            }
    }

    fun openSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
