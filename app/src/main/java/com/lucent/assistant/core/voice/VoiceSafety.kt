package com.lucent.assistant.core.voice

import com.lucent.assistant.core.inference.VisionPayloadKind

/**
 * Pure safety rules for hands-free voice turns. Kept out of Compose screens so
 * the privacy-critical decisions are unit-tested independently of the UI.
 */
object VoiceConsentPolicy {
    const val VISION_EXPLICIT_TAP_NOTICE =
        "This image or screen request needs an explicit tap on its disclosure card. Voice cannot approve vision."

    /**
     * Hands-free cloud auto-approval covers sensitive text turns only. A
     * screenshot, camera frame or attached image always needs the explicit
     * on-screen approval button.
     */
    fun canAutoApprovePendingCloud(
        handsFreeCloudEnabled: Boolean,
        pendingVisionKind: VisionPayloadKind?
    ): Boolean = handsFreeCloudEnabled && pendingVisionKind == null

    /**
     * What a spoken transcript may do with an already pending cloud card.
     * Vision is never approved by speech, even when hands-free sends are on.
     */
    fun voiceTranscriptConsentDecision(
        handsFreeCloudEnabled: Boolean,
        pendingVisionKind: VisionPayloadKind?
    ): VoiceConsentDecision = if (canAutoApprovePendingCloud(handsFreeCloudEnabled, pendingVisionKind)) {
        VoiceConsentDecision.AutoApproveText
    } else {
        VoiceConsentDecision.RequireExplicitTap
    }
}

enum class VoiceConsentDecision {
    AutoApproveText,
    RequireExplicitTap
}
