package com.lucent.assistant.core.inference

import com.lucent.assistant.core.model.CloudProvider
import com.lucent.assistant.core.model.DataCategory
import com.lucent.assistant.core.model.PrivacySettings
import com.lucent.assistant.core.model.Secret
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InferenceRouterTest {

    private fun settings(
        cloud: Boolean = true,
        relay: String = "https://relay.example.com"
    ) = PrivacySettings(
        cloudAssistantEnabled = cloud,
        relayBaseUrl = relay
    )

    private fun router(
        cloud: Boolean = true,
        relay: String = "https://relay.example.com",
        nano: Boolean = false,
        online: Boolean = true
    ) = InferenceRouter(
        settingsProvider = { settings(cloud, relay) },
        onDeviceGenerativeAvailable = { nano },
        networkOnline = { online }
    )

    @Test
    fun `screen context can never route to cloud`() {
        val decision = router(cloud = true, online = true).decide(
            prompt = "What does this button do?",
            categories = setOf(DataCategory.SCREEN_CONTENT),
            includeScreen = true,
            hasAttachment = false,
            localTask = null
        )
        assertTrue("Screen must be local-only", decision is RoutingDecision.Local)
    }

    @Test
    fun `attachment stays local`() {
        val decision = router().decide(
            prompt = "Describe this image",
            categories = setOf(DataCategory.IMAGE),
            includeScreen = false,
            hasAttachment = true,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.Local)
    }

    @Test
    fun `sensitive request with cloud enabled asks for per-request consent`() {
        val decision = router(cloud = true).decide(
            prompt = "Summarize my medical results",
            categories = setOf(DataCategory.HEALTH),
            includeScreen = false,
            hasAttachment = false,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.CloudConsentRequired)
    }

    @Test
    fun `sensitive request with cloud off is blocked`() {
        val decision = router(cloud = false).decide(
            prompt = "What is my bank balance?",
            categories = setOf(DataCategory.FINANCE),
            includeScreen = false,
            hasAttachment = false,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.Blocked)
    }

    @Test
    fun `sensitive request uses available on-device model without cloud consent`() {
        val decision = router(cloud = true, nano = true).decide(
            prompt = "Draft a reply to this private message",
            categories = setOf(DataCategory.MESSAGES),
            includeScreen = false,
            hasAttachment = false,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.Local)
    }

    @Test
    fun `general request routes to cloud when enabled and configured`() {
        val decision = router(cloud = true, online = true).decide(
            prompt = "Explain photosynthesis",
            categories = emptySet(),
            includeScreen = false,
            hasAttachment = false,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.Cloud)
    }

    @Test
    fun `cloud enabled without relay is blocked, not silently downgraded`() {
        val decision = router(cloud = true, relay = "").decide(
            prompt = "Explain photosynthesis",
            categories = emptySet(),
            includeScreen = false,
            hasAttachment = false,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.Blocked)
    }

    @Test
    fun `local summarization takes precedence over cloud`() {
        val decision = router(cloud = true).decide(
            prompt = "Summarize these notes",
            categories = emptySet(),
            includeScreen = false,
            hasAttachment = false,
            localTask = LocalTask.SUMMARIZE
        )
        assertTrue(decision is RoutingDecision.Local)
        assertEquals(LocalTask.SUMMARIZE, (decision as RoutingDecision.Local).task)
    }

    @Test
    fun `an http endpoint is disclosed as unencrypted`() {
        val settings = PrivacySettings(
            cloudAssistantEnabled = true,
            cloudProvider = CloudProvider.CUSTOM_OPENAI,
            apiKey = Secret("local-key"),
            apiModel = "llama3.2",
            apiBaseUrl = "http://192.168.1.20:11434/v1",
            allowInsecureHttp = true
        )
        val router = InferenceRouter(
            settingsProvider = { settings },
            onDeviceGenerativeAvailable = { false },
            networkOnline = { true }
        )
        val decision = router.decide(
            prompt = "Write a haiku",
            categories = emptySet(),
            includeScreen = false,
            hasAttachment = false,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.Cloud)
        assertTrue((decision as RoutingDecision.Cloud).disclosure.contains("unencrypted"))
    }

    @Test
    fun `local search and a missing key are disclosed before sensitive consent`() {
        val settings = PrivacySettings(
            cloudAssistantEnabled = true,
            cloudProvider = CloudProvider.CUSTOM_OPENAI,
            apiKey = Secret(),
            apiModel = "qwen3.5:4b",
            apiBaseUrl = "http://192.168.1.20:11434/v1",
            allowInsecureHttp = true,
            localWebSearch = true
        )
        val router = InferenceRouter(
            settingsProvider = { settings },
            onDeviceGenerativeAvailable = { false },
            networkOnline = { true }
        )
        val decision = router.decide(
            prompt = "Summarize my medical results",
            categories = setOf(DataCategory.HEALTH),
            includeScreen = false,
            hasAttachment = false,
            localTask = null
        )
        val disclosure = (decision as RoutingDecision.CloudConsentRequired).disclosure
        assertTrue(disclosure.contains("No API key"))
        assertTrue(disclosure.contains("Wikipedia and Google News"))
    }
}
