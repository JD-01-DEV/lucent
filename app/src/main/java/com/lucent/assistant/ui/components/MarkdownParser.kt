package com.lucent.assistant.ui.components

/**
 * Dependency-free Markdown block parser for assistant replies. It deliberately
 * covers the subset the app renders and leaves inline emphasis to MarkdownText.
 * Unknown constructs fall back to visible text rather than being dropped.
 */
internal sealed interface MarkdownBlock {
    data class Paragraph(val text: String) : MarkdownBlock
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class BulletList(val items: List<MarkdownListItem>) : MarkdownBlock
    data class OrderedList(val items: List<MarkdownListItem>) : MarkdownBlock
    data class FencedCode(val language: String, val code: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class Table(val header: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data object Rule : MarkdownBlock
}

internal data class MarkdownListItem(
    val text: String,
    val level: Int = 0,
    val number: Int? = null
)

private val HEADING = Regex("""^(#{1,6})\s+(.+?)\s*#*\s*$""")
private val FENCE_OPEN = Regex("""^(`{3,}|~{3,})\s*([A-Za-z0-9_+.#-]*)\s*$""")
private val FENCE_CLOSE = Regex("""^(`{3,}|~{3,})\s*$""")
private val BULLET = Regex("""^(\s*)[-*+]\s+(.+)$""")
private val ORDERED = Regex("""^(\s*)(\d{1,9})[.)]\s+(.+)$""")
private val QUOTE = Regex("""^\s*>\s?(.*)$""")
private val RULE = Regex("""^\s{0,3}(?:(?:\*\s*){3,}|(?:-\s*){3,}|(?:_\s*){3,})$""")
private val TABLE_SEPARATOR_CELL = Regex(""":?-{3,}:?""")

internal fun parseMarkdown(source: String): List<MarkdownBlock> {
    if (source.isBlank()) return emptyList()
    val lines = source.replace("\r\n", "\n").replace('\r', '\n').lines()
    val blocks = mutableListOf<MarkdownBlock>()
    var index = 0

    while (index < lines.size) {
        val raw = lines[index]
        if (raw.isBlank()) {
            index++
            continue
        }

        val fence = FENCE_OPEN.matchEntire(raw.trimStart())
        if (fence != null) {
            val marker = fence.groupValues[1]
            val language = fence.groupValues[2].trim()
            val code = mutableListOf<String>()
            index++
            while (index < lines.size) {
                val close = FENCE_CLOSE.matchEntire(lines[index].trimStart())
                if (close != null &&
                    close.groupValues[1].first() == marker.first() &&
                    close.groupValues[1].length >= marker.length
                ) {
                    index++
                    break
                }
                code += lines[index]
                index++
            }
            blocks += MarkdownBlock.FencedCode(language, code.joinToString("\n"))
            continue
        }

        val heading = HEADING.matchEntire(raw)
        if (heading != null) {
            blocks += MarkdownBlock.Heading(
                level = heading.groupValues[1].length,
                text = heading.groupValues[2].trim()
            )
            index++
            continue
        }

        if (RULE.matches(raw)) {
            blocks += MarkdownBlock.Rule
            index++
            continue
        }

        if (raw.contains('|') &&
            index + 1 < lines.size &&
            isTableSeparator(lines[index + 1])
        ) {
            val header = splitTableRow(raw)
            if (header.any { it.isNotBlank() }) {
                index += 2
                val rows = mutableListOf<List<String>>()
                while (index < lines.size &&
                    lines[index].isNotBlank() &&
                    lines[index].contains('|')
                ) {
                    val cells = splitTableRow(lines[index])
                    rows += List(header.size) { cell -> cells.getOrElse(cell) { "" } }
                    index++
                }
                blocks += MarkdownBlock.Table(header, rows)
                continue
            }
        }

        if (QUOTE.matches(raw)) {
            val quoted = mutableListOf<String>()
            while (index < lines.size) {
                val match = QUOTE.matchEntire(lines[index]) ?: break
                quoted += match.groupValues[1]
                index++
            }
            blocks += MarkdownBlock.Quote(quoted.joinToString("\n").trim())
            continue
        }

        val firstBullet = BULLET.matchEntire(raw)
        if (firstBullet != null) {
            val items = mutableListOf<MarkdownListItem>()
            while (index < lines.size) {
                val match = BULLET.matchEntire(lines[index]) ?: break
                val itemText = match.groupValues[2].trim()
                if (itemText.isNotEmpty()) {
                    items += MarkdownListItem(
                        text = itemText,
                        level = listLevel(match.groupValues[1])
                    )
                }
                index++
            }
            if (items.isNotEmpty()) blocks += MarkdownBlock.BulletList(items)
            continue
        }

        val firstOrdered = ORDERED.matchEntire(raw)
        if (firstOrdered != null) {
            val items = mutableListOf<MarkdownListItem>()
            while (index < lines.size) {
                val match = ORDERED.matchEntire(lines[index]) ?: break
                val itemText = match.groupValues[3].trim()
                if (itemText.isNotEmpty()) {
                    items += MarkdownListItem(
                        text = itemText,
                        level = listLevel(match.groupValues[1]),
                        number = match.groupValues[2].toIntOrNull()
                    )
                }
                index++
            }
            if (items.isNotEmpty()) blocks += MarkdownBlock.OrderedList(items)
            continue
        }

        val paragraph = mutableListOf<String>()
        while (index < lines.size) {
            val line = lines[index]
            if (line.isBlank()) break
            if (paragraph.isNotEmpty() && isBlockStart(lines, index)) break
            paragraph += line.trimEnd()
            index++
        }
        val text = paragraph.joinToString("\n").trim()
        if (text.isNotEmpty()) blocks += MarkdownBlock.Paragraph(text)
    }

    return blocks
}

private fun isBlockStart(lines: List<String>, index: Int): Boolean {
    val line = lines[index]
    if (line.isBlank()) return true
    if (HEADING.matches(line) ||
        FENCE_OPEN.matches(line.trimStart()) ||
        RULE.matches(line) ||
        QUOTE.matches(line) ||
        BULLET.matches(line) ||
        ORDERED.matches(line)
    ) {
        return true
    }
    return line.contains('|') &&
        index + 1 < lines.size &&
        isTableSeparator(lines[index + 1])
}

private fun listLevel(indent: String): Int {
    val spaces = indent.replace("\t", "    ").length
    return (spaces / 2).coerceIn(0, 6)
}

private fun isTableSeparator(line: String): Boolean {
    if (!line.contains('|')) return false
    val cells = splitTableRow(line)
    return cells.isNotEmpty() && cells.all { TABLE_SEPARATOR_CELL.matches(it) }
}

private fun splitTableRow(line: String): List<String> {
    val trimmed = line.trim().removePrefix("|").removeSuffix("|")
    val cells = mutableListOf<String>()
    val current = StringBuilder()
    var escaped = false
    trimmed.forEach { char ->
        when {
            escaped -> {
                current.append(char)
                escaped = false
            }
            char == '\\' -> escaped = true
            char == '|' -> {
                cells += current.toString().trim()
                current.clear()
            }
            else -> current.append(char)
        }
    }
    cells += current.toString().trim()
    return cells
}
