package com.lucent.assistant.core.inference

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.lucent.assistant.BuildConfig
import com.lucent.assistant.core.model.DataCategory
import com.lucent.assistant.core.privacy.RelayUrlPolicy
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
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
    data class Success(val text: String, val model: String?, val mock: Boolean) : CloudResult
    data class Failure(val userMessage: String) : CloudResult
}

/**
 * Sends a conversation to the self-hosted relay only. No Gemini key ever exists
 * on the device. TLS is required and request/response bodies are never logged.
 */
class RelayCloudGateway(private val client: OkHttpClient = defaultClient()) {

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
                        if (bodyText == null || bodyText.length > 512_000) {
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

    private companion object {
        val JSON = Json { ignoreUnknownKeys = true }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(75, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }
}
