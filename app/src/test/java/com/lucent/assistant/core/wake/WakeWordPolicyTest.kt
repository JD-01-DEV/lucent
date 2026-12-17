package com.lucent.assistant.core.wake

import com.lucent.assistant.core.model.PrivacySettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WakeWordPolicyTest {

    private fun listeningInput() = WakeGateInput(
        featureEnabled = true,
        microphoneConsent = true,
        systemPermission = true,
        inCall = false,
        otherAppRecording = false,
        assistantActive = false,
        engineAvailable = true
    )

    @Test
    fun wakeWordIsOffByDefault() {
        assertFalse(PrivacySettings().wakeWordEnabled)
    }

    @Test
    fun gateListensOnlyWhenEverythingIsAllowed() {
        assertEquals(WakeGateResult.Listening, WakeWordPolicy.gate(listeningInput()))
    }

    @Test
    fun disabledFeatureFailsClosed() {
        assertEquals(
            WakeGateResult.Paused(WakePauseReason.DISABLED),
            WakeWordPolicy.gate(listeningInput().copy(featureEnabled = false))
        )
    }

    @Test
    fun missingConsentOrSystemPermissionPauses() {
        assertEquals(
            WakeGateResult.Paused(WakePauseReason.PERMISSION),
            WakeWordPolicy.gate(listeningInput().copy(microphoneConsent = false))
        )
        assertEquals(
            WakeGateResult.Paused(WakePauseReason.PERMISSION),
            WakeWordPolicy.gate(listeningInput().copy(systemPermission = false))
        )
    }

    @Test
    fun missingNotificationPermissionPauses() {
        assertEquals(
            WakeGateResult.Paused(WakePauseReason.PERMISSION),
            WakeWordPolicy.gate(listeningInput().copy(notificationPermission = false))
        )
    }

    @Test
    fun callPausesEvenWithConsent() {
        assertEquals(
            WakeGateResult.Paused(WakePauseReason.CALL),
            WakeWordPolicy.gate(listeningInput().copy(inCall = true))
        )
    }

    @Test
    fun otherAppMicrophoneUsePauses() {
        assertEquals(
            WakeGateResult.Paused(WakePauseReason.OTHER_APP_MIC),
            WakeWordPolicy.gate(listeningInput().copy(otherAppRecording = true))
        )
    }

    @Test
    fun openAssistantPausesListening() {
        assertEquals(
            WakeGateResult.Paused(WakePauseReason.ASSISTANT),
            WakeWordPolicy.gate(listeningInput().copy(assistantActive = true))
        )
    }

    @Test
    fun missingEnginePauses() {
        assertEquals(
            WakeGateResult.Paused(WakePauseReason.ENGINE),
            WakeWordPolicy.gate(listeningInput().copy(engineAvailable = false))
        )
    }

    @Test
    fun lockedWakePromptsUnlockInsteadOfOpeningAssistant() {
        assertEquals(WakeTrigger.SHOW_UNLOCK, WakeWordPolicy.onWake(listeningInput(), keyguardLocked = true))
    }

    @Test
    fun unlockedWakeOpensAssistantAndListens() {
        assertEquals(WakeTrigger.OPEN_AND_LISTEN, WakeWordPolicy.onWake(listeningInput(), keyguardLocked = false))
    }

    @Test
    fun pausedGateIgnoresWakeEvenWhenUnlocked() {
        val paused = listeningInput().copy(inCall = true)
        assertEquals(WakeTrigger.IGNORE, WakeWordPolicy.onWake(paused, keyguardLocked = false))
        assertEquals(WakeTrigger.IGNORE, WakeWordPolicy.onWake(paused, keyguardLocked = true))
    }

    @Test
    fun lockedWakeTurnNeverStartsCapture() {
        assertEquals(
            WakeTurnStart.SHOW_UNLOCK,
            WakeWordPolicy.wakeTurn(
                keyguardLocked = true,
                microphoneConsent = true,
                onDeviceSttAvailable = true
            )
        )
    }

    @Test
    fun wakeTurnRequiresMicrophoneConsent() {
        assertEquals(
            WakeTurnStart.MICROPHONE_REQUIRED,
            WakeWordPolicy.wakeTurn(
                keyguardLocked = false,
                microphoneConsent = false,
                onDeviceSttAvailable = true
            )
        )
    }

    @Test
    fun wakeTurnFailsClosedWithoutOnDeviceStt() {
        assertEquals(
            WakeTurnStart.ON_DEVICE_STT_UNAVAILABLE,
            WakeWordPolicy.wakeTurn(
                keyguardLocked = false,
                microphoneConsent = true,
                onDeviceSttAvailable = false
            )
        )
    }

    @Test
    fun wakeTurnStartsOnDeviceOnlyWhenAllClear() {
        assertEquals(
            WakeTurnStart.START_ON_DEVICE,
            WakeWordPolicy.wakeTurn(
                keyguardLocked = false,
                microphoneConsent = true,
                onDeviceSttAvailable = true
            )
        )
    }

    @Test
    fun runtimeTracksAssistantVisibilityWithReferenceCount() {
        val runtime = WakeWordRuntime()
        runtime.setAssistantVisible(true)
        runtime.setAssistantVisible(true)
        assertTrue(runtime.isAssistantVisible())
        runtime.setAssistantVisible(false)
        assertTrue(runtime.isAssistantVisible())
        runtime.setAssistantVisible(false)
        assertFalse(runtime.isAssistantVisible())
        // Balanced extra disposes never underflow.
        runtime.setAssistantVisible(false)
        assertFalse(runtime.isAssistantVisible())
    }

    @Test
    fun runtimeStatusTracksListeningAndLockedPrompt() {
        val runtime = WakeWordRuntime()
        runtime.setListening(enabled = true, listening = true, pauseReason = null)
        assertTrue(runtime.status.value.listening)
        runtime.setListening(enabled = true, listening = false, pauseReason = WakePauseReason.CALL)
        assertEquals(WakePauseReason.CALL, runtime.status.value.pauseReason)
        runtime.setLockedPrompt(true)
        assertTrue(runtime.status.value.lockedPrompt)
        runtime.reset()
        assertEquals(WakeWordStatus(), runtime.status.value)
    }

    @Test
    fun runtimeAckWakesLaunchAwaiter() = runBlocking {
        val runtime = WakeWordRuntime()
        val before = runtime.startAcks.value
        launch {
            delay(20)
            runtime.ackAssistantStart()
        }
        assertTrue(runtime.awaitAssistantStart(before, timeoutMs = 500))
        // A stale ack before the new launch base does not count as handled.
        assertFalse(runtime.awaitAssistantStart(runtime.startAcks.value, timeoutMs = 50))
    }

    @Test
    fun bundledKeywordConfigMatchesSpecAndTokens() {
        val root = listOf(File("src/main/assets/wake"), File("app/src/main/assets/wake"))
            .firstOrNull { it.isDirectory }
        assertTrue("Bundled wake assets directory is missing", root != null)
        val keywords = root!!.resolve("keywords.txt")
        val tokens = root.resolve("tokens.txt")
        assertTrue("keywords.txt is missing", keywords.isFile)
        assertTrue("tokens.txt is missing", tokens.isFile)
        for (asset in listOf("encoder.int8.onnx", "decoder.onnx", "joiner.int8.onnx")) {
            val model = root.resolve(asset)
            assertTrue("$asset is missing", model.isFile && model.length() > 0L)
        }
        val line = keywords.readText().trim()
        assertEquals(WakeWordSpec.KEYWORD_LINE, line)
        assertEquals(WakeWordSpec.KEYWORD_LABEL, line.substringAfter('@').substringBefore(' '))
        val tokenSet = tokens.readLines().map { it.substringBefore(' ') }.toSet()
        val phraseTokens = line.substringBefore('@').trim().split(Regex("\\s+"))
        for (token in phraseTokens) {
            assertTrue("Missing token $token in tokens.txt", token in tokenSet)
        }
    }
}
