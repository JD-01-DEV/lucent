package com.lucent.assistant.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lucent.assistant.core.inference.CloudFirstUseDisclosure
import com.lucent.assistant.core.privacy.Capability
import com.lucent.assistant.core.privacy.GrantScope

/**
 * Explains the capability before the OS prompt. The scope choice is an
 * app-level grant; Android's runtime permission is still requested separately.
 */
@Composable
fun ConsentScopeDialog(
    capability: Capability,
    onDismiss: () -> Unit,
    onChooseScope: (GrantScope) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
        title = { Text("Allow ${capability.label.lowercase()}?") },
        text = {
            Column {
                Text(
                    capability.rationale,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    "Choose how long Lucent may use it:",
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(Modifier.height(8.dp))
                GrantScope.entries.forEach { scope ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onChooseScope(scope) },
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    scope.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    scope.explanation,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Lucent also invokes Android's own permission prompt. You can revoke either layer at any time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Not now") }
        }
    )
}

@Composable
fun ExplicitCloudDialog(
    disclosure: String,
    categoryLabels: List<String>,
    onDecline: () -> Unit,
    onApprove: () -> Unit,
    isVision: Boolean = false
) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text(if (isVision) "Send this image to cloud?" else "Send this request to cloud?") },
        text = {
            Column {
                Text(
                    disclosure,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                )
                if (categoryLabels.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Included categories: ${categoryLabels.joinToString()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    if (isVision) {
                        "This one-time approval covers only the image or screen shown in this request. " +
                            "It is not saved to chat history or reused for later context. Declining sends nothing."
                    } else {
                        "This is a one-time approval. Declining keeps the request on-device and sends nothing."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onApprove) { Text(if (isVision) "Send image once" else "Send once") }
        },
        dismissButton = {
            TextButton(onClick = onDecline) { Text("Keep local") }
        }
    )
}

@Composable
fun FirstCloudDisclosureDialog(
    disclosure: CloudFirstUseDisclosure,
    categoryLabels: List<String>,
    onDecline: () -> Unit,
    onAcknowledge: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text("Before your first cloud request") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 400.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "Cloud assistance is on, but nothing has been sent yet. " +
                        "Acknowledge this one-time disclosure to continue. Declining sends nothing.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                FirstCloudDisclosureSections(
                    disclosure = disclosure,
                    categoryLabels = categoryLabels
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onAcknowledge) {
                Text(
                    if (disclosure.requiresPerRequestConsent) {
                        "Acknowledge & continue"
                    } else {
                        "Acknowledge & send"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDecline) { Text("Keep local") }
        }
    )
}

/** Shared first-cloud disclosure copy for dialogs and inline cards. */
@Composable
fun FirstCloudDisclosureSections(
    disclosure: CloudFirstUseDisclosure,
    categoryLabels: List<String>,
    modifier: Modifier = Modifier
) {
    Column(modifier) {
        FirstCloudDisclosureSection(
            label = "Destination",
            text = "${disclosure.destination} ${disclosure.transport}."
        )
        Spacer(Modifier.height(10.dp))
        FirstCloudDisclosureSection(label = "What is sent", text = disclosure.whatIsSent)
        Spacer(Modifier.height(10.dp))
        FirstCloudDisclosureSection(label = "Retention", text = disclosure.retention)
        if (disclosure.destinationNote.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                disclosure.destinationNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (categoryLabels.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                "This request includes: ${categoryLabels.joinToString()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (disclosure.requiresPerRequestConsent) {
            Spacer(Modifier.height(10.dp))
            Text(
                "A separate one-time approval card still follows. Acknowledging this screen sends nothing.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FirstCloudDisclosureSection(label: String, text: String) {
    Column {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium
        )
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
fun ScreenConsentInfoDialog(
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Screen context is off") },
        text = {
            Text(
                "Lucent can read the visible screen only when you ask a question. Password fields are redacted " +
                    "and Lucent's own UI is excluded.\n\nFor a screen question, Lucent may capture one in-memory " +
                    "screenshot. It is sent to your configured cloud model only after a separate one-time approval " +
                    "card for that request; otherwise screen content stays on this device.\n\n" +
                    "Enable \"Lucent screen context\" in Android Accessibility settings.",
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            TextButton(onClick = onOpenSettings) { Text("Open settings") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
