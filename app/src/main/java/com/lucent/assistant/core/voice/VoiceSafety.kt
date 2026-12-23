package com.lucent.assistant.core.voice

import com.lucent.assistant.core.inference.VisionPayloadKind

/**
 * Pure safety rules for hands-free voice turns. Kept out of Compose screens so
 * the privacy-critical decisions are unit-tested independently of the UI.
 */
object VoiceConsentPolicy {
    const val VISION_EXPLICIT_TAP_NOTICE =
        "This image or screen request needs an explicit tap on its disclosure card. Voice cannot approve vision."

    const val FIRST_CLOUD_EXPLICIT_TAP_NOTICE =
        "The first-cloud disclosure needs an explicit on-screen tap. Voice cannot acknowledge it."

    /**
     * Hands-free cloud auto-approval covers sensitive text turns only. A
     * screenshot, camera frame or attached image always needs the explicit
     * on-screen approval button, and the first-cloud disclosure must have been
     * acknowledged on screen before any hands-free cloud send can happen.
     */
    fun canAutoApprovePendingCloud(
        handsFreeCloudEnabled: Boolean,
        pendingVisionKind: VisionPayloadKind?,
        firstCloudDisclosureAcknowledged: Boolean = true
    ): Boolean = handsFreeCloudEnabled &&
        pendingVisionKind == null &&
        firstCloudDisclosureAcknowledged

    /**
     * What a spoken transcript may do with an already pending cloud card.
     * Vision is never approved by speech, even when hands-free sends are on.
     */
    fun voiceTranscriptConsentDecision(
        handsFreeCloudEnabled: Boolean,
        pendingVisionKind: VisionPayloadKind?,
        firstCloudDisclosureAcknowledged: Boolean = true
    ): VoiceConsentDecision = if (
        canAutoApprovePendingCloud(
            handsFreeCloudEnabled = handsFreeCloudEnabled,
            pendingVisionKind = pendingVisionKind,
            firstCloudDisclosureAcknowledged = firstCloudDisclosureAcknowledged
        )
    ) {
        VoiceConsentDecision.AutoApproveText
    } else {
        VoiceConsentDecision.RequireExplicitTap
    }

    /** The one-time first-cloud disclosure is always acknowledged by an on-screen tap. */
    fun canVoiceAcknowledgeFirstCloudDisclosure(): Boolean = false
}

enum class VoiceConsentDecision {
    AutoApproveText,
    RequireExplicitTap
}
