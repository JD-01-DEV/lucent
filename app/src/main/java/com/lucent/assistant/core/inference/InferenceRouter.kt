package com.lucent.assistant.core.inference

import com.lucent.assistant.core.model.DataCategory
import com.lucent.assistant.core.model.PrivacySettings

sealed interface RoutingDecision {
    data class Local(val reason: String, val task: LocalTask? = null) : RoutingDecision

    data class Cloud(val disclosure: String) : RoutingDecision

    data class CloudConsentRequired(
        val categories: Set<DataCategory>,
        val disclosure: String
    ) : RoutingDecision

    /**
     * The first cloud-bound request must stop for a dedicated disclosure naming
     * the destination, what is sent and the retention terms before any cloud
     * decision can send. After acknowledgement the request is routed again; a
     * sensitive request or a visual payload still gets its own per-request card.
     */
    data class CloudDisclosureRequired(
        val categories: Set<DataCategory>,
        val disclosure: CloudFirstUseDisclosure,
        /**
         * Non-null when the request is sensitive or carries a visual payload,
         * so the existing per-request approval card must still follow.
         */
        val perRequestDisclosure: String? = null
    ) : RoutingDecision

    data class Blocked(val message: String) : RoutingDecision
}

/**
 * Structured copy for the one-time first-request cloud disclosure. Pure data so
 * every surface shows the same destination, payload and retention statement and
 * tests can assert them without touching the UI.
 */
data class CloudFirstUseDisclosure(
    /** e.g. "your relay at relay.example.com" or "Google Gemini at ...". */
    val destination: String,
    /** "over TLS" or "over an unencrypted HTTP connection". */
    val transport: String,
    /** What cloud requests may send, including whether this request asks again. */
    val whatIsSent: String,
    /** Provider/relay retention and training statement. */
    val retention: String,
    /** Destination-specific key or relay note. */
    val destinationNote: String,
    /** True when a separate per-request approval card follows acknowledgement. */
    val requiresPerRequestConsent: Boolean
)

/** What kind of visual payload a request carries, for disclosure and routing. */
enum class VisionPayloadKind {
    SCREENSHOT,
    CAMERA_FRAME,
    IMAGE_ATTACHMENT
}

/**
 * Privacy-first routing policy, kept pure and testable.
 *
 * Invariants:
 *  1. Screen content, camera frames and attachments stay local by default.
 *     No on-device vision model is compiled in yet, so there is no silent
 *     local-vision downgrade. A visual payload may go to the configured cloud
 *     target only after an explicit per-request consent naming that payload;
 *     cloud assistance must be enabled, configured and online. There is no
 *     persistent opt-in for vision and hands-free auto-approval never applies
 *     to a visual payload.
 *  2. Sensitive text categories prefer an available on-device generative model;
 *     if unavailable, cloud requires an explicit per-request confirmation.
 *  3. Cloud is used only when enabled, configured, online, and after the
 *     one-time first-cloud disclosure has been explicitly acknowledged.
 *     Sensitive text and visual payloads still require a separate per-request
 *     approval after that acknowledgement.
 *  4. Local summarization/quiz tasks use the on-device extractive engine first.
 */
class InferenceRouter(
    private val settingsProvider: () -> PrivacySettings,
    private val onDeviceGenerativeAvailable: () -> Boolean,
    private val networkOnline: () -> Boolean
) {
    fun decide(
        prompt: String,
        categories: Set<DataCategory>,
        includeScreen: Boolean,
        hasAttachment: Boolean,
        localTask: LocalTask?,
        visionKind: VisionPayloadKind? = null
    ): RoutingDecision {
        val settings = settingsProvider()
        val kind = visionKind ?: when {
            includeScreen -> VisionPayloadKind.SCREENSHOT
            hasAttachment -> VisionPayloadKind.IMAGE_ATTACHMENT
            else -> null
        }

        if (kind != null) {
            val visionCategories = categories + when (kind) {
                VisionPayloadKind.SCREENSHOT -> DataCategory.SCREEN_CONTENT
                VisionPayloadKind.CAMERA_FRAME,
                VisionPayloadKind.IMAGE_ATTACHMENT -> DataCategory.IMAGE
            }
            if (!settings.cloudAssistantEnabled) {
                return RoutingDecision.Local(
                    visionLocalReason(kind, "Cloud assistance is off, so nothing was sent.")
                )
            }
            val target = resolveCloudTarget(settings)
                ?: return RoutingDecision.Local(
                    visionLocalReason(kind, "Cloud is not ready. ${cloudTargetProblem(settings)}")
                )
            if (!networkOnline()) {
                return RoutingDecision.Local(
                    visionLocalReason(kind, "The device is offline, so nothing was sent.")
                )
            }
            val perRequest = visionDisclosure(target, kind, visionCategories)
            if (!settings.firstCloudDisclosureAcknowledged) {
                return RoutingDecision.CloudDisclosureRequired(
                    categories = visionCategories,
                    disclosure = firstCloudDisclosure(
                        target = target,
                        visionKind = kind,
                        requiresPerRequestConsent = true
                    ),
                    perRequestDisclosure = perRequest
                )
            }
            return RoutingDecision.CloudConsentRequired(
                categories = visionCategories,
                disclosure = perRequest
            )
        }

        if (SensitivityClassifier.isSensitive(categories)) {
            if (onDeviceGenerativeAvailable()) {
                return RoutingDecision.Local("Sensitive request handled on-device by Gemini Nano.", localTask)
            }
            if (!settings.cloudAssistantEnabled) {
                return RoutingDecision.Blocked(
                    "This looks sensitive (${categories.joinToString { it.label }}). Cloud assistance is off and no on-device generative model is available, so nothing was sent."
                )
            }
            val target = resolveCloudTarget(settings)
                ?: return RoutingDecision.Blocked(
                    "This is sensitive, and cloud assistance is enabled but not ready. Nothing was sent. ${cloudTargetProblem(settings)}"
                )
            if (!networkOnline()) {
                return RoutingDecision.Blocked(
                    "This is sensitive and the device is offline. Nothing was sent; sensitive data was not queued."
                )
            }
            val perRequest = cloudDisclosure(target, categories)
            if (!settings.firstCloudDisclosureAcknowledged) {
                return RoutingDecision.CloudDisclosureRequired(
                    categories = categories,
                    disclosure = firstCloudDisclosure(
                        target = target,
                        visionKind = null,
                        requiresPerRequestConsent = true
                    ),
                    perRequestDisclosure = perRequest
                )
            }
            return RoutingDecision.CloudConsentRequired(
                categories = categories,
                disclosure = perRequest
            )
        }

        if (localTask != null) {
            return RoutingDecision.Local("Local content task: summary/quiz stays on-device.", localTask)
        }

        if (!settings.cloudAssistantEnabled) {
            return RoutingDecision.Local(
                "Cloud assistance is off. You are seeing the local demo behaviour; no request left this device."
            )
        }

        val target = resolveCloudTarget(settings)
            ?: return RoutingDecision.Blocked(cloudTargetProblem(settings))
        if (!networkOnline()) {
            return RoutingDecision.Blocked("You are offline. This request was not queued for cloud processing.")
        }
        if (!settings.firstCloudDisclosureAcknowledged) {
            return RoutingDecision.CloudDisclosureRequired(
                categories = categories,
                disclosure = firstCloudDisclosure(
                    target = target,
                    visionKind = null,
                    requiresPerRequestConsent = false
                )
            )
        }
        return RoutingDecision.Cloud(cloudDisclosure(target, categories))
    }

    private fun visionLocalReason(kind: VisionPayloadKind, reason: String): String = when (kind) {
        VisionPayloadKind.SCREENSHOT -> "Screen content stays on this device. $reason"
        VisionPayloadKind.CAMERA_FRAME -> "The camera frame stays on this device and is discarded. $reason"
        VisionPayloadKind.IMAGE_ATTACHMENT -> "This image stays in encrypted storage on this device. $reason"
    }

    private data class CloudTargetCopy(
        val destination: String,
        val transport: String,
        val directNote: String,
        val searchNote: String
    )

    private fun targetCopy(target: CloudTarget): CloudTargetCopy {
        val baseUrl = when (target) {
            is CloudTarget.Relay -> target.baseUrl
            is CloudTarget.Direct -> target.baseUrl
        }
        val transport = if (baseUrl.startsWith("http://")) {
            "over an unencrypted HTTP connection"
        } else {
            "over TLS"
        }
        val destination = when (target) {
            is CloudTarget.Relay -> "your relay at ${target.host}"
            is CloudTarget.Direct -> "${target.provider.spec.label} at ${target.host}"
        }
        val settings = settingsProvider()
        val directNote = if (target is CloudTarget.Direct) {
            if (target.provider.spec.custom && settings.apiKey.isBlank()) {
                " No API key is used for this endpoint."
            } else {
                " The provider key is stored encrypted on this device and is sent only to this provider."
            }
        } else {
            " The relay access token is stored encrypted on this device and is sent only to your relay."
        }
        val searchNote = if (
            target is CloudTarget.Direct &&
            target.provider.spec.custom &&
            settings.localWebSearch
        ) {
            " The model may request a web search; those queries go directly from this device to Wikipedia and Google News over TLS, not through the model endpoint."
        } else {
            ""
        }
        return CloudTargetCopy(
            destination = destination,
            transport = transport,
            directNote = directNote,
            searchNote = searchNote
        )
    }

    private fun firstCloudDisclosure(
        target: CloudTarget,
        visionKind: VisionPayloadKind?,
        requiresPerRequestConsent: Boolean
    ): CloudFirstUseDisclosure {
        val copy = targetCopy(target)
        val whatIsSent = when {
            visionKind != null -> {
                val payload = when (visionKind) {
                    VisionPayloadKind.SCREENSHOT -> "one screenshot"
                    VisionPayloadKind.CAMERA_FRAME -> "one camera frame"
                    VisionPayloadKind.IMAGE_ATTACHMENT -> "one attached image"
                }
                "This visual request would send your prompt plus $payload to the cloud. " +
                    "Acknowledging only continues to a separate one-time visual approval card; " +
                    "no image or screen data is sent by tapping Acknowledge."
            }

            requiresPerRequestConsent ->
                "This sensitive request would send only your prompt and recent cloud-safe chat context " +
                    "(local-only turns, screen content, images and attachments are excluded). " +
                    "A separate one-time approval card still follows; nothing is sent by tapping Acknowledge."

            else ->
                "This request sends your prompt and recent cloud-safe chat context. " +
                    "Local-only turns, screen content, camera frames, images and attachments are excluded " +
                    "from general cloud requests; sensitive topics and visual requests always stop for a " +
                    "separate one-time approval card."
        }
        return CloudFirstUseDisclosure(
            destination = copy.destination,
            transport = copy.transport,
            whatIsSent = whatIsSent,
            retention = "Lucent does not train on your data. Server-side retention and the model provider's terms apply.",
            destinationNote = (copy.directNote + copy.searchNote).trim(),
            requiresPerRequestConsent = requiresPerRequestConsent
        )
    }

    private fun cloudDisclosure(target: CloudTarget, categories: Set<DataCategory>): String {
        val categoryText = categories.joinToString { it.label }.ifBlank { "no special categories" }
        val copy = targetCopy(target)
        return "This request ($categoryText) will be sent ${copy.transport} to ${copy.destination} for cloud processing." +
            copy.directNote +
            copy.searchNote +
            " Lucent does not train on your data; server-side retention and the model provider's terms apply. " +
            "Screen content, images and attachments are excluded. You can decline and nothing will be sent."
    }

    private fun visionDisclosure(
        target: CloudTarget,
        kind: VisionPayloadKind,
        categories: Set<DataCategory>
    ): String {
        val copy = targetCopy(target)
        val categoryText = categories.joinToString { it.label }
        val (what, retention) = when (kind) {
            VisionPayloadKind.SCREENSHOT -> (
                "This request includes a screenshot of your screen plus a bounded text snapshot of visible interface elements" +
                    " (screen content: $categoryText)"
                ) to
                " The screenshot is held in memory only for this request, not saved to chat history and not added to future cloud context."
            VisionPayloadKind.CAMERA_FRAME -> (
                "This request includes one camera frame captured on demand" +
                    " (image: $categoryText)"
                ) to
                " The frame is held in memory only for this request, not saved to chat history and not added to future cloud context."
            VisionPayloadKind.IMAGE_ATTACHMENT -> (
                "This request includes the image you attached, read from encrypted storage" +
                    " (image: $categoryText)"
                ) to
                " The image is sent only for this request and is not added to future cloud context."
        }
        return "$what. It will be sent ${copy.transport} to ${copy.destination} for one-time visual analysis." +
            copy.directNote +
            retention +
            " Lucent does not train on your data; server-side retention and the model provider's terms apply. " +
            "You can decline and nothing will be sent."
    }
}
