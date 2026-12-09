package com.lucent.assistant.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Compact, persistent opt-in for reading each new reply aloud. */
@Composable
fun AutoSpeakToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    FilterChip(
        selected = checked,
        onClick = { onCheckedChange(!checked) },
        label = { Text("Auto-speak", style = MaterialTheme.typography.labelSmall) },
        leadingIcon = {
            Icon(
                if (checked) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
        },
        modifier = modifier
    )
}

/**
 * Speaks each newly completed assistant reply when auto-speak is enabled.
 *
 * Turning the setting on, or switching conversations, establishes a baseline so
 * existing messages are never replayed. [messageId] must identify the latest
 * finished, non-error assistant reply; [busy] keeps the effect quiet until the
 * stream finishes. The caller owns the [SpeechPlayback] lifecycle.
 */
@Composable
fun AutoSpeakEffect(
    enabled: Boolean,
    playback: SpeechPlayback,
    conversationKey: String?,
    messageId: String?,
    text: String?,
    busy: Boolean
) {
    var lastSpokenId by remember { mutableStateOf<String?>(null) }
    var lastConversationKey by remember { mutableStateOf<String?>(null) }
    var wasEnabled by remember { mutableStateOf(false) }

    LaunchedEffect(enabled, conversationKey, messageId, text, busy) {
        if (!enabled) {
            wasEnabled = false
            return@LaunchedEffect
        }
        val justEnabled = !wasEnabled
        val changedConversation = conversationKey != lastConversationKey
        wasEnabled = true
        lastConversationKey = conversationKey
        if (justEnabled || changedConversation) {
            // Never replay history when the toggle is switched on or the user
            // opens another conversation.
            lastSpokenId = messageId
            return@LaunchedEffect
        }
        val id = messageId ?: return@LaunchedEffect
        val content = text ?: return@LaunchedEffect
        if (busy || id == lastSpokenId) return@LaunchedEffect
        lastSpokenId = id
        playback.speak(content, id)
    }
}
