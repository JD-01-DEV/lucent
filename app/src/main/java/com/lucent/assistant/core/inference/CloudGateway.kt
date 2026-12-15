package com.lucent.assistant.core.inference

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.lucent.assistant.BuildConfig
import com.lucent.assistant.core.model.CloudProvider
import com.lucent.assistant.core.model.DataCategory
import com.lucent.assistant.core.model.PrivacySettings
import com.lucent.assistant.core.privacy.RelayUrlPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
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
    val stream: Boolean = false,
    val client: String = "lucent-android/${BuildConfig.VERSION_NAME}"
)

@Serializable
private data class ChatResponse(
    val text: String? = null,
    val reasoning: String? = null,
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
        val providerLabel: String? = null,
        val reasoning: String? = null
    ) : CloudResult

    data class Failure(val userMessage: String) : CloudResult
}

/** One incremental piece produced by a streaming provider. */
data class CloudStreamDelta(val text: String = "", val reasoning: String = "")

sealed interface CloudStreamEvent {
    data class Delta(val delta: CloudStreamDelta) : CloudStreamEvent

    data class Done(
        val text: String,
        val model: String?,
        val mock: Boolean,
        val providerLabel: String? = null,
        val reasoning: String? = null
    ) : CloudStreamEvent

    data class Failure(val userMessage: String) : CloudStreamEvent
}

/**
 * Sends a conversation to the self-hosted relay. The relay keeps the upstream
 * model key server-side. Request and response bodies are never logged.
 */
class RelayCloudGateway(private val client: OkHttpClient = defaultCloudHttpClient()) {

    suspend fun complete(
        relayBase: String,
        messages: List<CloudMessage>,
        categories: Set<DataCategory>,
        allowInsecureHttp: Boolean = false
    ): CloudResult {
        val endpoint = runCatching {
            RelayUrlPolicy.chatEndpoint(relayBase, allowInsecureHttp)
        }.getOrElse {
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
                                CloudResult.Success(
                                    text = text,
                                    model = parsed.model,
                                    mock = parsed.mock,
                                    reasoning = parsed.reasoning?.trim()?.takeIf { it.isNotBlank() }
                                )
                            )
                        }
                    }
                }
            })
        }
    }

    /** Streams the relay's server-sent events instead of waiting for one JSON body. */
    fun stream(
        relayBase: String,
        messages: List<CloudMessage>,
        categories: Set<DataCategory>,
        allowInsecureHttp: Boolean = false
    ): Flow<CloudStreamEvent> {
        val endpoint = runCatching {
            RelayUrlPolicy.chatEndpoint(relayBase, allowInsecureHttp)
        }.getOrElse {
            return flowOfFailure("Cloud relay is not configured correctly.")
        }
        if (messages.isEmpty()) return flowOfFailure("There is nothing to send yet.")
        val payload = ChatRequest(
            messages = messages.takeLast(16).map { WireMessage(it.role, it.text.take(8_000)) },
            categories = categories.map { it.name },
            stream = true
        )
        val body = JSON.encodeToString(ChatRequest.serializer(), payload)
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url(endpoint)
            .header("Accept", "text/event-stream")
            .header("User-Agent", "Lucent-Android/${BuildConfig.VERSION_NAME}")
            .post(body)
            .build()
        return streamSse(
            client = client,
            request = request,
            protocol = CloudProtocol.RELAY,
            providerLabel = "cloud relay",
            failureForStatus = { code, _ ->
                "The relay declined the request (HTTP $code). Nothing was retried automatically."
            },
            invalidMessage = "The relay returned an invalid response."
        )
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

internal data class ProviderReply(
    val text: String,
    val model: String?,
    val reasoning: String? = null
)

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
                                    providerLabel = http.providerLabel,
                                    reasoning = parsed.reasoning?.trim()?.takeIf { it.isNotBlank() }
                                )
                            )
                        }
                    }
                }
            })
        }
    }

    /** Streams provider-native server-sent events with text and reasoning deltas. */
    fun stream(
        request: DirectApiRequest,
        messages: List<CloudMessage>
    ): Flow<CloudStreamEvent> {
        if (request.apiKey.isBlank()) {
            return flowOfFailure(
                "No API key is saved for ${request.provider.spec.label}. Add one in Settings."
            )
        }
        if (messages.isEmpty()) return flowOfFailure("There is nothing to send yet.")
        val http = buildProviderRequest(request, messages, stream = true).getOrElse {
            return flowOfFailure(it.message ?: "The provider request could not be built.")
        }
        val body = http.body.toRequestBody("application/json; charset=utf-8".toMediaType())
        val builder = Request.Builder()
            .url(http.url)
            .header("Accept", "text/event-stream")
            .header("User-Agent", "Lucent-Android/${BuildConfig.VERSION_NAME}")
            .post(body)
        http.headers.forEach { (name, value) -> builder.header(name, value) }
        val okhttpRequest = builder.build()
        val apiKey = request.apiKey
        return streamSse(
            client = client,
            request = okhttpRequest,
            protocol = request.provider.spec.protocol,
            providerLabel = http.providerLabel,
            failureForStatus = { code, bodyText ->
                buildString {
                    append("${http.providerLabel} declined the request (HTTP $code).")
                    providerErrorDetail(bodyText, apiKey)?.let { append(" $it") }
                    append(" Nothing was retried.")
                }
            },
            invalidMessage = "${http.providerLabel} returned an invalid response.",
            sanitizeError = { message -> sanitizeProviderError(message, apiKey) }
        )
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
            is CloudTarget.Relay -> relay.complete(
                target.baseUrl,
                messages,
                categories,
                allowInsecureHttp = settings.allowInsecureHttp
            )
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

    /** Streaming counterpart of [complete]; same routing and privacy gates. */
    fun stream(
        settings: PrivacySettings,
        messages: List<CloudMessage>,
        categories: Set<DataCategory>
    ): Flow<CloudStreamEvent> {
        if (!settings.cloudAssistantEnabled) {
            return flowOfFailure(
                "Cloud assistance is off. Nothing was sent; turn it on in Privacy Hub first."
            )
        }
        val target = resolveCloudTarget(settings)
            ?: return flowOfFailure(cloudTargetProblem(settings))
        return when (target) {
            is CloudTarget.Relay -> relay.stream(
                target.baseUrl,
                messages,
                categories,
                allowInsecureHttp = settings.allowInsecureHttp
            )
            is CloudTarget.Direct -> direct.stream(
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

private fun flowOfFailure(message: String): Flow<CloudStreamEvent> =
    flow { emit(CloudStreamEvent.Failure(message)) }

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
    messages: List<CloudMessage>,
    stream: Boolean = false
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
        "Accept" to if (stream) "text/event-stream" else "application/json",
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
            payload = openAiPayload(request.provider, request.model, safeMessages, stream)
        }

        CloudProtocol.ANTHROPIC -> {
            url = if (base.endsWith("/messages")) base else "$base/messages"
            headers["x-api-key"] = request.apiKey
            headers["anthropic-version"] = ANTHROPIC_VERSION
            payload = anthropicPayload(request.model, safeMessages, stream)
        }

        CloudProtocol.GEMINI -> {
            val encodedModel = URLEncoder.encode(request.model, StandardCharsets.UTF_8.name())
                .replace("+", "%20")
            url = if (stream) {
                "$base/models/$encodedModel:streamGenerateContent?alt=sse"
            } else {
                "$base/models/$encodedModel:generateContent"
            }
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
    messages: List<CloudMessage>,
    stream: Boolean
): JsonObject =
    buildJsonObject {
        put("model", model)
        if (stream) put("stream", true)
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

private fun anthropicPayload(
    model: String,
    messages: List<CloudMessage>,
    stream: Boolean
): JsonObject =
    buildJsonObject {
        put("model", model)
        if (stream) put("stream", true)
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

private fun geminiPayload(
    model: String,
    messages: List<CloudMessage>
): JsonObject =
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
                    // Ask the API to include its thinking summary when the model
                    // exposes one, so Lucent can show it instead of inventing it.
                    put("includeThoughts", true)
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
            ProviderReply(
                text.trim(),
                root["model"]?.jsonPrimitive?.contentOrNull,
                message?.let(::openAiReasoning)?.trim()?.takeIf { it.isNotBlank() }
            )
        }

        CloudProtocol.ANTHROPIC -> {
            val blocks = root["content"]?.jsonArray.orEmpty()
            val text = blocks
                .mapNotNull { element ->
                    val obj = element.jsonObject
                    if (obj["type"]?.jsonPrimitive?.contentOrNull == "text") {
                        obj["text"]?.jsonPrimitive?.contentOrNull
                    } else {
                        null
                    }
                }
                .joinToString("")
            val reasoning = blocks
                .mapNotNull { element ->
                    val obj = element.jsonObject
                    if (obj["type"]?.jsonPrimitive?.contentOrNull == "thinking") {
                        obj["thinking"]?.jsonPrimitive?.contentOrNull
                    } else {
                        null
                    }
                }
                .joinToString("")
            ProviderReply(
                text.trim(),
                root["model"]?.jsonPrimitive?.contentOrNull,
                reasoning.trim().takeIf { it.isNotBlank() }
            )
        }

        CloudProtocol.GEMINI -> {
            val parts = root["candidates"]
                ?.jsonArray
                ?.firstOrNull()
                ?.jsonObject
                ?.get("content")
                ?.jsonObject
                ?.get("parts")
                ?.jsonArray
                .orEmpty()
            val text = parts
                .mapNotNull { part ->
                    val obj = part.jsonObject
                    if (obj["thought"]?.jsonPrimitive?.booleanOrNull == true) null
                    else obj["text"]?.jsonPrimitive?.contentOrNull
                }
                .joinToString("")
            val reasoning = parts
                .mapNotNull { part ->
                    val obj = part.jsonObject
                    if (obj["thought"]?.jsonPrimitive?.booleanOrNull == true) {
                        obj["text"]?.jsonPrimitive?.contentOrNull
                    } else {
                        null
                    }
                }
                .joinToString("")
            ProviderReply(
                text.trim(),
                root["modelVersion"]?.jsonPrimitive?.contentOrNull,
                reasoning.trim().takeIf { it.isNotBlank() }
            )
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
    return sanitizeProviderError(message, apiKey)
}

/**
 * Redacts the key first, then truncates, so neither a whole key nor a fragment
 * of one can survive a cut boundary in a surfaced provider error.
 */
internal fun sanitizeProviderError(message: String, apiKey: String): String {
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

/** Reads reasoning fields used by OpenAI-compatible providers (OpenRouter included). */
private fun openAiReasoning(message: JsonObject): String {
    message["reasoning_content"]?.let { return contentText(it) }
    message["reasoning"]?.let { return contentText(it) }
    val details = message["reasoning_details"]
        ?.let { runCatching { it.jsonArray }.getOrNull() }
        .orEmpty()
    return details.mapNotNull { element ->
        (element as? JsonObject)?.let { detail ->
            detail["text"]?.jsonPrimitive?.contentOrNull
                ?: detail["summary"]?.jsonPrimitive?.contentOrNull
        }
    }.joinToString("")
}

/** One parsed SSE event. Empty when the event carries no text or metadata. */
internal data class StreamPiece(
    val text: String = "",
    val reasoning: String = "",
    val model: String? = null,
    val mock: Boolean = false,
    val done: Boolean = false,
    val error: String? = null
)

/**
 * Parses one `data:` payload from each provider's SSE format. Pure and
 * unit-tested so provider wire changes cannot silently break streaming.
 */
internal fun parseStreamData(protocol: CloudProtocol, data: String): StreamPiece? {
    if (data == "[DONE]") return StreamPiece(done = true)
    val root = runCatching { JSON.parseToJsonElement(data).jsonObject }.getOrNull() ?: return null
    root.streamError()?.let { return StreamPiece(error = it) }
    return when (protocol) {
        CloudProtocol.RELAY -> StreamPiece(
            text = root["text"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            reasoning = root["reasoning"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            model = root["model"]?.jsonPrimitive?.contentOrNull,
            mock = root["mock"]?.jsonPrimitive?.booleanOrNull ?: false,
            done = root["done"]?.jsonPrimitive?.booleanOrNull ?: false
        )

        CloudProtocol.OPENAI -> {
            val delta = root["choices"]
                ?.jsonArray
                ?.firstOrNull()
                ?.jsonObject
                ?.get("delta")
                ?.jsonObject
            StreamPiece(
                text = delta?.get("content")?.let(::contentText).orEmpty(),
                reasoning = delta?.let(::openAiReasoning).orEmpty(),
                model = root["model"]?.jsonPrimitive?.contentOrNull
            )
        }

        CloudProtocol.ANTHROPIC -> {
            val type = root["type"]?.jsonPrimitive?.contentOrNull
            val delta = root["delta"] as? JsonObject
            when (type) {
                "content_block_delta" -> StreamPiece(
                    text = if (delta?.get("type")?.jsonPrimitive?.contentOrNull == "text_delta") {
                        delta["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    } else {
                        ""
                    },
                    reasoning = if (delta?.get("type")?.jsonPrimitive?.contentOrNull == "thinking_delta") {
                        delta["thinking"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    } else {
                        ""
                    }
                )

                "message_start" -> StreamPiece(
                    model = root["message"]
                        ?.jsonObject
                        ?.get("model")
                        ?.jsonPrimitive
                        ?.contentOrNull
                )

                "message_stop" -> StreamPiece(done = true)
                else -> StreamPiece()
            }
        }

        CloudProtocol.GEMINI -> {
            val parts = root["candidates"]
                ?.jsonArray
                ?.firstOrNull()
                ?.jsonObject
                ?.get("content")
                ?.jsonObject
                ?.get("parts")
                ?.jsonArray
                .orEmpty()
            val text = StringBuilder()
            val reasoning = StringBuilder()
            parts.forEach { element ->
                val part = element as? JsonObject ?: return@forEach
                val chunk = part["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (chunk.isEmpty()) return@forEach
                if (part["thought"]?.jsonPrimitive?.booleanOrNull == true) {
                    reasoning.append(chunk)
                } else {
                    text.append(chunk)
                }
            }
            StreamPiece(
                text = text.toString(),
                reasoning = reasoning.toString(),
                model = root["modelVersion"]?.jsonPrimitive?.contentOrNull
            )
        }
    }
}

private fun JsonObject.streamError(): String? {
    val error = this["error"] ?: return null
    val message = when (error) {
        is JsonObject -> error["message"]?.jsonPrimitive?.contentOrNull
        is JsonPrimitive -> error.contentOrNull
        else -> null
    }
    return message?.trim() ?: "The provider reported an error."
}

/**
 * Shared SSE reader. Emits deltas as they arrive, then one terminal event.
 * Cancelling the collector cancels the underlying HTTP call.
 */
private fun streamSse(
    client: OkHttpClient,
    request: Request,
    protocol: CloudProtocol,
    providerLabel: String,
    failureForStatus: (Int, String?) -> String,
    invalidMessage: String,
    sanitizeError: (String) -> String = { it.take(180) }
): Flow<CloudStreamEvent> = flow {
    val call = client.newCall(request)
    val cancellation = currentCoroutineContext()[Job]?.invokeOnCompletion {
        runCatching { call.cancel() }
    }
    val text = StringBuilder()
    val reasoning = StringBuilder()
    var model: String? = null
    var mock = false
    try {
        call.execute().use { res ->
            if (!res.isSuccessful) {
                val bodyText = runCatching { res.body?.string() }.getOrNull()
                if (currentCoroutineContext().isActive) {
                    emit(CloudStreamEvent.Failure(failureForStatus(res.code, bodyText)))
                }
                return@use
            }
            val source = res.body?.source()
            if (source == null) {
                if (currentCoroutineContext().isActive) {
                    emit(CloudStreamEvent.Failure(invalidMessage))
                }
                return@use
            }
            while (currentCoroutineContext().isActive) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data.isEmpty()) continue
                if (data == "[DONE]") break
                val piece = parseStreamData(protocol, data) ?: continue
                piece.error?.let { message ->
                    if (currentCoroutineContext().isActive) {
                        emit(CloudStreamEvent.Failure("$providerLabel: ${sanitizeError(message)}"))
                    }
                    return@use
                }
                piece.model?.let { model = it }
                if (piece.mock) mock = true
                if (piece.text.isNotEmpty() || piece.reasoning.isNotEmpty()) {
                    if (text.length + piece.text.length > MAX_RESPONSE_CHARS ||
                        reasoning.length + piece.reasoning.length > MAX_RESPONSE_CHARS
                    ) {
                        if (currentCoroutineContext().isActive) {
                            emit(
                                CloudStreamEvent.Failure(
                                    "$providerLabel returned more text than Lucent will display."
                                )
                            )
                        }
                        return@use
                    }
                    text.append(piece.text)
                    reasoning.append(piece.reasoning)
                    emit(CloudStreamEvent.Delta(CloudStreamDelta(piece.text, piece.reasoning)))
                }
                if (piece.done) break
            }
            val finalText = text.toString().trim()
            when {
                finalText.isBlank() -> if (currentCoroutineContext().isActive) {
                    emit(
                        CloudStreamEvent.Failure(
                            "$providerLabel returned no text (possibly blocked by a safety filter)."
                        )
                    )
                }

                currentCoroutineContext().isActive -> emit(
                    CloudStreamEvent.Done(
                        text = finalText,
                        model = model,
                        mock = mock,
                        providerLabel = providerLabel.takeIf { protocol != CloudProtocol.RELAY },
                        reasoning = reasoning.toString().trim().takeIf { it.isNotBlank() }
                    )
                )
            }
        }
    } catch (io: IOException) {
        if (currentCoroutineContext().isActive) {
            emit(
                CloudStreamEvent.Failure(
                    "Could not reach $providerLabel. Check your connection and try again. Nothing was retried."
                )
            )
        }
    } finally {
        cancellation?.dispose()
    }
}.flowOn(Dispatchers.IO)

internal fun defaultCloudHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    // Streamed answers can legitimately take longer than a single request, so
    // the overall call timeout is disabled. The read timeout still catches a
    // stalled stream and cancellation closes the socket immediately.
    .readTimeout(120, TimeUnit.SECONDS)
    .writeTimeout(30, TimeUnit.SECONDS)
    .callTimeout(0, TimeUnit.SECONDS)
    .retryOnConnectionFailure(false)
    .build()

private val JSON = Json { ignoreUnknownKeys = true }
