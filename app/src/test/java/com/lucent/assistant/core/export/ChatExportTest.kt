package com.lucent.assistant.core.export

import com.lucent.assistant.core.model.Attachment
import com.lucent.assistant.core.model.AttachmentKind
import com.lucent.assistant.core.model.ChatMessage
import com.lucent.assistant.core.model.ChatThread
import com.lucent.assistant.core.model.MessageRole
import com.lucent.assistant.core.model.ProcessingKind
import com.lucent.assistant.core.model.RichBlock
import com.lucent.assistant.core.model.RichBlockKind
import com.lucent.assistant.core.model.RichItem
import com.lucent.assistant.core.model.RouteInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatExportTest {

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
                text = "Explain photosynthesis",
                createdAt = 1_000L,
                attachment = attachment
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
                        body = "Light becomes sugar.",
                        items = listOf(RichItem("Key idea", "Chlorophyll"))
                    )
                ),
                reasoning = "hidden-reasoning-token",
                streaming = false
            ),
            ChatMessage(
                id = "stream1",
                role = MessageRole.ASSISTANT,
                text = "partial-stream-token",
                streaming = true
            )
        )
    )

    @Test
    fun supportedFormatsCoverMarkdownJsonAndPlainText() {
        assertEquals(
            listOf(ChatExportFormat.MARKDOWN, ChatExportFormat.JSON, ChatExportFormat.PLAIN_TEXT),
            ChatExporter.supportedFormats
        )
        assertEquals("text/markdown", ChatExportFormat.MARKDOWN.mimeType)
        assertEquals("application/json", ChatExportFormat.JSON.mimeType)
        assertEquals("text/plain", ChatExportFormat.PLAIN_TEXT.mimeType)
    }

    @Test
    fun markdownIncludesMessagesBlocksAndAttachmentMetadataOnly() {
        val text = ChatExporter.format(thread, ChatExportFormat.MARKDOWN, exportedAt = 5_000L)

        assertTrue(text.startsWith("# Photosynthesis: notes & quiz!"))
        assertTrue(text.contains("Explain photosynthesis"))
        assertTrue(text.contains("Plants convert light into chemical energy."))
        assertTrue(text.contains("neutral-photo.jpg"))
        assertTrue(text.contains("1234 bytes"))
        assertTrue(text.contains("file contents not included"))
        assertTrue(text.contains("Summary"))
        assertTrue(text.contains("Chlorophyll"))
        assertTrue(text.contains("On-device"))
        assertFalse(text.contains("hidden-reasoning-token"))
        assertFalse(text.contains("partial-stream-token"))
        assertFalse(text.contains("attachment-id-1234567890"))
    }

    @Test
    fun plainTextIncludesMessagesAndExcludesReasoningAndStreaming() {
        val text = ChatExporter.format(thread, ChatExportFormat.PLAIN_TEXT, exportedAt = 5_000L)

        assertTrue(text.contains("Photosynthesis: notes & quiz!"))
        assertTrue(text.contains("[1970-01-01T00:00:01Z] You"))
        assertTrue(text.contains("Explain photosynthesis"))
        assertTrue(text.contains("neutral-photo.jpg (image/jpeg, 1234 bytes"))
        assertTrue(text.contains("Light becomes sugar."))
        assertFalse(text.contains("hidden-reasoning-token"))
        assertFalse(text.contains("partial-stream-token"))
    }

    @Test
    fun jsonContainsStructuredThreadWithoutEphemeralFields() {
        val text = ChatExporter.format(thread, ChatExportFormat.JSON, exportedAt = 5_000L)
        val root = Json.parseToJsonElement(text).jsonObject

        assertEquals("lucent-chat-export", root.getValue("format").jsonPrimitive.content)
        assertEquals("1", root.getValue("version").jsonPrimitive.content)
        assertEquals("5000", root.getValue("exportedAt").jsonPrimitive.content)
        val exportedThread = root.getValue("thread").jsonObject
        assertEquals("Photosynthesis: notes & quiz!", exportedThread.getValue("title").jsonPrimitive.content)
        val messages = exportedThread.getValue("messages").toString()
        assertTrue(messages.contains("Explain photosynthesis"))
        assertTrue(messages.contains("neutral-photo.jpg"))
        assertTrue(messages.contains("image/jpeg"))
        assertFalse(text.contains("hidden-reasoning-token"))
        assertFalse(text.contains("partial-stream-token"))
        assertFalse(text.contains("reasoning"))
        assertFalse(text.contains("streaming"))
    }

    @Test
    fun filenameIsSluggedAndUsesFormatExtension() {
        assertEquals("lucent-photosynthesis-notes-quiz.md", ChatExporter.filename(thread, ChatExportFormat.MARKDOWN))
        assertEquals("lucent-photosynthesis-notes-quiz.json", ChatExporter.filename(thread, ChatExportFormat.JSON))
        assertEquals("lucent-photosynthesis-notes-quiz.txt", ChatExporter.filename(thread, ChatExportFormat.PLAIN_TEXT))
        val blank = thread.copy(title = "!!!")
        assertEquals("lucent-conversation.md", ChatExporter.filename(blank, ChatExportFormat.MARKDOWN))
    }

    @Test
    fun exportUsesSelectedFormatMimeAndFilename() {
        val exported = ChatExporter.export(thread, ChatExportFormat.JSON, exportedAt = 5_000L)
        assertEquals(ChatExportFormat.JSON, exported.format)
        assertEquals("lucent-photosynthesis-notes-quiz.json", exported.filename)
        assertEquals("application/json", exported.mimeType)
        assertTrue(exported.content.contains("\"format\": \"lucent-chat-export\""))
    }
}
