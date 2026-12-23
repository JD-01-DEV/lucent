package com.lucent.assistant.ui.cloud

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lucent.assistant.AppContainer
import com.lucent.assistant.TestStorage
import com.lucent.assistant.core.inference.VisionPayloadKind
import com.lucent.assistant.core.media.EncodedImage
import com.lucent.assistant.core.model.CloudProvider
import com.lucent.assistant.core.model.MessageRole
import com.lucent.assistant.core.model.ProcessingKind
import com.lucent.assistant.core.model.RichItem
import com.lucent.assistant.core.model.Secret
import com.lucent.assistant.core.screen.ScreenCaptureResult
import com.lucent.assistant.core.screen.ScreenContextProvider
import com.lucent.assistant.core.screen.ScreenSnapshot
import com.lucent.assistant.core.voice.VoicePhase
import com.lucent.assistant.core.voice.VoiceSessionBus
import com.lucent.assistant.ui.assistant.AssistantViewModel
import com.lucent.assistant.ui.chat.ChatViewModel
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
 * Explicit first-cloud-request disclosure gate. Nothing may leave the device
 * until the user taps the on-screen acknowledgement, and a sensitive or visual
 * request still shows its separate per-request approval card afterwards.
 */
@RunWith(AndroidJUnit4::class)
class FirstCloudDisclosureInstrumentedTest {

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
                firstCloudDisclosureAcknowledged = false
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

    private fun attachScreen(screenshot: EncodedImage) {
        ScreenContextProvider.attach {
            ScreenCaptureResult.Success(
                ScreenSnapshot(
                    packageName = "com.example.neutral",
                    capturedAt = 1L,
                    elementCount = 1,
                    truncated = false,
                    json = """{"elements":[]}""",
                    preview = listOf(RichItem("Neutral label", "Text")),
                    screenshot = screenshot,
                    screenshotNote = null
                )
            )
        }
    }

    private fun awaitChat(
        viewModel: ChatViewModel,
        predicate: (com.lucent.assistant.ui.chat.ChatUiState) -> Boolean
    ) = runBlocking { withTimeout(10_000) { viewModel.state.first(predicate) } }

    private fun awaitAssistant(
        viewModel: AssistantViewModel,
        predicate: (com.lucent.assistant.ui.assistant.AssistantUiState) -> Boolean
    ) = runBlocking { withTimeout(10_000) { viewModel.state.first(predicate) } }

    private fun awaitLive(
        viewModel: LiveViewModel,
        predicate: (com.lucent.assistant.ui.live.LiveUiState) -> Boolean
    ) = runBlocking { withTimeout(10_000) { viewModel.state.first(predicate) } }

    @Test
    fun enablingCloudNeverAcknowledgesFirstDisclosure() = runBlocking<Unit> {
        val freshStorage = TestStorage(context)
        try {
            val fresh = AppContainer(
                context = context,
                storageRoot = freshStorage.root,
                networkOnlineOverride = { true }
            )
            fresh.settingsRepository.awaitLoaded()
            assertFalse(fresh.settingsRepository.settings.value.cloudAssistantEnabled)
            assertFalse(fresh.settingsRepository.settings.value.firstCloudDisclosureAcknowledged)
            fresh.settingsRepository.update { it.copy(cloudAssistantEnabled = true) }
            assertFalse(fresh.settingsRepository.settings.value.firstCloudDisclosureAcknowledged)
        } finally {
            freshStorage.cleanup()
        }
    }

    @Test
    fun chatGeneralRequestRequiresDisclosureAndDeclineSendsNothing() = runBlocking<Unit> {
        val viewModel = ChatViewModel(container)
        awaitChat(viewModel) { it.loaded }

        viewModel.sendPrompt("Explain photosynthesis")
        val pendingState = awaitChat(viewModel) { it.pendingFirstCloudDisclosure != null }
        val pending = pendingState.pendingFirstCloudDisclosure!!
        assertNull(pendingState.pendingCloudConsent)
        assertFalse(pending.disclosure.requiresPerRequestConsent)
        assertTrue(pending.disclosure.destination.contains("Custom OpenAI-compatible"))
        assertTrue(pending.disclosure.transport.contains("unencrypted HTTP"))
        assertTrue(pending.disclosure.whatIsSent.contains("prompt"))
        assertTrue(pending.disclosure.whatIsSent.contains("cloud-safe chat context"))
        assertTrue(pending.disclosure.retention.contains("Server-side retention"))
        assertEquals(0, server.requestCount)
        assertFalse(container.settingsRepository.settings.value.firstCloudDisclosureAcknowledged)

        viewModel.declineFirstCloudDisclosure()
        val declined = awaitChat(viewModel) { state ->
            state.pendingFirstCloudDisclosure == null &&
                !state.isGenerating &&
                state.activeThread?.messages?.lastOrNull()?.role == MessageRole.ASSISTANT
        }
        assertTrue(declined.activeThread!!.messages.last().text.contains("Cloud sharing was declined"))
        assertEquals(ProcessingKind.BLOCKED, declined.activeThread!!.messages.last().route!!.kind)
        assertNull(server.takeRequest(250, TimeUnit.MILLISECONDS))
        assertEquals(0, server.requestCount)
        assertFalse(container.settingsRepository.settings.value.firstCloudDisclosureAcknowledged)
    }

    @Test
    fun chatGeneralRequestSendsOnceAfterExplicitAcknowledgement() = runBlocking<Unit> {
        val viewModel = ChatViewModel(container)
        awaitChat(viewModel) { it.loaded }
        enqueueReply("Disclosed reply.")

        viewModel.sendPrompt("Explain photosynthesis")
        awaitChat(viewModel) { it.pendingFirstCloudDisclosure != null }
        assertEquals(0, server.requestCount)

        viewModel.acknowledgeFirstCloudDisclosure()
        val replied = awaitChat(viewModel) { state ->
            !state.isGenerating &&
                state.pendingFirstCloudDisclosure == null &&
                state.activeThread?.messages?.lastOrNull()?.text == "Disclosed reply."
        }
        assertNull(replied.pendingCloudConsent)
        assertTrue(container.settingsRepository.settings.value.firstCloudDisclosureAcknowledged)
        assertEquals(1, server.requestCount)
        val first = server.takeRequest(1, TimeUnit.SECONDS)
        assertNotNull(first)
        assertTrue(first!!.body.readUtf8().contains("Explain photosynthesis"))
        assertEquals(ProcessingKind.CLOUD, replied.activeThread!!.messages.last().route!!.kind)

        // The disclosure is one-time: a second general request goes straight out.
        enqueueReply("Second reply.")
        viewModel.sendPrompt("What is photosynthesis?")
        val second = awaitChat(viewModel) { state ->
            state.activeThread?.messages?.lastOrNull()?.text == "Second reply."
        }
        assertNull(second.pendingFirstCloudDisclosure)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun chatSensitiveFirstRequestStillShowsPerRequestConsentAfterAcknowledgement() =
        runBlocking<Unit> {
            val viewModel = ChatViewModel(container)
            awaitChat(viewModel) { it.loaded }

            viewModel.sendPrompt(SENSITIVE_PROMPT)
            val first = awaitChat(viewModel) { it.pendingFirstCloudDisclosure != null }
            val pending = first.pendingFirstCloudDisclosure!!
            assertTrue(pending.disclosure.requiresPerRequestConsent)
            assertTrue(pending.perRequestDisclosure!!.contains("You can decline and nothing will be sent."))
            assertNull(first.pendingCloudConsent)
            assertEquals(0, server.requestCount)

            viewModel.acknowledgeFirstCloudDisclosure()
            val consent = awaitChat(viewModel) { it.pendingCloudConsent != null }
            assertTrue(container.settingsRepository.settings.value.firstCloudDisclosureAcknowledged)
            assertNull(consent.pendingFirstCloudDisclosure)
            assertTrue(consent.pendingCloudConsent!!.disclosure.contains("You can decline and nothing will be sent."))
            assertEquals(0, server.requestCount)

            viewModel.declineCloudConsent()
            awaitChat(viewModel) { state ->
                state.pendingCloudConsent == null && !state.isGenerating
            }
            assertNull(server.takeRequest(250, TimeUnit.MILLISECONDS))
            assertEquals(0, server.requestCount)
        }

    @Test
    fun chatVisionFirstRequestKeepsImageInMemoryForSeparateApproval() =
        runBlocking<Unit> {
            attachScreen(EncodedImage("image/jpeg", SCREEN_IMAGE_BASE64))
            val viewModel = ChatViewModel(container)
            awaitChat(viewModel) { it.loaded }

            viewModel.onComposerChange("What does this button do?")
            viewModel.sendScreenContextQuestion()
            val first = awaitChat(viewModel) { it.pendingFirstCloudDisclosure != null }
            val pending = first.pendingFirstCloudDisclosure!!
            assertEquals(VisionPayloadKind.SCREENSHOT, pending.visionKind)
            assertNotNull(pending.image)
            assertTrue(pending.disclosure.requiresPerRequestConsent)
            assertTrue(pending.disclosure.whatIsSent.contains("one screenshot"))
            assertNotNull(pending.perRequestDisclosure)
            assertEquals(0, server.requestCount)

            viewModel.acknowledgeFirstCloudDisclosure()
            val consent = awaitChat(viewModel) { it.pendingCloudConsent != null }
            val vision = consent.pendingCloudConsent!!
            assertEquals(VisionPayloadKind.SCREENSHOT, vision.visionKind)
            assertNotNull(vision.image)
            assertTrue(container.settingsRepository.settings.value.firstCloudDisclosureAcknowledged)
            assertEquals(0, server.requestCount)

            viewModel.declineCloudConsent()
            awaitChat(viewModel) { state ->
                state.pendingCloudConsent == null && !state.isGenerating
            }
            assertNull(server.takeRequest(250, TimeUnit.MILLISECONDS))
            assertEquals(0, server.requestCount)
            assertNull(viewModel.state.value.pendingFirstCloudDisclosure)
        }

    @Test
    fun assistantSensitiveFirstRequestKeepsSeparateConsentAfterAcknowledgement() =
        runBlocking<Unit> {
            enqueueReply("Assistant approved reply.")
            val viewModel = AssistantViewModel(container)
            viewModel.submit(SENSITIVE_PROMPT)

            val first = awaitAssistant(viewModel) { it.pendingFirstCloudDisclosure != null }
            val pending = first.pendingFirstCloudDisclosure!!
            assertTrue(pending.disclosure.requiresPerRequestConsent)
            assertNull(first.pendingCloudConsent)
            assertEquals(0, server.requestCount)

            // Voice-style paths only ever approve a per-request consent card,
            // never the first-cloud disclosure.
            viewModel.approveCloudConsent()
            assertNotNull(viewModel.state.value.pendingFirstCloudDisclosure)
            assertEquals(0, server.requestCount)
            assertFalse(container.settingsRepository.settings.value.firstCloudDisclosureAcknowledged)

            viewModel.acknowledgeFirstCloudDisclosure()
            val consent = awaitAssistant(viewModel) { it.pendingCloudConsent != null }
            assertTrue(container.settingsRepository.settings.value.firstCloudDisclosureAcknowledged)
            assertNull(consent.pendingFirstCloudDisclosure)
            assertTrue(consent.pendingCloudConsent!!.disclosure.contains("You can decline and nothing will be sent."))
            assertEquals(0, server.requestCount)

            viewModel.approveCloudConsent()
            val replied = awaitAssistant(viewModel) { state ->
                !state.isWorking &&
                    state.pendingCloudConsent == null &&
                    state.turns.lastOrNull()?.text == "Assistant approved reply."
            }
            assertNull(replied.pendingFirstCloudDisclosure)
            assertEquals(1, server.requestCount)
        }

    @Test
    fun liveHandsFreeNeverAcknowledgesFirstDisclosureOrAutoApprovesSensitiveText() =
        runBlocking<Unit> {
            val viewModel = LiveViewModel(container)
            viewModel.startSession()
            viewModel.submitTyped(SENSITIVE_PROMPT)

            val first = awaitLive(viewModel) { it.pendingFirstDisclosure != null }
            assertEquals(VoicePhase.AWAITING_CONSENT, first.phase)
            assertNull(first.pendingConsent)
            assertEquals(0, server.requestCount)

            // Spoken "yes" cannot acknowledge the first-use disclosure.
            val before = viewModel.state.value
            viewModel.onFinalTranscript("yes")
            assertEquals(before, viewModel.state.value)
            assertNotNull(viewModel.state.value.pendingFirstDisclosure)
            assertNull(server.takeRequest(250, TimeUnit.MILLISECONDS))
            assertEquals(0, server.requestCount)
            assertFalse(container.settingsRepository.settings.value.firstCloudDisclosureAcknowledged)

            viewModel.acknowledgeFirstCloudDisclosure()
            val consent = awaitLive(viewModel) { it.pendingConsent != null }
            assertTrue(container.settingsRepository.settings.value.firstCloudDisclosureAcknowledged)
            assertNull(consent.pendingFirstDisclosure)
            assertEquals(VoicePhase.AWAITING_CONSENT, consent.phase)
            assertEquals(0, server.requestCount)

            viewModel.declineCloudConsent()
            awaitLive(viewModel) { it.pendingConsent == null }
            assertNull(server.takeRequest(250, TimeUnit.MILLISECONDS))
            assertEquals(0, server.requestCount)
        }

    @Test
    fun liveGeneralRequestSendsOnlyAfterExplicitAcknowledgement() = runBlocking<Unit> {
        enqueueReply("Live disclosed reply.")
        val viewModel = LiveViewModel(container)
        viewModel.startSession()
        viewModel.submitTyped("Explain photosynthesis")

        awaitLive(viewModel) { it.pendingFirstDisclosure != null }
        assertEquals(0, server.requestCount)
        viewModel.onFinalTranscript("yes")
        assertEquals(0, server.requestCount)

        viewModel.acknowledgeFirstCloudDisclosure()
        val speaking = awaitLive(viewModel) {
            it.phase == VoicePhase.SPEAKING &&
                it.turns.any { turn -> !turn.fromUser && turn.text == "Live disclosed reply." }
        }
        assertTrue(container.settingsRepository.settings.value.firstCloudDisclosureAcknowledged)
        assertNull(speaking.pendingFirstDisclosure)
        assertEquals(1, server.requestCount)
    }

    private companion object {
        const val SENSITIVE_PROMPT = "What dosage of metformin is typical?"
        const val SCREEN_IMAGE_BASE64 = "c2NyZWVuLWltYWdl"
    }
}
