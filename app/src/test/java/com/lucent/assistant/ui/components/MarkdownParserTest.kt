package com.lucent.assistant.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownParserTest {

    @Test
    fun `parses headings paragraphs and rules`() {
        val blocks = parseMarkdown(
            "# Title\nFirst line\nSecond line\n\n---"
        )

        assertEquals(MarkdownBlock.Heading(1, "Title"), blocks[0])
        assertEquals(MarkdownBlock.Paragraph("First line\nSecond line"), blocks[1])
        assertEquals(MarkdownBlock.Rule, blocks[2])
    }

    @Test
    fun `parses nested bullet and ordered lists`() {
        val blocks = parseMarkdown(
            "- one\n  - nested\n1. first\n2. second"
        )

        val bullets = blocks[0] as MarkdownBlock.BulletList
        assertEquals(2, bullets.items.size)
        assertEquals("one", bullets.items[0].text)
        assertEquals(0, bullets.items[0].level)
        assertEquals("nested", bullets.items[1].text)
        assertEquals(1, bullets.items[1].level)

        val ordered = blocks[1] as MarkdownBlock.OrderedList
        assertEquals(listOf("first", "second"), ordered.items.map { it.text })
        assertEquals(listOf(1, 2), ordered.items.map { it.number })
    }

    @Test
    fun `parses fenced code and keeps its content unchanged`() {
        val block = parseMarkdown("```kotlin\nval x = 1\n```").single()
            as MarkdownBlock.FencedCode

        assertEquals("kotlin", block.language)
        assertEquals("val x = 1", block.code)
    }

    @Test
    fun `an unclosed fence captures the remaining text`() {
        val block = parseMarkdown("```\ncode\nstill code").single()
            as MarkdownBlock.FencedCode

        assertEquals("code\nstill code", block.code)
    }

    @Test
    fun `parses blockquotes`() {
        val block = parseMarkdown("> quoted **text**\n> second line").single()
            as MarkdownBlock.Quote

        assertEquals("quoted **text**\nsecond line", block.text)
    }

    @Test
    fun `parses tables and escaped pipes`() {
        val block = parseMarkdown(
            "| Name | Value |\n| --- | ---: |\n| A \\| B | 2 |\n| C | 3 |"
        ).single() as MarkdownBlock.Table

        assertEquals(listOf("Name", "Value"), block.header)
        assertEquals(listOf("A | B", "2"), block.rows[0])
        assertEquals(listOf("C", "3"), block.rows[1])
    }

    @Test
    fun `malformed input stays visible and does not crash`() {
        val blocks = parseMarkdown("**unclosed emphasis\n* *\nplain")

        assertTrue(blocks.isNotEmpty())
        assertTrue(blocks.all { it !is MarkdownBlock.FencedCode })
        assertTrue(parseMarkdown("").isEmpty())
    }
}
