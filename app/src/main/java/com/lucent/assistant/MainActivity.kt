package com.lucent.assistant

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.lucent.assistant.ui.LucentRoot
import com.lucent.assistant.ui.theme.LucentTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Prevent screenshots and the recents thumbnail from exposing a chat.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        val container = (application as LucentApp).container
        if (intent.opensAssistant()) {
            container.assistantInvocation.request()
        }
        setContent {
            LucentTheme {
                LucentRoot(container)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.opensAssistant()) {
            (application as LucentApp).container.assistantInvocation.request()
        }
    }

    private fun Intent.opensAssistant(): Boolean =
        action == Intent.ACTION_ASSIST ||
            action == Intent.ACTION_VOICE_COMMAND ||
            action == ACTION_OPEN_ASSISTANT

    private companion object {
        const val ACTION_OPEN_ASSISTANT = "com.lucent.assistant.action.OPEN_ASSISTANT"
    }
}
