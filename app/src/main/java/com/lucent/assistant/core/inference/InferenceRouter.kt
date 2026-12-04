package com.lucent.assistant.core.inference

import com.lucent.assistant.core.model.DataCategory
import com.lucent.assistant.core.model.PrivacySettings
import com.lucent.assistant.core.privacy.RelayUrlPolicy
import java.net.URI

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
            val relay = settings.relayBaseUrl
            val relayReady = relay.isNotBlank() && RelayUrlPolicy.normalizeBase(relay).isSuccess
            if (!settings.cloudAssistantEnabled) {
                return RoutingDecision.Blocked(
                    "This looks sensitive (${categories.joinToString { it.label }}). Cloud assistance is off and no on-device generative model is available, so nothing was sent."
                )
            }
            if (!relayReady) {
                return RoutingDecision.Blocked(
                    "This is sensitive, and cloud assistance is enabled but no valid relay is configured. Nothing was sent. Add an HTTPS relay in Settings or turn cloud off."
                )
            }
            if (!networkOnline()) {
                return RoutingDecision.Blocked(
                    "This is sensitive and the device is offline. Nothing was sent; sensitive data was not queued."
                )
            }
            return RoutingDecision.CloudConsentRequired(
                categories = categories,
                disclosure = cloudDisclosure(settings, categories)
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

        if (settings.relayBaseUrl.isBlank() || RelayUrlPolicy.normalizeBase(settings.relayBaseUrl).isFailure) {
            return RoutingDecision.Blocked(
                "Cloud assistance is on, but no valid relay URL is configured. Add an HTTPS relay in Settings."
            )
        }
        if (!networkOnline()) {
            return RoutingDecision.Blocked("You are offline. This request was not queued for cloud processing.")
        }
        return RoutingDecision.Cloud(cloudDisclosure(settings, categories))
    }

    private fun cloudDisclosure(settings: PrivacySettings, categories: Set<DataCategory>): String {
        val host = runCatching { URI(settings.relayBaseUrl).host }.getOrNull() ?: "your relay"
        val categoryText = categories.joinToString { it.label }.ifBlank { "no special categories" }
        return "This request ($categoryText) will be sent over TLS to $host for cloud processing. " +
            "It is not used for training. Screen content, images and attachments are excluded. " +
            "You can decline and nothing will be sent."
    }
}
