package com.lucent.assistant.ui.live

import com.lucent.assistant.core.voice.VoicePhase
import kotlin.math.roundToLong

/**
 * Presentation-only state for the Live surface. Keeping the mapping pure makes
 * the waveform and labels testable without an Android context.
 */
enum class LiveVisual {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    MUTED,
    PAUSED,
    ATTENTION,
    ERROR,
    ENDED
}

fun liveVisualFor(
    phase: VoicePhase,
    sessionActive: Boolean,
    muted: Boolean
): LiveVisual = when {
    phase == VoicePhase.ERROR -> LiveVisual.ERROR
    phase == VoicePhase.AWAITING_CONSENT || phase == VoicePhase.AWAITING_ACTION -> LiveVisual.ATTENTION
    phase == VoicePhase.LISTENING -> if (muted) LiveVisual.MUTED else LiveVisual.LISTENING
    phase == VoicePhase.THINKING -> LiveVisual.THINKING
    phase == VoicePhase.SPEAKING -> LiveVisual.SPEAKING
    phase == VoicePhase.PAUSED -> if (muted) LiveVisual.MUTED else LiveVisual.PAUSED
    phase == VoicePhase.ENDED -> LiveVisual.ENDED
    muted -> LiveVisual.MUTED
    sessionActive -> LiveVisual.LISTENING
    else -> LiveVisual.IDLE
}

fun liveVisualLabel(visual: LiveVisual): String = when (visual) {
    LiveVisual.IDLE -> "Ready"
    LiveVisual.LISTENING -> "Listening"
    LiveVisual.THINKING -> "Thinking"
    LiveVisual.SPEAKING -> "Speaking"
    LiveVisual.MUTED -> "Muted"
    LiveVisual.PAUSED -> "Paused"
    LiveVisual.ATTENTION -> "Needs you"
    LiveVisual.ERROR -> "Needs attention"
    LiveVisual.ENDED -> "Ended"
}

fun liveVisualHint(visual: LiveVisual): String = when (visual) {
    LiveVisual.IDLE -> "Tap start, then just talk."
    LiveVisual.LISTENING -> "Speak naturally. Lucent answers aloud."
    LiveVisual.THINKING -> "Preparing a reply through your privacy router."
    LiveVisual.SPEAKING -> "Tap the wave or the mic to interrupt."
    LiveVisual.MUTED -> "Microphone is muted. Tap the mic to resume."
    LiveVisual.PAUSED -> "Listening paused. Tap the mic to resume."
    LiveVisual.ATTENTION -> "Review the card below to continue."
    LiveVisual.ERROR -> "End this session and try again."
    LiveVisual.ENDED -> "Start another conversation when you're ready."
}

/**
 * Target waveform energy for a state. [level] is a normalized 0..1 microphone
 * or speech envelope value supplied by the host.
 */
fun liveAmplitude(visual: LiveVisual, level: Float): Float {
    val input = level.coerceIn(0f, 1f)
    return when (visual) {
        LiveVisual.IDLE -> 0.07f + input * 0.04f
        LiveVisual.LISTENING -> 0.16f + input * 0.84f
        LiveVisual.THINKING -> 0.13f + input * 0.10f
        LiveVisual.SPEAKING -> 0.52f + input * 0.48f
        LiveVisual.MUTED -> 0.035f
        LiveVisual.PAUSED -> 0.035f
        LiveVisual.ATTENTION -> 0.28f + input * 0.10f
        LiveVisual.ERROR -> 0.03f
        LiveVisual.ENDED -> 0.02f
    }.coerceIn(0f, 1f)
}

/** SpeechRecognizer reports roughly -2..10 dB; map it into a stable 0..1 range. */
fun normalizeMicLevel(rmsDb: Float): Float {
    if (!rmsDb.isFinite()) return 0f
    return ((rmsDb + 2f) / 12f).coerceIn(0f, 1f)
}

/** Compact mm:ss, or h:mm:ss for long sessions. */
fun formatLiveElapsed(seconds: Long): String {
    val total = seconds.coerceAtLeast(0)
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val secs = total % 60
    return if (hours > 0) {
        "${hours}:${minutes.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
    } else {
        "${minutes.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
    }
}

fun liveElapsedFromMillis(millis: Long): Long =
    (millis.coerceAtLeast(0) / 1000f).roundToLong()
