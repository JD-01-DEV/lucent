package com.lucent.assistant.core.inference

import com.lucent.assistant.BuildConfig
import com.lucent.assistant.core.model.CloudProvider
import com.lucent.assistant.core.model.PrivacySettings
import com.lucent.assistant.core.model.Secret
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

/** One selectable model in the Settings picker. */
data class ModelOption(
    val id: String,
    val label: String,
    val note: String? = null
)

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
            // Cost-efficient current model. GPT-5/6 use reasoning fields rather
            // than sampling fields; the gateway handles that split.
            defaultModel = "gpt-6-luna",
            defaultBaseUrl = "https://api.openai.com/v1"
        ),
        CloudProviderSpec(
            provider = CloudProvider.ANTHROPIC,
            label = "Anthropic Claude",
            protocol = CloudProtocol.ANTHROPIC,
            defaultModel = "claude-haiku-5-5",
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

    /**
     * Curated chat models shown in Settings. The provider docs move quickly, so
     * the saved model is always preserved by [modelChoicesFor] even when it is
     * no longer in this list. Custom endpoints keep manual model entry because
     * their catalog is provider-defined.
     */
    private val models = mapOf(
        CloudProvider.OPENROUTER to listOf(
            ModelOption("openrouter/free", "Free Models Router", "Automatically picks an available free model"),
            ModelOption("nvidia/nemotron-3-ultra-550b-a55b:free", "Nemotron 3 Ultra (free)", "1M context · strongest free model"),
            ModelOption("nvidia/nemotron-3.5-super-vl:free", "Nemotron 3.5 Super VL (free)", "1M context · multimodal"),
            ModelOption("nvidia/nemotron-3.5-lightning:free", "Nemotron 3.5 Lightning (free)", "1M context · low latency"),
            ModelOption("z-ai/glm-5.3:free", "GLM 5.3 (free)", "1M context · strong general model"),
            ModelOption("google/gemma-4-31b-it:free", "Gemma 4 31B (free)", "262K context · multimodal"),
            ModelOption("google/gemma-4-26b-a4b-it:free", "Gemma 4 26B A4B (free)", "262K context · compact"),
            ModelOption("recursive/flint-v1.1:free", "Flint 1.1 (free)", "262K context"),
            ModelOption("liquid/lfm-3-1.7b:free", "LFM3 1.7B (free)", "262K context · compact")
        ),
        CloudProvider.GOOGLE_GEMINI to listOf(
            ModelOption("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite", "Fast, low-cost default"),
            ModelOption("gemini-4-carbon", "Gemini 4 Carbon", "Most capable"),
            ModelOption("gemini-4-neon", "Gemini 4 Neon", "Fast frontier"),
            ModelOption("gemini-4-hydrogen", "Gemini 4 Hydrogen", "Everyday"),
            ModelOption("gemini-3.8-flash", "Gemini 3.8 Flash", "Stable previous generation"),
            ModelOption("gemini-3.6-flash", "Gemini 3.6 Flash", "Stable"),
            ModelOption("gemini-3.1-flash-lite", "Gemini 3.1 Flash-Lite", "Budget"),
            ModelOption("gemini-2.5-flash-lite", "Gemini 2.5 Flash-Lite", "Legacy")
        ),
        CloudProvider.OPENAI to listOf(
            ModelOption("gpt-6-luna", "GPT-6 Luna", "Most efficient · default"),
            ModelOption("gpt-6.2-sol", "GPT-6.2 Sol", "Everyday flagship"),
            ModelOption("gpt-6.2-astra", "GPT-6.2 Astra", "Most capable"),
            ModelOption("gpt-6.1-terra", "GPT-6.1 Terra", "Fast · visual reasoning"),
            ModelOption("gpt-6.1-sol", "GPT-6.1 Sol", "Near-Astra"),
            ModelOption("gpt-6-sol", "GPT-6 Sol", "Agentic workflows"),
            ModelOption("gpt-6-astra", "GPT-6 Astra", "Complex reasoning"),
            ModelOption("gpt-5.6-sol", "GPT-5.6 Sol", "Previous flagship"),
            ModelOption("gpt-5.4-mini", "GPT-5.4 mini", "Lower cost"),
            ModelOption("gpt-5.4", "GPT-5.4", "Affordable")
        ),
        CloudProvider.ANTHROPIC to listOf(
            ModelOption("claude-haiku-5-5", "Claude Haiku 5.5", "Fastest, low-cost default"),
            ModelOption("claude-sonnet-5-5", "Claude Sonnet 5.5", "Speed and intelligence"),
            ModelOption("claude-opus-5-5", "Claude Opus 5.5", "Recommended for most work"),
            ModelOption("claude-fable-5-2", "Claude Fable 5.2", "Demanding reasoning"),
            ModelOption("claude-opus-4-8", "Claude Opus 4.8", "Previous generation"),
            ModelOption("claude-sonnet-5", "Claude Sonnet 5", "Previous generation"),
            ModelOption("claude-haiku-4-5", "Claude Haiku 4.5", "Legacy")
        )
    )

    fun modelsFor(provider: CloudProvider): List<ModelOption> = models[provider].orEmpty()

    /** Adds an unknown saved model so an upgrade never silently changes it. */
    fun modelChoicesFor(provider: CloudProvider, savedModel: String): List<ModelOption> {
        val catalog = modelsFor(provider)
        val saved = savedModel.trim()
        if (saved.isBlank() || catalog.any { it.id == saved }) return catalog
        return listOf(ModelOption(saved, saved, "Saved current model")) + catalog
    }
}

/**
 * Shared relay access token policy. Must stay in sync with `relay/server.mjs`,
 * which refuses to start without a 32-512 character visible-ASCII token.
 * Tokens travel only in the Authorization header and are encrypted at rest.
 */
object RelayAuthTokenPolicy {
    const val MIN_LENGTH = 32
    const val MAX_LENGTH = 512
    private val pattern = Regex("^[\\x21-\\x7E]{32,512}$")

    fun validate(input: String): Result<String> {
        val token = input.trim()
        if (token.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter the relay access token."))
        }
        if (token.length !in MIN_LENGTH..MAX_LENGTH || !pattern.matches(token)) {
            return Result.failure(
                IllegalArgumentException(
                    "Relay access token must be $MIN_LENGTH–$MAX_LENGTH visible characters with no spaces."
                )
            )
        }
        return Result.success(token)
    }
}

/**
 * Endpoint policy. HTTPS is the default; plaintext HTTP is accepted only for
 * debug loopback hosts or when the user explicitly allows insecure HTTP for a
 * trusted local endpoint.
 */
object ApiUrlPolicy {
    fun normalizeBase(input: String, allowInsecureHttp: Boolean = false): Result<String> {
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
            if (!(scheme == "http" && (localDebug || allowInsecureHttp))) {
                return Result.failure(
                    IllegalArgumentException(
                        "API base URL must use HTTPS. Turn on \"Allow insecure HTTP\" in Cloud AI settings for a trusted local endpoint."
                    )
                )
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
        // OpenAI-compatible servers (Ollama, LM Studio, vLLM) conventionally
        // serve under /v1. A bare origin such as http://host:11434 is the most
        // common input mistake, so treat it as the /v1 root. An explicit path
        // is always respected.
        val path = uri.path.orEmpty().trimEnd('/')
        if (path.isBlank()) {
            return Result.success("$trimmed/v1")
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
 * Settings after the user picks a different transport. The previous key is
 * always cleared so it can never be carried to another provider, and custom
 * endpoints get their conventional default base URL. Selecting the already
 * active provider is a no-op.
 */
fun settingsAfterProviderSwitch(
    current: PrivacySettings,
    provider: CloudProvider
): PrivacySettings {
    if (provider == current.cloudProvider) return current
    val spec = provider.spec
    return current.copy(
        cloudProvider = provider,
        apiKey = Secret(),
        // Credentials never travel across a provider switch; re-enter the
        // relay token when returning to relay mode.
        relayAuthToken = Secret(),
        apiModel = spec.defaultModel,
        apiBaseUrl = if (spec.custom) {
            if (provider == CloudProvider.CUSTOM_ANTHROPIC) {
                "https://api.anthropic.com/v1"
            } else {
                "https://api.openai.com/v1"
            }
        } else {
            ""
        }
    )
}

/**
 * Resolves the configured cloud destination without touching the API key. This
 * is intentionally pure so routing behavior stays unit-testable.
 */
fun resolveCloudTarget(settings: PrivacySettings): CloudTarget? {
    val provider = settings.cloudProvider
    if (provider == CloudProvider.RELAY) {
        val base = RelayUrlPolicy.normalizeBase(
            settings.relayBaseUrl,
            allowInsecureHttp = settings.allowInsecureHttp
        ).getOrNull() ?: return null
        if (RelayAuthTokenPolicy.validate(settings.relayAuthToken.value).isFailure) return null
        return CloudTarget.Relay(base)
    }

    if (settings.apiKey.isBlank() && !provider.spec.custom) return null
    val spec = provider.spec
    val base = if (spec.requiresBaseUrl) {
        ApiUrlPolicy.normalizeBase(
            settings.apiBaseUrl,
            allowInsecureHttp = settings.allowInsecureHttp
        ).getOrNull() ?: return null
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
        if (RelayUrlPolicy.normalizeBase(
                settings.relayBaseUrl,
                allowInsecureHttp = settings.allowInsecureHttp
            ).isFailure
        ) {
            return "Cloud assistance is on, but the relay URL is invalid. Fix it in Settings."
        }
        if (settings.relayAuthToken.isBlank()) {
            return "Cloud assistance is on, but the relay access token is missing. Add it in Settings → Cloud AI."
        }
        if (RelayAuthTokenPolicy.validate(settings.relayAuthToken.value).isFailure) {
            return "Cloud assistance is on, but the relay access token is invalid. Replace it in Settings → Cloud AI."
        }
        return "Cloud assistance is not ready."
    }

    if (settings.apiKey.isBlank() && !provider.spec.custom) {
        return "Cloud assistance is on and ${provider.spec.label} is selected, but no API key is saved. Add one in Settings or switch to the relay."
    }
    if (provider.spec.requiresBaseUrl) {
        if (settings.apiBaseUrl.isBlank()) {
            return "Add the ${provider.spec.label} base URL in Settings. It must use HTTPS unless insecure HTTP is allowed."
        }
        if (ApiUrlPolicy.normalizeBase(
                settings.apiBaseUrl,
                allowInsecureHttp = settings.allowInsecureHttp
            ).isFailure
        ) {
            return "The custom API base URL is invalid. It must use HTTPS unless insecure HTTP is allowed."
        }
    }
    val model = settings.apiModel.trim().ifBlank { provider.spec.defaultModel }
    if (model.isBlank()) {
        return "Add a model ID for ${provider.spec.label} in Settings."
    }
    return "Cloud assistance is not ready."
}

fun PrivacySettings.hasDirectApi(): Boolean =
    cloudProvider != CloudProvider.RELAY && (!apiKey.isBlank() || cloudProvider.spec.custom)
