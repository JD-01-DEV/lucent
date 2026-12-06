package com.lucent.assistant.core.inference

import com.lucent.assistant.core.model.DataCategory
import com.lucent.assistant.core.model.MessageRole
import com.lucent.assistant.core.model.ChatMessage

enum class LocalTask { SUMMARIZE, QUIZ }

/**
 * Conservative, deterministic classifier. It is intentionally explainable: the
 * router can tell the person *why* a request is treated as sensitive. It is not
 * a substitute for a trained classifier and is covered by privacy tests.
 */
object SensitivityClassifier {
    private val health = listOf(
        "health", "medical", "symptom", "medication", "prescription", "doctor",
        "diagnosis", "therapy", "mental health", "blood test", "hospital",
        "side effect", "dose", "dosage", "medicine", "pharmacy", "pharmacist",
        "surgery", "allergy", "blood pressure", "diabetes", "insulin", "fever",
        "cancer", "pregnan", "anxiety", "depress"
    )
    /**
     * Short health words need word boundaries: substring matching made
     * "Spain" a pain symptom and "pillow" a medication.
     */
    private val ambiguousHealth = Regex("""\b(?:pain|pill)\b""")
    /**
     * Conservative catch for common prescription-drug name endings, so a prompt
     * like "I take metformin" cannot slip through as general. It is a heuristic,
     * not a medical classifier; false positives simply ask for consent.
     */
    private val medicationName = Regex(
        """\b\w+(?:olol|pril|sartan|statin|formin|cillin|mycin|azepam|prazole|dipine|triptan|gliptin|gliflozin)\b"""
    )
    private val finance = listOf(
        "bank", "payment", "pay ", "salary", "invoice", "credit card", "debit card",
        "transaction", "balance", "loan", "tax", "investment", "wallet"
    )
    private val messages = listOf(
        "email", "e-mail", "text message", "whatsapp", "dm ", "inbox", "draft a message",
        "send a message", "send an email", "reply to", "chat history"
    )
    private val contacts = listOf(
        "contact", "phone number", "address book", "my boss", "my colleague", "my friend"
    )
    private val location = listOf(
        "location", "gps", "where am i", "my address", "near me", "directions to"
    )
    private val notes = listOf(
        "my notes", "journal", "diary", "private", "personal note", "meeting notes",
        "summarize my", "summarise my", "my document"
    )

    fun classify(text: String): Set<DataCategory> {
        val lower = text.lowercase()
        val categories = mutableSetOf<DataCategory>()
        if (
            health.any { lower.contains(it) } ||
            ambiguousHealth.containsMatchIn(lower) ||
            medicationName.containsMatchIn(lower)
        ) {
            categories += DataCategory.HEALTH
        }
        if (finance.any { lower.contains(it) }) categories += DataCategory.FINANCE
        if (messages.any { lower.contains(it) }) categories += DataCategory.MESSAGES
        if (contacts.any { lower.contains(it) }) categories += DataCategory.CONTACTS
        if (location.any { lower.contains(it) }) categories += DataCategory.LOCATION
        if (notes.any { lower.contains(it) }) categories += DataCategory.NOTES
        return categories
    }

    fun localTask(text: String): LocalTask? {
        val lower = text.lowercase()
        return when {
            listOf("quiz me", "make a quiz", "create a quiz", "flashcards", "practice questions")
                .any { lower.contains(it) } -> LocalTask.QUIZ
            listOf("summarize", "summarise", "tl;dr", "key points", "brief me")
                .any { lower.contains(it) } -> LocalTask.SUMMARIZE
            else -> null
        }
    }

    fun isSensitive(categories: Set<DataCategory>): Boolean =
        categories.any { it != DataCategory.GENERAL }

    /** Builds local-only content from the prompt or prior cloud-safe user messages. */
    fun localContent(prompt: String, history: List<ChatMessage>): String? {
        val stripped = prompt
            .replace(
                Regex(
                    "(?i)^(please\\s+)?(can you\\s+)?(summari[sz]e|quiz me( on)?|make (a )?quiz( from)?|create (a )?quiz( from)?|flashcards from)"
                ),
                ""
            )
            .trim(' ', ':', '-', '\n')
        val candidates = buildList {
            if (stripped.length >= 80) add(stripped)
            history.asReversed()
                .filter { it.role == MessageRole.USER && it.cloudSafe }
                .take(6)
                .forEach { message ->
                    if (message.text.length >= 80) add(message.text)
                }
        }
        return candidates.maxByOrNull { it.length }?.take(20_000)
    }

    fun actionIntent(text: String): ActionIntent? {
        val lower = text.lowercase()
        return when {
            (lower.contains("send") || lower.contains("draft")) &&
                (lower.contains("email") || lower.contains("message") || lower.contains("text")) ->
                ActionIntent.SEND_MESSAGE
            lower.contains("delete") && (lower.contains("data") || lower.contains("account") || lower.contains("photo")) ->
                ActionIntent.DELETE_DATA
            (lower.contains("pay") || lower.contains("transfer") || lower.contains("buy")) &&
                (lower.contains("$") || lower.contains("dollar") || lower.contains("bill") || lower.contains("card")) ->
                ActionIntent.PAYMENT
            else -> null
        }
    }
}

enum class ActionIntent { SEND_MESSAGE, DELETE_DATA, PAYMENT }
