package com.lucent.assistant.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.lucent.assistant.core.model.RichItem
import com.lucent.assistant.core.screen.ScreenCaptureResult
import com.lucent.assistant.core.screen.ScreenContextProvider
import com.lucent.assistant.core.screen.ScreenSnapshot
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reads the active window only when the person explicitly taps "Ask about this
 * screen". The service:
 *  - never captures in the background or on a timer;
 *  - skips password fields and Lucent's own UI;
 *  - when Lucent itself is the active window (for example the assistant sheet
 *    over another app), reads the topmost visible non-Lucent app window;
 *  - keeps the snapshot in memory, with no file, log, or network write;
 *  - bounds traversal to 220 nodes / 32 KB.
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
    private fun selectCapturableRoot(): Pair<AccessibilityNodeInfo, String>? {
        val ownPackage = applicationContext.packageName

        fun usable(pkg: String): Boolean = pkg.isNotBlank() && pkg != ownPackage

        val active = rootInActiveWindow
        val activePackage = active?.packageName?.toString().orEmpty()
        if (active != null && usable(activePackage)) return active to activePackage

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
            if (usable(packageName)) return root to packageName
        }
        return null
    }

    private fun captureSnapshot(): ScreenCaptureResult {
        return try {
            val selected = selectCapturableRoot()
                ?: return ScreenCaptureResult.Unavailable(
                    "No other app window could be read. Open the app you want to ask about, or enable Lucent screen context, then try again."
                )
            val root = selected.first
            val packageName = selected.second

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

            ScreenCaptureResult.Success(
                ScreenSnapshot(
                    packageName = packageName,
                    capturedAt = System.currentTimeMillis(),
                    elementCount = elements.length(),
                    truncated = truncated,
                    json = json,
                    preview = preview
                )
            )
        } catch (_: Throwable) {
            ScreenCaptureResult.Unavailable(
                "The current screen could not be read. Nothing was captured; try again."
            )
        }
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
