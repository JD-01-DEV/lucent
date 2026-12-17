package com.lucent.assistant.core.wake

/**
 * Fixed, auditable description of the bundled wake-word engine and phrase.
 * The keyword file and tokens live in `assets/wake/` and are covered by tests.
 */
object WakeWordSpec {
    const val PHRASE = "Hey Lucent"
    const val KEYWORD_LABEL = "HEY_LUCENT"
    const val KEYWORDS_ASSET = "wake/keywords.txt"
    const val TOKENS_ASSET = "wake/tokens.txt"
    const val ENCODER_ASSET = "wake/encoder.int8.onnx"
    const val DECODER_ASSET = "wake/decoder.onnx"
    const val JOINER_ASSET = "wake/joiner.int8.onnx"

    /**
     * espeak-style phoneme tokens for “Hey Lucent” (/heɪ ˈluːsənt/) understood by
     * the sherpa-onnx zh-en KWS model. Keep this in sync with keywords.txt.
     */
    const val KEYWORD_LINE = "HH EY1 L UW1 S AH0 N T @HEY_LUCENT"
    const val SAMPLE_RATE = 16000
    const val KEYWORDS_SCORE = 1.5f
    const val KEYWORDS_THRESHOLD = 0.25f
}

enum class WakePauseReason(val label: String) {
    DISABLED("Off"),
    PERMISSION("Microphone or notification permission is off"),
    CALL("Paused during a call"),
    OTHER_APP_MIC("Paused: another app is using the microphone"),
    ASSISTANT("Paused while Lucent is open"),
    ENGINE("Wake detector unavailable")
}

data class WakeGateInput(
    val featureEnabled: Boolean,
    val microphoneConsent: Boolean,
    val systemPermission: Boolean,
    val inCall: Boolean,
    val otherAppRecording: Boolean,
    val assistantActive: Boolean,
    val engineAvailable: Boolean = true,
    /** API 33+ requires POST_NOTIFICATIONS so the listening indicator is visible. */
    val notificationPermission: Boolean = true
)

sealed interface WakeGateResult {
    data object Listening : WakeGateResult
    data class Paused(val reason: WakePauseReason) : WakeGateResult
}

enum class WakeTrigger {
    OPEN_AND_LISTEN,
    SHOW_UNLOCK,
    IGNORE
}

enum class WakeTurnStart {
    START_ON_DEVICE,
    SHOW_UNLOCK,
    MICROPHONE_REQUIRED,
    ON_DEVICE_STT_UNAVAILABLE
}

/**
 * Pure, unit-tested gating for background wake capture and the wake-initiated
 * assistant turn. Capture fails closed on every missing consent or conflict.
 */
object WakeWordPolicy {
    fun gate(input: WakeGateInput): WakeGateResult {
        if (!input.featureEnabled) return WakeGateResult.Paused(WakePauseReason.DISABLED)
        if (!input.microphoneConsent || !input.systemPermission || !input.notificationPermission) {
            return WakeGateResult.Paused(WakePauseReason.PERMISSION)
        }
        if (input.inCall) return WakeGateResult.Paused(WakePauseReason.CALL)
        if (input.otherAppRecording) return WakeGateResult.Paused(WakePauseReason.OTHER_APP_MIC)
        if (input.assistantActive) return WakeGateResult.Paused(WakePauseReason.ASSISTANT)
        if (!input.engineAvailable) return WakeGateResult.Paused(WakePauseReason.ENGINE)
        return WakeGateResult.Listening
    }

    fun onWake(input: WakeGateInput, keyguardLocked: Boolean): WakeTrigger {
        if (gate(input) !is WakeGateResult.Listening) return WakeTrigger.IGNORE
        return if (keyguardLocked) WakeTrigger.SHOW_UNLOCK else WakeTrigger.OPEN_AND_LISTEN
    }

    /**
     * After “Hey Lucent”, a turn is captured only when unlocked, consented and
     * an on-device recognizer exists. There is no network-STT fallback.
     */
    fun wakeTurn(
        keyguardLocked: Boolean,
        microphoneConsent: Boolean,
        onDeviceSttAvailable: Boolean
    ): WakeTurnStart = when {
        keyguardLocked -> WakeTurnStart.SHOW_UNLOCK
        !microphoneConsent -> WakeTurnStart.MICROPHONE_REQUIRED
        !onDeviceSttAvailable -> WakeTurnStart.ON_DEVICE_STT_UNAVAILABLE
        else -> WakeTurnStart.START_ON_DEVICE
    }
}
