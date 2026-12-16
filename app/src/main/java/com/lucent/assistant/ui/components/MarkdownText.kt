package com.lucent.assistant.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp

/**
 * Renders the Markdown subset returned by cloud and local assistants without
 * loading remote content. Links are clickable only for HTTPS; images are shown
 * as alt text so a model reply can never trigger a network fetch.
 */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    compact: Boolean = false
) {
    if (markdown.isBlank()) return
    val blocks = remember(markdown) { parseMarkdown(markdown) }
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBackground = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val bodyStyle = if (compact) {
        MaterialTheme.typography.bodySmall
    } else {
        MaterialTheme.typography.bodyLarge
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 8.dp)
    ) {
        blocks.forEach { block ->
            MarkdownBlockView(block, color, linkColor, codeBackground, bodyStyle, compact)
        }
    }
}

@Composable
private fun MarkdownBlockView(
    block: MarkdownBlock,
    textColor: Color,
    linkColor: Color,
    codeBackground: Color,
    bodyStyle: TextStyle,
    compact: Boolean
) {
    when (block) {
        is MarkdownBlock.Paragraph -> MarkdownInlineText(
            text = block.text,
            style = bodyStyle,
            color = textColor,
            linkColor = linkColor,
            codeBackground = codeBackground
        )

        is MarkdownBlock.Heading -> {
            val style = if (compact) {
                when (block.level) {
                    1 -> MaterialTheme.typography.titleMedium
                    2 -> MaterialTheme.typography.titleSmall
                    3 -> MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold)
                    else -> bodyStyle.copy(fontWeight = FontWeight.SemiBold)
                }
            } else {
                when (block.level) {
                    1 -> MaterialTheme.typography.headlineSmall
                    2 -> MaterialTheme.typography.titleLarge
                    3 -> MaterialTheme.typography.titleMedium
                    else -> bodyStyle.copy(fontWeight = FontWeight.SemiBold)
                }
            }
            MarkdownInlineText(
                text = block.text,
                style = style,
                color = textColor,
                linkColor = linkColor,
                codeBackground = codeBackground
            )
        }

        is MarkdownBlock.BulletList -> MarkdownList(
            items = block.items,
            ordered = false,
            textColor = textColor,
            linkColor = linkColor,
            codeBackground = codeBackground,
            bodyStyle = bodyStyle
        )

        is MarkdownBlock.OrderedList -> MarkdownList(
            items = block.items,
            ordered = true,
            textColor = textColor,
            linkColor = linkColor,
            codeBackground = codeBackground,
            bodyStyle = bodyStyle
        )

        is MarkdownBlock.FencedCode -> MarkdownCodeBlock(
            block = block,
            textColor = textColor,
            codeBackground = codeBackground
        )

        is MarkdownBlock.Quote -> Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(linkColor.copy(alpha = 0.5f))
            )
            Spacer(Modifier.width(10.dp))
            MarkdownInlineText(
                text = block.text,
                style = bodyStyle.copy(fontStyle = FontStyle.Italic),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                linkColor = linkColor,
                codeBackground = codeBackground,
                modifier = Modifier.weight(1f)
            )
        }

        is MarkdownBlock.Table -> MarkdownTable(
            block = block,
            textColor = textColor,
            linkColor = linkColor,
            codeBackground = codeBackground
        )

        MarkdownBlock.Rule -> HorizontalDivider(
            modifier = Modifier.padding(vertical = 4.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun MarkdownList(
    items: List<MarkdownListItem>,
    ordered: Boolean,
    textColor: Color,
    linkColor: Color,
    codeBackground: Color,
    bodyStyle: TextStyle
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        items.forEach { item ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = (item.level * 14).dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = if (ordered) {
                        "${item.number ?: 1}."
                    } else if (item.level == 0) {
                        "•"
                    } else {
                        "◦"
                    },
                    style = bodyStyle,
                    color = linkColor,
                    modifier = Modifier.padding(top = 1.dp)
                )
                Spacer(Modifier.width(8.dp))
                MarkdownInlineText(
                    text = item.text,
                    style = bodyStyle,
                    color = textColor,
                    linkColor = linkColor,
                    codeBackground = codeBackground,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MarkdownCodeBlock(
    block: MarkdownBlock.FencedCode,
    textColor: Color,
    codeBackground: Color
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
        color = codeBackground
    ) {
        Column(Modifier.padding(12.dp)) {
            if (block.language.isNotBlank()) {
                Text(
                    block.language.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
            }
            SelectionContainer {
                Text(
                    text = block.code.ifBlank { " " },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = textColor,
                    softWrap = false,
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                )
            }
        }
    }
}

@Composable
private fun MarkdownTable(
    block: MarkdownBlock.Table,
    textColor: Color,
    linkColor: Color,
    codeBackground: Color
) {
    val border = MaterialTheme.colorScheme.outlineVariant
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .border(1.dp, border, MaterialTheme.shapes.small)
    ) {
        MarkdownTableRow(block.header, true, textColor, linkColor, codeBackground)
        block.rows.forEach { row ->
            HorizontalDivider(color = border)
            MarkdownTableRow(row, false, textColor, linkColor, codeBackground)
        }
    }
}

@Composable
private fun MarkdownTableRow(
    cells: List<String>,
    header: Boolean,
    textColor: Color,
    linkColor: Color,
    codeBackground: Color
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(
                if (header) codeBackground else Color.Transparent
            )
    ) {
        cells.forEach { cell ->
            MarkdownInlineText(
                text = cell,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = if (header) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = textColor,
                linkColor = linkColor,
                codeBackground = codeBackground,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 9.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun MarkdownInlineText(
    text: String,
    style: TextStyle,
    color: Color,
    linkColor: Color,
    codeBackground: Color,
    modifier: Modifier = Modifier
) {
    val annotated = remember(text, style, color, linkColor, codeBackground) {
        buildAnnotatedString {
            appendInlineMarkdown(text, linkColor, codeBackground)
        }
    }
    Text(
        text = annotated,
        modifier = modifier,
        style = style,
        color = color
    )
}

/**
 * Inline subset: strong, emphasis, strikethrough, inline code, HTTPS links and
 * autolinks. Malformed or unsafe markup stays visible as text.
 */
internal fun AnnotatedString.Builder.appendInlineMarkdown(
    text: String,
    linkColor: Color,
    codeBackground: Color
) {
    var index = 0
    val plain = StringBuilder()

    fun flushPlain() {
        if (plain.isNotEmpty()) {
            append(plain.toString())
            plain.clear()
        }
    }

    while (index < text.length) {
        val char = text[index]

        if (char == '\\' && index + 1 < text.length && text[index + 1] in ESCAPABLE) {
            plain.append(text[index + 1])
            index += 2
            continue
        }

        if (char == '`') {
            var ticks = 1
            while (index + ticks < text.length && text[index + ticks] == '`') ticks++
            val close = text.indexOf("`".repeat(ticks), index + ticks)
            if (close >= 0) {
                flushPlain()
                pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground))
                append(text.substring(index + ticks, close).trim())
                pop()
                index = close + ticks
                continue
            }
        }

        if (char == '!' && index + 1 < text.length && text[index + 1] == '[') {
            val image = parseLink(text, index + 1)
            if (image != null) {
                plain.append(if (image.label.isBlank()) "Image" else "Image: ${image.label}")
                index = image.end
                continue
            }
        }

        if (char == '[') {
            val link = parseLink(text, index)
            if (link != null && isSafeLink(link.url)) {
                flushPlain()
                val start = length
                append(link.label)
                addLink(
                    LinkAnnotation.Url(
                        url = link.url,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline
                            )
                        )
                    ),
                    start,
                    length
                )
                index = link.end
                continue
            }
        }

        if (char == '<') {
            val close = text.indexOf('>', index + 1)
            if (close > index) {
                val candidate = text.substring(index + 1, close).trim()
                if (isSafeLink(candidate)) {
                    flushPlain()
                    val start = length
                    append(candidate)
                    addLink(
                        LinkAnnotation.Url(
                            url = candidate,
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = linkColor,
                                    textDecoration = TextDecoration.Underline
                                )
                            )
                        ),
                        start,
                        length
                    )
                    index = close + 1
                    continue
                }
            }
        }

        val markers = when {
            text.startsWith("***", index) || text.startsWith("___", index) -> 3
            text.startsWith("**", index) || text.startsWith("__", index) -> 2
            text.startsWith("~~", index) -> 2
            char == '*' || char == '_' -> 1
            else -> 0
        }
        if (markers > 0) {
            val marker = text.substring(index, index + markers)
            if (canOpenEmphasis(text, index, markers, char)) {
                val close = findClosingMarker(text, index + markers, marker)
                if (close >= 0) {
                    flushPlain()
                    val style = when {
                        marker == "~~" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                        markers == 3 -> SpanStyle(
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic
                        )
                        markers == 2 -> SpanStyle(fontWeight = FontWeight.Bold)
                        else -> SpanStyle(fontStyle = FontStyle.Italic)
                    }
                    pushStyle(style)
                    appendInlineMarkdown(
                        text.substring(index + markers, close),
                        linkColor,
                        codeBackground
                    )
                    pop()
                    index = close + markers
                    continue
                }
            }
        }

        plain.append(char)
        index++
    }

    flushPlain()
}

private data class ParsedLink(val label: String, val url: String, val end: Int)

private fun parseLink(text: String, start: Int): ParsedLink? {
    if (text.getOrNull(start) != '[') return null
    var depth = 0
    var labelEnd = -1
    var index = start
    while (index < text.length) {
        when (text[index]) {
            '[' -> depth++
            ']' -> {
                depth--
                if (depth == 0) {
                    labelEnd = index
                    break
                }
            }
        }
        index++
    }
    if (labelEnd < 0 || text.getOrNull(labelEnd + 1) != '(') return null

    var parens = 0
    var end = -1
    index = labelEnd + 2
    while (index < text.length) {
        when (text[index]) {
            '(' -> parens++
            ')' -> {
                if (parens == 0) {
                    end = index
                    break
                }
                parens--
            }
        }
        index++
    }
    if (end < 0) return null

    val label = text.substring(start + 1, labelEnd)
    val url = text.substring(labelEnd + 2, end).trim().substringBefore(' ').trim()
    if (url.isBlank()) return null
    return ParsedLink(label, url, end + 1)
}

private fun isSafeLink(url: String): Boolean =
    url.startsWith("https://", ignoreCase = true) && url.none(Char::isWhitespace)

private fun canOpenEmphasis(text: String, index: Int, markers: Int, marker: Char): Boolean {
    val next = text.getOrNull(index + markers) ?: return false
    if (next.isWhitespace()) return false
    if (marker == '_') {
        val previous = text.getOrNull(index - 1)
        if (previous != null && previous.isLetterOrDigit()) return false
    }
    return true
}

private fun findClosingMarker(text: String, from: Int, marker: String): Int {
    var index = text.indexOf(marker, from)
    while (index >= 0) {
        val before = text.getOrNull(index - 1)
        val after = text.getOrNull(index + marker.length)
        val hasContent = before != null && !before.isWhitespace()
        val underscoreBoundary = marker.first() != '_' ||
            after == null ||
            !after.isLetterOrDigit()
        val nextToLongerMarker = marker.length != 1 ||
            (before != marker.first() && after != marker.first())
        val doubleMarkerBoundary = marker.length != 2 ||
            marker.first() != '*' ||
            after != '*'
        if (hasContent && underscoreBoundary && nextToLongerMarker && doubleMarkerBoundary) {
            return index
        }
        index = text.indexOf(marker, index + 1)
    }
    return -1
}

private const val ESCAPABLE = "\\`*_{}[]()#+-.!|>~"
