package com.lucent.assistant.core.inference

import com.lucent.assistant.core.model.CloudProvider
import com.lucent.assistant.core.model.DataCategory
import com.lucent.assistant.core.model.PrivacySettings
import com.lucent.assistant.core.model.Secret
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Exercises the real relay HTTP/SSE path against a local mock relay: bearer
 * header placement, token validation before any request, rate-limit/auth error
 * copy, and the CloudGateway settings wiring.
 */
class RelayGatewayTest {

    private lateinit var server: MockWebServer
    private val token = "relay-test-token-".repeat(3)

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun baseUrl(): String = server.url("/").toString().trimEnd('/')

    private fun relaySettings() = PrivacySettings(
        cloudAssistantEnabled = true,
        firstCloudDisclosureAcknowledged = true,
        cloudProvider = CloudProvider.RELAY,
        relayBaseUrl = baseUrl(),
        relayAuthToken = Secret(token),
        allowInsecureHttp = true
    )

    private fun sse(body: String) = MockResponse()
        .setHeader("Content-Type", "text/event-stream")
        .setBody(body)

    @Test
    fun `complete sends the bearer token only in the authorization header`() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("""{"text":"Hello from relay","model":"relay-mock","mock":true}""")
        )
        val result = RelayCloudGateway(OkHttpClient()).complete(
            relayBase = baseUrl(),
            authToken = token,
            messages = listOf(CloudMessage("user", "Say hello")),
            categories = setOf(DataCategory.GENERAL),
            allowInsecureHttp = true
        )
        assertTrue(result is CloudResult.Success)
        result as CloudResult.Success
        assertEquals("Hello from relay", result.text)
        assertTrue(result.mock)

        val recorded = server.takeRequest()
        assertEquals("/v1/chat", recorded.path)
        assertEquals("Bearer $token", recorded.getHeader("Authorization"))
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("Say hello"))
        assertFalse(body.contains(token))
        assertFalse(recorded.path!!.contains(token))
    }

    @Test
    fun `complete refuses a missing or malformed token before any request`() = runBlocking {
        val gateway = RelayCloudGateway(OkHttpClient())
        val missing = gateway.complete(
            relayBase = baseUrl(),
            authToken = "",
            messages = listOf(CloudMessage("user", "Hi")),
            categories = emptySet(),
            allowInsecureHttp = true
        )
        assertTrue(missing is CloudResult.Failure)
        assertTrue((missing as CloudResult.Failure).userMessage.contains("access token"))

        val tooShort = gateway.complete(
            relayBase = baseUrl(),
            authToken = "short-token",
            messages = listOf(CloudMessage("user", "Hi")),
            categories = emptySet(),
            allowInsecureHttp = true
        )
        assertTrue(tooShort is CloudResult.Failure)
        assertTrue((tooShort as CloudResult.Failure).userMessage.contains("access token"))
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `complete maps auth, rate-limit and bus failures without echoing the token`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"Unauthorized"}"""))
        server.enqueue(MockResponse().setResponseCode(429).setBody("""{"error":"Rate limit"}"""))
        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"error":"Busy"}"""))
        server.enqueue(MockResponse().setResponseCode(500).setBody("""{"error":"Upstream"}"""))
        val gateway = RelayCloudGateway(OkHttpClient())
        suspend fun call(): CloudResult = gateway.complete(
            relayBase = baseUrl(),
            authToken = token,
            messages = listOf(CloudMessage("user", "Hi")),
            categories = emptySet(),
            allowInsecureHttp = true
        )

        val unauthorized = call() as CloudResult.Failure
        assertTrue(unauthorized.userMessage.contains("rejected the access token (HTTP 401)"))
        assertTrue(unauthorized.userMessage.contains("Settings"))
        assertFalse(unauthorized.userMessage.contains(token))

        val limited = call() as CloudResult.Failure
        assertTrue(limited.userMessage.contains("rate limited or busy (HTTP 429)"))
        assertFalse(limited.userMessage.contains(token))

        val busy = call() as CloudResult.Failure
        assertTrue(busy.userMessage.contains("busy (HTTP 503)"))
        assertFalse(busy.userMessage.contains(token))

        val other = call() as CloudResult.Failure
        assertTrue(other.userMessage.contains("declined the request (HTTP 500)"))
        assertEquals(4, server.requestCount)
        repeat(4) {
            assertEquals("Bearer $token", server.takeRequest().getHeader("Authorization"))
        }
    }

    @Test
    fun `stream sends the bearer header and emits deltas and done`() = runBlocking {
        server.enqueue(
            sse(
                """
                data: {"text":"Hel"}

                data: {"text":"lo","reasoning":"why"}

                data: {"done":true,"model":"relay-mock","mock":true}

                """.trimIndent()
            )
        )
        val events = RelayCloudGateway(OkHttpClient()).stream(
            relayBase = baseUrl(),
            authToken = token,
            messages = listOf(CloudMessage("user", "Hi")),
            categories = emptySet(),
            allowInsecureHttp = true
        ).toList()
        assertEquals(3, events.size)
        assertEquals("Hel", (events[0] as CloudStreamEvent.Delta).delta.text)
        assertEquals("lo", (events[1] as CloudStreamEvent.Delta).delta.text)
        assertEquals("why", (events[1] as CloudStreamEvent.Delta).delta.reasoning)
        val done = events[2] as CloudStreamEvent.Done
        assertEquals("Hello", done.text)
        assertTrue(done.mock)

        val recorded = server.takeRequest()
        assertEquals("/v1/chat", recorded.path)
        assertEquals("Bearer $token", recorded.getHeader("Authorization"))
        assertFalse(recorded.body.readUtf8().contains(token))
    }

    @Test
    fun `stream maps a rejected token to actionable copy and refuses a blank token`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"Unauthorized"}"""))
        val gateway = RelayCloudGateway(OkHttpClient())
        val rejected = gateway.stream(
            relayBase = baseUrl(),
            authToken = token,
            messages = listOf(CloudMessage("user", "Hi")),
            categories = emptySet(),
            allowInsecureHttp = true
        ).toList()
        val failure = rejected.single() as CloudStreamEvent.Failure
        assertTrue(failure.userMessage.contains("rejected the access token (HTTP 401)"))
        assertFalse(failure.userMessage.contains(token))
        assertEquals("Bearer $token", server.takeRequest().getHeader("Authorization"))

        val refused = gateway.stream(
            relayBase = baseUrl(),
            authToken = "",
            messages = listOf(CloudMessage("user", "Hi")),
            categories = emptySet(),
            allowInsecureHttp = true
        ).toList()
        assertTrue((refused.single() as CloudStreamEvent.Failure).userMessage.contains("access token"))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `cloud gateway passes the saved relay token through to the wire`() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/json")
                .setBody("""{"text":"Wired reply","model":"relay-mock","mock":true}""")
        )
        val gateway = CloudGateway(relay = RelayCloudGateway(OkHttpClient()))
        val result = gateway.complete(
            settings = relaySettings(),
            messages = listOf(CloudMessage("user", "Hi")),
            categories = emptySet()
        )
        assertTrue(result is CloudResult.Success)
        assertEquals("Wired reply", (result as CloudResult.Success).text)
        assertEquals("Bearer $token", server.takeRequest().getHeader("Authorization"))

        val missing = gateway.complete(
            settings = relaySettings().copy(relayAuthToken = Secret()),
            messages = listOf(CloudMessage("user", "Hi")),
            categories = emptySet()
        )
        assertTrue(missing is CloudResult.Failure)
        assertTrue((missing as CloudResult.Failure).userMessage.contains("relay access token is missing"))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `relay http failure copy is generic for other statuses`() {
        assertTrue(relayHttpFailureMessage(401).contains("rejected the access token"))
        assertTrue(relayHttpFailureMessage(403).contains("rejected the access token"))
        assertTrue(relayHttpFailureMessage(429).contains("rate limited or busy"))
        assertTrue(relayHttpFailureMessage(503).contains("busy"))
        assertTrue(relayHttpFailureMessage(502).contains("declined the request (HTTP 502)"))
        assertFalse(relayHttpFailureMessage(401).contains(token))
    }
}
