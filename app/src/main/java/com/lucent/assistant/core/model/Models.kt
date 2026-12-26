package com.lucent.assistant.core.model

import kotlinx.serialization.Serializable
import java.util.UUID

/** How a response was produced. Shown on every assistant message. */
@Serializable
enum class ProcessingKind {
    ON_DEVICE,
    CLOUD,
    LOCAL_ONLY,
    DEMO,
    BLOCKED
}

@Serializable
data class RouteInfo(
    val kind: ProcessingKind,
    val label: String,
    val detail: String? = null
)

/** Coarse categories used by the router and transparency UI. Never raw content. */
@Serializable
enum class DataCategory(val label: String) {
    SCREEN_CONTENT("Screen content"),
    MESSAGES("Messages"),
    FINANCE("Financial information"),
    HEALTH("Health information"),
    CONTACTS("Contacts"),
    LOCATION("Location"),
    NOTES("Personal notes"),
    IMAGE("Image"),
    GENERAL("General")
}

@Serializable
enum class MessageRole { USER, ASSISTANT, SYSTEM }

@Serializable
enum class AttachmentKind { IMAGE, AUDIO, DOCUMENT }

@Serializable
data class Attachment(
    val id: String,
    val mimeType: String,
    val displayName: String,
    val kind: AttachmentKind,
    val sizeBytes: Long
)

@Serializable
enum class RichBlockKind { SUMMARY, QUIZ, CHECKLIST, TIMELINE, IMAGE, SCREEN, NOTE }

@Serializable
data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val answerIndex: Int
)

@Serializable
data class RichItem(
    val title: String,
    val detail: String? = null
)

@Serializable
data class RichBlock(
    val kind: RichBlockKind,
    val title: String,
    val body: String = "",
    val items: List<RichItem> = emptyList(),
    val questions: List<QuizQuestion> = emptyList(),
    val footer: String? = null
)

@Serializable
data class Source(
    val title: String,
    val url: String
)

@Serializable
enum class ActionKind {
    SEND_MESSAGE,
    DELETE_DATA,
    PAYMENT,
    SHARE_CONTENT,
    OTHER
}

/**
 * A proposed agentic action. It is never executed by the model. The UI must
 * collect an explicit confirmation and the SafetyGate must approve it first.
 */
@Serializable
data class ActionProposal(
    val id: String = UUID.randomUUID().toString(),
    val kind: ActionKind,
    val title: String,
    val description: String,
    val payloadPreview: String? = null
)

@Serializable
data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: MessageRole,
    val text: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val route: RouteInfo? = null,
    val attachment: Attachment? = null,
    val blocks: List<RichBlock> = emptyList(),
    val sources: List<Source> = emptyList(),
    val proposal: ActionProposal? = null,
    val isError: Boolean = false,
    /** Provider-supplied reasoning, shown only while the turn is on screen. */
    val reasoning: String? = null,
    /** True only for the in-flight placeholder that is being updated by deltas. */
    val streaming: Boolean = false,
    /**
     * False when the message was derived from local-only data (screen content,
     * on-device sensitive summaries, attachments). Such messages are excluded
     * from future cloud context windows.
     */
    val cloudSafe: Boolean = true,
    val dataCategories: List<DataCategory> = emptyList()
)

@Serializable
data class ChatThread(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New conversation",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val messages: List<ChatMessage> = emptyList()
) {
    fun preview(): String =
        messages.lastOrNull { it.role == MessageRole.ASSISTANT && it.text.isNotBlank() }?.text
            ?.take(80)
            ?: "No messages yet"
}

@Serializable
data class ChatArchive(
    val activeThreadId: String? = null,
    val threads: List<ChatThread> = emptyList()
)

@Serializable
enum class ActivityEventType {
    CHAT,
    SCREEN_CONTEXT,
    LIVE_SESSION,
    PERMISSION,
    SETTINGS,
    ACTION
}

/**
 * Privacy-minimal analytics-of-self. Stores labels and routing metadata only —
 * never prompts, screen text, captions, or model output.
 */
@Serializable
data class ActivityEntry(
    val id: String = UUID.randomUUID().toString(),
    val createdAt: Long = System.currentTimeMillis(),
    val type: ActivityEventType,
    val label: String,
    val routeKind: ProcessingKind? = null,
    val categories: List<DataCategory> = emptyList(),
    val cloudDisclosure: String? = null
)

@Serializable
data class ActivityArchive(
    val entries: List<ActivityEntry> = emptyList()
)

@Serializable
enum class CloudProvider {
    /** Self-hosted relay: model keys stay on the server. */
    RELAY,
    OPENROUTER,
    GOOGLE_GEMINI,
    OPENAI,
    ANTHROPIC,
    /** OpenAI-compatible endpoint such as Groq, Together, Ollama or a proxy. */
    CUSTOM_OPENAI,
    /** Anthropic-compatible endpoint or proxy. */
    CUSTOM_ANTHROPIC
}

/**
 * Wrapper that keeps an API key out of accidental logs and data-class dumps.
 * The value is still encrypted at rest by [PrivacySettings]'s encrypted store.
 */
@Serializable
data class Secret(val value: String = "") {
    fun isBlank(): Boolean = value.isBlank()
    override fun toString(): String = "Secret(redacted)"
}

@Serializable
data class PrivacySettings(
    val onboardingComplete: Boolean = false,
    val historyEnabled: Boolean = true,
    /** 0 means "keep until I delete it". */
    val autoDeleteMonths: Int = 3,
    /** Reserved for a future explicitly opt-in research programme. Always false today. */
    val trainingOptIn: Boolean = false,
    /** Read each completed assistant reply aloud with Android's default TTS. */
    val autoSpeakReplies: Boolean = false,
    /** Start the Digital Assistant in hands-free voice conversation mode. */
    val voiceFirstAssistant: Boolean = true,
    /**
     * Keep an on-device foreground service listening for “Hey Lucent” while the
     * screen is on or off. Off by default; requires always-on microphone consent
     * and a persistent notification. Audio is processed in memory only.
     */
    val wakeWordEnabled: Boolean = false,
    /** Persist Live voice turns into encrypted Chat history instead of memory only. */
    val saveVoiceConversations: Boolean = false,
    /**
     * Let a voice conversation send cloud requests, including sensitive ones,
     * without a per-turn approval. Cloud itself must still be enabled.
     */
    val voiceCloudAutoApprove: Boolean = true,
    /**
     * Experimental: when the assistant is invoked from another app, render the
     * sheet over that app's dimmed screen instead of bringing Lucent forward.
     * Off by default. Lucent still cannot read the other app unless the user
     * also enables screen context.
     */
    val assistantOverOtherApps: Boolean = false,
    val cloudAssistantEnabled: Boolean = false,
    /**
     * Set only when the user taps the explicit acknowledge action on the
     * first-request cloud disclosure screen. Enabling cloud, finishing
     * onboarding, voice auto-approval and per-request consent taps must never
     * set this flag.
     */
    val firstCloudDisclosureAcknowledged: Boolean = false,
    /** HTTPS origin of the self-hosted relay. Never contains credentials. */
    val relayBaseUrl: String = "",
    /**
     * Shared bearer token for the self-hosted relay, encrypted at rest with the
     * rest of the settings. Sent only as an Authorization header to the relay;
     * never placed in a URL or log.
     */
    val relayAuthToken: Secret = Secret(),
    /** Which transport the cloud router should use. Relay remains the default. */
    val cloudProvider: CloudProvider = CloudProvider.RELAY,
    /** Optional direct-provider key, encrypted at rest. Empty for relay mode. */
    val apiKey: Secret = Secret(),
    /** Model ID; blank means use the provider's default. */
    val apiModel: String = "",
    /** Custom endpoint base URL; only used by CUSTOM_OPENAI/CUSTOM_ANTHROPIC. */
    val apiBaseUrl: String = "",
    /**
     * Explicitly allow plaintext HTTP endpoints (for local models such as
     * Ollama or a trusted LAN relay). Off by default; the UI warns that prompts
     * and keys are unencrypted when it is on.
     */
    val allowInsecureHttp: Boolean = false,
    /**
     * Ask a custom OpenAI-compatible server to skip hidden reasoning tokens
     * (`reasoning_effort=none`). Useful for local reasoning models such as
     * qwen3 that otherwise spend the whole reply budget thinking.
     */
    val disableModelThinking: Boolean = false,
    /**
     * Offer a `web_search` tool to a custom OpenAI-compatible (local) model.
     * Off by default. Queries go to public, keyless search endpoints, so this
     * is an explicit per-device opt-in rather than part of cloud consent.
     */
    val localWebSearch: Boolean = false,
    val alwaysGrantedCapabilities: Set<String> = emptySet(),
    val integrationToggles: Map<String, Boolean> = emptyMap()
)

@Serializable
data class ConsentSnapshot(
    val capability: String,
    val scope: String,
    val grantedAt: Long
)

object RetentionOptions {
    val values = listOf(3, 36, 0)
    fun label(months: Int): String = when (months) {
        0 -> "Until I delete it"
        3 -> "After 3 months"
        36 -> "After 36 months"
        else -> "After $months months"
    }
}
