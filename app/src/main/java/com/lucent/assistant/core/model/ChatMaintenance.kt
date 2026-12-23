package com.lucent.assistant.core.model

/** Longest title accepted from the rename dialog or generated from a prompt. */
const val MAX_THREAD_TITLE_LENGTH = 80

/**
 * Trims, collapses whitespace and bounds a conversation title. Returns null
 * for blank input so callers never persist an empty title.
 */
fun normalizeThreadTitle(input: String): String? =
    input.trim()
        .replace(Regex("\\s+"), " ")
        .take(MAX_THREAD_TITLE_LENGTH)
        .trim()
        .ifBlank { null }

/**
 * Attachment ids that were referenced by [removedMessages] but are no longer
 * referenced anywhere in [remainingThreads]. Removal must happen only after
 * the thread state has been updated so shared attachments are kept.
 */
fun orphanAttachmentIds(
    removedMessages: List<ChatMessage>,
    remainingThreads: List<ChatThread>
): Set<String> {
    val kept = remainingThreads
        .asSequence()
        .flatMap { it.messages.asSequence() }
        .mapNotNull { it.attachment?.id }
        .toSet()
    return removedMessages
        .asSequence()
        .mapNotNull { it.attachment?.id }
        .filterNot { it in kept }
        .toSet()
}
