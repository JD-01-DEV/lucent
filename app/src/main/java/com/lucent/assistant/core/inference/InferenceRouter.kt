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

    data class Blocked(val message: String) : RoutingDecision
}

/**
 * Privacy-first routing policy, kept pure and testable.
 *
 * Invariants:
 *  1. Screen context and attachments never go to cloud in this build.
 *  2. Sensitive categories prefer an available on-device generative model; if
 *     unavailable, cloud requires an explicit per-request confirmation.
 *  3. Cloud is used only when enabled, configured, online, and acknowledged.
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
        localTask: LocalTask?
    ): RoutingDecision {
        val settings = settingsProvider()

        if (includeScreen) {
            return if (onDeviceGenerativeAvailable()) {
                RoutingDecision.Local("Screen content is processed on this device. It never goes to cloud.")
            } else {
                RoutingDecision.Local(
                    "Screen content stays on this device. A local structural summary is shown; no cloud model is used."
                )
            }
        }

        if (hasAttachment) {
            return RoutingDecision.Local(
                "Attachments remain in encrypted storage on this device. Cloud vision is disabled in this build."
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
            return RoutingDecision.CloudConsentRequired(
                categories = categories,
                disclosure = cloudDisclosure(target, categories)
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
        return RoutingDecision.Cloud(cloudDisclosure(target, categories))
    }

    private fun cloudDisclosure(target: CloudTarget, categories: Set<DataCategory>): String {
        val categoryText = categories.joinToString { it.label }.ifBlank { "no special categories" }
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
            ""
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
        return "This request ($categoryText) will be sent $transport to $destination for cloud processing." +
            directNote +
            searchNote +
            " Lucent does not train on your data; server-side retention and the model provider's terms apply. " +
            "Screen content, images and attachments are excluded. You can decline and nothing will be sent."
    }
}
