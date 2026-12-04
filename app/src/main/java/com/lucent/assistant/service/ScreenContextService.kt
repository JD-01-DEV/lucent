package com.lucent.assistant.service

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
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

    private fun captureSnapshot(): ScreenCaptureResult {
        return try {
            val root = rootInActiveWindow
                ?: return ScreenCaptureResult.Unavailable(
                    "No active window could be read. Open the app you want to ask about and try again."
                )
            val packageName = root.packageName?.toString().orEmpty()
            if (packageName == applicationContext.packageName) {
                return ScreenCaptureResult.Unavailable(
                    "Lucent's own screen is excluded from screen context. Open another app, then try again."
                )
            }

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
