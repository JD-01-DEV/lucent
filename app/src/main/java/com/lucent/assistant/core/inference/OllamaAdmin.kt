package com.lucent.assistant.core.inference

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Small admin surface for Ollama's native API. It is used only for a
 * user-configured local endpoint: listing installed models for the model picker
 * and asking Ollama to release a model that is no longer selected. No prompt
 * content or API key is sent here.
 */
object OllamaAdmin {

    private val client: OkHttpClient by lazy {
        defaultCloudHttpClient().newBuilder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    /** Strips the OpenAI-compatible `/v1` suffix to reach Ollama's native API. */
    fun nativeBase(baseUrl: String): String? {
        val trimmed = baseUrl.trim().trimEnd('/')
        if (trimmed.isBlank()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host ?: return null
        val port = if (uri.port > 0) ":${uri.port}" else ""
        return "$scheme://$host$port"
    }

    /**
     * True for endpoints that are plausibly a local/LAN Ollama server: plain
     * HTTP (the user already opted into it) or a loopback/private address.
     * This keeps the admin unload from poking unrelated public providers.
     */
    fun isLocalOrigin(baseUrl: String): Boolean {
        val uri = runCatching { URI(baseUrl.trim()) }.getOrNull() ?: return false
        if (uri.scheme?.lowercase() == "http") return true
        val host = uri.host?.trim('[', ']')?.lowercase() ?: return false
        if (host == "localhost" || host == "::1" || host == "0.0.0.0") return true
        if (host.startsWith("127.")) return true
        if (host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".internal")) {
            return true
        }
        val parts = host.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val (a, b) = octets
        return a == 10 ||
            (a == 192 && b == 168) ||
            (a == 172 && b in 16..31) ||
            (a == 169 && b == 254)
    }

    /**
     * Sends Ollama `keep_alive: 0` for a model that is being replaced. Returns
     * true only when the server acknowledged it. Failures are non-fatal: the
     * model may already be gone, or the endpoint may not be Ollama.
     */
    suspend fun unloadModel(baseUrl: String, model: String): Boolean =
        withContext(Dispatchers.IO) {
            val name = model.trim()
            if (name.isBlank()) return@withContext false
            if (!isLocalOrigin(baseUrl)) return@withContext false
            val native = nativeBase(baseUrl) ?: return@withContext false
            val payload = buildJsonObject {
                put("model", name)
                put("keep_alive", 0)
                put("stream", false)
            }
            runCatching {
                val request = Request.Builder()
                    .url("$native/api/generate")
                    .header("Content-Type", "application/json")
                    .header("User-Agent", USER_AGENT)
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                client.newCall(request).execute().use { response ->
                    response.isSuccessful
                }
            }.getOrDefault(false)
        }

    /**
     * Lists the models installed on a local/LAN Ollama server so the user can
     * pick one instead of typing its exact ID. Never talks to public hosts.
     */
    suspend fun listModels(baseUrl: String): Result<List<String>> =
        withContext(Dispatchers.IO) {
            if (!isLocalOrigin(baseUrl)) {
                return@withContext Result.failure(
                    IllegalArgumentException(
                        "Model listing is only available for local or private-network endpoints."
                    )
                )
            }
            val native = nativeBase(baseUrl)
                ?: return@withContext Result.failure(
                    IllegalArgumentException("The endpoint URL is not valid.")
                )
            runCatching {
                val request = Request.Builder()
                    .url("$native/api/tags")
                    .header("Accept", "application/json")
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("Ollama returned HTTP ${response.code}.")
                    }
                    parseOllamaTags(response.body?.string().orEmpty())
                }
            }
        }

    private const val USER_AGENT = "Lucent-Android/OllamaAdmin"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
}

/** Parses Ollama's `/api/tags` response into sorted, unique model names. */
internal fun parseOllamaTags(body: String): List<String> {
    val root = runCatching {
        Json.parseToJsonElement(body).jsonObject
    }.getOrNull() ?: return emptyList()
    return root["models"]
        ?.jsonArray
        ?.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val name = item["name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            name.takeIf { it.isNotBlank() }
        }
        .orEmpty()
        .distinct()
        .sorted()
}
