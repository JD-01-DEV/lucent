package com.lucent.assistant.ui.chat

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lucent.assistant.AppContainer
import com.lucent.assistant.TestStorage
import com.lucent.assistant.core.data.ChatRepository
import com.lucent.assistant.core.inference.VisionPayloadKind
import com.lucent.assistant.core.media.EncodedImage
import com.lucent.assistant.core.model.CloudProvider
import com.lucent.assistant.core.model.ProcessingKind
import com.lucent.assistant.core.model.RichItem
import com.lucent.assistant.core.model.Secret
import com.lucent.assistant.core.screen.ScreenCaptureResult
import com.lucent.assistant.core.screen.ScreenContextProvider
import com.lucent.assistant.core.screen.ScreenSnapshot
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
 * End-to-end instrumented check of the sensitive-request cloud consent flow.
 * Uses a real [ChatViewModel] and [AppContainer] with isolated storage and a
 * local MockWebServer as the custom endpoint. Declining must send nothing;
 * approving must send exactly one request.
 */
@RunWith(AndroidJUnit4::class)
class ChatCloudConsentInstrumentedTest {

    private lateinit var context: Context
    private lateinit var storage: TestStorage
    private lateinit var server: MockWebServer
    private lateinit var container: AppContainer
    private lateinit var viewModel: ChatViewModel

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
                firstCloudDisclosureAcknowledged = true
            )
        }
        viewModel = ChatViewModel(container)
        awaitState { it.loaded }
    }

    @After
    fun tearDown() {
        ScreenContextProvider.detach()
        server.shutdown()
        storage.cleanup()
    }

    private fun awaitState(predicate: (ChatUiState) -> Boolean): ChatUiState = runBlocking {
        withTimeout(10_000) { viewModel.state.first(predicate) }
    }

    @Test
    fun decliningSensitiveCloudRequestSendsNothing() = runBlocking {
        viewModel.sendPrompt(SENSITIVE_PROMPT)
        val pendingState = awaitState { it.pendingCloudConsent != null }
        val pending = pendingState.pendingCloudConsent
        assertNotNull(pending)
        assertTrue(pending!!.categories.isNotEmpty())
        assertTrue(pending.disclosure.contains("You can decline and nothing will be sent."))
        assertTrue(pending.disclosure.contains("No API key is used for this endpoint."))
        assertFalse(pendingState.isGenerating)
        assertEquals(0, server.requestCount)

        viewModel.declineCloudConsent()

        val declined = awaitState {
            it.pendingCloudConsent == null &&
                !it.isGenerating &&
                it.activeThread?.messages?.lastOrNull()?.role ==
                com.lucent.assistant.core.model.MessageRole.ASSISTANT
        }
        val message = declined.activeThread!!.messages.last()
        assertTrue(message.text.startsWith("Cloud sharing was declined. Nothing was sent."))
        assertEquals(ProcessingKind.BLOCKED, message.route!!.kind)
        assertEquals("Cloud • declined by you", message.route!!.label)

        assertNull(server.takeRequest(250, TimeUnit.MILLISECONDS))
        assertEquals(0, server.requestCount)

        // The decline is recorded locally as a blocked turn, never as cloud.
        withTimeout(5_000) {
            container.chatRepository.archive.first { archive ->
                archive.threads.any { thread ->
                    thread.messages.any { it.text.startsWith("Cloud sharing was declined.") }
                }
            }
        }
        val persisted = ChatRepository(context, storage.root)
        persisted.load()
        val saved = persisted.archive.value.threads
            .flatMap { it.messages }
            .single { it.text.startsWith("Cloud sharing was declined.") }
        assertEquals(ProcessingKind.BLOCKED, saved.route!!.kind)

        withTimeout(5_000) {
            container.activityRepository.archive.first { it.entries.isNotEmpty() }
        }
        val entries = container.activityRepository.archive.value.entries
        assertTrue(entries.none { it.routeKind == ProcessingKind.CLOUD })
        assertTrue(entries.none { it.cloudDisclosure != null })
    }

    @Test
    fun approvingSensitiveCloudRequestSendsExactlyOnePrompt() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setHeader("Cache-Control", "no-cache")
                .setBody(
                    """
                    data: {"model":"test-model","choices":[{"delta":{"content":"Approved reply."}}]}

                    data: [DONE]

                    """.trimIndent()
                )
        )

        viewModel.sendPrompt(SENSITIVE_PROMPT)
        val pendingState = awaitState { it.pendingCloudConsent != null }
        val pending = pendingState.pendingCloudConsent!!
        assertEquals(0, server.requestCount)
        assertTrue(container.settingsRepository.settings.value.firstCloudDisclosureAcknowledged)

        viewModel.approveCloudConsent()

        // Wait for the reply and the consent acknowledgement side effects.
        awaitState { state ->
            !state.isGenerating &&
                state.pendingCloudConsent == null &&
                state.activeThread?.messages?.lastOrNull()?.text == "Approved reply."
        }
        withTimeout(5_000) {
            container.activityRepository.archive.first { archive ->
                archive.entries.any { it.routeKind == ProcessingKind.CLOUD }
            }
        }
        assertTrue(container.settingsRepository.settings.value.firstCloudDisclosureAcknowledged)

        val recorded = server.takeRequest(1, TimeUnit.SECONDS)
        assertNotNull(recorded)
        assertEquals("/v1/chat/completions", recorded!!.path)
        assertNull(recorded.getHeader("Authorization"))
        assertTrue(recorded.body.readUtf8().contains(SENSITIVE_PROMPT))
        assertEquals(1, server.requestCount)

        val reply = viewModel.state.value.activeThread!!.messages.last()
        assertEquals(ProcessingKind.CLOUD, reply.route!!.kind)
        assertEquals("Cloud • Custom OpenAI-compatible", reply.route!!.label)

        val cloudEntry = container.activityRepository.archive.value.entries
            .first { it.routeKind == ProcessingKind.CLOUD }
        assertEquals(pending.disclosure, cloudEntry.cloudDisclosure)
        assertTrue(cloudEntry.categories.isNotEmpty())
    }

    @Test
    fun decliningScreenVisionSendsNothing() = runBlocking {
        attachScreen(screenshot = EncodedImage("image/jpeg", SCREEN_IMAGE_BASE64), note = null)
        viewModel.onComposerChange("What does this button do?")
        viewModel.sendScreenContextQuestion()

        val pendingState = awaitState { it.pendingCloudConsent != null }
        val pending = pendingState.pendingCloudConsent!!
        assertEquals(VisionPayloadKind.SCREENSHOT, pending.visionKind)
        assertNotNull(pending.image)
        assertTrue(pending.disclosure.contains("screenshot"))
        assertTrue(pending.disclosure.contains("not added to future cloud context"))
        assertEquals(0, server.requestCount)

        viewModel.declineCloudConsent()
        awaitState { state ->
            state.pendingCloudConsent == null &&
                !state.isGenerating &&
                state.activeThread?.messages?.lastOrNull()?.route?.kind == ProcessingKind.BLOCKED
        }
        assertNull(server.takeRequest(250, TimeUnit.MILLISECONDS))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun approvingScreenVisionSendsOneImageAndNeverPersistsIt() = runBlocking {
        attachScreen(screenshot = EncodedImage("image/jpeg", SCREEN_IMAGE_BASE64), note = null)
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/event-stream")
                .setHeader("Cache-Control", "no-cache")
                .setBody(
                    """
                    data: {"model":"test-model","choices":[{"delta":{"content":"Vision reply."}}]}

                    data: [DONE]

                    """.trimIndent()
                )
        )
        viewModel.onComposerChange("What does this button do?")
        viewModel.sendScreenContextQuestion()

        val pending = awaitState { it.pendingCloudConsent != null }.pendingCloudConsent!!
        assertEquals(0, server.requestCount)
        assertTrue(container.settingsRepository.settings.value.firstCloudDisclosureAcknowledged)

        viewModel.approveCloudConsent()
        awaitState { state ->
            !state.isGenerating &&
                state.pendingCloudConsent == null &&
                state.activeThread?.messages?.lastOrNull()?.text == "Vision reply."
        }

        val recorded = server.takeRequest(1, TimeUnit.SECONDS)
        assertNotNull(recorded)
        val body = recorded!!.body.readUtf8()
        assertTrue(body.contains("data:image/jpeg;base64,$SCREEN_IMAGE_BASE64"))
        assertTrue(body.contains("What does this button do?"))
        assertTrue(body.contains("Visible screen text snapshot"))
        assertEquals(1, server.requestCount)

        // The one-shot frame stays out of persisted chat history and state.
        assertNull(viewModel.state.value.pendingCloudConsent)
        withTimeout(5_000) {
            container.chatRepository.archive.first { archive ->
                archive.threads.any { thread ->
                    thread.messages.any { it.text == "Vision reply." }
                }
            }
        }
        val archivedMessages = container.chatRepository.archive.value.threads
            .flatMap { it.messages }
        val saved = archivedMessages.single { it.text == "What does this button do?" }
        assertNull(saved.attachment)
        assertTrue(archivedMessages.none { it.text.contains(SCREEN_IMAGE_BASE64) })
        val reply = viewModel.state.value.activeThread!!.messages.last()
        assertEquals(ProcessingKind.CLOUD, reply.route!!.kind)
        assertTrue(reply.route!!.detail?.contains("one screenshot sent once") == true)
    }

    @Test
    fun blockedScreenshotFailsClosedToLocalTextWithoutCloudConsent() = runBlocking {
        attachScreen(
            screenshot = null,
            note = "This screen is protected, so Android blocked the screenshot. Lucent read the visible text locally instead."
        )
        viewModel.onComposerChange("What is on this screen?")
        viewModel.sendScreenContextQuestion()

        val terminal = awaitState { state ->
            !state.isGenerating &&
                state.activeThread?.messages?.lastOrNull()?.role ==
                com.lucent.assistant.core.model.MessageRole.ASSISTANT
        }
        assertNull(terminal.pendingCloudConsent)
        assertEquals(0, server.requestCount)
        val reply = terminal.activeThread!!.messages.last()
        assertEquals(ProcessingKind.LOCAL_ONLY, reply.route!!.kind)
        assertTrue(reply.text.contains("No screenshot was understood or sent to a cloud model."))
        assertTrue(reply.text.contains("protected"))
    }

    private fun attachScreen(screenshot: EncodedImage?, note: String?) {
        ScreenContextProvider.attach {
            ScreenCaptureResult.Success(
                ScreenSnapshot(
                    packageName = "com.example.app",
                    capturedAt = 1L,
                    elementCount = 1,
                    truncated = false,
                    json = """{"elements":[]}""",
                    preview = listOf(RichItem("Login button", "Button")),
                    screenshot = screenshot,
                    screenshotNote = note
                )
            )
        }
    }

    private companion object {
        const val SENSITIVE_PROMPT = "What dosage of metformin is typical?"
        const val SCREEN_IMAGE_BASE64 = "c2NyZWVuLWltYWdl"
    }
}
