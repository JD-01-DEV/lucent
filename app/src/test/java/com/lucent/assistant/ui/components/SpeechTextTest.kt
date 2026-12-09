package com.lucent.assistant.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechTextTest {

    @Test
    fun stripsCommonMarkdownForSpeech() {
        val markdown = """
            # Heading

            Some **bold** and *italic* with `code`.

            - first item
            - second item

            [Link label](https://example.com)
        """.trimIndent()

        val spoken = speechText(markdown)
        assertTrue(spoken.contains("Heading"))
        assertTrue(spoken.contains("bold"))
        assertTrue(spoken.contains("italic"))
        assertTrue(spoken.contains("code"))
        assertTrue(spoken.contains("Link label"))
        assertTrue(!spoken.contains("**"))
        assertTrue(!spoken.contains("#"))
        assertTrue(!spoken.contains("https://"))
    }

    @Test
    fun keepsCodeAndDropsFenceMarkers() {
        val spoken = speechText("Before\n```kotlin\nval x = 1\n```\nAfter")
        assertTrue(spoken.contains("val x = 1"))
        assertTrue(!spoken.contains("```"))
        assertTrue(!spoken.contains("kotlin"))
    }

    @Test
    fun blankInputBecomesEmptySpeech() {
        assertEquals("", speechText(""))
        assertEquals("", speechText("   \n  "))
    }

    @Test
    fun splitsLongTextWithinLimit() {
        val text = (1..400).joinToString(" ") { "word$it." }
        val chunks = chunkForSpeech(text, maxChars = 500)
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.length <= 500 })
        assertEquals(text.replace(" ", ""), chunks.joinToString("").replace(" ", ""))
    }

    @Test
    fun shortTextIsOneChunk() {
        assertEquals(listOf("Short reply."), chunkForSpeech("Short reply."))
        assertEquals(emptyList<String>(), chunkForSpeech("   "))
    }
}
