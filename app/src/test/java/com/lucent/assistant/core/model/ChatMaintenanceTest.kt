package com.lucent.assistant.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatMaintenanceTest {

    private fun message(id: String, attachmentId: String? = null) = ChatMessage(
        id = id,
        role = MessageRole.USER,
        text = id,
        attachment = attachmentId?.let {
            Attachment(
                id = it,
                mimeType = "image/jpeg",
                displayName = "photo.jpg",
                kind = AttachmentKind.IMAGE,
                sizeBytes = 10
            )
        }
    )

    @Test
    fun titleIsTrimmedAndWhitespaceCollapsed() {
        assertEquals("Notes on light", normalizeThreadTitle("  Notes\n\t on   light  "))
        assertNull(normalizeThreadTitle("   \n "))
    }

    @Test
    fun titleIsBounded() {
        val bounded = normalizeThreadTitle("a".repeat(200))!!
        assertEquals(MAX_THREAD_TITLE_LENGTH, bounded.length)
    }

    @Test
    fun orphanAttachmentsExcludeOnesStillReferencedElsewhere() {
        val removed = listOf(message("u1", "orphan"), message("u2", "shared"))
        val remaining = listOf(
            ChatThread(id = "t2", messages = listOf(message("u3", "shared"), message("u4", "kept")))
        )

        val orphans = orphanAttachmentIds(removed, remaining)

        assertEquals(setOf("orphan"), orphans)
        assertTrue(orphanAttachmentIds(emptyList(), remaining).isEmpty())
    }
}
