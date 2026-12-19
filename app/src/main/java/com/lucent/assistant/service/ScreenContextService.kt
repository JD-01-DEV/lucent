package com.lucent.assistant.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.lucent.assistant.core.media.EncodedImage
import com.lucent.assistant.core.media.ImageEncoder
import com.lucent.assistant.core.model.RichItem
import com.lucent.assistant.core.screen.ScreenCaptureResult
import com.lucent.assistant.core.screen.ScreenContextProvider
import com.lucent.assistant.core.screen.ScreenSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

/**
 * Reads the active window only when the person explicitly taps "Ask about this
 * screen". The service:
 *  - never captures in the background or on a timer;
 *  - skips password fields and Lucent's own UI;
 *  - when Lucent itself is the active window (for example the assistant sheet
 *    over another app), reads the topmost visible non-Lucent app window;
 *  - keeps the snapshot in memory, with no file, log, or network write;
 *  - bounds traversal to 220 nodes / 32 KB;
 *  - on Android 11+ also grabs one in-memory screenshot on the same explicit
 *    request. The screenshot is offered to cloud vision only after a separate
 *    per-request consent card; protected (FLAG_SECURE) windows and failures
 *    fail closed to the local text snapshot.
 *
 * It deliberately does not perform clicks or text injection in this build.
 * Screen actions require the AISeal-backed executor and confirmation flow
 * described in docs/TECHNICAL_SPEC.md.
 */
class ScreenContextService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        ScreenContextProvider.attach { captureSnapshot() }
        ScreenContextProvider.onWindowChanged(null)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val packageName = event?.packageName?.toString()
        if (!packageName.isNullOrBlank() && packageName != applicationContext.packageName) {
            ScreenContextProvider.onWindowChanged(packageName)
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        ScreenContextProvider.detach()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        ScreenContextProvider.detach()
        super.onDestroy()
    }

    /**
     * Prefers the active window, but falls back to the topmost visible
     * application window that does not belong to Lucent. That lets the
     * bottom-sheet assistant read the app underneath it without ever capturing
     * Lucent's own UI, the keyboard or system overlays.
     */
    private data class CapturableWindow(
        val root: AccessibilityNodeInfo,
        val packageName: String,
        val windowId: Int
    )

    private fun selectCapturableWindow(): CapturableWindow? {
        val ownPackage = applicationContext.packageName

        fun usable(pkg: String): Boolean = pkg.isNotBlank() && pkg != ownPackage

        val active = rootInActiveWindow
        val activePackage = active?.packageName?.toString().orEmpty()
        if (active != null && usable(activePackage)) {
            return CapturableWindow(active, activePackage, active.windowId)
        }

        val visibleWindows = try {
            windows
        } catch (_: Throwable) {
            null
        } ?: return null

        val ordered = visibleWindows.sortedByDescending {
            try {
                it.layer
            } catch (_: Throwable) {
                0
            }
        }
        for (window in ordered) {
            if (window.type != AccessibilityWindowInfo.TYPE_APPLICATION) continue
            val root = try {
                window.root
            } catch (_: Throwable) {
                null
            } ?: continue
            val packageName = root.packageName?.toString().orEmpty()
            if (usable(packageName)) {
                return CapturableWindow(root, packageName, window.id)
            }
        }
        return null
    }

    private suspend fun captureSnapshot(): ScreenCaptureResult {
        return try {
            val selected = selectCapturableWindow()
                ?: return ScreenCaptureResult.Unavailable(
                    "No other app window could be read. Open the app you want to ask about, or enable Lucent screen context, then try again."
                )
            val root = selected.root
            val packageName = selected.packageName
            val windowId = selected.windowId

            val elements = JSONArray()
            val preview = mutableListOf<RichItem>()
            val stack = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
            stack.addLast(root to 0)
            var visited = 0
            var truncated = false
            var estimatedBytes = 0

            fun appendText(node: AccessibilityNodeInfo): String {
                val raw = node.text?.toString().orEmpty()
                val description = node.contentDescription?.toString().orEmpty()
                return when {
                    node.isPassword -> "[password field]"
                    raw.isNotBlank() -> raw.take(200)
                    description.isNotBlank() -> description.take(200)
                    else -> ""
                }
            }

            while (stack.isNotEmpty()) {
                if (visited >= MAX_NODES) {
                    truncated = true
                    break
                }
                val (node, depth) = stack.removeLast()
                try {
                    visited++
                    if (node.isVisibleToUser && depth <= MAX_DEPTH) {
                        val text = appendText(node)
                        val className = node.className?.toString().orEmpty().substringAfterLast('.')
                        val effectiveText = if (node.isPassword) "[password field]" else text
                        val isInteresting = effectiveText.isNotBlank() ||
                            node.isClickable || node.isEditable || node.isCheckable
                        if (isInteresting && packageName != applicationContext.packageName) {
                            val bounds = android.graphics.Rect().also { node.getBoundsInScreen(it) }
                            val ref = "n${elements.length()}"
                            val element = JSONObject().apply {
                                put("ref", ref)
                                put("role", roleFor(node, className))
                                put("text", effectiveText)
                                put("class", className)
                                put("clickable", node.isClickable)
                                put("editable", node.isEditable)
                                put("checkable", node.isCheckable)
                                put("checked", node.isChecked)
                                put("enabled", node.isEnabled)
                                put("password", node.isPassword)
                                put("bounds", JSONArray(listOf(bounds.left, bounds.top, bounds.right, bounds.bottom)))
                            }
                            elements.put(element)
                            estimatedBytes += element.toString().length
                            if (preview.size < 10 && effectiveText.isNotBlank()) {
                                preview += RichItem(
                                    title = effectiveText.take(90),
                                    detail = roleFor(node, className).replaceFirstChar { it.uppercase() }
                                )
                            }
                            if (estimatedBytes >= MAX_BYTES) {
                                truncated = true
                                break
                            }
                        }
                        for (index in 0 until node.childCount) {
                            val child = node.getChild(index) ?: continue
                            stack.addLast(child to depth + 1)
                        }
                    }
                } catch (_: SecurityException) {
                    truncated = true
                } finally {
                    // recycle() is a no-op on API 33+, but this app supports API 29.
                    @Suppress("DEPRECATION")
                    runCatching { node.recycle() }
                }
            }

            val json = JSONObject().apply {
                put("version", 1)
                put("package", packageName)
                put("capturedAt", System.currentTimeMillis())
                put("elementCount", elements.length())
                put("truncated", truncated)
                put("elements", elements)
            }.toString()

            val (screenshot, screenshotNote) = takeScreenshotImage(windowId)
            ScreenCaptureResult.Success(
                ScreenSnapshot(
                    packageName = packageName,
                    capturedAt = System.currentTimeMillis(),
                    elementCount = elements.length(),
                    truncated = truncated,
                    json = json,
                    preview = preview,
                    screenshot = screenshot,
                    screenshotNote = screenshotNote
                )
            )
        } catch (_: Throwable) {
            ScreenCaptureResult.Unavailable(
                "The current screen could not be read. Nothing was captured; try again."
            )
        }
    }

    /**
     * One in-memory screenshot, no file output. Returns (image, null) on
     * success or (null, reason) so the reply can say why only text was read.
     */
    private suspend fun takeScreenshotImage(windowId: Int?): Pair<EncodedImage?, String?> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return null to "Screenshots need Android 11 or newer, so Lucent read the visible text locally instead."
        }
        val captured = withTimeoutOrNull(2_500) {
            suspendCancellableCoroutine<Pair<Bitmap?, String?>> { continuation ->
                try {
                    val callback = object : AccessibilityService.TakeScreenshotCallback {
                        override fun onSuccess(screenshot: AccessibilityService.ScreenshotResult) {
                            val buffer = screenshot.hardwareBuffer
                            val copy = try {
                                val wrapped = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                                val software = wrapped?.copy(Bitmap.Config.ARGB_8888, false)
                                wrapped?.recycle()
                                software
                            } catch (_: Throwable) {
                                null
                            } finally {
                                runCatching { buffer.close() }
                            }
                            if (continuation.isActive) {
                                if (copy != null) {
                                    continuation.resume(copy to null)
                                } else {
                                    continuation.resume(
                                        null to "The screenshot could not be decoded, so Lucent read the visible text locally instead."
                                    )
                                }
                            } else {
                                copy?.recycle()
                            }
                        }

                        override fun onFailure(errorCode: Int) {
                            if (continuation.isActive) {
                                continuation.resume(null to screenshotFailureNote(errorCode))
                            }
                        }
                    }
                    // Android 14+ can capture just the target app window, so a
                    // FLAG_SECURE Lucent overlay never blocks or leaks into it.
                    if (windowId != null && windowId >= 0 &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                    ) {
                        takeScreenshotOfWindow(windowId, mainExecutor, callback)
                    } else {
                        takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, callback)
                    }
                } catch (_: Throwable) {
                    if (continuation.isActive) {
                        continuation.resume(
                            null to "Screenshots are unavailable on this screen, so Lucent read the visible text locally instead."
                        )
                    }
                }
            }
        } ?: return null to "The screenshot timed out, so Lucent read the visible text locally instead."

        val bitmap = captured.first ?: return null to captured.second
        return withContext(Dispatchers.Default) {
            try {
                ImageEncoder.encodeJpeg(bitmap) to null
            } catch (_: Throwable) {
                null to "The screenshot could not be prepared, so Lucent read the visible text locally instead."
            } finally {
                bitmap.recycle()
            }
        }
    }

    private fun screenshotFailureNote(errorCode: Int): String = when (errorCode) {
        ERROR_TAKE_SCREENSHOT_SECURE_WINDOW ->
            "This screen is protected, so Android blocked the screenshot. Lucent read the visible text locally instead."
        ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT ->
            "A screenshot was requested too soon after the last one, so Lucent read the visible text locally instead."
        ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS ->
            "Screen access is not active, so Lucent read the visible text locally instead."
        else ->
            "The screenshot was not available on this screen, so Lucent read the visible text locally instead."
    }

    private fun roleFor(node: AccessibilityNodeInfo, className: String): String = when {
        node.isEditable -> "Text field"
        node.isPassword -> "Password field"
        node.isCheckable -> "Toggle"
        node.isClickable -> "Button"
        className.contains("Image", ignoreCase = true) -> "Image"
        else -> "Text"
    }

    private companion object {
        const val MAX_NODES = 220
        const val MAX_DEPTH = 14
        const val MAX_BYTES = 32_000
    }
}
