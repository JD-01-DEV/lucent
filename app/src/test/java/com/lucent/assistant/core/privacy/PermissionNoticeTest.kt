package com.lucent.assistant.core.privacy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionNoticeTest {

    @Test
    fun permissionDenialNoticesOfferSettingsAction() {
        val messages = listOf(
            "Permission was not granted. Nothing was captured.",
            "Permission was not granted. Nothing was captured. Android will not ask again; enable it in settings.",
            "Microphone permission is required for a voice conversation.",
            "Camera permission was denied by Android. The viewfinder stays off.",
            "Microphone permission was revoked. The session ended.",
            "Microphone permission is not active. Nothing was captured.",
            "Microphone access is off. Enable it in Privacy Hub or Android settings.",
            "Wake word needs microphone and notification permission. Nothing is listening.",
            "Notification permission is needed for the persistent listening indicator.",
            "Camera permission was not granted."
        )
        messages.forEach { assertTrue("Expected settings action for: $it", permissionNoticeOffersSettings(it)) }
    }

    @Test
    fun nonPermissionNoticesDoNotOfferSettingsAction() {
        val messages = listOf(
            null,
            "",
            "I didn't hear anything. Tap the sparkle to resume.",
            "Screen access was turned off. Screen sharing stopped.",
            "Speech output stopped. Tap the sparkle to try again.",
            "The cloud request could not be completed.",
            "On-device speech recognition stopped. No network fallback was used; typing still works."
        )
        messages.forEach { assertFalse("Unexpected settings action for: $it", permissionNoticeOffersSettings(it)) }
    }
}
