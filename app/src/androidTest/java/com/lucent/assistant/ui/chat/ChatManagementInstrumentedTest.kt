package com.lucent.assistant.ui.chat

import android.content.Context
import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lucent.assistant.AppContainer
import com.lucent.assistant.TestStorage
import com.lucent.assistant.core.data.ChatRepository
import com.lucent.assistant.core.model.Attachment
import com.lucent.assistant.core.model.ChatArchive
import com.lucent.assistant.core.model.ChatMessage
import com.lucent.assistant.core.model.ChatThread
import com.lucent.assistant.core.model.CloudProvider
import com.lucent.assistant.core.model.MessageRole
import com.lucent.assistant.core.model.Secret
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Per-message delete, conversation delete and rename against the real
 * ChatViewModel, encrypted ChatRepository and encrypted attachment store in an
 * isolated cache root.
 */
@RunWith(AndroidJUnit4::class)
class ChatManagementInstrumentedTest {

    private lateinit var context: Context
    private lateinit var storage: TestStorage
    private lateinit var container: AppContainer

    @Before
    fun setUp() = runBlocking<Unit> {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        storage = TestStorage(context)
        container = AppContainer(
            context = context,
            storageRoot = storage.root,
            networkOnlineOverride = { true }
        )
        container.settingsRepository.awaitLoaded()
        container.consentManager.initialize()
        container.settingsRepository.update {
            it.copy(historyEnabled = true, cloudAssistantEnabled = false)
        }
    }

    @After
    fun tearDown() {
        storage.cleanup()
    }

    private fun awaitChat(
        viewModel: ChatViewModel,
        predicate: (ChatUiState) -> Boolean
    ) = runBlocking { withTimeout(10_000) { viewModel.state.first(predicate) } }

    private suspend fun seed(vararg threads: ChatThread) {
        container.chatRepository.mutate {
            ChatArchive(
                activeThreadId = threads.firstOrNull()?.id,
                threads = threads.toList()
            )
        }
    }

    private suspend fun newAttachment(): Attachment {
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        try {
            return container.attachmentManager.saveBitmap(bitmap).getOrThrow()
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun renamePersistsAndRejectsBlankTitles() = runBlocking<Unit> {
        seed(
            ChatThread(
                id = "t1",
                title = "Old title",
                updatedAt = 1_000L,
                messages = listOf(
                    ChatMessage(role = MessageRole.USER, text = "Hello"),
                    ChatMessage(role = MessageRole.ASSISTANT, text = "Hi")
                )
            )
        )
        val viewModel = ChatViewModel(container)
        awaitChat(viewModel) { it.loaded }

        viewModel.renameThread("t1", "  Renamed   conversation  ")
        val renamed = awaitChat(viewModel) { it.activeThread?.title == "Renamed conversation" }
        assertEquals("Renamed conversation", renamed.threads.single().title)

        withTimeout(5_000) {
            container.chatRepository.archive.first { archive ->
                archive.threads.singleOrNull()?.title == "Renamed conversation"
            }
        }
        viewModel.renameThread("t1", "   ")
        assertEquals("Renamed conversation", viewModel.state.value.activeThread!!.title)

        val reloaded = ChatRepository(context, storage.root)
        withTimeout(5_000) {
            while (true) {
                reloaded.load()
                if (reloaded.archive.value.threads.singleOrNull()?.title == "Renamed conversation") break
                delay(40)
            }
        }
        assertEquals("Renamed conversation", reloaded.archive.value.threads.single().title)
    }

    @Test
    fun deleteMessageRemovesOrphanAttachmentAndEmptyThreadClearsActiveState() = runBlocking<Unit> {
        val attachment = newAttachment()
        val userMessage = ChatMessage(
            id = "u1",
            role = MessageRole.USER,
            text = "Shared an image",
            attachment = attachment
        )
        val assistantMessage = ChatMessage(
            id = "a1",
            role = MessageRole.ASSISTANT,
            text = "Reply"
        )
        seed(
            ChatThread(
                id = "t1",
                title = "With attachment",
                updatedAt = 2_000L,
                messages = listOf(userMessage, assistantMessage)
            ),
            ChatThread(
                id = "t2",
                title = "Other conversation",
                updatedAt = 1_000L,
                messages = listOf(ChatMessage(role = MessageRole.USER, text = "Other"))
            )
        )
        val viewModel = ChatViewModel(container)
        awaitChat(viewModel) { it.loaded }
        assertEquals("t1", viewModel.state.value.activeThread?.id)

        viewModel.deleteMessage("u1")
        val afterMessageDelete = awaitChat(viewModel) { state ->
            state.activeThread?.messages?.size == 1
        }
        assertEquals("a1", afterMessageDelete.activeThread!!.messages.single().id)
        withTimeout(5_000) {
            container.chatRepository.archive.first { archive ->
                archive.threads.first { it.id == "t1" }.messages.size == 1
            }
        }
        withTimeout(5_000) {
            while (container.attachmentManager.load(attachment.id) != null) delay(40)
        }

        viewModel.attachCameraBitmap(Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888))
        val withPending = awaitChat(viewModel) { it.pendingAttachment != null }
        val pendingId = withPending.pendingAttachment!!.id
        viewModel.onComposerChange("draft in progress")
        viewModel.deleteMessage("a1")
        val cleared = awaitChat(viewModel) { state ->
            state.activeThread == null &&
                state.pendingAttachment == null &&
                state.composer.isEmpty()
        }
        assertTrue(cleared.threads.none { it.id == "t1" })
        assertEquals(listOf("t2"), cleared.threads.map { it.id })
        withTimeout(5_000) {
            container.chatRepository.archive.first { archive ->
                archive.threads.none { it.id == "t1" } &&
                    archive.threads.any { it.id == "t2" }
            }
        }
        withTimeout(5_000) {
            while (container.attachmentManager.load(pendingId) != null) delay(40)
        }
    }

    @Test
    fun deletingConversationKeepsAttachmentSharedWithAnotherThread() = runBlocking<Unit> {
        val attachment = newAttachment()
        fun thread(id: String, updatedAt: Long) = ChatThread(
            id = id,
            updatedAt = updatedAt,
            messages = listOf(
                ChatMessage(
                    role = MessageRole.USER,
                    text = "Same image",
                    attachment = attachment
                )
            )
        )
        seed(thread("t1", 2_000L), thread("t2", 1_000L))
        val viewModel = ChatViewModel(container)
        awaitChat(viewModel) { it.loaded }

        viewModel.deleteThread("t1")
        val remaining = awaitChat(viewModel) { state ->
            state.activeThread == null && state.threads.map { it.id } == listOf("t2")
        }
        assertNull(remaining.activeThread)
        withTimeout(5_000) {
            container.chatRepository.archive.first { archive ->
                archive.threads.map { it.id } == listOf("t2")
            }
        }
        delay(150)
        assertNotNull(container.attachmentManager.load(attachment.id))
    }

    @Test
    fun deletingActiveThreadOrLastMessageClearsPendingDisclosureAndConsent() = runBlocking<Unit> {
        val server = MockWebServer().apply { start() }
        try {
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
                    firstCloudDisclosureAcknowledged = false
                )
            }
            val viewModel = ChatViewModel(container)
            awaitChat(viewModel) { it.loaded }

            viewModel.sendPrompt("Explain photosynthesis")
            val pendingDisclosure = awaitChat(viewModel) { it.pendingFirstCloudDisclosure != null }
            val threadId = pendingDisclosure.activeThread!!.id
            viewModel.deleteThread(threadId)
            val afterDeleteThread = awaitChat(viewModel) { state ->
                state.activeThread == null &&
                    state.pendingFirstCloudDisclosure == null &&
                    state.pendingCloudConsent == null &&
                    !state.isGenerating &&
                    state.threads.isEmpty()
            }
            assertTrue(afterDeleteThread.threads.isEmpty())
            withTimeout(5_000) {
                container.chatRepository.archive.first { it.threads.isEmpty() }
            }

            container.settingsRepository.update { it.copy(firstCloudDisclosureAcknowledged = true) }
            viewModel.sendPrompt("What dosage of metformin is typical?")
            val pendingConsent = awaitChat(viewModel) { it.pendingCloudConsent != null }
            val userMessageId = pendingConsent.activeThread!!.messages.first().id
            viewModel.deleteMessage(userMessageId)
            val afterDeleteMessage = awaitChat(viewModel) { state ->
                state.activeThread == null &&
                    state.pendingCloudConsent == null &&
                    state.pendingFirstCloudDisclosure == null &&
                    !state.isGenerating &&
                    state.threads.isEmpty()
            }
            assertTrue(afterDeleteMessage.threads.isEmpty())
            assertEquals(0, server.requestCount)
        } finally {
            server.shutdown()
        }
    }
}
