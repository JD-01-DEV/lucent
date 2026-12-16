package com.lucent.assistant.core.inference

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Small admin surface for Ollama's native API. It is used only for a
 * user-configured local endpoint: asking Ollama to release a model that is no
 * longer selected. No prompt content or API key is sent here.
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

    private const val USER_AGENT = "Lucent-Android/OllamaAdmin"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
}
