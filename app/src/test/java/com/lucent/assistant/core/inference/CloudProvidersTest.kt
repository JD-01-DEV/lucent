package com.lucent.assistant.core.inference

import com.lucent.assistant.core.media.EncodedImage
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
    fun `custom provider works without a key for a local server`() {
        val settings = direct(
            CloudProvider.CUSTOM_OPENAI,
            key = "",
            model = "qwen3.5:4b",
            baseUrl = "http://10.0.0.5:11434/v1"
        )
        assertNull(resolveCloudTarget(settings))

        val target = resolveCloudTarget(settings.copy(allowInsecureHttp = true)) as CloudTarget.Direct
        assertEquals("http://10.0.0.5:11434/v1", target.baseUrl)
        val request = DirectApiRequest(
            provider = target.provider,
            baseUrl = target.baseUrl,
            model = target.model,
            apiKey = ""
        )
        val built = buildProviderRequest(
            request,
            listOf(CloudMessage("user", "Say hello."))
        ).getOrThrow()
        assertNull(built.headers["Authorization"])
        assertNull(built.headers["x-api-key"])
    }

    @Test
    fun `a bare custom origin is treated as the v1 root`() {
        assertEquals(
            "https://example.com/v1",
            ApiUrlPolicy.normalizeBase("https://example.com").getOrThrow()
        )
        assertEquals(
            "http://192.168.1.20:11434/v1",
            ApiUrlPolicy.normalizeBase(
                "http://192.168.1.20:11434",
                allowInsecureHttp = true
            ).getOrThrow()
        )
        assertEquals(
            "https://example.com/custom/path",
            ApiUrlPolicy.normalizeBase("https://example.com/custom/path").getOrThrow()
        )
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
    fun `custom openai can ask a local model to skip hidden reasoning`() {
        val base = DirectApiRequest(
            provider = CloudProvider.CUSTOM_OPENAI,
            baseUrl = "http://10.0.0.5:11434/v1",
            model = "qwen3.5:4b",
            apiKey = ""
        )
        val messages = listOf(CloudMessage("user", "Say hello in three words."))
        val withThinking = buildProviderRequest(base, messages).getOrThrow()
        assertFalse(withThinking.body.contains("reasoning_effort"))

        val withoutThinking = buildProviderRequest(
            base.copy(disableReasoning = true),
            messages
        ).getOrThrow()
        assertTrue(withoutThinking.body.contains("\"reasoning_effort\":\"none\""))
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
        assertEquals("2026-10-21", built.headers["anthropic-version"])
        assertFalse(built.headers.containsKey("Authorization"))
        assertFalse(built.body.contains("\"temperature\""))
    }

    @Test
    fun `openai reasoning models use completion tokens without sampling fields`() {
        val request = DirectApiRequest(
            provider = CloudProvider.OPENAI,
            baseUrl = "https://api.openai.com/v1",
            model = "gpt-6-luna",
            apiKey = "sk-secret"
        )
        val built = buildProviderRequest(
            request,
            listOf(CloudMessage("user", "Hello"))
        ).getOrThrow()

        assertTrue(built.body.contains("\"max_completion_tokens\":4096"))
        assertTrue(built.body.contains("\"reasoning_effort\":\"low\""))
        assertFalse(built.body.contains("\"temperature\""))
        assertFalse(built.body.contains("\"max_tokens\""))
    }

    @Test
    fun `openrouter keeps classic openai sampling fields`() {
        val request = DirectApiRequest(
            provider = CloudProvider.OPENROUTER,
            baseUrl = "https://openrouter.ai/api/v1",
            model = "openrouter/free",
            apiKey = "sk-or-secret"
        )
        val built = buildProviderRequest(
            request,
            listOf(CloudMessage("user", "Hello"))
        ).getOrThrow()

        assertTrue(built.body.contains("\"temperature\":0.6"))
        assertTrue(built.body.contains("\"max_tokens\":1400"))
    }

    @Test
    fun `built-in direct providers expose a model list containing the default`() {
        listOf(
            CloudProvider.OPENROUTER,
            CloudProvider.GOOGLE_GEMINI,
            CloudProvider.OPENAI,
            CloudProvider.ANTHROPIC
        ).forEach { provider ->
            val models = CloudProviders.modelsFor(provider)
            assertTrue("${provider.name} has no models", models.isNotEmpty())
            assertTrue(
                "${provider.name} default is missing from its list",
                models.any { it.id == provider.spec.defaultModel }
            )
        }
        assertTrue(CloudProviders.modelsFor(CloudProvider.CUSTOM_OPENAI).isEmpty())
        assertTrue(CloudProviders.modelsFor(CloudProvider.CUSTOM_ANTHROPIC).isEmpty())
        assertEquals("gpt-6-luna", CloudProvider.OPENAI.spec.defaultModel)
        assertEquals("claude-haiku-5-5", CloudProvider.ANTHROPIC.spec.defaultModel)
    }

    @Test
    fun `an unknown saved model stays selectable at the top of the list`() {
        val choices = CloudProviders.modelChoicesFor(CloudProvider.OPENAI, "gpt-4o-mini")
        assertEquals("gpt-4o-mini", choices.first().id)
        assertEquals("Saved current model", choices.first().note)
        assertTrue(choices.any { it.id == "gpt-6-luna" })

        val known = CloudProviders.modelChoicesFor(CloudProvider.OPENAI, "gpt-6-luna")
        assertEquals(CloudProviders.modelsFor(CloudProvider.OPENAI).size, known.size)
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
    fun `openai vision payload embeds the image as a data url`() {
        val request = DirectApiRequest(
            provider = CloudProvider.OPENAI,
            baseUrl = "https://api.openai.com/v1",
            model = "gpt-6-luna",
            apiKey = "test-key"
        )
        val message = CloudMessage(
            role = "user",
            text = "What is this?",
            images = listOf(EncodedImage("image/jpeg", "c2VjcmV0"))
        )
        val built = buildProviderRequest(request, listOf(message)).getOrThrow()
        assertTrue(built.body.contains("\"type\":\"image_url\""))
        assertTrue(built.body.contains("data:image/jpeg;base64,c2VjcmV0"))
        assertTrue(built.body.contains("\"text\":\"What is this?\""))
    }

    @Test
    fun `anthropic vision payload uses base64 source blocks`() {
        val request = DirectApiRequest(
            provider = CloudProvider.ANTHROPIC,
            baseUrl = "https://api.anthropic.com/v1",
            model = "claude-haiku-5-5",
            apiKey = "test-key"
        )
        val message = CloudMessage(
            role = "user",
            text = "What is this?",
            images = listOf(EncodedImage("image/webp", "c2VjcmV0"))
        )
        val built = buildProviderRequest(request, listOf(message)).getOrThrow()
        assertTrue(built.body.contains("\"type\":\"image\""))
        assertTrue(built.body.contains("\"type\":\"base64\""))
        assertTrue(built.body.contains("\"media_type\":\"image/webp\""))
        assertTrue(built.body.contains("\"data\":\"c2VjcmV0\""))
    }

    @Test
    fun `gemini vision payload uses inline data parts before text`() {
        val request = DirectApiRequest(
            provider = CloudProvider.GOOGLE_GEMINI,
            baseUrl = "https://generativelanguage.googleapis.com/v1beta",
            model = "gemini-2.5-flash",
            apiKey = "test-key"
        )
        val message = CloudMessage(
            role = "user",
            text = "What is this?",
            images = listOf(EncodedImage("image/png", "c2VjcmV0"))
        )
        val built = buildProviderRequest(request, listOf(message)).getOrThrow()
        assertTrue(built.body.contains("\"inline_data\""))
        assertTrue(built.body.contains("\"mime_type\":\"image/png\""))
        assertTrue(built.body.contains("\"data\":\"c2VjcmV0\""))
        assertTrue(built.body.indexOf("inline_data") < built.body.indexOf("What is this?"))
    }

    @Test
    fun `cloud image validation rejects bad mime type blank and oversized payloads`() {
        val good = EncodedImage("image/jpeg", "c2VjcmV0")
        assertNull(cloudImageError(listOf(CloudMessage("user", "hi", images = listOf(good)))))
        assertTrue(
            cloudImageError(
                listOf(CloudMessage("user", "hi", images = listOf(EncodedImage("image/svg+xml", "PHN2Zz4="))))
            )!!.contains("not supported")
        )
        assertTrue(
            cloudImageError(
                listOf(CloudMessage("user", "hi", images = listOf(EncodedImage("image/jpeg", ""))))
            )!!.contains("empty")
        )
        assertTrue(
            cloudImageError(
                listOf(
                    CloudMessage(
                        "user",
                        "hi",
                        images = listOf(EncodedImage("image/jpeg", "A".repeat(2_000_001)))
                    )
                )
            )!!.contains("too large")
        )
        val tooMany = List(5) { EncodedImage("image/jpeg", "c2VjcmV0") }
        assertTrue(
            cloudImageError(listOf(CloudMessage("user", "hi", images = tooMany)))!!.contains("Too many")
        )
    }

    @Test
    fun `encoded image string form never reveals base64 bytes`() {
        val image = EncodedImage("image/jpeg", "c2VjcmV0LWJ5dGVz")
        assertFalse(image.toString().contains("c2VjcmV0"))
        assertTrue(image.mimeType == "image/jpeg")
        assertEquals(16, image.base64.length)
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
    fun `http endpoints are accepted only with the insecure opt-in`() {
        val localModel = "http://192.168.1.20:11434/v1"
        assertTrue(ApiUrlPolicy.normalizeBase(localModel).isFailure)
        assertEquals(
            localModel,
            ApiUrlPolicy.normalizeBase(localModel, allowInsecureHttp = true).getOrThrow()
        )
        assertTrue(
            ApiUrlPolicy.normalizeBase(
                "http://user:pass@192.168.1.20:11434/v1",
                allowInsecureHttp = true
            ).isFailure
        )
        val settings = direct(
            CloudProvider.CUSTOM_OPENAI,
            model = "llama3.2",
            baseUrl = localModel
        )
        assertNull(resolveCloudTarget(settings))
        val target = resolveCloudTarget(settings.copy(allowInsecureHttp = true))
        assertTrue(target is CloudTarget.Direct)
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
    fun `gateway refuses to send before the first cloud disclosure is acknowledged`() =
        kotlinx.coroutines.runBlocking {
            val settings = direct(CloudProvider.OPENROUTER)
            assertFalse(settings.firstCloudDisclosureAcknowledged)
            val result = CloudGateway().complete(
                settings = settings,
                messages = listOf(CloudMessage("user", "Hello")),
                categories = emptySet()
            )
            assertTrue(result is CloudResult.Failure)
            assertTrue(
                (result as CloudResult.Failure).userMessage.contains("first-cloud disclosure")
            )
        }

    @Test
    fun `secret wrapper redacts itself in string form`() {
        val secret = Secret("sk-should-not-print")
        assertFalse(secret.toString().contains("sk-should-not-print"))
    }

    @Test
    fun `switching providers clears the previous key and resets the model`() {
        val current = direct(
            CloudProvider.OPENAI,
            key = "sk-openai-secret",
            model = "gpt-4o-mini"
        ).copy(allowInsecureHttp = true)
        val next = settingsAfterProviderSwitch(current, CloudProvider.ANTHROPIC)

        assertEquals(CloudProvider.ANTHROPIC, next.cloudProvider)
        assertTrue(next.apiKey.isBlank())
        assertEquals(CloudProvider.ANTHROPIC.spec.defaultModel, next.apiModel)
        assertEquals("", next.apiBaseUrl)
        assertTrue("transport opt-in is device-wide", next.allowInsecureHttp)
    }

    @Test
    fun `switching to a custom provider seeds its conventional base url`() {
        val current = direct(CloudProvider.OPENROUTER, key = "sk-or-secret")

        val openAi = settingsAfterProviderSwitch(current, CloudProvider.CUSTOM_OPENAI)
        assertTrue(openAi.apiKey.isBlank())
        assertEquals("https://api.openai.com/v1", openAi.apiBaseUrl)

        val anthropic = settingsAfterProviderSwitch(current, CloudProvider.CUSTOM_ANTHROPIC)
        assertTrue(anthropic.apiKey.isBlank())
        assertEquals("https://api.anthropic.com/v1", anthropic.apiBaseUrl)
    }

    @Test
    fun `switching to the relay also drops the on-device key`() {
        val current = direct(CloudProvider.OPENROUTER, key = "sk-or-secret")
        val next = settingsAfterProviderSwitch(current, CloudProvider.RELAY)

        assertTrue(next.apiKey.isBlank())
        assertEquals(CloudProvider.RELAY, next.cloudProvider)
    }

    @Test
    fun `switching providers clears any saved relay token`() {
        val relayToken = "r".repeat(48)
        val relay = PrivacySettings(
            cloudProvider = CloudProvider.RELAY,
            relayBaseUrl = "https://relay.example.com",
            relayAuthToken = Secret(relayToken)
        )
        val directNext = settingsAfterProviderSwitch(relay, CloudProvider.OPENROUTER)
        assertTrue(directNext.relayAuthToken.isBlank())
        assertTrue(directNext.apiKey.isBlank())

        val back = settingsAfterProviderSwitch(
            direct(CloudProvider.OPENROUTER, key = "sk-or-secret"),
            CloudProvider.RELAY
        )
        assertTrue(back.relayAuthToken.isBlank())
        assertTrue(back.apiKey.isBlank())
    }

    @Test
    fun `relay target requires a valid encrypted access token`() {
        val token = "r".repeat(48)
        val configured = PrivacySettings(
            cloudAssistantEnabled = true,
            relayBaseUrl = "https://relay.example.com",
            relayAuthToken = Secret(token)
        )
        assertTrue(resolveCloudTarget(configured) is CloudTarget.Relay)

        val missing = configured.copy(relayAuthToken = Secret())
        assertNull(resolveCloudTarget(missing))
        assertTrue(cloudTargetProblem(missing).contains("relay access token is missing"))

        val invalid = configured.copy(relayAuthToken = Secret("short"))
        assertNull(resolveCloudTarget(invalid))
        assertTrue(cloudTargetProblem(invalid).contains("relay access token is invalid"))
    }

    @Test
    fun `relay token policy requires 32 to 512 visible ascii characters`() {
        val token = "a".repeat(48)
        assertEquals(token, RelayAuthTokenPolicy.validate("  $token  ").getOrThrow())
        assertTrue(RelayAuthTokenPolicy.validate("").isFailure)
        assertTrue(RelayAuthTokenPolicy.validate("a".repeat(31)).isFailure)
        assertTrue(RelayAuthTokenPolicy.validate("$token with-space").isFailure)
        assertTrue(RelayAuthTokenPolicy.validate("a".repeat(513)).isFailure)
        assertTrue(RelayAuthTokenPolicy.validate("$token\n").isSuccess)
    }

    @Test
    fun `relay token is redacted from settings string form`() {
        val token = "relay-secret-".repeat(4)
        val settings = PrivacySettings(relayAuthToken = Secret(token))
        assertFalse(settings.toString().contains(token))
        assertFalse(settings.relayAuthToken.toString().contains(token))
    }

    @Test
    fun `re-selecting the active provider leaves its key untouched`() {
        val current = direct(CloudProvider.OPENROUTER, key = "sk-or-secret", model = "custom/model")
        val next = settingsAfterProviderSwitch(current, CloudProvider.OPENROUTER)
        assertEquals("sk-or-secret", next.apiKey.value)
        assertEquals("custom/model", next.apiModel)
    }
}
