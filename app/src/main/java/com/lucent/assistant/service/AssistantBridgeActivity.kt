package com.lucent.assistant.service

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts

/**
 * Transparent bridge used only by the assistant overlay service. System result
 * APIs (photo picker, runtime permissions) require an Activity token; this
 * activity starts them, reports the result to the service, and finishes. It
 * shows no content of its own.
 */
class AssistantBridgeActivity : ComponentActivity() {

    companion object {
        const val EXTRA_ACTION = "com.lucent.assistant.extra.BRIDGE_ACTION"
        const val ACTION_PICK_IMAGE = "pick_image"
        const val ACTION_REQUEST_MIC = "request_mic"
        const val ACTION_REQUEST_NOTIFICATIONS = "request_notifications"
    }

    private val picker = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        finishWith(AssistantOverlayService.ACTION_IMAGE_RESULT) {
            putExtra(AssistantOverlayService.EXTRA_URI, uri?.toString())
        }
    }

    private val micPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        finishWith(AssistantOverlayService.ACTION_MIC_RESULT) {
            putExtra(AssistantOverlayService.EXTRA_GRANTED, granted)
        }
    }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        finishWith(AssistantOverlayService.ACTION_NOTIFICATION_RESULT) {
            putExtra(AssistantOverlayService.EXTRA_GRANTED, granted)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when (intent.getStringExtra(EXTRA_ACTION)) {
            ACTION_PICK_IMAGE -> picker.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )

            ACTION_REQUEST_MIC -> micPermission.launch(Manifest.permission.RECORD_AUDIO)

            ACTION_REQUEST_NOTIFICATIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    finishWith(AssistantOverlayService.ACTION_NOTIFICATION_RESULT) {
                        putExtra(AssistantOverlayService.EXTRA_GRANTED, true)
                    }
                }
            }

            else -> finish()
        }
    }

    private fun finishWith(action: String, extras: Intent.() -> Unit) {
        val intent = Intent(this, AssistantOverlayService::class.java)
            .setAction(action)
            .apply(extras)
        runCatching { startService(intent) }
        finish()
        overridePendingTransition(0, 0)
    }
}
