package com.lucent.assistant.core.inference

import com.lucent.assistant.core.model.CloudProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudStreamingTest {

    private fun request(provider: CloudProvider, model: String = "test-model") = DirectApiRequest(
        provider = provider,
        baseUrl = "https://api.example.com/v1",
        model = model,
        apiKey = "test-key"
    )

    @Test
    fun `openai delta carries text and reasoning content`() {
        val piece = parseStreamData(
            CloudProtocol.OPENAI,
            """{"model":"gpt-6-luna","choices":[{"delta":{"content":"Hello","reasoning_content":"Check "}}]}"""
        )
        assertEquals("Hello", piece?.text)
        assertEquals("Check ", piece?.reasoning)
        assertEquals("gpt-6-luna", piece?.model)
    }

    @Test
    fun `openrouter reasoning details are flattened`() {
        val piece = parseStreamData(
            CloudProtocol.OPENAI,
            """{"choices":[{"delta":{"reasoning_details":[{"type":"reasoning.text","text":"step one "},{"text":"step two"}]}}]}"""
        )
        assertEquals("step one step two", piece?.reasoning)
        assertEquals("", piece?.text)
        assertNull(piece?.error)
    }

    @Test
    fun `anthropic separates text and thinking deltas`() {
        val text = parseStreamData(
            CloudProtocol.ANTHROPIC,
            """{"type":"content_block_delta","delta":{"type":"text_delta","text":"Answer"}}"""
        )
        assertEquals("Answer", text?.text)
        assertEquals("", text?.reasoning)

        val thinking = parseStreamData(
            CloudProtocol.ANTHROPIC,
            """{"type":"content_block_delta","delta":{"type":"thinking_delta","thinking":"Reason"}}"""
        )
        assertEquals("", thinking?.text)
        assertEquals("Reason", thinking?.reasoning)

        val stop = parseStreamData(CloudProtocol.ANTHROPIC, """{"type":"message_stop"}""")
        assertTrue(stop?.done == true)
    }

    @Test
    fun `gemini thought parts are not mixed into the answer`() {
        val piece = parseStreamData(
            CloudProtocol.GEMINI,
            """{"modelVersion":"gemini-4","candidates":[{"content":{"parts":[{"text":"think ","thought":true},{"text":"answer"}]}}]}"""
        )
        assertEquals("answer", piece?.text)
        assertEquals("think ", piece?.reasoning)
        assertEquals("gemini-4", piece?.model)
    }

    @Test
    fun `relay chunks and terminal metadata parse`() {
        val chunk = parseStreamData(
            CloudProtocol.RELAY,
            """{"text":"partial","reasoning":"why","mock":false}"""
        )
        assertEquals("partial", chunk?.text)
        assertEquals("why", chunk?.reasoning)

        val done = parseStreamData(
            CloudProtocol.RELAY,
            """{"done":true,"model":"relay-mock","mock":true}"""
        )
        assertTrue(done?.done == true)
        assertTrue(done?.mock == true)
        assertEquals("relay-mock", done?.model)
    }

    @Test
    fun `done sentinel and provider errors are recognised`() {
        assertTrue(parseStreamData(CloudProtocol.OPENAI, "[DONE]")?.done == true)
        val error = parseStreamData(
            CloudProtocol.OPENAI,
            """{"error":{"message":"rate limited"}}"""
        )
        assertEquals("rate limited", error?.error)
    }

    @Test
    fun `streaming provider requests ask for server-sent events`() {
        val openAi = buildProviderRequest(
            request(CloudProvider.OPENROUTER),
            listOf(CloudMessage("user", "Hello")),
            stream = true
        ).getOrThrow()
        assertEquals("text/event-stream", openAi.headers["Accept"])
        assertTrue(openAi.body.contains("\"stream\":true"))
        assertTrue(openAi.url.endsWith("/chat/completions"))

        val anthropic = buildProviderRequest(
            request(CloudProvider.ANTHROPIC),
            listOf(CloudMessage("user", "Hello")),
            stream = true
        ).getOrThrow()
        assertTrue(anthropic.body.contains("\"stream\":true"))
        assertEquals("text/event-stream", anthropic.headers["Accept"])

        val gemini = buildProviderRequest(
            request(CloudProvider.GOOGLE_GEMINI, "gemini-4-hydrogen"),
            listOf(CloudMessage("user", "Hello")),
            stream = true
        ).getOrThrow()
        assertTrue(gemini.url.endsWith(":streamGenerateContent?alt=sse"))
        assertTrue(gemini.body.contains("\"includeThoughts\":true"))
        assertEquals("text/event-stream", gemini.headers["Accept"])
    }

    @Test
    fun `non-streaming requests still ask for one json body`() {
        val built = buildProviderRequest(
            request(CloudProvider.OPENROUTER),
            listOf(CloudMessage("user", "Hello"))
        ).getOrThrow()
        assertEquals("application/json", built.headers["Accept"])
        assertFalse(built.body.contains("\"stream\":true"))
    }

    @Test
    fun `non-streaming responses expose reasoning without polluting text`() {
        val openAi = parseProviderResponse(
            CloudProvider.OPENAI,
            """{"model":"gpt-6-luna","choices":[{"message":{"content":"Answer","reasoning_content":"Trace"}}]}"""
        )
        assertEquals("Answer", openAi?.text)
        assertEquals("Trace", openAi?.reasoning)

        val gemini = parseProviderResponse(
            CloudProvider.GOOGLE_GEMINI,
            """{"candidates":[{"content":{"parts":[{"text":"Trace","thought":true},{"text":"Answer"}]}}]}"""
        )
        assertEquals("Answer", gemini?.text)
        assertEquals("Trace", gemini?.reasoning)
    }
}
