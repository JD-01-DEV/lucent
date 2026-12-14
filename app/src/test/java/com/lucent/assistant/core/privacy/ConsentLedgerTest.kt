package com.lucent.assistant.core.privacy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsentLedgerTest {

    @Test
    fun `once grants are consumed after one use`() {
        val ledger = ConsentLedger()
        ledger.grant(Capability.MICROPHONE, GrantScope.ONCE)

        assertTrue(ledger.isGranted(Capability.MICROPHONE))
        ledger.consumeOnce(Capability.MICROPHONE)

        assertFalse(ledger.isGranted(Capability.MICROPHONE))
        assertNull(ledger.scopeOf(Capability.MICROPHONE))
    }

    @Test
    fun `session grants end but always grants survive`() {
        val ledger = ConsentLedger()
        ledger.grant(Capability.MICROPHONE, GrantScope.SESSION)
        ledger.grant(Capability.CAMERA, GrantScope.ALWAYS)

        ledger.endSession()

        assertFalse(ledger.isGranted(Capability.MICROPHONE))
        assertTrue(ledger.isGranted(Capability.CAMERA))
        assertEquals(setOf("camera"), ledger.alwaysGranted())
    }

    @Test
    fun `restoring always grants keeps the persisted set`() {
        val ledger = ConsentLedger()
        ledger.restoreAlways(setOf("microphone", "camera"))

        assertEquals(setOf("microphone", "camera"), ledger.alwaysGranted())
        assertTrue(ledger.isGranted(Capability.MICROPHONE))
        assertTrue(ledger.isGranted(Capability.CAMERA))
    }

    @Test
    fun `restoring ignores unknown capability keys`() {
        val ledger = ConsentLedger()
        ledger.restoreAlways(setOf("microphone", "not-a-capability"))

        assertEquals(setOf("microphone"), ledger.alwaysGranted())
        assertFalse(ledger.isGranted(Capability.CAMERA))
    }

    @Test
    fun `grant replaces an earlier scope`() {
        val ledger = ConsentLedger()
        ledger.grant(Capability.CAMERA, GrantScope.ONCE)
        ledger.grant(Capability.CAMERA, GrantScope.ALWAYS)

        assertEquals(GrantScope.ALWAYS, ledger.scopeOf(Capability.CAMERA))
        ledger.consumeOnce(Capability.CAMERA)
        assertTrue(ledger.isGranted(Capability.CAMERA))
    }

    @Test
    fun `revoke and clear remove grants`() {
        val ledger = ConsentLedger()
        ledger.grant(Capability.MICROPHONE, GrantScope.ALWAYS)
        ledger.grant(Capability.CAMERA, GrantScope.SESSION)

        ledger.revoke(Capability.MICROPHONE)
        assertFalse(ledger.isGranted(Capability.MICROPHONE))
        assertTrue(ledger.isGranted(Capability.CAMERA))

        ledger.clear()
        assertFalse(ledger.isGranted(Capability.CAMERA))
        assertTrue(ledger.alwaysGranted().isEmpty())
    }

    @Test
    fun `consume once does not affect non-once scopes`() {
        val ledger = ConsentLedger()
        ledger.grant(Capability.CAMERA, GrantScope.SESSION)

        ledger.consumeOnce(Capability.CAMERA)

        assertTrue(ledger.isGranted(Capability.CAMERA))
    }
}
