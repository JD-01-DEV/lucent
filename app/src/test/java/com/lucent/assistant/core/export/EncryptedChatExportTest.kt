package com.lucent.assistant.core.export

import com.lucent.assistant.core.model.Attachment
import com.lucent.assistant.core.model.AttachmentKind
import com.lucent.assistant.core.model.ChatMessage
import com.lucent.assistant.core.model.ChatThread
import com.lucent.assistant.core.model.MessageRole
import com.lucent.assistant.core.model.ProcessingKind
import com.lucent.assistant.core.model.RichBlock
import com.lucent.assistant.core.model.RichBlockKind
import com.lucent.assistant.core.model.RouteInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class EncryptedChatExportTest {

    private val passphrase = "correct horse battery staple".toCharArray()
    private val exportedAt = Instant.parse("2026-12-24T12:00:00Z").toEpochMilli()

    private val attachment = Attachment(
        id = "attachment-id-1234567890",
        mimeType = "image/jpeg",
        displayName = "neutral-photo.jpg",
        kind = AttachmentKind.IMAGE,
        sizeBytes = 1234
    )

    private val thread = ChatThread(
        id = "thread-1",
        title = "Photosynthesis: notes & quiz!",
        createdAt = 1_000L,
        updatedAt = 2_000L,
        messages = listOf(
            ChatMessage(
                id = "u1",
                role = MessageRole.USER,
                text = "Explain photosynthesis with neutral example 8842",
                createdAt = 1_000L,
                attachment = attachment,
                cloudSafe = true
            ),
            ChatMessage(
                id = "a1",
                role = MessageRole.ASSISTANT,
                text = "Plants convert light into chemical energy.",
                createdAt = 2_000L,
                route = RouteInfo(ProcessingKind.ON_DEVICE, "On-device", "Local extractive"),
                blocks = listOf(
                    RichBlock(
                        kind = RichBlockKind.SUMMARY,
                        title = "Summary",
                        body = "Light becomes sugar."
                    )
                ),
                reasoning = "hidden-reasoning-token",
                streaming = false,
                cloudSafe = true
            ),
            ChatMessage(
                id = "stream1",
                role = MessageRole.ASSISTANT,
                text = "partial-stream-token",
                streaming = true
            )
        )
    )

    private fun encryptThread(thread: ChatThread = this.thread): EncryptedChatFile {
        val result = EncryptedChatExport.encrypt(thread, passphrase.copyOf(), exportedAt)
        assertTrue(result is EncryptChatResult.Success)
        return (result as EncryptChatResult.Success).file
    }

    private fun mutateEnvelope(
        bytes: ByteArray,
        transform: (MutableMap<String, JsonElement>) -> Unit
    ): ByteArray {
        val root = Json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject
        val map = root.toMutableMap()
        transform(map)
        return Json.encodeToString(JsonObject.serializer(), JsonObject(map))
            .toByteArray(Charsets.UTF_8)
    }

    private fun flipBase64(value: String): String {
        val first = value.first()
        return (if (first == 'A') 'B' else 'A') + value.drop(1)
    }

    @Test
    fun validateNewPassphraseRejectsBlankAndMismatchedInput() {
        assertEquals(PassphraseIssue.EMPTY, validateNewPassphrase("", ""))
        assertEquals(PassphraseIssue.EMPTY, validateNewPassphrase("   ", "   "))
        assertEquals(PassphraseIssue.MISMATCH, validateNewPassphrase("secret", "secret2"))
        assertEquals(null, validateNewPassphrase("correct horse battery staple", "correct horse battery staple"))
    }

    @Test
    fun encryptedRoundTripPreservesSanitizedConversationWithFreshIds() {
        val file = encryptThread()

        assertEquals("lucent-photosynthesis-notes-quiz-2026-12-24.lucent", file.filename)
        assertEquals(EncryptedChatExport.MIME_TYPE, file.mimeType)

        val raw = file.bytes.toString(Charsets.UTF_8)
        assertFalse(raw.contains("Photosynthesis"))
        assertFalse(raw.contains("Explain photosynthesis"))
        assertFalse(raw.contains("neutral-photo.jpg"))
        assertFalse(raw.contains("correct horse battery staple"))
        assertFalse(raw.contains("hidden-reasoning-token"))
        assertFalse(raw.contains("partial-stream-token"))
        assertFalse(raw.contains(attachment.id))

        val envelope = Json.parseToJsonElement(raw).jsonObject
        assertEquals(EncryptedChatExport.FORMAT, envelope.getValue("format").jsonPrimitive.content)
        assertEquals(EncryptedChatExport.VERSION, envelope.getValue("version").jsonPrimitive.intOrNull)
        assertEquals(EncryptedChatExport.KDF, envelope.getValue("kdf").jsonPrimitive.content)
        assertEquals(EncryptedChatExport.CIPHER, envelope.getValue("cipher").jsonPrimitive.content)
        assertEquals(EncryptedChatExport.ITERATIONS, envelope.getValue("iterations").jsonPrimitive.intOrNull)
        assertNotNull(envelope["salt"]?.jsonPrimitive?.content)
        assertNotNull(envelope["iv"]?.jsonPrimitive?.content)
        assertNotNull(envelope["ciphertext"]?.jsonPrimitive?.content)

        val result = EncryptedChatExport.decrypt(file.bytes, passphrase.copyOf())
        assertTrue(result is DecryptChatResult.Success)
        val conversation = (result as DecryptChatResult.Success).conversation
        assertEquals(2, conversation.messageCount)
        assertEquals(1, conversation.attachmentCount)
        assertEquals(exportedAt, conversation.exportedAt)

        val imported = conversation.thread
        assertNotEquals(thread.id, imported.id)
        assertEquals(thread.title, imported.title)
        assertEquals(thread.createdAt, imported.createdAt)
        assertEquals(thread.updatedAt, imported.updatedAt)
        assertEquals(listOf("u1", "a1"), thread.messages.take(2).map { it.id })
        val importedIds = imported.messages.map { it.id }
        assertEquals(importedIds.size, importedIds.toSet().size)
        assertFalse(importedIds.contains("u1"))
        assertFalse(importedIds.contains("a1"))
        assertTrue(imported.messages.none { it.streaming })
        assertTrue(imported.messages.none { it.reasoning != null })
        assertTrue(imported.messages.none { it.cloudSafe })

        val importedAttachment = imported.messages.first().attachment
        assertNotNull(importedAttachment)
        assertNotEquals(attachment.id, importedAttachment!!.id)
        assertEquals(attachment.mimeType, importedAttachment.mimeType)
        assertEquals(attachment.displayName, importedAttachment.displayName)
        assertEquals(attachment.kind, importedAttachment.kind)
        assertEquals(attachment.sizeBytes, importedAttachment.sizeBytes)

        assertEquals(
            "Plants convert light into chemical energy.",
            imported.messages[1].text
        )
        assertEquals("Summary", imported.messages[1].blocks.single().title)
        assertEquals("On-device", imported.messages[1].route?.label)
    }

    @Test
    fun wrongPassphraseFailsClosedWithGenericMessage() {
        val file = encryptThread()
        val wrong = EncryptedChatExport.decrypt(
            file.bytes,
            "wrong passphrase".toCharArray()
        )
        assertTrue(wrong is DecryptChatResult.Failure)
        assertEquals(
            ImportFailure.WRONG_PASSPHRASE_OR_TAMPERED,
            (wrong as DecryptChatResult.Failure).failure
        )
        assertEquals(
            "Couldn’t decrypt this file. Check the passphrase and try again.",
            wrong.failure.message
        )
    }

    @Test
    fun tamperedCiphertextIvSaltAndHeaderFailClosed() {
        val file = encryptThread()

        val flippedCiphertext = mutateEnvelope(file.bytes) { map ->
            map["ciphertext"] = JsonPrimitive(
                flipBase64(map.getValue("ciphertext").jsonPrimitive.content)
            )
        }
        assertEquals(
            ImportFailure.WRONG_PASSPHRASE_OR_TAMPERED,
            (EncryptedChatExport.decrypt(flippedCiphertext, passphrase.copyOf()) as DecryptChatResult.Failure).failure
        )

        val flippedIv = mutateEnvelope(file.bytes) { map ->
            map["iv"] = JsonPrimitive(flipBase64(map.getValue("iv").jsonPrimitive.content))
        }
        assertEquals(
            ImportFailure.WRONG_PASSPHRASE_OR_TAMPERED,
            (EncryptedChatExport.decrypt(flippedIv, passphrase.copyOf()) as DecryptChatResult.Failure).failure
        )

        val flippedSalt = mutateEnvelope(file.bytes) { map ->
            map["salt"] = JsonPrimitive(flipBase64(map.getValue("salt").jsonPrimitive.content))
        }
        assertEquals(
            ImportFailure.WRONG_PASSPHRASE_OR_TAMPERED,
            (EncryptedChatExport.decrypt(flippedSalt, passphrase.copyOf()) as DecryptChatResult.Failure).failure
        )

        val changedIterations = mutateEnvelope(file.bytes) { map ->
            map["iterations"] = JsonPrimitive(EncryptedChatExport.ITERATIONS + 1)
        }
        assertEquals(
            ImportFailure.WRONG_PASSPHRASE_OR_TAMPERED,
            (EncryptedChatExport.decrypt(changedIterations, passphrase.copyOf()) as DecryptChatResult.Failure).failure
        )

        val changedKdf = mutateEnvelope(file.bytes) { map ->
            map["kdf"] = JsonPrimitive("other-kdf")
        }
        assertEquals(
            ImportFailure.WRONG_PASSPHRASE_OR_TAMPERED,
            (EncryptedChatExport.decrypt(changedKdf, passphrase.copyOf()) as DecryptChatResult.Failure).failure
        )

        val wrongSaltLength = mutateEnvelope(file.bytes) { map ->
            map["salt"] = JsonPrimitive("AAAAAAAAAAA=")
        }
        assertEquals(
            ImportFailure.WRONG_PASSPHRASE_OR_TAMPERED,
            (EncryptedChatExport.decrypt(wrongSaltLength, passphrase.copyOf()) as DecryptChatResult.Failure).failure
        )
    }

    @Test
    fun unsupportedVersionAndInvalidFilesAreRejectedSeparately() {
        val file = encryptThread()

        val futureVersion = mutateEnvelope(file.bytes) { map ->
            map["version"] = JsonPrimitive(2)
        }
        assertEquals(
            ImportFailure.UNSUPPORTED_VERSION,
            (EncryptedChatExport.decrypt(futureVersion, passphrase.copyOf()) as DecryptChatResult.Failure).failure
        )

        val wrongFormat = mutateEnvelope(file.bytes) { map ->
            map["format"] = JsonPrimitive("something-else")
        }
        assertEquals(
            ImportFailure.NOT_LUCENT_FILE,
            (EncryptedChatExport.decrypt(wrongFormat, passphrase.copyOf()) as DecryptChatResult.Failure).failure
        )

        val malformedBase64 = mutateEnvelope(file.bytes) { map ->
            map["ciphertext"] = JsonPrimitive("not-valid-base64!!")
        }
        assertEquals(
            ImportFailure.NOT_LUCENT_FILE,
            (EncryptedChatExport.decrypt(malformedBase64, passphrase.copyOf()) as DecryptChatResult.Failure).failure
        )

        assertEquals(
            ImportFailure.NOT_LUCENT_FILE,
            (EncryptedChatExport.decrypt("not json".toByteArray(), passphrase.copyOf()) as DecryptChatResult.Failure).failure
        )
        assertEquals(
            ImportFailure.NOT_LUCENT_FILE,
            (EncryptedChatExport.decrypt(ByteArray(0), passphrase.copyOf()) as DecryptChatResult.Failure).failure
        )
    }

    @Test
    fun blankPassphraseIsRejectedForEncryptAndDecrypt() {
        assertEquals(
            EncryptChatResult.EmptyPassphrase,
            EncryptedChatExport.encrypt(thread, "".toCharArray(), exportedAt)
        )
        assertEquals(
            EncryptChatResult.EmptyPassphrase,
            EncryptedChatExport.encrypt(thread, "   ".toCharArray(), exportedAt)
        )
        val file = encryptThread()
        assertEquals(
            ImportFailure.EMPTY_PASSPHRASE,
            (EncryptedChatExport.decrypt(file.bytes, "".toCharArray()) as DecryptChatResult.Failure).failure
        )
        assertEquals(
            ImportFailure.EMPTY_PASSPHRASE,
            (EncryptedChatExport.decrypt(file.bytes, " \t ".toCharArray()) as DecryptChatResult.Failure).failure
        )
    }

    @Test
    fun decryptedButUnrelatedPayloadIsInvalidContent() {
        val sealed = EncryptedChatExport.seal(
            """{"format":"something-else"}""".toByteArray(Charsets.UTF_8),
            passphrase.copyOf()
        )
        assertEquals(
            ImportFailure.INVALID_CONTENT,
            (EncryptedChatExport.decrypt(sealed, passphrase.copyOf()) as DecryptChatResult.Failure).failure
        )

        val futurePayload = withVersion(
            ChatExporter.format(thread, ChatExportFormat.JSON, exportedAt),
            version = 2
        )
        val sealedFuture = EncryptedChatExport.seal(
            futurePayload.toByteArray(Charsets.UTF_8),
            passphrase.copyOf()
        )
        assertEquals(
            ImportFailure.INVALID_CONTENT,
            (EncryptedChatExport.decrypt(sealedFuture, passphrase.copyOf()) as DecryptChatResult.Failure).failure
        )
    }

    @Test
    fun importNormalizesBlankTitleCapsMessagesAndClearsCloudSafe() {
        val longThread = ChatThread(
            id = "long-thread",
            title = "   ",
            createdAt = 10L,
            updatedAt = 20L,
            messages = (1..205).map { index ->
                ChatMessage(
                    id = "m$index",
                    role = if (index % 2 == 0) MessageRole.ASSISTANT else MessageRole.USER,
                    text = "Message $index",
                    createdAt = index.toLong(),
                    cloudSafe = true
                )
            }
        )
        val file = encryptThread(longThread)
        val result = EncryptedChatExport.decrypt(file.bytes, passphrase.copyOf())
        assertTrue(result is DecryptChatResult.Success)
        val imported = (result as DecryptChatResult.Success).conversation.thread
        assertEquals("Imported conversation", imported.title)
        assertEquals(EncryptedChatExport.MAX_IMPORTED_MESSAGES, imported.messages.size)
        assertEquals("Message 6", imported.messages.first().text)
        assertEquals("Message 205", imported.messages.last().text)
        assertTrue(imported.messages.none { it.cloudSafe })
    }

    @Test
    fun filenameIsSluggedDatedInUtcAndHandlesBlankTitles() {
        assertEquals(
            "lucent-photosynthesis-notes-quiz-2026-12-24.lucent",
            EncryptedChatExport.filename(thread, exportedAt)
        )
        assertEquals(
            "lucent-conversation-1970-01-01.lucent",
            EncryptedChatExport.filename(thread.copy(title = "!!!"), 5_000L)
        )
    }

    @Test
    fun structuredExportParserAcceptsOnlyVersionOneChatEnvelopes() {
        val content = ChatExporter.format(thread, ChatExportFormat.JSON, exportedAt)
        val parsed = ChatExporter.parseStructured(content)
        assertNotNull(parsed)
        assertEquals(exportedAt, parsed!!.exportedAt)
        assertEquals(thread.title, parsed.thread.title)
        assertTrue(parsed.thread.messages.none { it.streaming })
        assertTrue(parsed.thread.messages.none { it.reasoning != null })

        assertEquals(null, ChatExporter.parseStructured("not json"))
        assertEquals(null, ChatExporter.parseStructured("""{"format":"other","version":1,"thread":{}}"""))
        assertEquals(
            null,
            ChatExporter.parseStructured(withVersion(content, version = 2))
        )
    }

    private fun withVersion(content: String, version: Int): String {
        val map = Json.parseToJsonElement(content).jsonObject.toMutableMap()
        map["version"] = JsonPrimitive(version)
        return Json.encodeToString(JsonObject.serializer(), JsonObject(map))
    }

    @Test
    fun encryptedBytesDifferForSamePlaintextAndPassphrase() {
        val first = encryptThread()
        val second = encryptThread()
        assertFalse(first.bytes.contentEquals(second.bytes))
        assertArrayEquals(
            first.bytes,
            first.bytes.copyOf()
        )
    }
}
