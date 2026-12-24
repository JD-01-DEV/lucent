package com.lucent.assistant.ui.chat

import android.content.Context
import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lucent.assistant.AppContainer
import com.lucent.assistant.TestStorage
import com.lucent.assistant.core.export.DecryptChatResult
import com.lucent.assistant.core.export.EncryptChatResult
import com.lucent.assistant.core.export.EncryptedChatExport
import com.lucent.assistant.core.export.ImportFailure
import com.lucent.assistant.core.model.ChatArchive
import com.lucent.assistant.core.model.ChatMessage
import com.lucent.assistant.core.model.ChatThread
import com.lucent.assistant.core.model.MessageRole
import com.lucent.assistant.core.model.ProcessingKind
import com.lucent.assistant.core.model.RouteInfo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Passphrase-encrypted export/import against the real ChatViewModel and
 * encrypted ChatRepository in an isolated cache root. Asserts round-trip
 * metadata hygiene, fail-closed passphrase/tamper handling, and that no
 * plaintext or passphrase marker is left in app storage.
 */
@RunWith(AndroidJUnit4::class)
class EncryptedChatExportInstrumentedTest {

    private lateinit var context: Context
    private lateinit var storage: TestStorage
    private lateinit var container: AppContainer
    private val passphrase = "violet-orbit-4821"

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

    private fun decryptSuccess(bytes: ByteArray): DecryptChatResult.Success {
        val result = EncryptedChatExport.decrypt(bytes, passphrase.toCharArray())
        assertTrue(result is DecryptChatResult.Success)
        return result as DecryptChatResult.Success
    }

    @Test
    fun importedConversationIsPersistedAsNewThreadAndLeavesNoPlaintextOnDisk() = runBlocking<Unit> {
        val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        val localAttachment = try {
            container.attachmentManager.saveBitmap(bitmap).getOrThrow()
        } finally {
            bitmap.recycle()
        }
        seed(
            ChatThread(
                id = "existing-1",
                title = "Existing conversation",
                updatedAt = 2_000L,
                messages = listOf(ChatMessage(role = MessageRole.USER, text = "Existing message"))
            )
        )
        val exportedThread = ChatThread(
            id = "source-thread",
            title = "Photosynthesis notes 71234",
            createdAt = 1_000L,
            updatedAt = 3_000L,
            messages = listOf(
                ChatMessage(
                    id = "src-u1",
                    role = MessageRole.USER,
                    text = "Plaintext marker 88421",
                    createdAt = 1_000L,
                    attachment = localAttachment,
                    cloudSafe = true
                ),
                ChatMessage(
                    id = "src-a1",
                    role = MessageRole.ASSISTANT,
                    text = "Answer marker 99317",
                    createdAt = 2_000L,
                    route = RouteInfo(ProcessingKind.ON_DEVICE, "On-device", "Local extractive"),
                    reasoning = "Reasoning marker 44556",
                    cloudSafe = true
                ),
                ChatMessage(
                    id = "src-stream",
                    role = MessageRole.ASSISTANT,
                    text = "Streaming marker 66778",
                    streaming = true
                )
            )
        )
        val encrypted = EncryptedChatExport.encrypt(
            exportedThread,
            passphrase.toCharArray(),
            exportedAt = 1_798_070_400_000L
        )
        assertTrue(encrypted is EncryptChatResult.Success)
        val file = (encrypted as EncryptChatResult.Success).file
        assertEquals("lucent-photosynthesis-notes-71234-2026-12-24.lucent", file.filename)
        val rawEnvelope = file.bytes.toString(Charsets.UTF_8)
        assertFalse(rawEnvelope.contains("Plaintext marker 88421"))
        assertFalse(rawEnvelope.contains("Answer marker 99317"))
        assertFalse(rawEnvelope.contains("Reasoning marker 44556"))
        assertFalse(rawEnvelope.contains("Streaming marker 66778"))
        assertFalse(rawEnvelope.contains(passphrase))
        assertFalse(rawEnvelope.contains(localAttachment.id))

        val conversation = decryptSuccess(file.bytes).conversation
        assertEquals("Photosynthesis notes 71234", conversation.thread.title)
        assertEquals(2, conversation.messageCount)
        assertEquals(1, conversation.attachmentCount)
        val importedAttachment = conversation.thread.messages.first().attachment
        assertNotNull(importedAttachment)
        assertNotEquals(localAttachment.id, importedAttachment!!.id)

        val viewModel = ChatViewModel(container)
        awaitChat(viewModel) { it.loaded }
        assertEquals("existing-1", viewModel.state.value.activeThread?.id)

        assertTrue(viewModel.importConversation(conversation.thread))
        val importedId = conversation.thread.id
        val afterImport = awaitChat(viewModel) { state ->
            state.activeThread?.id == importedId && state.threads.size == 2
        }
        val active = afterImport.activeThread!!
        assertEquals("Photosynthesis notes 71234", active.title)
        assertTrue(active.messages.none { it.streaming })
        assertTrue(active.messages.none { it.reasoning != null })
        assertTrue(active.messages.none { it.cloudSafe })
        assertTrue(active.messages.none { it.id == "src-u1" || it.id == "src-a1" })
        assertEquals(
            listOf("existing-1", importedId).sorted(),
            afterImport.threads.map { it.id }.sorted()
        )
        assertEquals(
            "Existing conversation",
            afterImport.threads.first { it.id == "existing-1" }.title
        )
        assertTrue(afterImport.notice?.contains("Imported") == true)

        withTimeout(5_000) {
            container.chatRepository.archive.first { archive ->
                archive.activeThreadId == importedId &&
                    archive.threads.size == 2 &&
                    archive.threads.any { it.id == importedId && it.title == "Photosynthesis notes 71234" } &&
                    archive.threads.any { it.id == "existing-1" }
            }
        }
        // The real encrypted attachment blob is untouched and still readable.
        assertNotNull(container.attachmentManager.load(localAttachment.id))

        // No passphrase or plaintext marker may appear in any file under the
        // app's storage root, and import/export must not create loose export files.
        val files = storage.root.walkTopDown().filter { it.isFile }.toList()
        assertTrue(files.isNotEmpty())
        assertTrue(files.none { it.extension == EncryptedChatExport.EXTENSION })
        val markers = listOf(
            "Plaintext marker 88421",
            "Answer marker 99317",
            "Reasoning marker 44556",
            "Streaming marker 66778",
            "Photosynthesis notes 71234",
            passphrase
        )
        files.forEach { fileOnDisk ->
            val text = fileOnDisk.readBytes().toString(Charsets.ISO_8859_1)
            markers.forEach { marker ->
                assertFalse(
                    "Found plaintext marker in ${fileOnDisk.name}",
                    text.contains(marker)
                )
            }
        }
    }

    @Test
    fun wrongTamperedAndBlankPassphraseLeaveHistoryUntouched() = runBlocking<Unit> {
        seed(
            ChatThread(
                id = "existing-1",
                title = "Existing conversation",
                updatedAt = 2_000L,
                messages = listOf(ChatMessage(role = MessageRole.USER, text = "Existing message"))
            )
        )
        val exportedThread = ChatThread(
            id = "source-thread",
            title = "Import target",
            messages = listOf(ChatMessage(role = MessageRole.USER, text = "Marker 55123"))
        )
        val encrypted = EncryptedChatExport.encrypt(
            exportedThread,
            passphrase.toCharArray()
        )
        assertTrue(encrypted is EncryptChatResult.Success)
        val file = (encrypted as EncryptChatResult.Success).file

        val wrong = EncryptedChatExport.decrypt(file.bytes, "wrong-passphrase".toCharArray())
        assertTrue(wrong is DecryptChatResult.Failure)
        assertEquals(
            ImportFailure.WRONG_PASSPHRASE_OR_TAMPERED,
            (wrong as DecryptChatResult.Failure).failure
        )

        val root = Json.parseToJsonElement(file.bytes.toString(Charsets.UTF_8)).jsonObject
        val map = root.toMutableMap()
        val ciphertext = map.getValue("ciphertext").jsonPrimitive.content
        map["ciphertext"] = JsonPrimitive(
            (if (ciphertext.first() == 'A') "B" else "A") + ciphertext.drop(1)
        )
        val tampered = Json.encodeToString(JsonObject.serializer(), JsonObject(map))
            .toByteArray(Charsets.UTF_8)
        val tamperedResult = EncryptedChatExport.decrypt(tampered, passphrase.toCharArray())
        assertTrue(tamperedResult is DecryptChatResult.Failure)
        assertEquals(
            ImportFailure.WRONG_PASSPHRASE_OR_TAMPERED,
            (tamperedResult as DecryptChatResult.Failure).failure
        )

        val blankDecrypt = EncryptedChatExport.decrypt(file.bytes, "  ".toCharArray())
        assertTrue(blankDecrypt is DecryptChatResult.Failure)
        assertEquals(
            ImportFailure.EMPTY_PASSPHRASE,
            (blankDecrypt as DecryptChatResult.Failure).failure
        )
        assertEquals(
            EncryptChatResult.EmptyPassphrase,
            EncryptedChatExport.encrypt(exportedThread, "   ".toCharArray())
        )

        // Failed decrypts and a canceled picker never call importConversation;
        // history must remain exactly as seeded.
        val viewModel = ChatViewModel(container)
        val loaded = awaitChat(viewModel) { it.loaded }
        assertEquals(listOf("existing-1"), loaded.threads.map { it.id })
        assertEquals("existing-1", loaded.activeThread?.id)
        assertEquals(
            listOf("existing-1"),
            container.chatRepository.archive.value.threads.map { it.id }
        )
        assertEquals("Existing conversation", container.chatRepository.archive.value.threads.single().title)
    }

    @Test
    fun importRejectsAtConversationLimitWithoutEvictingExistingThreads() = runBlocking<Unit> {
        seed(
            *(1..40).map { index ->
                ChatThread(
                    id = "t$index",
                    title = "Conversation $index",
                    updatedAt = 10_000L - index,
                    messages = listOf(ChatMessage(role = MessageRole.USER, text = "Message $index"))
                )
            }.toTypedArray()
        )
        val viewModel = ChatViewModel(container)
        val loaded = awaitChat(viewModel) { it.loaded }
        assertEquals(40, loaded.threads.size)
        val before = container.chatRepository.archive.value

        val exportedThread = ChatThread(
            id = "source-thread",
            title = "Import target",
            messages = listOf(ChatMessage(role = MessageRole.USER, text = "Marker 55123"))
        )
        val encrypted = EncryptedChatExport.encrypt(exportedThread, passphrase.toCharArray())
        val file = (encrypted as EncryptChatResult.Success).file
        val conversation = decryptSuccess(file.bytes).conversation

        assertFalse(viewModel.importConversation(conversation.thread))
        val after = viewModel.state.value
        assertEquals(40, after.threads.size)
        assertTrue(after.threads.all { it.id.startsWith("t") })
        assertTrue(after.notice?.contains("Conversation limit") == true)
        assertEquals(before.threads.map { it.id }, container.chatRepository.archive.value.threads.map { it.id })
        assertEquals("t1", container.chatRepository.archive.value.activeThreadId)
    }
}
