package com.lucent.assistant.core.inference

import com.lucent.assistant.BuildConfig
import com.lucent.assistant.core.model.CloudProvider
import com.lucent.assistant.core.model.PrivacySettings
import com.lucent.assistant.core.privacy.RelayUrlPolicy
import java.net.URI

/** Wire protocol, not the upstream brand. */
enum class CloudProtocol {
    RELAY,
    OPENAI,
    ANTHROPIC,
    GEMINI
}

data class CloudProviderSpec(
    val provider: CloudProvider,
    val label: String,
    val protocol: CloudProtocol,
    val defaultModel: String,
    val defaultBaseUrl: String,
    val requiresBaseUrl: Boolean = false,
    val custom: Boolean = false
) {
    val host: String
        get() = runCatching { URI(defaultBaseUrl).host }.getOrNull().orEmpty()
}

val CloudProvider.spec: CloudProviderSpec
    get() = CloudProviders.spec(this)

object CloudProviders {
    private val values = listOf(
        CloudProviderSpec(
            provider = CloudProvider.RELAY,
            label = "Self-hosted relay",
            protocol = CloudProtocol.RELAY,
            defaultModel = "",
            defaultBaseUrl = ""
        ),
        CloudProviderSpec(
            provider = CloudProvider.OPENROUTER,
            label = "OpenRouter",
            protocol = CloudProtocol.OPENAI,
            // A free router that keeps testing free unless the user replaces it.
            defaultModel = "openrouter/free",
            defaultBaseUrl = "https://openrouter.ai/api/v1"
        ),
        CloudProviderSpec(
            provider = CloudProvider.GOOGLE_GEMINI,
            label = "Google Gemini",
            protocol = CloudProtocol.GEMINI,
            // Device-verified free-tier model; Gemini 4 Hydrogen can be
            // entered manually when its capacity is available.
            defaultModel = "gemini-3.5-flash-lite",
            defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta"
        ),
        CloudProviderSpec(
            provider = CloudProvider.OPENAI,
            label = "OpenAI",
            protocol = CloudProtocol.OPENAI,
            defaultModel = "gpt-4o-mini",
            defaultBaseUrl = "https://api.openai.com/v1"
        ),
        CloudProviderSpec(
            provider = CloudProvider.ANTHROPIC,
            label = "Anthropic Claude",
            protocol = CloudProtocol.ANTHROPIC,
            defaultModel = "claude-haiku-4-5",
            defaultBaseUrl = "https://api.anthropic.com/v1"
        ),
        CloudProviderSpec(
            provider = CloudProvider.CUSTOM_OPENAI,
            label = "Custom OpenAI-compatible",
            protocol = CloudProtocol.OPENAI,
            defaultModel = "",
            defaultBaseUrl = "",
            requiresBaseUrl = true,
            custom = true
        ),
        CloudProviderSpec(
            provider = CloudProvider.CUSTOM_ANTHROPIC,
            label = "Custom Claude-compatible",
            protocol = CloudProtocol.ANTHROPIC,
            defaultModel = "",
            defaultBaseUrl = "",
            requiresBaseUrl = true,
            custom = true
        )
    )

    private val byProvider = values.associateBy { it.provider }

    fun spec(provider: CloudProvider): CloudProviderSpec = byProvider.getValue(provider)

    fun all(): List<CloudProviderSpec> = values
}

/** HTTPS-only endpoint policy. Debug loopback HTTP exists for local testing only. */
object ApiUrlPolicy {
    fun normalizeBase(input: String): Result<String> {
        val trimmed = input.trim().trimEnd('/')
        if (trimmed.isBlank()) {
            return Result.failure(IllegalArgumentException("API base URL is empty."))
        }
        val uri = runCatching { URI(trimmed) }
            .getOrElse { return Result.failure(IllegalArgumentException("API base URL is invalid.", it)) }
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        if (scheme != "https") {
            val localDebug = BuildConfig.DEBUG &&
                (host == "localhost" || host == "127.0.0.1" || host == "10.0.2.2")
            if (!(scheme == "http" && localDebug)) {
                return Result.failure(IllegalArgumentException("API base URL must use HTTPS."))
            }
        }
        if (host.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("API host is missing."))
        }
        if (!uri.userInfo.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Do not put credentials in the API base URL."))
        }
        if (!uri.query.isNullOrBlank() || !uri.fragment.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("API base URL must not contain a query or fragment."))
        }
        return Result.success(trimmed)
    }
}

sealed interface CloudTarget {
    val host: String

    data class Relay(val baseUrl: String) : CloudTarget {
        override val host: String
            get() = runCatching { URI(baseUrl).host }.getOrNull() ?: "relay"
    }

    data class Direct(
        val provider: CloudProvider,
        val baseUrl: String,
        val model: String
    ) : CloudTarget {
        override val host: String
            get() = runCatching { URI(baseUrl).host }.getOrNull() ?: provider.spec.label
    }
}

/**
 * Resolves the configured cloud destination without touching the API key. This
 * is intentionally pure so routing behavior stays unit-testable.
 */
fun resolveCloudTarget(settings: PrivacySettings): CloudTarget? {
    val provider = settings.cloudProvider
    if (provider == CloudProvider.RELAY) {
        val base = RelayUrlPolicy.normalizeBase(settings.relayBaseUrl).getOrNull() ?: return null
        return CloudTarget.Relay(base)
    }

    if (settings.apiKey.isBlank()) return null
    val spec = provider.spec
    val base = if (spec.requiresBaseUrl) {
        ApiUrlPolicy.normalizeBase(settings.apiBaseUrl).getOrNull() ?: return null
    } else {
        spec.defaultBaseUrl
    }
    if (base.isBlank()) return null
    val model = settings.apiModel.trim().ifBlank { spec.defaultModel }
    if (model.isBlank()) return null
    return CloudTarget.Direct(provider, base, model)
}

/** Human-readable reason cloud is unavailable, used by the router. */
fun cloudTargetProblem(settings: PrivacySettings): String {
    val provider = settings.cloudProvider
    if (provider == CloudProvider.RELAY) {
        if (settings.relayBaseUrl.isBlank()) {
            return "Cloud assistance is on, but no relay is configured. Add an HTTPS relay in Settings or choose a direct API provider."
        }
        if (RelayUrlPolicy.normalizeBase(settings.relayBaseUrl).isFailure) {
            return "Cloud assistance is on, but the relay URL is invalid. Fix it in Settings."
        }
        return "Cloud assistance is not ready."
    }

    if (settings.apiKey.isBlank()) {
        return "Cloud assistance is on and ${provider.spec.label} is selected, but no API key is saved. Add one in Settings or switch to the relay."
    }
    if (provider.spec.requiresBaseUrl) {
        if (settings.apiBaseUrl.isBlank()) {
            return "Add the ${provider.spec.label} base URL in Settings. It must use HTTPS."
        }
        if (ApiUrlPolicy.normalizeBase(settings.apiBaseUrl).isFailure) {
            return "The custom API base URL is invalid. It must use HTTPS."
        }
    }
    val model = settings.apiModel.trim().ifBlank { provider.spec.defaultModel }
    if (model.isBlank()) {
        return "Add a model ID for ${provider.spec.label} in Settings."
    }
    return "Cloud assistance is not ready."
}

fun PrivacySettings.hasDirectApi(): Boolean =
    cloudProvider != CloudProvider.RELAY && !apiKey.isBlank()
