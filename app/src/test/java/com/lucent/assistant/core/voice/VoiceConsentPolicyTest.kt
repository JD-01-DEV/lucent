package com.lucent.assistant.core.voice

import com.lucent.assistant.core.inference.VisionPayloadKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceConsentPolicyTest {

    @Test
    fun `hands-free auto approval covers only non-vision text consent`() {
        assertTrue(VoiceConsentPolicy.canAutoApprovePendingCloud(true, null))
        assertFalse(VoiceConsentPolicy.canAutoApprovePendingCloud(false, null))
    }

    @Test
    fun `hands-free auto approval never covers any vision payload`() {
        VisionPayloadKind.entries.forEach { kind ->
            assertFalse(
                "auto-approval must not cover $kind",
                VoiceConsentPolicy.canAutoApprovePendingCloud(true, kind)
            )
            assertFalse(
                "auto-approval must not cover $kind when disabled",
                VoiceConsentPolicy.canAutoApprovePendingCloud(false, kind)
            )
        }
    }

    @Test
    fun `voice transcript cannot approve pending vision even with hands-free sends on`() {
        VisionPayloadKind.entries.forEach { kind ->
            assertEquals(
                VoiceConsentDecision.RequireExplicitTap,
                VoiceConsentPolicy.voiceTranscriptConsentDecision(true, kind)
            )
        }
    }

    @Test
    fun `spoken text consent follows the hands-free setting`() {
        assertEquals(
            VoiceConsentDecision.AutoApproveText,
            VoiceConsentPolicy.voiceTranscriptConsentDecision(true, null)
        )
        assertEquals(
            VoiceConsentDecision.RequireExplicitTap,
            VoiceConsentPolicy.voiceTranscriptConsentDecision(false, null)
        )
    }

    @Test
    fun `vision notice tells the user a tap is required and voice cannot approve`() {
        assertTrue(VoiceConsentPolicy.VISION_EXPLICIT_TAP_NOTICE.contains("explicit tap"))
        assertTrue(VoiceConsentPolicy.VISION_EXPLICIT_TAP_NOTICE.contains("Voice cannot approve vision"))
    }

    @Test
    fun `hands-free voice cannot auto-approve before the first-cloud disclosure is acknowledged`() {
        assertFalse(
            VoiceConsentPolicy.canAutoApprovePendingCloud(
                handsFreeCloudEnabled = true,
                pendingVisionKind = null,
                firstCloudDisclosureAcknowledged = false
            )
        )
        assertEquals(
            VoiceConsentDecision.RequireExplicitTap,
            VoiceConsentPolicy.voiceTranscriptConsentDecision(
                handsFreeCloudEnabled = true,
                pendingVisionKind = null,
                firstCloudDisclosureAcknowledged = false
            )
        )
    }

    @Test
    fun `voice can never acknowledge the first-cloud disclosure`() {
        assertFalse(VoiceConsentPolicy.canVoiceAcknowledgeFirstCloudDisclosure())
        assertTrue(VoiceConsentPolicy.FIRST_CLOUD_EXPLICIT_TAP_NOTICE.contains("explicit on-screen tap"))
        assertTrue(VoiceConsentPolicy.FIRST_CLOUD_EXPLICIT_TAP_NOTICE.contains("Voice cannot acknowledge it"))
    }
}
