package com.lucent.assistant.core.export

import com.lucent.assistant.core.model.ChatMessage
import com.lucent.assistant.core.model.ChatThread
import com.lucent.assistant.core.model.MessageRole
import com.lucent.assistant.core.model.QuizQuestion
import com.lucent.assistant.core.model.RichBlock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.Instant
import java.util.Locale

/**
 * Formats a single Chat conversation for a user-initiated share. Exports are
 * intentionally unencrypted and only go through the Android share sheet; the
 * app never writes an export file or includes attachment bytes.
 */
enum class ChatExportFormat(
    val label: String,
    val extension: String,
    val mimeType: String
) {
    MARKDOWN("Markdown", "md", "text/markdown"),
    JSON("JSON", "json", "application/json"),
    PLAIN_TEXT("Plain text", "txt", "text/plain")
}

data class ExportedChat(
    val format: ChatExportFormat,
    val filename: String,
    val mimeType: String,
    val content: String
)

/** Structured JSON export plus the timestamp it was produced at. */
data class ParsedChatExport(
    val thread: ChatThread,
    val exportedAt: Long?
)

object ChatExporter {
    val supportedFormats: List<ChatExportFormat> = ChatExportFormat.entries

    /**
     * Builds the export entirely in memory. Reasoning and in-flight streaming
     * placeholders are excluded; attachments contribute metadata only.
     */
    fun export(
        thread: ChatThread,
        format: ChatExportFormat,
        exportedAt: Long = System.currentTimeMillis()
    ): ExportedChat = ExportedChat(
        format = format,
        filename = filename(thread, format),
        mimeType = format.mimeType,
        content = format(thread, format, exportedAt)
    )

    fun format(
        thread: ChatThread,
        format: ChatExportFormat,
        exportedAt: Long = System.currentTimeMillis()
    ): String = when (format) {
        ChatExportFormat.MARKDOWN -> markdown(thread, exportedAt)
        ChatExportFormat.JSON -> json(thread, exportedAt)
        ChatExportFormat.PLAIN_TEXT -> plainText(thread, exportedAt)
    }

    fun filename(thread: ChatThread, format: ChatExportFormat): String =
        "lucent-${slug(thread.title)}.${format.extension}"

    /**
     * Parses the versioned JSON export envelope (the same payload used inside
     * passphrase-encrypted exports). Returns null for malformed or unsupported
     * payloads instead of throwing.
     */
    fun parseStructured(content: String): ParsedChatExport? = runCatching {
        val root = Json.parseToJsonElement(content).jsonObject
        require(root["format"]?.jsonPrimitive?.contentOrNull == "lucent-chat-export")
        require(root["version"]?.jsonPrimitive?.intOrNull == 1)
        val thread = JSON.decodeFromJsonElement(
            ChatThread.serializer(),
            root.getValue("thread")
        )
        ParsedChatExport(
            thread = sanitized(thread),
            exportedAt = root["exportedAt"]?.jsonPrimitive?.longOrNull
        )
    }.getOrNull()

    /** Removes in-flight placeholders and provider reasoning before sharing. */
    internal fun sanitized(thread: ChatThread): ChatThread =
        thread.copy(messages = exportableMessages(thread))

    internal fun slug(title: String): String = title
        .lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')
        .take(40)
        .trim('-')
        .ifBlank { "conversation" }

    private fun exportableMessages(thread: ChatThread): List<ChatMessage> =
        thread.messages
            .filterNot { it.streaming }
            .map { it.copy(reasoning = null, streaming = false) }

    private fun markdown(thread: ChatThread, exportedAt: Long): String = buildString {
        val messages = exportableMessages(thread)
        appendLine("# ${thread.title}")
        appendLine()
        appendLine("_Exported from Lucent on ${iso(exportedAt)}. Unencrypted export._")
        if (messages.isEmpty()) {
            appendLine()
            appendLine("_No messages._")
        }
        messages.forEach { message ->
            appendLine()
            appendLine("## ${speaker(message.role)} · ${iso(message.createdAt)}")
            appendLine()
            if (message.text.isNotBlank()) {
                appendLine(message.text)
            }
            message.attachment?.let { attachment ->
                if (message.text.isNotBlank()) appendLine()
                appendLine(
                    "_Attachment: ${attachment.displayName} " +
                        "(${attachment.mimeType}, ${attachment.sizeBytes} bytes; " +
                        "file contents not included)_"
                )
            }
            message.route?.let { route ->
                appendLine()
                appendLine("_Route: ${route.label} (${route.kind})._")
            }
            message.blocks.forEach { block ->
                appendLine()
                appendBlockMarkdown(block)
            }
            if (message.sources.isNotEmpty()) {
                appendLine()
                appendLine("**Sources**")
                message.sources.forEach { source ->
                    appendLine("- ${source.title} — ${source.url}")
                }
            }
            message.proposal?.let { proposal ->
                appendLine()
                appendLine("_Proposed action: ${proposal.title} — ${proposal.description}_")
            }
        }
    }

    private fun StringBuilder.appendBlockMarkdown(block: RichBlock) {
        appendLine("### ${block.title}")
        if (block.body.isNotBlank()) {
            appendLine(block.body)
        }
        block.items.forEach { item ->
            val detail = item.detail?.takeIf { it.isNotBlank() }
            appendLine(if (detail != null) "- ${item.title}: $detail" else "- ${item.title}")
        }
        block.questions.forEachIndexed { index, question ->
            appendQuestionMarkdown(index + 1, question)
        }
        block.footer?.takeIf { it.isNotBlank() }?.let { appendLine("_${it}_") }
    }

    private fun StringBuilder.appendQuestionMarkdown(number: Int, question: QuizQuestion) {
        appendLine("$number. ${question.question}")
        question.options.forEachIndexed { optionIndex, option ->
            val marker = if (optionIndex == question.answerIndex) " (answer)" else ""
            appendLine("   - $option$marker")
        }
    }

    private fun plainText(thread: ChatThread, exportedAt: Long): String = buildString {
        val messages = exportableMessages(thread)
        appendLine(thread.title)
        appendLine("=".repeat(thread.title.length.coerceAtLeast(1)))
        appendLine()
        appendLine("Exported from Lucent on ${iso(exportedAt)}. Unencrypted export.")
        if (messages.isEmpty()) {
            appendLine()
            appendLine("No messages.")
        }
        messages.forEach { message ->
            appendLine()
            appendLine("[${iso(message.createdAt)}] ${speaker(message.role)}")
            if (message.text.isNotBlank()) appendLine(message.text)
            message.attachment?.let { attachment ->
                appendLine(
                    "Attachment: ${attachment.displayName} (${attachment.mimeType}, " +
                        "${attachment.sizeBytes} bytes; file contents not included)"
                )
            }
            message.route?.let { route ->
                appendLine("Route: ${route.label} (${route.kind})")
            }
            message.blocks.forEach { block ->
                appendLine()
                appendLine("-- ${block.title} --")
                if (block.body.isNotBlank()) appendLine(block.body)
                block.items.forEach { item ->
                    val detail = item.detail?.takeIf { it.isNotBlank() }
                    appendLine(if (detail != null) "- ${item.title}: $detail" else "- ${item.title}")
                }
                block.questions.forEachIndexed { index, question ->
                    appendLine("${index + 1}. ${question.question}")
                    question.options.forEachIndexed { optionIndex, option ->
                        val marker = if (optionIndex == question.answerIndex) " (answer)" else ""
                        appendLine("   - $option$marker")
                    }
                }
                block.footer?.takeIf { it.isNotBlank() }?.let { appendLine(it) }
            }
            if (message.sources.isNotEmpty()) {
                appendLine("Sources:")
                message.sources.forEach { source ->
                    appendLine("- ${source.title} — ${source.url}")
                }
            }
            message.proposal?.let { proposal ->
                appendLine("Proposed action: ${proposal.title} — ${proposal.description}")
            }
        }
    }

    private fun json(thread: ChatThread, exportedAt: Long): String {
        val sanitized = sanitized(thread)
        val payload = buildJsonObject {
            put("format", "lucent-chat-export")
            put("version", 1)
            put("exportedAt", exportedAt)
            put("thread", JSON.encodeToJsonElement(ChatThread.serializer(), sanitized))
        }
        return JSON.encodeToString(
            kotlinx.serialization.json.JsonObject.serializer(),
            payload
        )
    }

    private fun speaker(role: MessageRole): String = when (role) {
        MessageRole.USER -> "You"
        MessageRole.ASSISTANT -> "Lucent"
        MessageRole.SYSTEM -> "System"
    }

    private fun iso(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis).toString()

    private val JSON = Json {
        prettyPrint = true
        encodeDefaults = false
        explicitNulls = false
        ignoreUnknownKeys = true
    }
}
