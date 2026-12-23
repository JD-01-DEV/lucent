package com.lucent.assistant.ui.voice

import android.content.Context
import android.speech.SpeechRecognizer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lucent.assistant.AppContainer
import com.lucent.assistant.TestStorage
import com.lucent.assistant.core.inference.VisionPayloadKind
import com.lucent.assistant.core.media.EncodedImage
import com.lucent.assistant.core.model.CloudProvider
import com.lucent.assistant.core.model.DataCategory
import com.lucent.assistant.core.model.RichItem
import com.lucent.assistant.core.model.Secret
import com.lucent.assistant.core.screen.ScreenCaptureResult
import com.lucent.assistant.core.screen.ScreenContextProvider
import com.lucent.assistant.core.screen.ScreenSnapshot
import com.lucent.assistant.core.voice.VoicePhase
import com.lucent.assistant.core.voice.VoiceSessionBus
import com.lucent.assistant.ui.assistant.AssistantViewModel
import com.lucent.assistant.ui.live.LiveViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/**
 * Voice safety regressions against the real view models and router with an
 * isolated encrypted storage root and a local MockWebServer (no real network).
 */
@RunWith(AndroidJUnit4::class)
class VoiceSafetyInstrumentedTest {

    private lateinit var context: Context
    private lateinit var storage: TestStorage
    private lateinit var server: MockWebServer
    private lateinit var container: AppContainer

    @Before
    fun setUp() = runBlocking<Unit> {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        storage = TestStorage(context)
        server = MockWebServer().apply { start() }
        container = AppContainer(
            context = context,
            storageRoot = storage.root,
            networkOnlineOverride = { true }
        )
        container.settingsRepository.awaitLoaded()
        container.consentManager.initialize()
        container.settingsRepository.update {
            it.copy(
                cloudAssistantEnabled = true,
                cloudProvider = CloudProvider.CUSTOM_OPENAI,
                apiModel = "test-model",
                apiBaseUrl = server.url("/v1").toString().trimEnd('/'),
                allowInsecureHttp = true,
                apiKey = Secret(),
                localWebSearch = false,
                voiceCloudAutoApprove = true,
                historyEnabled = false,
                firstCloudDisclosureAcknowledged = true
            )
        }
        VoiceSessionBus.clear()
    }

    @After
    fun tearDown() {
        ScreenContextProvider.detach()
        VoiceSessionBus.clear()
        server.shutdown()
        storage.cleanup()
    }

    private fun awaitLive(
        viewModel: LiveViewModel,
        predicate: (com.lucent.assistant.ui.live.LiveUiState) -> Boolean
    ) = runBlocking {
        withTimeout(10_000) { viewModel.state.first(predicate) }
    }

    private fun awaitAssistant(
        viewModel: AssistantViewModel,
        predicate: (com.lucent.assistant.ui.assistant.AssistantUiState) -> Boolean
    ) = runBlocking {
        withTimeout(10_000) { viewModel.state.first(predicate) }
    }

    private fun enqueueReply(text: String) {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setHeader("Cache-Control", "no-cache")
                .setBody(
                    """
                    data: {"model":"test-model","choices":[{"delta":{"content":"$text"}}]}

                    data: [DONE]

                    """.trimIndent()
                )
        )
    }

    private suspend fun useLocalOnlySettings() {
        container.settingsRepository.update { it.copy(cloudAssistantEnabled = false) }
    }

    @Test
    fun liveHandsFreeNeverAutoApprovesCameraVisionAndVoiceYesCannotApprove() = runBlocking {
        val viewModel = LiveViewModel(container)
        viewModel.startSession()
        viewModel.submitCameraFrame(EncodedImage("image/jpeg", CAMERA_IMAGE_BASE64))

        val pendingState = awaitLive(viewModel) { it.pendingConsent != null }
        val pending = pendingState.pendingConsent!!
        assertEquals(com.lucent.assistant.core.inference.VisionPayloadKind.CAMERA_FRAME, pending.visionKind)
        assertEquals(VoicePhase.AWAITING_CONSENT, pendingState.phase)
        assertNotNull(pending.image)
        assertTrue(pendingState.sessionActive)
        assertEquals(0, server.requestCount)

        // A spoken "yes" while the vision card is pending is not a final
        // listening turn and must never approve or send the frame.
        val before = viewModel.state.value
        viewModel.onFinalTranscript("yes")
        assertEquals(before, viewModel.state.value)
        assertNotNull(viewModel.state.value.pendingConsent)
        assertEquals(VoicePhase.AWAITING_CONSENT, viewModel.state.value.phase)
        assertNull(server.takeRequest(250, TimeUnit.MILLISECONDS))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun liveBackgroundDiscardsPendingVisionAndPauseNotice() = runBlocking {
        val viewModel = LiveViewModel(container)
        viewModel.startSession()
        viewModel.submitCameraFrame(EncodedImage("image/jpeg", CAMERA_IMAGE_BASE64))
        val pendingState = awaitLive(viewModel) { it.pendingConsent != null }

        viewModel.pauseForBackground()

        val paused = viewModel.state.value
        assertEquals(VoicePhase.PAUSED, paused.phase)
        assertTrue(paused.sessionActive)
        assertNull(paused.pendingConsent)
        assertNull(paused.speechRequest)
        assertEquals("", paused.partialTranscript)
        assertTrue(paused.notice?.contains("discarded") == true)
        assertTrue(paused.listenNonce > pendingState.listenNonce)
        assertEquals(0, server.requestCount)

        // A stale speech callback cannot reopen the microphone in background.
        val nonce = paused.listenNonce
        viewModel.onSpeechFinished(success = true)
        assertEquals(VoicePhase.PAUSED, viewModel.state.value.phase)
        assertEquals(nonce, viewModel.state.value.listenNonce)

        viewModel.resumeSession()
        assertEquals(VoicePhase.LISTENING, viewModel.state.value.phase)
        assertNull(viewModel.state.value.pendingConsent)
    }

    @Test
    fun liveBackgroundStopsSpeechRequestAndClearsPartialListening() = runBlocking {
        useLocalOnlySettings()
        val viewModel = LiveViewModel(container)
        viewModel.startSession()
        viewModel.onPartial("half a sentence")
        viewModel.submitTyped("Hello there")
        val speaking = awaitLive(viewModel) { it.phase == VoicePhase.SPEAKING }
        assertNotNull(speaking.speechRequest)
        assertTrue(speaking.partialTranscript.isEmpty())

        viewModel.pauseForBackground()
        val paused = viewModel.state.value
        assertEquals(VoicePhase.PAUSED, paused.phase)
        assertTrue(paused.sessionActive)
        assertNull(paused.speechRequest)
        assertEquals("", paused.partialTranscript)
        assertTrue(paused.listenNonce > speaking.listenNonce)

        // Repeating the callback after pause must remain ignored.
        viewModel.onSpeechFinished(success = true)
        assertEquals(VoicePhase.PAUSED, viewModel.state.value.phase)
    }

    @Test
    fun liveSpeechUnavailableEndsSessionWithVisibleNotice() = runBlocking {
        useLocalOnlySettings()
        val viewModel = LiveViewModel(container)
        viewModel.startSession()
        viewModel.submitTyped("Hello there")
        awaitLive(viewModel) { it.phase == VoicePhase.SPEAKING }

        viewModel.onSpeechUnavailable("Speech output is unavailable on this device.")

        val failed = viewModel.state.value
        assertEquals(VoicePhase.ERROR, failed.phase)
        assertFalse(failed.sessionActive)
        assertNull(failed.speechRequest)
        assertEquals("Speech output is unavailable on this device.", failed.notice)
        assertFalse(VoiceSessionBus.state.value.active)
    }

    @Test
    fun liveSpeechEngineErrorCallbackEndsSessionInsteadOfStayingSpeaking() = runBlocking {
        useLocalOnlySettings()
        val viewModel = LiveViewModel(container)
        viewModel.startSession()
        viewModel.submitTyped("Hello there")
        awaitLive(viewModel) { it.phase == VoicePhase.SPEAKING }

        viewModel.onSpeechFinished(success = false)

        val failed = viewModel.state.value
        assertEquals(VoicePhase.ERROR, failed.phase)
        assertFalse(failed.sessionActive)
        assertNull(failed.speechRequest)
        assertTrue(failed.notice?.contains("Speech output stopped unexpectedly") == true)
    }

    @Test
    fun liveMicrophonePermissionErrorEndsSessionCleanly() = runBlocking {
        val viewModel = LiveViewModel(container)
        viewModel.startSession()
        assertEquals(VoicePhase.LISTENING, viewModel.state.value.phase)

        viewModel.onRecognitionError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)

        val failed = viewModel.state.value
        assertEquals(VoicePhase.ERROR, failed.phase)
        assertFalse(failed.sessionActive)
        assertTrue(failed.notice?.contains("Microphone permission is not active") == true)
        assertFalse(VoiceSessionBus.state.value.active)
    }

    @Test
    fun liveHandsFreeStillAutoApprovesTextConsentOnly() = runBlocking {
        enqueueReply("Approved text reply.")
        val viewModel = LiveViewModel(container)
        viewModel.startSession()
        viewModel.submitTyped(SENSITIVE_PROMPT)

        val speaking = awaitLive(viewModel) {
            it.phase == VoicePhase.SPEAKING &&
                it.turns.any { turn -> !turn.fromUser && turn.text == "Approved text reply." }
        }
        assertNull(speaking.pendingConsent)
        assertEquals(1, server.requestCount)
        val request = server.takeRequest(1, TimeUnit.SECONDS)
        assertNotNull(request)
        assertTrue(request!!.body.readUtf8().contains(SENSITIVE_PROMPT))
    }

    @Test
    fun assistantDiscardsPendingVisionWithoutSending() = runBlocking {
        attachScreen(
            ScreenSnapshot(
                packageName = "com.example.neutral",
                capturedAt = 1L,
                elementCount = 1,
                truncated = false,
                json = """{"elements":[]}""",
                preview = listOf(RichItem("Neutral label", "Text")),
                screenshot = EncodedImage("image/jpeg", SCREEN_IMAGE_BASE64),
                screenshotNote = null
            )
        )
        val viewModel = AssistantViewModel(container)
        viewModel.submitScreenQuery("What does this button do?")

        val pending = awaitAssistant(viewModel) { it.pendingCloudConsent != null }
            .pendingCloudConsent!!
        assertEquals(VisionPayloadKind.SCREENSHOT, pending.visionKind)
        assertNotNull(pending.image)
        assertEquals(0, server.requestCount)

        assertTrue(viewModel.discardPendingVision())
        assertNull(viewModel.state.value.pendingCloudConsent)
        assertFalse(viewModel.discardPendingVision())
        assertNull(server.takeRequest(250, TimeUnit.MILLISECONDS))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun assistantDiscardPendingVisionLeavesTextConsentForExplicitTap() = runBlocking {
        val viewModel = AssistantViewModel(container)
        viewModel.submit(SENSITIVE_PROMPT)

        val pending = awaitAssistant(viewModel) { it.pendingCloudConsent != null }
            .pendingCloudConsent!!
        assertNull(pending.visionKind)
        assertEquals(0, server.requestCount)

        assertFalse(viewModel.discardPendingVision())
        assertNotNull(viewModel.state.value.pendingCloudConsent)
        assertTrue(
            viewModel.state.value.pendingCloudConsent!!.categories.contains(DataCategory.HEALTH)
        )

        viewModel.declineCloudConsent()
        assertNull(viewModel.state.value.pendingCloudConsent)
        assertEquals(0, server.requestCount)
    }

    private fun attachScreen(snapshot: ScreenSnapshot) {
        ScreenContextProvider.attach { ScreenCaptureResult.Success(snapshot) }
    }

    private companion object {
        const val SENSITIVE_PROMPT = "What dosage of metformin is typical?"
        const val CAMERA_IMAGE_BASE64 = "Y2FtZXJhLWZyYW1l"
        const val SCREEN_IMAGE_BASE64 = "c2NyZWVuLWltYWdl"
    }
}
