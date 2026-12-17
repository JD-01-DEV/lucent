package com.lucent.assistant.core.inference

import com.lucent.assistant.core.model.CloudProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Exercises the real OkHttp/SSE path against a local mock endpoint. This is the
 * provider trust surface that request-shape unit tests cannot reach: partial
 * deltas, mid-stream errors, status failures and auth header placement.
 */
class DirectGatewayStreamTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun request(
        provider: CloudProvider,
        model: String = "mock-model",
        key: String = "sk-test-secret"
    ) = DirectApiRequest(
        provider = provider,
        baseUrl = server.url("/v1").toString().trimEnd('/'),
        model = model,
        apiKey = key
    )

    private fun sse(body: String) = MockResponse()
        .setHeader("Content-Type", "text/event-stream")
        .setHeader("Cache-Control", "no-cache")
        .setBody(body)

    private fun collect(
        provider: CloudProvider,
        model: String = "mock-model",
        key: String = "sk-test-secret"
    ): List<CloudStreamEvent> = runBlocking {
        DirectApiCloudGateway(OkHttpClient()).stream(
            request(provider, model, key),
            listOf(CloudMessage("user", "Hello"))
        ).toList()
    }

    @Test
    fun `openai stream emits each delta then one done event`() {
        server.enqueue(
            sse(
                """
                data: {"model":"mock-model","choices":[{"delta":{"content":"Partial answer."}}]}

                data: {"choices":[{"delta":{"content":" Second part."}}]}

                data: [DONE]

                """.trimIndent()
            )
        )

        val events = collect(CloudProvider.OPENROUTER)

        assertEquals(3, events.size)
        assertEquals("Partial answer.", (events[0] as CloudStreamEvent.Delta).delta.text)
        assertEquals(" Second part.", (events[1] as CloudStreamEvent.Delta).delta.text)
        val done = events[2] as CloudStreamEvent.Done
        assertEquals("Partial answer. Second part.", done.text)
        assertEquals("mock-model", done.model)
        assertNull(events.firstOrNull { it is CloudStreamEvent.Failure })
    }

    @Test
    fun `stream sends the key only in the authorization header`() {
        server.enqueue(sse("data: [DONE]\n\n"))
        collect(CloudProvider.OPENROUTER)

        val recorded = server.takeRequest()
        assertEquals("/v1/chat/completions", recorded.path)
        assertEquals("Bearer sk-test-secret", recorded.getHeader("Authorization"))
        assertEquals("text/event-stream", recorded.getHeader("Accept"))
        assertFalse(recorded.path!!.contains("sk-test-secret"))
        assertFalse(recorded.getHeader("User-Agent").orEmpty().contains("sk-test-secret"))
        assertTrue(recorded.body.readUtf8().contains("\"stream\":true"))
    }

    @Test
    fun `mid-stream error stops after the partial text`() {
        server.enqueue(
            sse(
                """
                data: {"choices":[{"delta":{"content":"Half an answer."}}]}

                data: {"error":{"message":"simulated mid-stream failure"}}

                """.trimIndent()
            )
        )

        val events = collect(CloudProvider.OPENROUTER)

        assertEquals(2, events.size)
        assertEquals("Half an answer.", (events[0] as CloudStreamEvent.Delta).delta.text)
        val failure = events[1] as CloudStreamEvent.Failure
        assertTrue(failure.userMessage.contains("simulated mid-stream failure"))
        assertTrue(events.none { it is CloudStreamEvent.Done })
    }

    @Test
    fun `mid-stream error never echoes the key`() {
        server.enqueue(
            sse(
                """
                data: {"choices":[{"delta":{"content":"Working"}}]}

                data: {"error":{"message":"bad credentials sk-test-secret"}}

                """.trimIndent()
            )
        )

        val events = collect(CloudProvider.OPENROUTER)
        val failure = events.last() as CloudStreamEvent.Failure
        assertFalse(failure.userMessage.contains("sk-test-secret"))
        assertTrue(failure.userMessage.contains("[redacted]"))
    }

    @Test
    fun `http failure surfaces the provider detail with the key redacted`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(500)
                .setHeader("Content-Type", "application/json")
                .setBody("""{"error":{"message":"Invalid key sk-test-secret for project"}}""")
        )

        val events = collect(CloudProvider.OPENROUTER)

        assertEquals(1, events.size)
        val failure = events.single() as CloudStreamEvent.Failure
        assertTrue(failure.userMessage.contains("HTTP 500"))
        assertTrue(failure.userMessage.contains("[redacted]"))
        assertFalse(failure.userMessage.contains("sk-test-secret"))
    }

    @Test
    fun `anthropic stream keeps thinking separate from the answer`() {
        server.enqueue(
            sse(
                """
                data: {"type":"message_start","message":{"model":"claude-test"}}

                data: {"type":"content_block_delta","delta":{"type":"thinking_delta","thinking":"Plan. "}}

                data: {"type":"content_block_delta","delta":{"type":"text_delta","text":"Answer."}}

                data: {"type":"message_stop"}

                """.trimIndent()
            )
        )

        val events = collect(CloudProvider.ANTHROPIC, model = "claude-test")
        val deltas = events.filterIsInstance<CloudStreamEvent.Delta>()
        assertEquals("Plan. ", deltas[0].delta.reasoning)
        assertEquals("", deltas[0].delta.text)
        assertEquals("Answer.", deltas[1].delta.text)
        val done = events.last() as CloudStreamEvent.Done
        assertEquals("Answer.", done.text)
        assertEquals("Plan.", done.reasoning)

        val recorded = server.takeRequest()
        assertEquals("/v1/messages", recorded.path)
        assertEquals("sk-test-secret", recorded.getHeader("x-api-key"))
        assertEquals("text/event-stream", recorded.getHeader("Accept"))
        assertTrue(recorded.getHeader("anthropic-version")!!.isNotBlank())
        assertNull(recorded.getHeader("Authorization"))
    }

    private fun localRequest(model: String = "qwen-local") = DirectApiRequest(
        provider = CloudProvider.CUSTOM_OPENAI,
        baseUrl = server.url("/v1").toString().trimEnd('/'),
        model = model,
        apiKey = "",
        disableReasoning = true,
        webSearch = true
    )

    private fun collectWithSearch(
        search: suspend (String) -> Result<List<WebSearchResult>>
    ): List<CloudStreamEvent> = runBlocking {
        DirectApiCloudGateway(OkHttpClient()).streamWithSearch(
            localRequest(),
            listOf(CloudMessage("user", "What is current in Tokyo?")),
            search
        ).toList()
    }

    private fun toolCallStream(query: String, id: String = "call_1") = sse(
        """
        data: {"model":"qwen-local","choices":[{"delta":{"tool_calls":[{"index":0,"id":"$id","type":"function","function":{"name":"web_search","arguments":"{\"query\":\"$query\"}"}}]}}]}

        data: {"choices":[{"delta":{},"finish_reason":"tool_calls"}]}

        data: [DONE]

        """.trimIndent()
    )

    @Test
    fun `custom model performs a web search round trip and reports sources`() {
        server.enqueue(toolCallStream("tokyo time"))
        server.enqueue(
            sse(
                """
                data: {"model":"qwen-local","choices":[{"delta":{"content":"Tokyo is UTC+9."}}]}

                data: [DONE]

                """.trimIndent()
            )
        )

        val events = collectWithSearch {
            Result.success(
                listOf(
                    WebSearchResult(
                        title = "Tokyo",
                        url = "https://en.wikipedia.org/wiki/Tokyo",
                        snippet = "Tokyo is the capital of Japan.",
                        source = "Wikipedia"
                    )
                )
            )
        }

        val done = events.last() as CloudStreamEvent.Done
        assertEquals("Tokyo is UTC+9.", done.text)
        assertEquals(1, done.sources.size)
        assertEquals("Tokyo", done.sources.single().title)
        assertEquals("https://en.wikipedia.org/wiki/Tokyo", done.sources.single().url)
        assertNull(events.firstOrNull { it is CloudStreamEvent.Failure })

        val first = server.takeRequest()
        assertTrue(first.body.readUtf8().contains("\"web_search\""))
        val second = server.takeRequest()
        val secondBody = second.body.readUtf8()
        assertTrue(secondBody.contains("\"role\":\"assistant\""))
        assertTrue(secondBody.contains("\"tool_calls\""))
        assertTrue(secondBody.contains("\"role\":\"tool\""))
        assertTrue(secondBody.contains("\"tool_call_id\":\"call_1\""))
        assertTrue(secondBody.contains("Tokyo is the capital of Japan."))
        assertFalse(secondBody.contains("sk-test-secret"))
    }

    @Test
    fun `a failed search is passed back as data and the model still answers`() {
        server.enqueue(toolCallStream("unreachable query"))
        server.enqueue(
            sse(
                """
                data: {"choices":[{"delta":{"content":"I could not verify that."}}]}

                data: [DONE]

                """.trimIndent()
            )
        )

        val events = collectWithSearch {
            Result.failure(IllegalStateException("The search returned no usable results."))
        }

        val done = events.last() as CloudStreamEvent.Done
        assertEquals("I could not verify that.", done.text)
        assertTrue(done.sources.isEmpty())
        server.takeRequest()
        val secondBody = server.takeRequest().body.readUtf8()
        assertTrue(secondBody.contains("Web search failed"))
        assertTrue(secondBody.contains("The search returned no usable results."))
    }

    @Test
    fun `every requested tool call gets a matching result message`() {
        server.enqueue(
            sse(
                """
                data: {"choices":[{"delta":{"tool_calls":[{"index":0,"id":"call_1","type":"function","function":{"name":"web_search","arguments":"{\"query\":\"tokyo\"}"}},{"index":1,"id":"call_2","type":"function","function":{"name":"other_tool","arguments":"{}"}}]}}]}

                data: [DONE]

                """.trimIndent()
            )
        )
        server.enqueue(
            sse(
                """
                data: {"choices":[{"delta":{"content":"Done."}}]}

                data: [DONE]

                """.trimIndent()
            )
        )

        val events = collectWithSearch { Result.success(emptyList()) }

        assertEquals("Done.", (events.last() as CloudStreamEvent.Done).text)
        server.takeRequest()
        val body = server.takeRequest().body.readUtf8()
        assertTrue(body.contains("\"tool_call_id\":\"call_1\""))
        assertTrue(body.contains("\"tool_call_id\":\"call_2\""))
        assertTrue(body.contains("Unknown tool. Only the web_search tool is available."))
    }

    @Test
    fun `web search tools are never offered to a hosted provider`() {
        val request = DirectApiRequest(
            provider = CloudProvider.OPENROUTER,
            baseUrl = "https://openrouter.ai/api/v1",
            model = "openrouter/free",
            apiKey = "sk-test-secret"
        )

        val body = buildProviderRequest(
            request,
            listOf(CloudMessage("user", "Hello")),
            stream = true,
            includeWebSearch = true
        ).getOrThrow().body

        assertFalse(body.contains("\"tools\""))
        assertFalse(body.contains("web_search"))
    }

    @Test
    fun `an empty stream reports a failure instead of a blank answer`() {
        server.enqueue(sse("data: [DONE]\n\n"))

        val events = collect(CloudProvider.OPENROUTER)

        assertEquals(1, events.size)
        assertTrue(events.single() is CloudStreamEvent.Failure)
        assertFalse((events.single() as CloudStreamEvent.Failure).userMessage.isBlank())
    }

    @Test
    fun `stopping during a web search cancels the tool loop before another request`() = runBlocking {
        server.enqueue(toolCallStream("tokyo time"))
        val searchStarted = CompletableDeferred<Unit>()

        val job = launch(Dispatchers.Default) {
            DirectApiCloudGateway(OkHttpClient()).streamWithSearch(
                localRequest(),
                listOf(CloudMessage("user", "What is current in Tokyo?"))
            ) {
                searchStarted.complete(Unit)
                awaitCancellation()
            }.toList()
        }

        withTimeout(5_000) { searchStarted.await() }
        withTimeout(2_000) { job.cancelAndJoin() }

        assertTrue(job.isCancelled)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `stopping during the follow-up stream cancels the pending HTTP call`() = runBlocking {
        server.enqueue(toolCallStream("tokyo time"))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))

        val job = launch(Dispatchers.Default) {
            DirectApiCloudGateway(OkHttpClient()).streamWithSearch(
                localRequest(),
                listOf(CloudMessage("user", "What is current in Tokyo?"))
            ) { Result.success(emptyList()) }.toList()
        }

        // The follow-up request reaches the server and never gets response headers.
        val first = withTimeout(5_000) { server.takeRequest(5, TimeUnit.SECONDS) }
        val second = withTimeout(5_000) { server.takeRequest(5, TimeUnit.SECONDS) }
        assertTrue(first != null && second != null)
        withTimeout(2_000) { job.cancelAndJoin() }
        assertTrue(job.isCancelled)
    }
}
