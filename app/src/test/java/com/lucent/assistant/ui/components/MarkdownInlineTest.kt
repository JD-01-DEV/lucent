package com.lucent.assistant.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownInlineTest {

    private fun inline(text: String) = buildAnnotatedString {
        appendInlineMarkdown(text, Color.Blue, Color.LightGray)
    }

    @Test
    fun `emphasis and inline code keep clean text and add styles`() {
        val result = inline("**bold** and *italic* and `code`")

        assertEquals("bold and italic and code", result.text)
        assertTrue(result.spanStyles.any { it.item.fontWeight == FontWeight.Bold })
        assertTrue(result.spanStyles.any { it.item.fontStyle == FontStyle.Italic })
        assertTrue(result.spanStyles.any { it.item.fontFamily == FontFamily.Monospace })
    }

    @Test
    fun `https links become link annotations`() {
        val result = inline("See [OpenAI](https://openai.com) for details.")

        assertEquals("See OpenAI for details.", result.text)
        val link = result.getLinkAnnotations(0, result.length).single().item
        assertEquals("https://openai.com", (link as LinkAnnotation.Url).url)
    }

    @Test
    fun `unsafe links stay visible and images never load remote content`() {
        val result = inline("[click](http://insecure.test) ![alt](https://image.test/x.png)")

        assertTrue(result.text.contains("[click](http://insecure.test)"))
        assertTrue(result.text.contains("Image: alt"))
        assertTrue(result.getLinkAnnotations(0, result.length).isEmpty())
        assertFalse(result.text.contains("https://image.test"))
    }

    @Test
    fun `escaped markers and snake case stay literal`() {
        val result = inline("\\*not italic\\* and snake_case_name")

        assertEquals("*not italic* and snake_case_name", result.text)
        assertTrue(result.spanStyles.isEmpty())
    }
}
