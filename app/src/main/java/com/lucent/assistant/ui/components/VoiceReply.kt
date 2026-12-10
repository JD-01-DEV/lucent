package com.lucent.assistant.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * Speaks each newly completed reply while a hands-free voice session is active.
 * Existing replies are baselined when the session starts, so opening the screen
 * never replays history. [onFinished] lets the caller reopen the microphone.
 */
@Composable
fun VoiceReplyEffect(
    active: Boolean,
    playback: SpeechPlayback,
    replyId: String?,
    replyText: String?,
    busy: Boolean,
    onStart: () -> Unit,
    onFinished: (Boolean) -> Unit
) {
    var lastSpokenId by remember { mutableStateOf<String?>(null) }
    var wasActive by remember { mutableStateOf(false) }

    LaunchedEffect(active, replyId, replyText, busy) {
        if (!active) {
            wasActive = false
            return@LaunchedEffect
        }
        // Baseline whatever is already on screen when the session opens so old
        // replies are never replayed, then speak each new completed reply.
        if (!wasActive) {
            wasActive = true
            lastSpokenId = replyId
            return@LaunchedEffect
        }
        val id = replyId ?: return@LaunchedEffect
        val text = replyText ?: return@LaunchedEffect
        if (busy || id == lastSpokenId) return@LaunchedEffect
        lastSpokenId = id
        onStart()
        val started = playback.speak(text, id) { success -> onFinished(success) }
        if (!started) onFinished(false)
    }
}
