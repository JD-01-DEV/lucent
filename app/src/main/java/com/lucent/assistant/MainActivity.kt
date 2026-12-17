package com.lucent.assistant

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.lucent.assistant.core.assistant.AssistantEntryPoints
import com.lucent.assistant.core.privacy.Capability
import com.lucent.assistant.service.AssistantOverlayService
import com.lucent.assistant.service.WakeWordService
import com.lucent.assistant.ui.LucentRoot
import com.lucent.assistant.ui.theme.LucentTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private var resumed = false
    private var rootShown = false

    /** True when the current launch intent opens the assistant. */
    private var assistantLaunch by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Prevent screenshots and the recents thumbnail from exposing a chat.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        val container = (application as LucentApp).container
        val assist = intent.opensAssistant()
        val wakeListen = intent.wakeListen()
        assistantLaunch = assist

        if (assist) {
            // Settings are encrypted and load asynchronously. Wait for the
            // stored value before deciding, otherwise every cold-start
            // invocation would look like over-app mode is off.
            lifecycleScope.launch {
                val settings = container.settingsRepository.awaitLoaded()
                if (shouldOverlay(settings.assistantOverOtherApps)) {
                    // The overlay window is the visible UI. Finishing this task
                    // returns the caller's app to the foreground underneath it.
                    AssistantOverlayService.show(this@MainActivity, wakeListen = wakeListen)
                    finish()
                } else {
                    // A rotation re-delivers the launch intent; only the fresh
                    // launch should start a new wake-initiated listening turn.
                    if (wakeListen && savedInstanceState == null) {
                        container.assistantInvocation.requestWake()
                    }
                    showRoot(container)
                }
            }
            return
        }

        showRoot(container)
    }

    private fun showRoot(container: AppContainer) {
        if (rootShown) return
        rootShown = true
        setContent {
            LucentTheme {
                LucentRoot(
                    container = container,
                    assistantLaunch = assistantLaunch
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        val container = (application as LucentApp).container
        lifecycleScope.launch {
            val settings = container.settingsRepository.awaitLoaded()
            container.consentManager.initialize()
            if (settings.wakeWordEnabled) {
                val micReady = container.consentManager.canUse(Capability.MICROPHONE)
                val notificationsReady = container.consentManager.hasSystemPermission(Capability.NOTIFICATIONS)
                if (micReady && notificationsReady) {
                    WakeWordService.start(this@MainActivity)
                } else {
                    // Consent or a required Android permission (mic or the visible
                    // notification) was lost while the feature was on: fail closed
                    // instead of leaving it armed.
                    container.settingsRepository.update { it.copy(wakeWordEnabled = false) }
                    WakeWordService.stop(this@MainActivity)
                    container.wakeRuntime.setListening(false, false, com.lucent.assistant.core.wake.WakePauseReason.DISABLED)
                    container.wakeRuntime.setLockedPrompt(false)
                }
            }
        }
    }

    override fun onPause() {
        resumed = false
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // The system delivers the new intent before the activity resumes, so a
        // false [resumed] means Lucent was in the background when it arrived.
        val external = !resumed
        setIntent(intent)
        if (!intent.opensAssistant()) return

        val container = (application as LucentApp).container
        val wakeListen = intent.wakeListen()
        assistantLaunch = true
        if (!external) {
            if (wakeListen) container.assistantInvocation.requestWake() else container.assistantInvocation.request()
            return
        }

        lifecycleScope.launch {
            val settings = container.settingsRepository.awaitLoaded()
            if (shouldOverlay(settings.assistantOverOtherApps)) {
                AssistantOverlayService.show(this@MainActivity, wakeListen = wakeListen)
                finish()
            } else if (wakeListen) {
                container.assistantInvocation.requestWake()
            } else {
                container.assistantInvocation.request()
            }
        }
    }

    /**
     * Over-app mode needs both the optional setting and Android's "Display over
     * other apps" permission. Without them the assistant stays inside Lucent.
     */
    private fun shouldOverlay(enabled: Boolean): Boolean {
        if (!enabled) return false
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(
                this,
                "Display over other apps is off. Assistant opened inside Lucent.",
                Toast.LENGTH_LONG
            ).show()
            return false
        }
        return true
    }

    private fun Intent.opensAssistant(): Boolean =
        action == Intent.ACTION_ASSIST ||
            action == Intent.ACTION_VOICE_COMMAND ||
            action == AssistantEntryPoints.ACTION_OPEN_ASSISTANT

    private fun Intent.wakeListen(): Boolean =
        getBooleanExtra(AssistantEntryPoints.EXTRA_WAKE_LISTEN, false)
}
