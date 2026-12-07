package com.lucent.assistant.core.inference

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.lucent.assistant.BuildConfig
import com.lucent.assistant.core.model.CloudProvider
import com.lucent.assistant.core.model.DataCategory
import com.lucent.assistant.core.model.PrivacySettings
import com.lucent.assistant.core.privacy.RelayUrlPolicy
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

class NetworkMonitor(context: Context) {
    private val manager = context.applicationContext
        .getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    fun isOnline(): Boolean {
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}

@Serializable
private data class WireMessage(val role: String, val text: String)

@Serializable
private data class ChatRequest(
    val messages: List<WireMessage>,
    val categories: List<String>,
    val client: String = "lucent-android/${BuildConfig.VERSION_NAME}"
)

@Serializable
private data class ChatResponse(
    val text: String? = null,
    val model: String? = null,
    val mock: Boolean = false,
    val error: String? = null
)

data class CloudMessage(val role: String, val text: String)

sealed interface CloudResult {
    data class Success(
        val text: String,
        val model: String?,
        val mock: Boolean,
        val providerLabel: String? = null
    ) : CloudResult

    data class Failure(val userMessage: String) : CloudResult
}

/**
 * Sends a conversation to the self-hosted relay. The relay keeps the upstream
 * model key server-side. Request and response bodies are never logged.
 */
class RelayCloudGateway(private val client: OkHttpClient = defaultCloudHttpClient()) {

    suspend fun complete(
        relayBase: String,
        messages: List<CloudMessage>,
        categories: Set<DataCategory>
    ): CloudResult {
        val endpoint = runCatching { RelayUrlPolicy.chatEndpoint(relayBase) }.getOrElse {
            return CloudResult.Failure("Cloud relay is not configured correctly.")
        }
        if (messages.isEmpty()) return CloudResult.Failure("There is nothing to send yet.")
        val payload = ChatRequest(
            messages = messages.takeLast(16).map { WireMessage(it.role, it.text.take(8_000)) },
            categories = categories.map { it.name }
        )
        val body = JSON.encodeToString(ChatRequest.serializer(), payload)
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url(endpoint)
            .header("Accept", "application/json")
            .header("User-Agent", "Lucent-Android/${BuildConfig.VERSION_NAME}")
            .post(body)
            .build()

        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(request)
            continuation.invokeOnCancellation { runCatching { call.cancel() } }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resume(
                            CloudResult.Failure("Could not reach the cloud relay. Nothing was saved on this device.")
                        )
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (!continuation.isActive) return
                        if (!res.isSuccessful) {
                            continuation.resume(
                                CloudResult.Failure(
                                    "The relay declined the request (HTTP ${res.code}). Nothing was retried automatically."
                                )
                            )
                            return
                        }
                        val bodyText = runCatching { res.body?.string() }.getOrNull()
                        if (bodyText == null || bodyText.length > MAX_RESPONSE_CHARS) {
                            continuation.resume(CloudResult.Failure("The relay returned an invalid response."))
                            return
                        }
                        val parsed = runCatching {
                            JSON.decodeFromString(ChatResponse.serializer(), bodyText)
                        }.getOrNull()
                        val text = parsed?.text?.trim()
                        if (parsed?.error != null || text.isNullOrBlank()) {
                            continuation.resume(
                                CloudResult.Failure(parsed?.error ?: "The relay returned an empty response.")
                            )
                        } else {
                            continuation.resume(
                                CloudResult.Success(text = text, model = parsed.model, mock = parsed.mock)
                            )
                        }
                    }
                }
            })
        }
    }
}

/** Encrypted on-device key plus endpoint configuration for a direct provider. */
data class DirectApiRequest(
    val provider: CloudProvider,
    val baseUrl: String,
    val model: String,
    val apiKey: String
) {
    override fun toString(): String =
        "DirectApiRequest(provider=$provider, model=$model, apiKey=redacted)"
}

internal data class ProviderHttpRequest(
    val url: String,
    val headers: Map<String, String>,
    val body: String,
    val providerLabel: String
)

internal data class ProviderReply(val text: String, val model: String?)

/**
 * Direct HTTPS providers. The key is sent only in the provider's auth header,
 * never in a URL or log. This path is opt-in and only exists because the user
 * explicitly chose to store a key on this device.
 */
class DirectApiCloudGateway(private val client: OkHttpClient = defaultCloudHttpClient()) {

    suspend fun complete(
        request: DirectApiRequest,
        messages: List<CloudMessage>
    ): CloudResult {
        if (request.apiKey.isBlank()) {
            return CloudResult.Failure("No API key is saved for ${request.provider.spec.label}. Add one in Settings.")
        }
        if (messages.isEmpty()) return CloudResult.Failure("There is nothing to send yet.")
        val http = buildProviderRequest(request, messages).getOrElse {
            return CloudResult.Failure(it.message ?: "The provider request could not be built.")
        }
        val body = http.body.toRequestBody("application/json; charset=utf-8".toMediaType())
        val builder = Request.Builder()
            .url(http.url)
            .header("Accept", "application/json")
            .header("User-Agent", "Lucent-Android/${BuildConfig.VERSION_NAME}")
            .post(body)
        http.headers.forEach { (name, value) -> builder.header(name, value) }
        val okhttpRequest = builder.build()

        return suspendCancellableCoroutine { continuation ->
            val call = client.newCall(okhttpRequest)
            continuation.invokeOnCancellation { runCatching { call.cancel() } }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resume(
                            CloudResult.Failure(
                                "Could not reach ${http.providerLabel}. Check your connection and API key. Nothing was retried."
                            )
                        )
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { res ->
                        if (!continuation.isActive) return
                        val bodyText = runCatching { res.body?.string() }.getOrNull()
                        if (!res.isSuccessful) {
                            val detail = providerErrorDetail(bodyText, request.apiKey)
                            continuation.resume(
                                CloudResult.Failure(
                                    buildString {
                                        append("${http.providerLabel} declined the request (HTTP ${res.code}).")
                                        if (detail != null) append(" $detail")
                                        append(" Nothing was retried.")
                                    }
                                )
                            )
                            return
                        }
                        if (bodyText == null || bodyText.length > MAX_RESPONSE_CHARS) {
                            continuation.resume(
                                CloudResult.Failure("${http.providerLabel} returned an invalid response.")
                            )
                            return
                        }
                        val parsed = runCatching {
                            parseProviderResponse(request.provider, bodyText)
                        }.getOrNull()
                        val text = parsed?.text?.trim()
                        if (text.isNullOrBlank()) {
                            continuation.resume(
                                CloudResult.Failure(
                                    "${http.providerLabel} returned no text (possibly blocked by a safety filter)."
                                )
                            )
                        } else {
                            continuation.resume(
                                CloudResult.Success(
                                    text = text,
                                    model = parsed.model ?: request.model,
                                    mock = false,
                                    providerLabel = http.providerLabel
                                )
                            )
                        }
                    }
                }
            })
        }
    }
}

/**
 * Chooses the relay or a direct provider from the encrypted settings. The
 * orchestrator only sees this facade, so routing cannot silently fall back from
 * one transport to another.
 */
class CloudGateway(
    private val relay: RelayCloudGateway = RelayCloudGateway(),
    private val direct: DirectApiCloudGateway = DirectApiCloudGateway()
) {
    suspend fun complete(
        settings: PrivacySettings,
        messages: List<CloudMessage>,
        categories: Set<DataCategory>
    ): CloudResult {
        // Defense in depth: routing already gates this, but the transport also
        // refuses to send anything while the global cloud switch is off.
        if (!settings.cloudAssistantEnabled) {
            return CloudResult.Failure(
                "Cloud assistance is off. Nothing was sent; turn it on in Privacy Hub first."
            )
        }
        val target = resolveCloudTarget(settings)
            ?: return CloudResult.Failure(cloudTargetProblem(settings))
        return when (target) {
            is CloudTarget.Relay -> relay.complete(target.baseUrl, messages, categories)
            is CloudTarget.Direct -> direct.complete(
                DirectApiRequest(
                    provider = target.provider,
                    baseUrl = target.baseUrl,
                    model = target.model,
                    apiKey = settings.apiKey.value
                ),
                messages
            )
        }
    }
}

private const val MAX_RESPONSE_CHARS = 512_000
private const val MAX_MESSAGES = 16
private const val MAX_MESSAGE_CHARS = 8_000
private const val MAX_OUTPUT_TOKENS = 1_400
private const val OPENAI_REASONING_MAX_OUTPUT_TOKENS = 4_096
private const val GEMINI_MAX_OUTPUT_TOKENS = 4_096
private const val ANTHROPIC_VERSION = "2026-10-21"

private val SYSTEM_PROMPT = listOf(
    "You are Lucent, a privacy-first assistant.",
    "The user explicitly opted in to this cloud request.",
    "Do not claim access to data you were not given.",
    "Screen content, images and attachments are not included.",
    "Be concise, practical and transparent when uncertain.",
    "Do not ask for or expose secrets, credentials, or personal identifiers."
).joinToString(" ")

/** Pure request construction, kept internal so it can be unit-tested offline. */
internal fun buildProviderRequest(
    request: DirectApiRequest,
    messages: List<CloudMessage>
): Result<ProviderHttpRequest> {
    if (request.apiKey.isBlank()) {
        return Result.failure(IllegalArgumentException("API key is empty."))
    }
    val spec = request.provider.spec
    if (spec.protocol == CloudProtocol.RELAY) {
        return Result.failure(IllegalArgumentException("Relay is not a direct API provider."))
    }
    val base = request.baseUrl.trim().trimEnd('/')
    if (base.isBlank()) {
        return Result.failure(IllegalArgumentException("API base URL is empty."))
    }
    val safeMessages = messages
        .filter { it.text.isNotBlank() }
        .takeLast(MAX_MESSAGES)
        .map { CloudMessage(it.role, it.text.take(MAX_MESSAGE_CHARS)) }
    if (safeMessages.isEmpty()) {
        return Result.failure(IllegalArgumentException("There is nothing to send yet."))
    }
    val headers = mutableMapOf(
        "Accept" to "application/json",
        "Content-Type" to "application/json"
    )
    val url: String
    val payload: JsonObject
    when (spec.protocol) {
        CloudProtocol.OPENAI -> {
            url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
            headers["Authorization"] = "Bearer ${request.apiKey}"
            if (request.provider == CloudProvider.OPENROUTER) {
                headers["X-Title"] = "Lucent"
            }
            payload = openAiPayload(request.provider, request.model, safeMessages)
        }

        CloudProtocol.ANTHROPIC -> {
            url = if (base.endsWith("/messages")) base else "$base/messages"
            headers["x-api-key"] = request.apiKey
            headers["anthropic-version"] = ANTHROPIC_VERSION
            payload = anthropicPayload(request.model, safeMessages)
        }

        CloudProtocol.GEMINI -> {
            val encodedModel = URLEncoder.encode(request.model, StandardCharsets.UTF_8.name())
                .replace("+", "%20")
            url = "$base/models/$encodedModel:generateContent"
            headers["x-goog-api-key"] = request.apiKey
            payload = geminiPayload(request.model, safeMessages)
        }

        CloudProtocol.RELAY -> return Result.failure(IllegalArgumentException("Relay is not a direct API provider."))
    }
    return Result.success(
        ProviderHttpRequest(
            url = url,
            headers = headers,
            body = payload.toString(),
            providerLabel = spec.label
        )
    )
}

private fun openAiPayload(
    provider: CloudProvider,
    model: String,
    messages: List<CloudMessage>
): JsonObject =
    buildJsonObject {
        put("model", model)
        if (provider == CloudProvider.OPENAI && usesOpenAiReasoningFields(model)) {
            // GPT-5/6 and o-series reject temperature, and max_tokens does not
            // cover their reasoning tokens.
            put("max_completion_tokens", OPENAI_REASONING_MAX_OUTPUT_TOKENS)
            put("reasoning_effort", "low")
        } else {
            // OpenRouter and custom gateways are most widely compatible with
            // the classic OpenAI fields.
            put("temperature", 0.6)
            put("max_tokens", MAX_OUTPUT_TOKENS)
        }
        putJsonArray("messages") {
            addJsonObject {
                put("role", "system")
                put("content", SYSTEM_PROMPT)
            }
            messages.forEach { message ->
                addJsonObject {
                    put("role", openAiRole(message.role))
                    put("content", message.text)
                }
            }
        }
    }

private fun usesOpenAiReasoningFields(model: String): Boolean {
    val normalized = model.trim().lowercase()
    return listOf("gpt-5", "gpt-6", "gpt-7", "o1", "o3", "o4").any(normalized::startsWith)
}

private fun anthropicPayload(model: String, messages: List<CloudMessage>): JsonObject =
    buildJsonObject {
        put("model", model)
        put("max_tokens", MAX_OUTPUT_TOKENS)
        // Current Claude models reject non-default sampling parameters.
        put("system", SYSTEM_PROMPT)
        putJsonArray("messages") {
            messages.filter { it.role != "system" }.forEach { message ->
                addJsonObject {
                    put("role", if (message.role == "model" || message.role == "assistant") "assistant" else "user")
                    put("content", message.text)
                }
            }
        }
    }

private fun geminiPayload(model: String, messages: List<CloudMessage>): JsonObject =
    buildJsonObject {
        putJsonObject("systemInstruction") {
            putJsonArray("parts") {
                addJsonObject { put("text", SYSTEM_PROMPT) }
            }
        }
        putJsonArray("contents") {
            messages.filter { it.role != "system" }.forEach { message ->
                addJsonObject {
                    put("role", if (message.role == "model" || message.role == "assistant") "model" else "user")
                    putJsonArray("parts") {
                        addJsonObject { put("text", message.text) }
                    }
                }
            }
        }
        putJsonObject("generationConfig") {
            put("maxOutputTokens", GEMINI_MAX_OUTPUT_TOKENS)
            // Gemini 3 and 4 use thinking levels instead of sampling fields.
            // Legacy 2.x models do not accept thinkingLevel.
            if (model.startsWith("gemini-4") || model.startsWith("gemini-3")) {
                putJsonObject("thinkingConfig") {
                    put("thinkingLevel", "low")
                }
            }
        }
    }

private fun openAiRole(role: String): String = when (role) {
    "model", "assistant" -> "assistant"
    "system" -> "system"
    else -> "user"
}

/** Parses the small, stable subset of each provider response that Lucent uses. */
internal fun parseProviderResponse(provider: CloudProvider, body: String): ProviderReply? {
    val root = runCatching { JSON.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
    return when (provider.spec.protocol) {
        CloudProtocol.OPENAI -> {
            val message = root["choices"]
                ?.jsonArray
                ?.firstOrNull()
                ?.jsonObject
                ?.get("message")
                ?.jsonObject
            val text = message?.get("content")?.let(::contentText).orEmpty()
            ProviderReply(text.trim(), root["model"]?.jsonPrimitive?.contentOrNull)
        }

        CloudProtocol.ANTHROPIC -> {
            val text = root["content"]
                ?.jsonArray
                ?.mapNotNull { element ->
                    val obj = element.jsonObject
                    if (obj["type"]?.jsonPrimitive?.contentOrNull == "text") {
                        obj["text"]?.jsonPrimitive?.contentOrNull
                    } else {
                        null
                    }
                }
                .orEmpty()
                .joinToString("")
            ProviderReply(text.trim(), root["model"]?.jsonPrimitive?.contentOrNull)
        }

        CloudProtocol.GEMINI -> {
            val candidate = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
            val text = candidate
                ?.get("content")
                ?.jsonObject
                ?.get("parts")
                ?.jsonArray
                ?.mapNotNull { part -> part.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                .orEmpty()
                .joinToString("")
            ProviderReply(text.trim(), root["modelVersion"]?.jsonPrimitive?.contentOrNull)
        }

        CloudProtocol.RELAY -> null
    }
}

/** Extracts a short provider error without ever echoing the key. */
internal fun providerErrorDetail(body: String?, apiKey: String): String? {
    if (body.isNullOrBlank()) return null
    val message = runCatching {
        val root = JSON.parseToJsonElement(body).jsonObject
        when (val error = root["error"]) {
            is JsonObject -> error["message"]?.jsonPrimitive?.contentOrNull
            is JsonPrimitive -> error.contentOrNull
            else -> null
        }
    }.getOrNull()?.trim()?.takeIf { it.isNotBlank() } ?: return null
    // Redact before truncating so a key cannot survive at the cut boundary.
    val redacted = if (apiKey.isBlank()) message else message.replace(apiKey, "[redacted]")
    return redacted.take(180)
}

private fun contentText(element: JsonElement): String = when (element) {
    is JsonPrimitive -> if (element.isString) element.content else ""
    is JsonArray -> element.mapNotNull { part ->
        (part as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull
    }.joinToString("")
    else -> ""
}

internal fun defaultCloudHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(75, TimeUnit.SECONDS)
    .writeTimeout(30, TimeUnit.SECONDS)
    .callTimeout(90, TimeUnit.SECONDS)
    .retryOnConnectionFailure(false)
    .build()

private val JSON = Json { ignoreUnknownKeys = true }
