package com.lucent.assistant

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
        setContent {
            LucentTheme {
                LucentRoot(container)
            }
        }
    }
}
