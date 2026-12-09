package com.lucent.assistant.ui.components

/**
 * Converts rendered Markdown into something worth reading aloud. Kept pure so the
 * TTS path has no UI or Android dependency and can be unit-tested.
 */
internal fun speechText(markdown: String): String {
    if (markdown.isBlank()) return ""
    var text = markdown

    // Keep the words inside fenced code but drop the fence markers and language.
    text = text.replace(Regex("(?s)```[^\\n]*\\n(.*?)```")) { match -> match.groupValues[1] }
    text = text.replace("```", "")

    // Links and images: read the label, never the URL.
    text = text.replace(Regex("!\\[([^\\]]*)]\\([^)]*\\)"), "$1")
    text = text.replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")

    // Block markers.
    text = text.replace(Regex("(?m)^\\s{0,3}#{1,6}\\s*"), "")
    text = text.replace(Regex("(?m)^\\s*>\\s?"), "")
    text = text.replace(Regex("(?m)^\\s*[-*+]\\s+"), "")
    text = text.replace(Regex("(?m)^\\s*\\d{1,9}[.)]\\s+"), "")
    text = text.replace(Regex("(?m)^\\s*(?:-{3,}|\\*{3,}|_{3,})\\s*$"), "")

    // Inline emphasis and code markers.
    text = text.replace(Regex("(\\*\\*|__)(.*?)\\1"), "$2")
    text = text.replace(Regex("(?<!\\w)[*_]([^*_\\n]+)[*_](?!\\w)"), "$1")
    text = text.replace(Regex("`([^`]*)`"), "$1")

    // Tables read as comma-separated cells rather than pipes.
    text = text.replace("|", ", ")

    text = text.replace(Regex("[ \\t]+"), " ")
    text = text.replace(Regex("\\n{3,}"), "\n\n")
    return text.trim()
}

/**
 * Splits long replies at a sentence or word boundary. Android TTS engines have
 * input limits, and queueing several utterances lets a long answer play without
 * truncation.
 */
internal fun chunkForSpeech(text: String, maxChars: Int = 3_000): List<String> {
    require(maxChars > 0) { "maxChars must be positive" }
    if (text.isBlank()) return emptyList()
    if (text.length <= maxChars) return listOf(text)

    val chunks = mutableListOf<String>()
    var remaining = text
    while (remaining.length > maxChars) {
        val window = remaining.take(maxChars)
        val candidates = listOf(
            window.lastIndexOf(". "),
            window.lastIndexOf("? "),
            window.lastIndexOf("! "),
            window.lastIndexOf('\n'),
            window.lastIndexOf(' ')
        )
        val splitAt = candidates
            .maxOrNull()
            ?.takeIf { it >= maxChars / 2 }
            ?.plus(1)
            ?: maxChars
        chunks += remaining.take(splitAt).trim()
        remaining = remaining.drop(splitAt).trimStart()
    }
    if (remaining.isNotBlank()) chunks += remaining
    return chunks
}
