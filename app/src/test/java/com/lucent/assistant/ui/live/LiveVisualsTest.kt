package com.lucent.assistant.ui.live

import com.lucent.assistant.core.voice.VoicePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveVisualsTest {

    @Test
    fun `phase mapping keeps voice states distinct`() {
        assertEquals(
            LiveVisual.LISTENING,
            liveVisualFor(VoicePhase.LISTENING, sessionActive = true, muted = false)
        )
        assertEquals(
            LiveVisual.THINKING,
            liveVisualFor(VoicePhase.THINKING, sessionActive = true, muted = false)
        )
        assertEquals(
            LiveVisual.SPEAKING,
            liveVisualFor(VoicePhase.SPEAKING, sessionActive = true, muted = false)
        )
        assertEquals(
            LiveVisual.ATTENTION,
            liveVisualFor(VoicePhase.AWAITING_CONSENT, sessionActive = true, muted = false)
        )
        assertEquals(
            LiveVisual.ATTENTION,
            liveVisualFor(VoicePhase.AWAITING_ACTION, sessionActive = true, muted = false)
        )
        assertEquals(
            LiveVisual.ERROR,
            liveVisualFor(VoicePhase.ERROR, sessionActive = false, muted = false)
        )
        assertEquals(
            LiveVisual.ENDED,
            liveVisualFor(VoicePhase.ENDED, sessionActive = false, muted = false)
        )
        assertEquals(
            LiveVisual.IDLE,
            liveVisualFor(VoicePhase.IDLE, sessionActive = false, muted = false)
        )
    }

    @Test
    fun `muted overrides listening and an un-muted pause is distinct`() {
        assertEquals(
            LiveVisual.MUTED,
            liveVisualFor(VoicePhase.LISTENING, sessionActive = true, muted = true)
        )
        assertEquals(
            LiveVisual.PAUSED,
            liveVisualFor(VoicePhase.PAUSED, sessionActive = true, muted = false)
        )
        assertEquals(
            LiveVisual.MUTED,
            liveVisualFor(VoicePhase.PAUSED, sessionActive = true, muted = true)
        )
    }

    @Test
    fun `labels and hints are present for every state`() {
        LiveVisual.entries.forEach { visual ->
            assertTrue(liveVisualLabel(visual).isNotBlank())
            assertTrue(liveVisualHint(visual).isNotBlank())
        }
    }

    @Test
    fun `listening amplitude follows the microphone level`() {
        val quiet = liveAmplitude(LiveVisual.LISTENING, 0f)
        val loud = liveAmplitude(LiveVisual.LISTENING, 1f)
        assertTrue(loud > quiet)
        assertTrue(quiet in 0f..1f)
        assertTrue(loud in 0f..1f)
    }

    @Test
    fun `muted and ended amplitudes stay low`() {
        assertTrue(liveAmplitude(LiveVisual.MUTED, 1f) < 0.1f)
        assertTrue(liveAmplitude(LiveVisual.PAUSED, 1f) < 0.1f)
        assertTrue(liveAmplitude(LiveVisual.ENDED, 1f) < 0.1f)
    }

    @Test
    fun `elapsed formatting handles minutes and hours`() {
        assertEquals("00:00", formatLiveElapsed(0))
        assertEquals("01:05", formatLiveElapsed(65))
        assertEquals("59:59", formatLiveElapsed(3599))
        assertEquals("1:00:00", formatLiveElapsed(3600))
        assertEquals("1:01:01", formatLiveElapsed(3661))
    }

    @Test
    fun `microphone rms is normalized and clamped`() {
        assertEquals(0f, normalizeMicLevel(-20f))
        assertEquals(1f, normalizeMicLevel(20f))
        assertEquals(0.5f, normalizeMicLevel(4f))
        assertEquals(0f, normalizeMicLevel(Float.NaN))
    }

    @Test
    fun `millis convert to whole seconds`() {
        assertEquals(0L, liveElapsedFromMillis(0))
        assertEquals(1L, liveElapsedFromMillis(1000))
        assertEquals(1L, liveElapsedFromMillis(1499))
        assertEquals(2L, liveElapsedFromMillis(1500))
    }
}
