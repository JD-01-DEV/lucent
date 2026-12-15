package com.lucent.assistant.core.privacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayUrlPolicyTest {

    @Test
    fun `accepts https origins and strips the trailing slash`() {
        val result = RelayUrlPolicy.normalizeBase("https://relay.example.com/")
        assertTrue(result.isSuccess)
        assertEquals("https://relay.example.com", result.getOrThrow())
        assertEquals(
            "https://relay.example.com/v1/chat",
            RelayUrlPolicy.chatEndpoint("https://relay.example.com/")
        )
        assertEquals(
            "wss://relay.example.com/v1/live",
            RelayUrlPolicy.liveEndpoint("https://relay.example.com/")
        )
    }

    @Test
    fun `rejects cleartext remote origins`() {
        val result = RelayUrlPolicy.normalizeBase("http://relay.example.com")
        assertTrue(result.isFailure)
    }

    @Test
    fun `cleartext is accepted only with the explicit opt-in`() {
        assertTrue(RelayUrlPolicy.normalizeBase("http://192.168.1.20:8787").isFailure)
        val allowed = RelayUrlPolicy.normalizeBase(
            "http://192.168.1.20:8787",
            allowInsecureHttp = true
        )
        assertEquals("http://192.168.1.20:8787", allowed.getOrThrow())
        assertEquals(
            "http://192.168.1.20:8787/v1/chat",
            RelayUrlPolicy.chatEndpoint("http://192.168.1.20:8787", allowInsecureHttp = true)
        )
        assertEquals(
            "ws://192.168.1.20:8787/v1/live",
            RelayUrlPolicy.liveEndpoint("http://192.168.1.20:8787", allowInsecureHttp = true)
        )
        assertTrue(
            RelayUrlPolicy.normalizeBase(
                "http://user:pass@192.168.1.20:8787",
                allowInsecureHttp = true
            ).isFailure
        )
    }

    @Test
    fun `rejects credentials in the origin`() {
        val result = RelayUrlPolicy.normalizeBase("https://user:secret@relay.example.com")
        assertTrue(result.isFailure)
    }

    @Test
    fun `rejects query and fragment`() {
        assertTrue(RelayUrlPolicy.normalizeBase("https://relay.example.com/?token=x").isFailure)
        assertTrue(RelayUrlPolicy.normalizeBase("https://relay.example.com/#fragment").isFailure)
    }

    @Test
    fun `rejects empty and hostless values`() {
        assertTrue(RelayUrlPolicy.normalizeBase("").isFailure)
        assertTrue(RelayUrlPolicy.normalizeBase("   ").isFailure)
        assertTrue(RelayUrlPolicy.normalizeBase("https:///path").isFailure)
    }
}
