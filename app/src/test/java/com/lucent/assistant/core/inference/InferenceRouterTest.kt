package com.lucent.assistant.core.inference

import com.lucent.assistant.core.model.CloudProvider
import com.lucent.assistant.core.model.DataCategory
import com.lucent.assistant.core.model.PrivacySettings
import com.lucent.assistant.core.model.Secret
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InferenceRouterTest {

    private val relayToken = "r".repeat(48)

    private fun settings(
        cloud: Boolean = true,
        relay: String = "https://relay.example.com",
        acknowledged: Boolean = true
    ) = PrivacySettings(
        cloudAssistantEnabled = cloud,
        relayBaseUrl = relay,
        relayAuthToken = Secret(relayToken),
        firstCloudDisclosureAcknowledged = acknowledged
    )

    private fun router(
        cloud: Boolean = true,
        relay: String = "https://relay.example.com",
        nano: Boolean = false,
        online: Boolean = true,
        acknowledged: Boolean = true
    ) = InferenceRouter(
        settingsProvider = { settings(cloud, relay, acknowledged) },
        onDeviceGenerativeAvailable = { nano },
        networkOnline = { online }
    )

    @Test
    fun `first cloud disclosure is unacknowledged by default`() {
        assertFalse(PrivacySettings().firstCloudDisclosureAcknowledged)
    }

    @Test
    fun `first general cloud request stops for destination payload and retention disclosure`() {
        val decision = router(cloud = true, acknowledged = false).decide(
            prompt = "Explain photosynthesis",
            categories = emptySet(),
            includeScreen = false,
            hasAttachment = false,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.CloudDisclosureRequired)
        val disclosure = (decision as RoutingDecision.CloudDisclosureRequired).disclosure
        assertTrue(disclosure.destination.contains("your relay at relay.example.com"))
        assertTrue(disclosure.transport.contains("over TLS"))
        assertTrue(disclosure.whatIsSent.contains("prompt"))
        assertTrue(disclosure.whatIsSent.contains("cloud-safe chat context"))
        assertTrue(disclosure.retention.contains("Lucent does not train"))
        assertTrue(disclosure.retention.contains("Server-side retention"))
        assertTrue(disclosure.destinationNote.contains("relay access token"))
        assertTrue(disclosure.destinationNote.contains("encrypted on this device"))
        assertFalse(disclosure.requiresPerRequestConsent)
        assertNull((decision as RoutingDecision.CloudDisclosureRequired).perRequestDisclosure)
    }

    @Test
    fun `relay without an access token is blocked and explains how to fix it`() {
        val missing = settings(cloud = true).copy(relayAuthToken = Secret())
        val router = InferenceRouter(
            settingsProvider = { missing },
            onDeviceGenerativeAvailable = { false },
            networkOnline = { true }
        )
        val decision = router.decide(
            prompt = "Explain photosynthesis",
            categories = emptySet(),
            includeScreen = false,
            hasAttachment = false,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.Blocked)
        assertTrue((decision as RoutingDecision.Blocked).message.contains("relay access token is missing"))

        val invalid = settings(cloud = true).copy(relayAuthToken = Secret("too-short"))
        val invalidRouter = InferenceRouter(
            settingsProvider = { invalid },
            onDeviceGenerativeAvailable = { false },
            networkOnline = { true }
        )
        val invalidDecision = invalidRouter.decide(
            prompt = "Explain photosynthesis",
            categories = emptySet(),
            includeScreen = false,
            hasAttachment = false,
            localTask = null
        )
        assertTrue(invalidDecision is RoutingDecision.Blocked)
        assertTrue((invalidDecision as RoutingDecision.Blocked).message.contains("relay access token is invalid"))
    }

    @Test
    fun `first cloud disclosure names a direct provider host over unencrypted http`() {
        val settings = PrivacySettings(
            cloudAssistantEnabled = true,
            cloudProvider = CloudProvider.CUSTOM_OPENAI,
            apiKey = Secret(),
            apiModel = "llama3.2",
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
            prompt = "Write a haiku",
            categories = emptySet(),
            includeScreen = false,
            hasAttachment = false,
            localTask = null
        )
        val pending = decision as RoutingDecision.CloudDisclosureRequired
        assertTrue(pending.disclosure.destination.contains("Custom OpenAI-compatible at 192.168.1.20"))
        assertTrue(pending.disclosure.transport.contains("unencrypted HTTP"))
        assertTrue(pending.disclosure.destinationNote.contains("No API key"))
        assertTrue(pending.disclosure.destinationNote.contains("Wikipedia and Google News"))
    }

    @Test
    fun `first sensitive request still requires separate per-request consent after disclosure`() {
        val decision = router(cloud = true, acknowledged = false).decide(
            prompt = "Summarize my medical results",
            categories = setOf(DataCategory.HEALTH),
            includeScreen = false,
            hasAttachment = false,
            localTask = null
        )
        val pending = decision as RoutingDecision.CloudDisclosureRequired
        assertTrue(pending.disclosure.requiresPerRequestConsent)
        assertTrue(pending.disclosure.whatIsSent.contains("separate one-time approval card"))
        assertNotNull(pending.perRequestDisclosure)
        assertTrue(pending.perRequestDisclosure!!.contains("You can decline and nothing will be sent."))
        assertNotNull(pending.perRequestDisclosure!!.contains("This request (Health)"))
    }

    @Test
    fun `first vision request still requires separate image consent after disclosure`() {
        val decision = router(cloud = true, acknowledged = false).decide(
            prompt = "What is on my screen?",
            categories = setOf(DataCategory.SCREEN_CONTENT),
            includeScreen = true,
            hasAttachment = false,
            localTask = null
        )
        val pending = decision as RoutingDecision.CloudDisclosureRequired
        assertTrue(pending.disclosure.requiresPerRequestConsent)
        assertTrue(pending.disclosure.whatIsSent.contains("one screenshot"))
        assertTrue(pending.disclosure.whatIsSent.contains("no image or screen data is sent"))
        assertNotNull(pending.perRequestDisclosure)
        assertTrue(pending.perRequestDisclosure!!.contains("screenshot"))
    }

    @Test
    fun `first camera frame disclosure names the frame and still requires per-request image consent`() {
        val decision = router(cloud = true, acknowledged = false).decide(
            prompt = "What is this?",
            categories = setOf(DataCategory.IMAGE),
            includeScreen = false,
            hasAttachment = false,
            localTask = null,
            visionKind = VisionPayloadKind.CAMERA_FRAME
        )
        val pending = decision as RoutingDecision.CloudDisclosureRequired
        assertTrue(pending.disclosure.requiresPerRequestConsent)
        assertTrue(pending.disclosure.whatIsSent.contains("one camera frame"))
        assertTrue(pending.disclosure.whatIsSent.contains("separate one-time visual approval card"))
        assertNotNull(pending.perRequestDisclosure)
        assertTrue(pending.perRequestDisclosure!!.contains("camera frame"))
    }

    @Test
    fun `first unacknowledged cloud request still stays local when cloud is off`() {
        val decision = router(cloud = false, acknowledged = false).decide(
            prompt = "Explain photosynthesis",
            categories = emptySet(),
            includeScreen = false,
            hasAttachment = false,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.Local)
    }

    @Test
    fun `first unacknowledged cloud request is not queued while offline`() {
        val decision = router(cloud = true, online = false, acknowledged = false).decide(
            prompt = "Explain photosynthesis",
            categories = emptySet(),
            includeScreen = false,
            hasAttachment = false,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.Blocked)
    }

    @Test
    fun `acknowledged sensitive request still requires per-request consent`() {
        val decision = router(cloud = true, acknowledged = true).decide(
            prompt = "Summarize my medical results",
            categories = setOf(DataCategory.HEALTH),
            includeScreen = false,
            hasAttachment = false,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.CloudConsentRequired)
    }

    @Test
    fun `screen context with cloud ready asks for per-request vision consent`() {
        val decision = router(cloud = true, online = true).decide(
            prompt = "What does this button do?",
            categories = setOf(DataCategory.SCREEN_CONTENT),
            includeScreen = true,
            hasAttachment = false,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.CloudConsentRequired)
        val disclosure = (decision as RoutingDecision.CloudConsentRequired).disclosure
        assertTrue(disclosure.contains("screenshot"))
        assertTrue(disclosure.contains("Screen content"))
        assertTrue(disclosure.contains("one-time visual analysis"))
        assertEquals(
            setOf(DataCategory.SCREEN_CONTENT),
            decision.categories
        )
    }

    @Test
    fun `vision never silently uses on-device generative model`() {
        val decision = router(cloud = false, nano = true).decide(
            prompt = "What is on my screen?",
            categories = setOf(DataCategory.SCREEN_CONTENT),
            includeScreen = true,
            hasAttachment = false,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.Local)
        assertTrue((decision as RoutingDecision.Local).reason.contains("stays on this device"))
    }

    @Test
    fun `vision stays local when cloud is off`() {
        val decision = router(cloud = false).decide(
            prompt = "Describe this image",
            categories = setOf(DataCategory.IMAGE),
            includeScreen = false,
            hasAttachment = true,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.Local)
        assertTrue((decision as RoutingDecision.Local).reason.contains("Cloud assistance is off"))
    }

    @Test
    fun `vision stays local when cloud is enabled but not configured`() {
        val decision = router(cloud = true, relay = "").decide(
            prompt = "Describe this image",
            categories = setOf(DataCategory.IMAGE),
            includeScreen = false,
            hasAttachment = true,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.Local)
        assertTrue((decision as RoutingDecision.Local).reason.contains("not ready"))
    }

    @Test
    fun `vision stays local while offline`() {
        val decision = router(cloud = true, online = false).decide(
            prompt = "What does the camera see?",
            categories = setOf(DataCategory.IMAGE),
            includeScreen = false,
            hasAttachment = false,
            localTask = null,
            visionKind = VisionPayloadKind.CAMERA_FRAME
        )
        assertTrue(decision is RoutingDecision.Local)
        assertTrue((decision as RoutingDecision.Local).reason.contains("offline"))
    }

    @Test
    fun `attachment with cloud ready asks for per-request image consent`() {
        val decision = router().decide(
            prompt = "Describe this image",
            categories = setOf(DataCategory.IMAGE),
            includeScreen = false,
            hasAttachment = true,
            localTask = null
        )
        assertTrue(decision is RoutingDecision.CloudConsentRequired)
        val disclosure = (decision as RoutingDecision.CloudConsentRequired).disclosure
        assertTrue(disclosure.contains("image you attached"))
        assertTrue(disclosure.contains("Image"))
    }

    @Test
    fun `camera frame disclosure names the frame and its one-time use`() {
        val decision = router().decide(
            prompt = "What is this?",
            categories = setOf(DataCategory.IMAGE),
            includeScreen = false,
            hasAttachment = false,
            localTask = null,
            visionKind = VisionPayloadKind.CAMERA_FRAME
        )
        val disclosure = (decision as RoutingDecision.CloudConsentRequired).disclosure
        assertTrue(disclosure.contains("camera frame"))
        assertTrue(disclosure.contains("held in memory only"))
        assertTrue(disclosure.contains("not saved to chat history"))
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
            allowInsecureHttp = true,
            firstCloudDisclosureAcknowledged = true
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
            localWebSearch = true,
            firstCloudDisclosureAcknowledged = true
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
