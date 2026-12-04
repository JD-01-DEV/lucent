package com.lucent.assistant.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lucent.assistant.AppContainer
import com.lucent.assistant.BuildConfig
import com.lucent.assistant.core.live.LiveSessionBus
import com.lucent.assistant.core.live.LiveStatus
import com.lucent.assistant.core.privacy.RelayUrlPolicy
import com.lucent.assistant.service.LiveSessionService
import com.lucent.assistant.ui.components.BrandMark
import com.lucent.assistant.ui.components.ClickableInfoRow
import com.lucent.assistant.ui.components.PrivacyPill
import com.lucent.assistant.ui.components.SectionCard
import com.lucent.assistant.ui.components.SimpleTopBar
import com.lucent.assistant.ui.theme.PrivacyGreen
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    container: AppContainer,
    onOpenPrivacy: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    val liveState by LiveSessionBus.state.collectAsStateWithLifecycle()
    val micLive = liveState.status == LiveStatus.CONNECTED && liveState.microphoneActive

    var relayInput by remember(settings.relayBaseUrl) { mutableStateOf(settings.relayBaseUrl) }
    var relayError by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var showPrivacySummary by remember { mutableStateOf(false) }
    var showOnboardingAgain by remember { mutableStateOf(false) }

    val active = liveState.status == LiveStatus.CONNECTED || liveState.status == LiveStatus.CONNECTING

    Column(Modifier.fillMaxSize()) {
        SimpleTopBar(
            title = "Settings",
            subtitle = "Relay, capabilities, and build details",
            leading = { BrandMark(36.dp) }
        )

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 26.dp)
        ) {
            notice?.let {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                }
                Spacer(Modifier.height(12.dp))
            }

            SectionCard(
                title = "Cloud relay",
                subtitle = "The only network destination for model requests. No API keys on this device."
            ) {
                OutlinedTextField(
                    value = relayInput,
                    onValueChange = {
                        relayInput = it
                        relayError = null
                    },
                    label = { Text("HTTPS relay origin") },
                    placeholder = { Text("https://relay.example.com") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = relayError != null,
                    supportingText = {
                        Text(
                            relayError ?: "TLS required. Localhost HTTP is allowed in debug builds only.",
                            color = if (relayError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (relayInput.isBlank()) {
                                scope.launch {
                                    container.settingsRepository.update { it.copy(relayBaseUrl = "") }
                                    notice = "Relay cleared. Cloud requests and Live are unavailable until a relay is set."
                                }
                            } else {
                                RelayUrlPolicy.normalizeBase(relayInput)
                                    .onSuccess { normalized ->
                                        scope.launch {
                                            container.settingsRepository.update { it.copy(relayBaseUrl = normalized) }
                                            relayInput = normalized
                                            relayError = null
                                            notice = "Relay saved locally. The app stores only the HTTPS origin, never credentials."
                                        }
                                    }
                                    .onFailure { relayError = it.message ?: "Invalid relay URL." }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save relay")
                    }
                    OutlinedButton(
                        onClick = {
                            relayInput = ""
                            scope.launch {
                                container.settingsRepository.update { it.copy(relayBaseUrl = "") }
                                notice = "Relay removed."
                            }
                        }
                    ) {
                        Text("Clear")
                    }
                }
                Spacer(Modifier.height(10.dp))
                ClickableInfoRow(
                    title = "API keys stay server-side",
                    detail = "Run /relay with a server environment secret. The client only knows this origin.",
                    icon = Icons.Outlined.Cloud,
                    onClick = null
                )
                ClickableInfoRow(
                    title = "Cloud is a separate control",
                    detail = if (settings.cloudAssistantEnabled) "Enabled in Privacy Hub; sensitive requests ask each time." else "Disabled by default. Turn it on only in Privacy Hub.",
                    icon = Icons.Outlined.Lock,
                    tint = PrivacyGreen,
                    onClick = onOpenPrivacy
                )
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(
                title = "App integrations",
                subtitle = "Planned; no OAuth tokens or connectors are present in this alpha."
            ) {
                IntegrationRow(Icons.Outlined.Mail, "Gmail", "Find and draft email through a scoped relay integration.")
                IntegrationRow(Icons.Outlined.CalendarMonth, "Calendar", "Read availability and propose events.")
                IntegrationRow(Icons.Outlined.PhotoLibrary, "Photos", "Search selected albums; never the whole library by default.")
                IntegrationRow(Icons.Outlined.PlayCircle, "YouTube", "Summarize opted-in videos.")
                IntegrationRow(Icons.Outlined.Search, "Search", "Private search via the relay, without an ad ID.")
                Spacer(Modifier.height(8.dp))
                Text(
                    "Deliberately not connected: integrations require OAuth brokering, per-scope consent, and an audit trail. " +
                        "Lucent will not ship a fake toggle that implies access it does not have.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(
                title = "Session",
                subtitle = "End “this chat” permissions and any active Live stream."
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PrivacyPill(
                        if (micLive) "Microphone live" else "No microphone session",
                        icon = Icons.Outlined.StopCircle,
                        tint = if (micLive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        scope.launch {
                            container.consentManager.endSession()
                            if (active) LiveSessionService.stop(context)
                            notice = "Session grants revoked. Always-grants remain until you revoke them in Privacy Hub."
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.StopCircle, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("End session")
                }
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(
                title = "Technical status",
                subtitle = "What is actually compiled into this build."
            ) {
                StatusLine("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                StatusLine("On-device LLM", "Not compiled · AICore ${if (container.aicoreDetected) "detected" else "not detected"}")
                StatusLine("Local extractive engine", "Available · summaries, quizzes, smart fallback")
                StatusLine("Screen context", "Accessibility service · local-only, in-memory")
                StatusLine("AISeal", "Integration point · requires Android 17+ / OEM support")
                StatusLine("At-rest encryption", "AES-256-GCM · Android Keystore")
                StatusLine("Cloud relay", if (settings.relayBaseUrl.isBlank()) "Not configured" else "Configured · ${runCatching { java.net.URI(settings.relayBaseUrl).host }.getOrNull() ?: "unknown"}")
                StatusLine("Relay transport", "TLS enforced in release; live requires WSS")
                StatusLine("Telemetry", "None")
                StatusLine("Training use", "None · locked off")
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(
                title = "About Lucent",
                subtitle = "Privacy-first assistant alpha"
            ) {
                ClickableInfoRow(
                    title = "Privacy summary",
                    detail = "On-device by default, explicit cloud, no training, no ads.",
                    icon = Icons.Outlined.Security,
                    onClick = { showPrivacySummary = true }
                )
                ClickableInfoRow(
                    title = "Review onboarding",
                    detail = "See the privacy model again and adjust defaults.",
                    icon = Icons.Outlined.Info,
                    onClick = { showOnboardingAgain = true }
                )
                Text(
                    "Lucent is an independent privacy-first reference implementation. It is not affiliated with Google. " +
                        "Gemini and Android are trademarks of Google LLC.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }

    if (showPrivacySummary) {
        AlertDialog(
            onDismissRequest = { showPrivacySummary = false },
            title = { Text("Privacy summary") },
            text = {
                Column {
                    PrivacySummaryLine("Collection", "No account and no ad ID. Only your chats, encrypted on-device, and minimal metadata if history is on.")
                    PrivacySummaryLine("On-device", "Screen context, attachments and sensitive summaries stay local. Screen data never has a cloud path.")
                    PrivacySummaryLine("Cloud", "Opt-in. General requests may use your relay; sensitive requests require a new approval. TLS only.")
                    PrivacySummaryLine("Training", "Never. No training pipeline, no telemetry SDKs, no sale of data.")
                    PrivacySummaryLine("Retention", "Auto-delete 3/36 months or manual. Deleting removes encrypted files and attachments.")
                    PrivacySummaryLine("Control", "Per-use / this-chat / always scopes, revocable in Privacy Hub. End session stops Live and this-chat grants.")
                    PrivacySummaryLine("Limits", "AISeal and cloud vision are not in this alpha. Relay logs and upstream retention depend on your server.")
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacySummary = false }) { Text("Close") }
            }
        )
    }

    if (showOnboardingAgain) {
        AlertDialog(
            onDismissRequest = { showOnboardingAgain = false },
            title = { Text("Review onboarding?") },
            text = {
                Text(
                    "This returns to the privacy onboarding screens. Your existing chats and permissions are not deleted.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showOnboardingAgain = false
                    scope.launch {
                        container.settingsRepository.update { it.copy(onboardingComplete = false) }
                    }
                }) { Text("Review") }
            },
            dismissButton = {
                TextButton(onClick = { showOnboardingAgain = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun IntegrationRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(7.dp))
                PrivacyPill("Not connected", icon = Icons.Outlined.Lock)
            }
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StatusLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(138.dp)
        )
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PrivacySummaryLine(title: String, detail: String) {
    Column(Modifier.padding(vertical = 5.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
