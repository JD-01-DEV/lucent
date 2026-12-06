package com.lucent.assistant.core.inference

import com.lucent.assistant.core.model.CloudProvider
import com.lucent.assistant.core.model.PrivacySettings
import com.lucent.assistant.core.model.Secret
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudProvidersTest {

    private fun direct(
        provider: CloudProvider,
        key: String = "test-key-123",
        model: String = "",
        baseUrl: String = ""
    ) = PrivacySettings(
        cloudAssistantEnabled = true,
        cloudProvider = provider,
        apiKey = Secret(key),
        apiModel = model,
        apiBaseUrl = baseUrl
    )

    @Test
    fun `openrouter resolves to a direct target at the default base url`() {
        val target = resolveCloudTarget(direct(CloudProvider.OPENROUTER)) as CloudTarget.Direct
        assertEquals("https://openrouter.ai/api/v1", target.baseUrl)
        assertEquals("openrouter/free", target.model)
        assertEquals("openrouter.ai", target.host)
    }

    @Test
    fun `direct provider without a key is not ready`() {
        assertNull(resolveCloudTarget(direct(CloudProvider.OPENROUTER, key = "")))
        assertTrue(cloudTargetProblem(direct(CloudProvider.OPENROUTER, key = "")).contains("API key"))
    }

    @Test
    fun `custom provider requires an https base url`() {
        assertNull(resolveCloudTarget(direct(CloudProvider.CUSTOM_OPENAI, model = "llama-3")))
        val insecure = resolveCloudTarget(
            direct(CloudProvider.CUSTOM_OPENAI, model = "llama-3", baseUrl = "http://example.com/v1")
        )
        assertNull(insecure)
        val secure = resolveCloudTarget(
            direct(CloudProvider.CUSTOM_OPENAI, model = "llama-3", baseUrl = "https://example.com/v1")
        )
        assertTrue(secure is CloudTarget.Direct)
    }

    @Test
    fun `openai request sends the key in the authorization header only`() {
        val request = DirectApiRequest(
            provider = CloudProvider.OPENROUTER,
            baseUrl = "https://openrouter.ai/api/v1",
            model = "openrouter/free",
            apiKey = "sk-or-secret"
        )
        val built = buildProviderRequest(
            request,
            listOf(CloudMessage("user", "Explain photosynthesis briefly."))
        ).getOrThrow()

        assertEquals("https://openrouter.ai/api/v1/chat/completions", built.url)
        assertFalse(built.url.contains("sk-or-secret"))
        assertEquals("Bearer sk-or-secret", built.headers["Authorization"])
        assertTrue(built.body.contains("\"model\":\"openrouter/free\""))
        assertTrue(built.body.contains("Explain photosynthesis"))
    }

    @Test
    fun `anthropic request uses x-api-key and version headers`() {
        val request = DirectApiRequest(
            provider = CloudProvider.ANTHROPIC,
            baseUrl = "https://api.anthropic.com/v1",
            model = "claude-haiku-4-5",
            apiKey = "sk-ant-secret"
        )
        val built = buildProviderRequest(
            request,
            listOf(CloudMessage("user", "Hello"), CloudMessage("assistant", "Hi"))
        ).getOrThrow()

        assertEquals("https://api.anthropic.com/v1/messages", built.url)
        assertEquals("sk-ant-secret", built.headers["x-api-key"])
        assertEquals("2023-06-01", built.headers["anthropic-version"])
        assertFalse(built.headers.containsKey("Authorization"))
    }

    @Test
    fun `gemini request uses the model path and google key header`() {
        val request = DirectApiRequest(
            provider = CloudProvider.GOOGLE_GEMINI,
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            model = "gemini-2.5-flash",
            apiKey = "AIza-secret"
        )
        val built = buildProviderRequest(
            request,
            listOf(CloudMessage("user", "Hello"))
        ).getOrThrow()

        assertTrue(built.url.endsWith("/models/gemini-2.5-flash:generateContent"))
        assertEquals("AIza-secret", built.headers["x-goog-api-key"])
    }

    @Test
    fun `gemini 4 payload uses thinking level and no deprecated sampling fields`() {
        val request = DirectApiRequest(
            provider = CloudProvider.GOOGLE_GEMINI,
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            model = "gemini-4-hydrogen",
            apiKey = "AIza-secret"
        )
        val built = buildProviderRequest(
            request,
            listOf(CloudMessage("user", "Hello"))
        ).getOrThrow()

        assertTrue(built.body.contains("\"thinkingLevel\":\"low\""))
        assertFalse(built.body.contains("\"temperature\""))
        assertTrue(built.body.contains("\"maxOutputTokens\":4096"))
    }

    @Test
    fun `openai response parsing returns text and model`() {
        val body = """{"model":"gpt-4o-mini","choices":[{"message":{"role":"assistant","content":"Paris."}}]}"""
        val parsed = parseProviderResponse(CloudProvider.OPENAI, body)
        assertEquals("Paris.", parsed?.text)
        assertEquals("gpt-4o-mini", parsed?.model)
    }

    @Test
    fun `anthropic response concatenates text blocks`() {
        val body = """{"model":"claude-haiku-4-5","content":[{"type":"text","text":"Hello "},{"type":"text","text":"world"}]}"""
        val parsed = parseProviderResponse(CloudProvider.ANTHROPIC, body)
        assertEquals("Hello world", parsed?.text)
    }

    @Test
    fun `gemini response parsing joins parts`() {
        val body = """{"modelVersion":"gemini-2.5-flash","candidates":[{"content":{"parts":[{"text":"Hello "},{"text":"there"}]}}]}"""
        val parsed = parseProviderResponse(CloudProvider.GOOGLE_GEMINI, body)
        assertEquals("Hello there", parsed?.text)
    }

    @Test
    fun `provider error detail never echoes the api key`() {
        val body = """{"error":{"message":"Invalid key sk-secret-999 for project"}}"""
        val detail = providerErrorDetail(body, "sk-secret-999")
        assertEquals("Invalid key [redacted] for project", detail)
    }

    @Test
    fun `provider error redacts a key at the truncation boundary`() {
        val key = "sk-secret-boundary-1234567890"
        val body = """{"error":{"message":"${"x".repeat(170)}$key"}}"""
        val detail = providerErrorDetail(body, key)
        assertTrue(detail != null)
        assertFalse(detail!!.contains(key))
        assertFalse(detail.contains("sk-secret"))
        assertTrue(detail.endsWith("[redacted]"))
    }

    @Test
    fun `api url policy rejects credentials and non-https hosts`() {
        assertTrue(ApiUrlPolicy.normalizeBase("http://api.example.com/v1").isFailure)
        assertTrue(ApiUrlPolicy.normalizeBase("https://user:pass@api.example.com/v1").isFailure)
        assertEquals(
            "https://api.example.com/v1",
            ApiUrlPolicy.normalizeBase(" https://api.example.com/v1/ ").getOrThrow()
        )
    }

    @Test
    fun `gateway refuses to send while cloud is off`() = kotlinx.coroutines.runBlocking {
        val settings = direct(CloudProvider.OPENROUTER).copy(cloudAssistantEnabled = false)
        val result = CloudGateway().complete(
            settings = settings,
            messages = listOf(CloudMessage("user", "Hello")),
            categories = emptySet()
        )
        assertTrue(result is CloudResult.Failure)
        assertTrue((result as CloudResult.Failure).userMessage.contains("Cloud assistance is off"))
    }

    @Test
    fun `secret wrapper redacts itself in string form`() {
        val secret = Secret("sk-should-not-print")
        assertFalse(secret.toString().contains("sk-should-not-print"))
    }
}
