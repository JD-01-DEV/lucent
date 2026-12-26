package com.lucent.assistant.ui.privacy

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lucent.assistant.AppContainer
import com.lucent.assistant.core.voice.VoicePhase
import com.lucent.assistant.core.voice.VoiceSessionBus
import com.lucent.assistant.core.inference.CloudTarget
import com.lucent.assistant.core.inference.resolveCloudTarget
import com.lucent.assistant.core.inference.spec
import com.lucent.assistant.core.model.ActivityEntry
import com.lucent.assistant.core.model.ActivityEventType
import com.lucent.assistant.core.model.RetentionOptions
import com.lucent.assistant.core.privacy.Capability
import com.lucent.assistant.core.privacy.GrantScope
import com.lucent.assistant.core.privacy.openAppSettings
import com.lucent.assistant.core.privacy.permissionNoticeOffersSettings
import com.lucent.assistant.core.screen.ScreenAccess
import com.lucent.assistant.core.screen.ScreenContextProvider
import com.lucent.assistant.core.wake.WakePauseReason
import com.lucent.assistant.service.WakeWordService
import com.lucent.assistant.ui.components.BrandMark
import com.lucent.assistant.ui.components.ConsentScopeDialog
import com.lucent.assistant.ui.components.PrivacyDot
import com.lucent.assistant.ui.components.PrivacyPill
import com.lucent.assistant.ui.components.SectionCard
import com.lucent.assistant.ui.components.SettingRow
import com.lucent.assistant.ui.components.SimpleTopBar
import com.lucent.assistant.ui.components.relativeTime
import com.lucent.assistant.ui.theme.PrivacyGreen
import com.lucent.assistant.ui.theme.PrivacyRed
import kotlinx.coroutines.launch

private enum class DeleteTarget { CHATS, ACTIVITY, ALL }

@Composable
fun PrivacyHubScreen(
    container: AppContainer,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    val activity by container.activityRepository.archive.collectAsStateWithLifecycle()
    val grants by container.consentManager.ledger.grants.collectAsStateWithLifecycle()
    val voiceState by VoiceSessionBus.state.collectAsStateWithLifecycle()
    val wakeStatus by container.wakeRuntime.status.collectAsStateWithLifecycle()
    val screenConnected by ScreenContextProvider.connected.collectAsStateWithLifecycle()

    var resumeTick by remember { mutableStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Read the tick so OS permission changes are reflected after returning to the app.
    val permissionSnapshot = resumeTick

    var notice by remember { mutableStateOf<String?>(null) }
    var consentCapability by remember { mutableStateOf<Capability?>(null) }
    var pendingCapability by remember { mutableStateOf<Capability?>(null) }
    var pendingScope by remember { mutableStateOf(GrantScope.SESSION) }
    var showRetentionDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<DeleteTarget?>(null) }
    var showCloudDisclosure by remember { mutableStateOf(false) }
    var showAllActivity by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val capability = pendingCapability
        val chosen = pendingScope
        pendingCapability = null
        if (granted && capability != null) {
            scope.launch {
                container.consentManager.grant(capability, chosen)
                logPermission(container, capability, chosen)
                notice = "${capability.label} is now available under the ${chosen.label.lowercase()} scope."
            }
        } else if (capability != null) {
            notice = "${capability.label} permission was not granted."
        }
    }

    val screenEnabled = ScreenAccess.isEnabled(context) || ScreenContextProvider.isAvailable()
    val micLive = voiceState.active && voiceState.phase == VoicePhase.LISTENING
    val ttsLive = voiceState.active && voiceState.phase == VoicePhase.SPEAKING
    val cloudTarget = resolveCloudTarget(settings)
    val cloudDestination = when (cloudTarget) {
        is CloudTarget.Relay -> "Relay: ${cloudTarget.host}"
        is CloudTarget.Direct -> "${cloudTarget.provider.spec.label}: ${cloudTarget.host}"
        null -> if (settings.cloudProvider == com.lucent.assistant.core.model.CloudProvider.RELAY) {
            when {
                settings.relayBaseUrl.isBlank() -> "No relay configured"
                settings.relayAuthToken.isBlank() -> "Relay access token missing"
                else -> "Relay not ready"
            }
        } else {
            "${settings.cloudProvider.spec.label}: not ready"
        }
    }
    val insecureTransport = when (cloudTarget) {
        is CloudTarget.Relay -> cloudTarget.baseUrl.startsWith("http://")
        is CloudTarget.Direct -> cloudTarget.baseUrl.startsWith("http://")
        null -> false
    }
    val cloudKeyDetail = if (settings.cloudProvider == com.lucent.assistant.core.model.CloudProvider.RELAY) {
        if (insecureTransport) {
            "API keys live on the server, never in this app. The relay access token is encrypted on this device. This relay uses unencrypted HTTP."
        } else {
            "API keys live on the server, never in this app. The relay access token is encrypted on this device; TLS is required."
        }
    } else if (settings.apiKey.isBlank()) {
        "No key stored. Optional for a local endpoint; anything sent uses ${if (insecureTransport) "unencrypted HTTP" else "TLS"}."
    } else {
        "Key encrypted on this device, sent only to this provider over ${if (insecureTransport) "unencrypted HTTP" else "TLS"}."
    }

    Column(Modifier.fillMaxSize()) {
        SimpleTopBar(
            title = "Privacy Hub",
            subtitle = "Controls, receipts, and data deletion",
            leading = { BrandMark(36.dp) },
            actions = {
                PrivacyPill(
                    if (screenEnabled) "Screen on" else "Screen off",
                    icon = Icons.Outlined.Accessibility
                )
            }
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
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        if (permissionNoticeOffersSettings(it)) {
                            TextButton(onClick = { openAppSettings(context) }) {
                                Text("Open settings")
                            }
                        }
                        TextButton(onClick = { notice = null }) { Text("Dismiss") }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            SectionCard(
                title = "Right now",
                subtitle = "Indicators are visible whenever a sensor or local screen reader is active."
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    PrivacyDot(active = micLive, label = "Microphone")
                    PrivacyDot(active = ttsLive, label = "Speech output")
                    PrivacyDot(active = screenConnected, label = "Screen reader")
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PrivacyDot(active = wakeStatus.listening, label = "Wake word")
                    Text(
                        when {
                            !settings.wakeWordEnabled -> "Wake word off"
                            wakeStatus.listening -> "Wake word listening on-device"
                            wakeStatus.enabled && wakeStatus.pauseReason != null &&
                                wakeStatus.pauseReason != WakePauseReason.DISABLED -> wakeStatus.pauseReason!!.label
                            else -> "Wake word starting"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Android's own microphone, camera and screen indicators remain authoritative. Lucent adds its own dots " +
                        "for screen context and wake-word listening; wake audio is processed in memory only.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(
                title = "Permissions",
                subtitle = "Lucent asks only when a feature needs access, and enforces a second app-level scope."
            ) {
                PermissionRow(
                    icon = Icons.Outlined.Mic,
                    title = "Microphone",
                    scope = grants[Capability.MICROPHONE],
                    osGranted = container.consentManager.hasSystemPermission(Capability.MICROPHONE),
                    onManage = { consentCapability = Capability.MICROPHONE },
                    onRevoke = {
                        scope.launch {
                            val wakeWasOn = container.settingsRepository.settings.value.wakeWordEnabled
                            container.consentManager.revoke(Capability.MICROPHONE)
                            WakeWordService.stop(container.appContext)
                            container.wakeRuntime.setListening(false, false, WakePauseReason.DISABLED)
                            container.wakeRuntime.setLockedPrompt(false)
                            notice = if (wakeWasOn) {
                                "Microphone access revoked inside Lucent. Wake word was turned off and stopped. " +
                                    "The Android permission can also be removed in system settings."
                            } else {
                                "Microphone access revoked inside Lucent. The Android permission can also be removed in system settings."
                            }
                        }
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                PermissionRow(
                    icon = Icons.Outlined.CameraAlt,
                    title = "Camera",
                    scope = grants[Capability.CAMERA],
                    osGranted = container.consentManager.hasSystemPermission(Capability.CAMERA),
                    onManage = { consentCapability = Capability.CAMERA },
                    onRevoke = {
                        scope.launch {
                            container.consentManager.revoke(Capability.CAMERA)
                            notice = "Camera access revoked inside Lucent."
                        }
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                PermissionRow(
                    icon = Icons.Outlined.Notifications,
                    title = "Notifications",
                    scope = grants[Capability.NOTIFICATIONS],
                    osGranted = container.consentManager.hasSystemPermission(Capability.NOTIFICATIONS),
                    onManage = { consentCapability = Capability.NOTIFICATIONS },
                    onRevoke = {
                        scope.launch {
                            container.consentManager.revoke(Capability.NOTIFICATIONS)
                            notice = "Notification access revoked inside Lucent."
                        }
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                PermissionRow(
                    icon = Icons.Outlined.PhotoLibrary,
                    title = "Photos",
                    scope = null,
                    osGranted = true,
                    onManage = null,
                    onRevoke = null,
                    note = "Scoped via the Android photo picker. Lucent never requests your whole library.",
                    key = permissionSnapshot
                )
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Accessibility, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Screen context", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            if (screenEnabled) "Accessibility service enabled. Snapshots occur only on request." else "Off. Enable in Android Accessibility settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { ScreenAccess.openSettings(context) }) {
                        Text(if (screenEnabled) "Manage" else "Enable")
                    }
                }
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = { openAppSettings(context) }
                ) {
                    Text("Open Android app permissions")
                }
                Text(
                    "Revoking inside Lucent blocks the feature immediately. Android Settings controls the OS layer independently.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(
                title = "Activity & retention",
                subtitle = "History is separate from model training."
            ) {
                SettingRow(
                    title = "Save chat history",
                    description = "Encrypted on this device for continuity. Turn off to stop new saves.",
                    control = {
                        Switch(
                            checked = settings.historyEnabled,
                            onCheckedChange = { enabled ->
                                scope.launch {
                                    container.settingsRepository.update { it.copy(historyEnabled = enabled) }
                                    notice = if (enabled) {
                                        "History saving is on. Existing items are kept until deleted or auto-deleted."
                                    } else {
                                        "History saving is off. New messages will not be written to disk."
                                    }
                                }
                            }
                        )
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SettingRow(
                    title = "Auto-delete",
                    description = "A daily on-device job removes older chats, activity metadata, and attachments.",
                    control = {
                        TextButton(onClick = { showRetentionDialog = true }) {
                            Text(RetentionOptions.label(settings.autoDeleteMonths))
                        }
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SettingRow(
                    title = "Used to train generative AI",
                    description = "No training pipeline exists. This control is locked off, independent of history.",
                    control = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PrivacyPill("Never", icon = Icons.Outlined.Lock)
                        }
                    }
                )
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SettingRow(
                    title = "Third-party analytics",
                    description = "No telemetry SDKs. Diagnostics stay on-device.",
                    control = { PrivacyPill("None", icon = Icons.Outlined.Shield) }
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { deleteTarget = DeleteTarget.ACTIVITY }) {
                        Text("Clear activity")
                    }
                    TextButton(onClick = { deleteTarget = DeleteTarget.CHATS }) {
                        Text("Delete chats")
                    }
                }
                Button(
                    onClick = { deleteTarget = DeleteTarget.ALL },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Delete all local data")
                }
                Text(
                    "Deletion removes encrypted chat files, attachment ciphertext, and activity metadata. It cannot be undone.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(
                title = "Cloud processing",
                subtitle = "Opt-in only. Visual payloads need a separate one-time approval for every request."
            ) {
                SettingRow(
                    title = "Cloud assistance",
                    description = if (settings.cloudAssistantEnabled) {
                        "On. General requests may use ${if (settings.cloudProvider == com.lucent.assistant.core.model.CloudProvider.RELAY) "your relay" else "a direct provider"}. Sensitive requests ask again, every time."
                    } else {
                        "Off. Requests stay local, or are declined if no local model can handle them."
                    },
                    control = {
                        Switch(
                            checked = settings.cloudAssistantEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) showCloudDisclosure = true
                                else scope.launch {
                                    container.settingsRepository.update { it.copy(cloudAssistantEnabled = false) }
                                    notice = "Cloud assistance is off. Nothing new will be sent."
                                }
                            }
                        )
                    }
                )
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Cloud, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            cloudDestination,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            cloudKeyDetail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onOpenSettings) { Text("Configure") }
                }
                Spacer(Modifier.height(8.dp))
                DisclosureLine(
                    "Transport",
                    if (insecureTransport) {
                        "Unencrypted HTTP because insecure HTTP is enabled. Prompts and any saved key are visible on the network."
                    } else {
                        "TLS. Plaintext HTTP is disabled for this destination."
                    }
                )
                DisclosureLine("At rest", "Chat copies are encrypted locally. Direct keys and the relay access token are encrypted on this device; relay retention is server-controlled and should be zero-log.")
                DisclosureLine("Training", "Lucent has no training pipeline. Relay retention and the upstream provider's terms apply; a production relay should forward an explicit no-training policy.")
                DisclosureLine("Escalation", "Sensitive categories require a one-time approval each time; declining sends nothing.")
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(
                title = "On-device processing",
                subtitle = "Sensitive work defaults to the device."
            ) {
                InfoLine(
                    icon = Icons.Outlined.PhoneAndroid,
                    title = "Extractive engine",
                    detail = "Summaries and quizzes run locally with no network request."
                )
                InfoLine(
                    icon = Icons.Outlined.Key,
                    title = "Storage",
                    detail = "AES-256-GCM files; keys generated in Android Keystore. Backups are disabled."
                )
                InfoLine(
                    icon = Icons.Outlined.Shield,
                    title = "AISeal",
                    detail = "Android 17+ hardware-isolated processing is a documented integration point. This alpha uses a no-network local fallback."
                )
                InfoLine(
                    icon = Icons.Outlined.PhoneAndroid,
                    title = "Gemini Nano",
                    detail = if (container.aicoreDetected) {
                        "AICore is present, but the preview adapter is not compiled into this alpha. No on-device LLM is claimed."
                    } else {
                        "AICore not detected. No on-device LLM is available; sensitive cloud escalation requires confirmation."
                    }
                )
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(
                title = "Interaction activity",
                subtitle = "Metadata only: never prompts, screen text, or model output."
            ) {
                val entries = if (showAllActivity) activity.entries else activity.entries.take(10)
                if (activity.entries.isEmpty()) {
                    Text(
                        "No activity recorded. History may be off, or nothing has happened yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    entries.forEach { entry ->
                        ActivityRow(entry)
                    }
                    if (activity.entries.size > 10) {
                        TextButton(onClick = { showAllActivity = !showAllActivity }) {
                            Text(if (showAllActivity) "Show fewer" else "Show all ${activity.entries.size}")
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Surface(
                Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Privacy by construction", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "No accounts, no ad IDs, no telemetry SDKs. Chat content is never logged. Screen snapshots exist only in memory. " +
                            "Cloud is a deliberate, revocable exception, not the default.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    consentCapability?.let { capability ->
        ConsentScopeDialog(
            capability = capability,
            onDismiss = { consentCapability = null },
            onChooseScope = { chosen ->
                consentCapability = null
                if (container.consentManager.hasSystemPermission(capability)) {
                    scope.launch {
                        container.consentManager.grant(capability, chosen)
                        logPermission(container, capability, chosen)
                        notice = "${capability.label}: ${chosen.label}."
                    }
                } else {
                    pendingCapability = capability
                    pendingScope = chosen
                    capability.permission?.let { permissionLauncher.launch(it) }
                        ?: run {
                            notice = "Android manages this permission automatically."
                        }
                }
            }
        )
    }

    if (showRetentionDialog) {
        AlertDialog(
            onDismissRequest = { showRetentionDialog = false },
            title = { Text("Auto-delete after") },
            text = {
                Column {
                    RetentionOptions.values.forEach { months ->
                        val selected = settings.autoDeleteMonths == months
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    showRetentionDialog = false
                                    scope.launch {
                                        container.settingsRepository.update { it.copy(autoDeleteMonths = months) }
                                        container.dataLifecycle.applyRetentionPolicy()
                                        container.notifyDataDeleted()
                                        notice = "Retention set to ${RetentionOptions.label(months).lowercase()}. Older local data was purged."
                                    }
                                },
                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(RetentionOptions.label(months), modifier = Modifier.weight(1f))
                                if (selected) Text("Current", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Shortening retention deletes older items immediately. “Until I delete it” still keeps encrypted data on this device.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showRetentionDialog = false }) { Text("Cancel") } }
        )
    }

    if (showCloudDisclosure) {
        AlertDialog(
            onDismissRequest = { showCloudDisclosure = false },
            title = { Text("Turn on cloud assistance?") },
            text = {
                Column {
                    Text(
                        "General requests can then leave this device over TLS through your relay or a direct provider after you acknowledge a " +
                            "separate first-cloud disclosure on your first cloud request. Enabling cloud sends nothing by itself. " +
                            "Sensitive requests and every screenshot, camera frame or image still require a separate per-request approval. " +
                            "Visual payloads are never part of future context.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "$cloudDestination. Cloud is off by default, cloud output is marked in every reply, and you can turn this off at any time.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (cloudTarget == null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Cloud is not ready yet, so requests will be declined until you finish the configuration in Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showCloudDisclosure = false
                    scope.launch {
                        container.settingsRepository.update {
                            it.copy(cloudAssistantEnabled = true)
                        }
                        notice = "Cloud assistance is on. Nothing has been sent yet; your first cloud request will show a disclosure to acknowledge. Sensitive requests still ask each time."
                    }
                }) { Text("Turn on cloud") }
            },
            dismissButton = {
                TextButton(onClick = { showCloudDisclosure = false }) { Text("Keep local") }
            }
        )
    }

    deleteTarget?.let { target ->
        val title = when (target) {
            DeleteTarget.CHATS -> "Delete all chats?"
            DeleteTarget.ACTIVITY -> "Clear interaction activity?"
            DeleteTarget.ALL -> "Delete all local data?"
        }
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(title) },
            text = {
                Text(
                    when (target) {
                        DeleteTarget.CHATS ->
                            "This permanently deletes every encrypted chat and attachment copy on this device. It cannot be undone."
                        DeleteTarget.ACTIVITY ->
                            "This permanently clears activity metadata on this device. It cannot be undone."
                        DeleteTarget.ALL ->
                            "This permanently deletes encrypted chats, attachments, activity, reminders, consent choices and relay settings " +
                                "on this device, then returns to onboarding. It cannot recall anything already processed by a cloud relay."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    scope.launch {
                        when (target) {
                            DeleteTarget.CHATS -> {
                                container.dataLifecycle.deleteChats()
                                container.notifyDataDeleted()
                                notice = "Chat history and encrypted attachments deleted."
                            }
                            DeleteTarget.ACTIVITY -> {
                                container.dataLifecycle.deleteActivity()
                                notice = "Interaction activity cleared."
                            }
                            DeleteTarget.ALL -> {
                                container.dataLifecycle.deleteAllData()
                                container.notifyDataDeleted()
                                notice = "All local data deleted."
                            }
                        }
                    }
                }) {
                    Text("Delete", color = PrivacyRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PermissionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    scope: GrantScope?,
    osGranted: Boolean,
    onManage: (() -> Unit)?,
    onRevoke: (() -> Unit)?,
    note: String? = null,
    key: Any? = null
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                when {
                    note != null -> note
                    scope == null && !osGranted -> "Not granted"
                    scope == null -> "OS permission granted · no app scope"
                    !osGranted -> "Revoked in Android Settings · app scope ${scope.label.lowercase()}"
                    else -> "${scope.label} · Android permission on"
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (scope != null && osGranted) PrivacyGreen else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (onManage != null) {
            TextButton(onClick = onManage) { Text("Manage") }
        }
        if (scope != null && onRevoke != null) {
            TextButton(onClick = onRevoke) {
                Text("Revoke", color = PrivacyRed)
            }
        }
    }
}

@Composable
private fun DisclosureLine(title: String, detail: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(82.dp)
        )
        Text(detail, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun InfoLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(9.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ActivityRow(entry: ActivityEntry) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(
                    when (entry.type) {
                        ActivityEventType.SCREEN_CONTEXT -> PrivacyGreen
                        ActivityEventType.ACTION -> PrivacyRed
                        ActivityEventType.LIVE_SESSION -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    }
                )
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(entry.label, style = MaterialTheme.typography.bodySmall)
            Text(
                buildString {
                    append(relativeTime(entry.createdAt))
                    entry.routeKind?.let { append(" · ${it.name.lowercase().replace('_', ' ')}") }
                    if (entry.categories.isNotEmpty()) append(" · ${entry.categories.joinToString { it.label }}")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private suspend fun logPermission(
    container: AppContainer,
    capability: Capability,
    scope: GrantScope
) {
    val current = container.settingsRepository.settings.value
    if (!current.historyEnabled) return
    container.activityRepository.add(
        ActivityEntry(
            type = ActivityEventType.PERMISSION,
            label = "Permission: ${capability.label} · ${scope.label}",
            routeKind = null
        )
    )
}
