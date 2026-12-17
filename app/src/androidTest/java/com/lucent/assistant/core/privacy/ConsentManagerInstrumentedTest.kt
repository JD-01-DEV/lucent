package com.lucent.assistant.core.privacy

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lucent.assistant.TestStorage
import com.lucent.assistant.core.data.PrivacySettingsRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConsentManagerInstrumentedTest {

    private lateinit var context: Context
    private lateinit var storage: TestStorage
    private lateinit var settings: PrivacySettingsRepository

    @Before
    fun setUp() = runBlocking {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        storage = TestStorage(context)
        settings = PrivacySettingsRepository(context, storage.root)
        settings.load()
    }

    @After
    fun tearDown() {
        storage.cleanup()
    }

    @Test
    fun deniedSystemPermissionFailsClosedEvenWithAnAlwaysGrant() = runBlocking {
        val manager = ConsentManager(
            context = context,
            settings = settings,
            permissionOverride = { false }
        )
        manager.initialize()

        manager.grant(Capability.CAMERA, GrantScope.ALWAYS)

        assertTrue(manager.ledger.isGranted(Capability.CAMERA))
        assertFalse(manager.hasSystemPermission(Capability.CAMERA))
        assertFalse(manager.canUse(Capability.CAMERA))
    }

    @Test
    fun systemPermissionAloneDoesNotBypassTheLedger() {
        val manager = ConsentManager(
            context = context,
            settings = settings,
            permissionOverride = { true }
        )

        assertTrue(manager.hasSystemPermission(Capability.MICROPHONE))
        assertFalse(manager.canUse(Capability.MICROPHONE))
    }

    @Test
    fun onceGrantIsConsumedAndCannotBeReused() = runBlocking {
        val manager = ConsentManager(
            context = context,
            settings = settings,
            permissionOverride = { true }
        )
        manager.initialize()
        manager.grant(Capability.MICROPHONE, GrantScope.ONCE)

        assertTrue(manager.canUse(Capability.MICROPHONE))
        manager.consumeOnce(Capability.MICROPHONE)

        assertFalse(manager.canUse(Capability.MICROPHONE))
    }

    @Test
    fun alwaysGrantSurvivesManagerRecreation() = runBlocking {
        val first = ConsentManager(
            context = context,
            settings = settings,
            permissionOverride = { true }
        )
        first.initialize()
        first.grant(Capability.CAMERA, GrantScope.ALWAYS)

        val second = ConsentManager(
            context = context,
            settings = settings,
            permissionOverride = { true }
        )
        second.initialize()

        assertTrue(second.canUse(Capability.CAMERA))
    }

    @Test
    fun sessionGrantEndsWithTheSessionAndIsNotRestored() = runBlocking {
        val first = ConsentManager(
            context = context,
            settings = settings,
            permissionOverride = { true }
        )
        first.initialize()
        first.grant(Capability.MICROPHONE, GrantScope.SESSION)
        first.endSession()

        val second = ConsentManager(
            context = context,
            settings = settings,
            permissionOverride = { true }
        )
        second.initialize()

        assertFalse(second.canUse(Capability.MICROPHONE))
    }

    @Test
    fun revokingAnAlwaysGrantClearsPersistence() = runBlocking {
        val first = ConsentManager(
            context = context,
            settings = settings,
            permissionOverride = { true }
        )
        first.initialize()
        first.grant(Capability.MICROPHONE, GrantScope.ALWAYS)
        first.revoke(Capability.MICROPHONE)

        val second = ConsentManager(
            context = context,
            settings = settings,
            permissionOverride = { true }
        )
        second.initialize()

        assertFalse(second.canUse(Capability.MICROPHONE))
    }

    @Test
    fun revokingMicrophoneTurnsWakeWordOff() = runBlocking {
        val manager = ConsentManager(
            context = context,
            settings = settings,
            permissionOverride = { true }
        )
        manager.initialize()
        settings.update { it.copy(wakeWordEnabled = true) }
        manager.grant(Capability.MICROPHONE, GrantScope.ALWAYS)
        assertTrue(settings.settings.value.wakeWordEnabled)

        manager.revoke(Capability.MICROPHONE)

        assertFalse(settings.settings.value.wakeWordEnabled)
        assertFalse(manager.ledger.isGranted(Capability.MICROPHONE))
    }
}
