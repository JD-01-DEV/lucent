package com.lucent.assistant.ui.settings

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lucent.assistant.AppContainer
import com.lucent.assistant.BuildConfig
import com.lucent.assistant.core.privacy.Capability
import com.lucent.assistant.core.privacy.GrantScope
import com.lucent.assistant.core.privacy.openAppSettings
import com.lucent.assistant.core.privacy.permissionNoticeOffersSettings
import com.lucent.assistant.core.voice.VoicePhase
import com.lucent.assistant.core.voice.VoiceSessionBus
import com.lucent.assistant.core.wake.WakePauseReason
import com.lucent.assistant.core.wake.WakeWordSpec
import com.lucent.assistant.service.WakeWordService
import com.lucent.assistant.ui.components.BrandMark
import com.lucent.assistant.ui.components.ClickableInfoRow
import com.lucent.assistant.ui.components.PrivacyPill
import com.lucent.assistant.ui.components.SectionCard
import com.lucent.assistant.ui.components.SimpleTopBar
import com.lucent.assistant.ui.theme.PrivacyAmber
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    container: AppContainer,
    onOpenPrivacy: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    val wakeStatus by container.wakeRuntime.status.collectAsStateWithLifecycle()
    val voiceState by VoiceSessionBus.state.collectAsStateWithLifecycle()
    // The recognizer only runs during LISTENING; speaking and thinking phases
    // are still an active voice session, but the microphone itself is off.
    val micLive = voiceState.active && voiceState.phase == VoicePhase.LISTENING
    val voiceActive = voiceState.active

    var notice by remember { mutableStateOf<String?>(null) }
    var showPrivacySummary by remember { mutableStateOf(false) }
    var showOnboardingAgain by remember { mutableStateOf(false) }
    var showWakeDisclosure by remember { mutableStateOf(false) }
    var overlayRefresh by remember { mutableIntStateOf(0) }
    var pendingOverlayEnable by remember { mutableStateOf(false) }
    val canDrawOverlays = remember(overlayRefresh) { Settings.canDrawOverlays(context) }
    val overlayLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        overlayRefresh++
    }

    val wakePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val micGranted = container.consentManager.hasSystemPermission(Capability.MICROPHONE)
        val notificationsGranted = Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (micGranted && notificationsGranted) {
            scope.launch {
                container.consentManager.grant(Capability.MICROPHONE, GrantScope.ALWAYS)
                container.settingsRepository.update { it.copy(wakeWordEnabled = true) }
                WakeWordService.start(context)
                notice = "Wake word is on. “${WakeWordSpec.PHRASE}” works with the screen on or off " +
                    "while the ongoing notification stays visible."
            }
        } else {
            scope.launch {
                container.settingsRepository.update { it.copy(wakeWordEnabled = false) }
            }
            WakeWordService.stop(context)
            notice = when {
                !micGranted && !notificationsGranted ->
                    "Wake word needs microphone and notification permission. Nothing is listening. Enable them in Android settings or try again."
                !micGranted ->
                    "Microphone permission was not granted. Wake word stays off and nothing is listening. Enable it in Android settings or try again."
                else ->
                    "Notification permission is needed for the persistent listening indicator. Wake word stays off. Enable it in Android settings or try again."
            }
        }
    }

    fun requestWakePermissions() {
        val permissions = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()
        wakePermissionLauncher.launch(permissions)
    }

    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    var roleRefresh by remember { mutableIntStateOf(0) }
    val roleAvailable = remember(roleRefresh) {
        roleManager?.isRoleAvailable(RoleManager.ROLE_ASSISTANT) == true
    }
    val roleHeld = remember(roleRefresh) {
        roleManager?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true
    }
    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        roleRefresh++
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                roleRefresh++
                overlayRefresh++
                if (pendingOverlayEnable) {
                    pendingOverlayEnable = false
                    val granted = Settings.canDrawOverlays(context)
                    scope.launch {
                        container.settingsRepository.update {
                            it.copy(assistantOverOtherApps = granted)
                        }
                        notice = if (granted) {
                            "Over-app assistant enabled. The sheet can now appear over another app."
                        } else {
                            "Display over other apps was not granted. The assistant stays inside Lucent."
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(Modifier.fillMaxSize()) {
        SimpleTopBar(
            title = "Settings",
            subtitle = "Cloud AI, capabilities, and build details",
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
                    Row(
                        Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        if (permissionNoticeOffersSettings(it)) {
                            TextButton(onClick = { openAppSettings(context) }) {
                                Text("Open settings")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            CloudProviderCard(
                container = container,
                settings = settings,
                onNotice = { notice = it },
                onOpenPrivacy = onOpenPrivacy
            )

            Spacer(Modifier.height(12.dp))

            SectionCard(
                title = "Digital assistant",
                subtitle = "System entry point and on-device actions."
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            when {
                                roleHeld -> "Lucent is your default assistant"
                                roleAvailable -> "Assistant role is available"
                                else -> "Assistant role is unavailable"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            when {
                                roleHeld -> "Android will route the assistant gesture here."
                                roleAvailable -> "Set the role to use the system gesture instead of opening Lucent manually."
                                else -> "This device does not expose the Android assistant role."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    PrivacyPill(
                        text = when {
                            roleHeld -> "Default"
                            roleAvailable -> "Not set"
                            else -> "Unavailable"
                        },
                        icon = Icons.Outlined.AutoAwesome,
                        tint = if (roleHeld) MaterialTheme.colorScheme.primary else PrivacyAmber
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "Open apps, set encrypted reminders, launch alarms and timers, search the web, navigate, " +
                        "and prefill the dialer. Calls, messages, and payments still require your confirmation in the target app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { container.assistantInvocation.request() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Open assistant")
                    }
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = {
                            if (roleHeld) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }.onFailure {
                                    notice = "Android did not open default-app settings."
                                }
                            } else if (roleManager != null && roleAvailable) {
                                runCatching {
                                    roleLauncher.launch(
                                        roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
                                    )
                                }.onFailure {
                                    notice = "Android did not open the assistant role prompt."
                                }
                            } else {
                                notice = "This device does not expose the Android assistant role."
                            }
                        },
                        enabled = roleHeld || (roleAvailable && roleManager != null)
                    ) {
                        Text(if (roleHeld) "Change" else "Set default")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Android owns the power-button hold and the corner swipe. They open whichever app holds the " +
                        "assistant role; some manufacturers reserve the gesture for their own assistant. In that case " +
                        "use the Lucent icon in Chat or the button above.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "For a gesture-independent shortcut, add the \"Ask Lucent\" Quick Settings tile: " +
                        "open Quick Settings, tap Edit, and drag it into the panel. The tile requires an unlocked device.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(
                title = "Voice conversation",
                subtitle = "Hands-free STT and TTS. Audio and synthesized speech are never stored."
            ) {
                VoiceSettingRow(
                    title = "Open the assistant hands-free",
                    description = "Start listening and continue turn by turn when the Digital Assistant opens. Chat stays text-first.",
                    icon = Icons.Outlined.Mic
                ) {
                    Switch(
                        checked = settings.voiceFirstAssistant,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                container.settingsRepository.update { it.copy(voiceFirstAssistant = enabled) }
                                notice = if (enabled) {
                                    "The assistant will open with the microphone ready when consent allows."
                                } else {
                                    "The assistant opens in text mode. Tap the microphone to start a voice session."
                                }
                            }
                        }
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                VoiceSettingRow(
                    title = "Save voice conversations",
                    description = when {
                        !settings.historyEnabled ->
                            "Chat history is off, so voice turns stay temporary even if this is on."
                        settings.saveVoiceConversations ->
                            "Transcripts are appended to encrypted Chat history in this app."
                        else ->
                            "Temporary. Transcripts stay in memory and disappear when the screen or session ends."
                    },
                    icon = Icons.Outlined.Security
                ) {
                    Switch(
                        checked = settings.saveVoiceConversations && settings.historyEnabled,
                        enabled = settings.historyEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                container.settingsRepository.update { it.copy(saveVoiceConversations = enabled) }
                                notice = if (enabled) {
                                    "Saved voice turns use the same encrypted Chat storage as typing."
                                } else {
                                    "Voice conversations are temporary again. Nothing new is written to disk."
                                }
                            }
                        }
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                VoiceSettingRow(
                    title = "Hands-free cloud sends",
                    description = when {
                        !settings.cloudAssistantEnabled ->
                            "Cloud is off. Voice turns answer locally only."
                        settings.voiceCloudAutoApprove ->
                            "After an explicit on-screen acknowledgement of the first-cloud disclosure, text voice requests may go to the cloud without a per-turn prompt. Screenshots, camera frames and attached images still pause for an on-screen approval every time."
                        else ->
                            "The first cloud request shows a disclosure to acknowledge on screen. After that, sensitive text requests and every visual request pause for an on-screen approval."
                    },
                    icon = Icons.Outlined.Cloud
                ) {
                    Switch(
                        checked = settings.voiceCloudAutoApprove,
                        enabled = settings.cloudAssistantEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                container.settingsRepository.update { it.copy(voiceCloudAutoApprove = enabled) }
                                notice = if (enabled) {
                                    "Text voice turns will not stop for per-request cloud approval. Vision always stops for an explicit approval, and the global cloud opt-in still applies."
                                } else {
                                    "Sensitive voice turns pause for on-screen approval."
                                }
                            }
                        }
                    )
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                VoiceSettingRow(
                    title = "Read replies aloud",
                    description = "Use Android's default text-to-speech engine for replies in Chat and the assistant.",
                    icon = Icons.Outlined.GraphicEq
                ) {
                    Switch(
                        checked = settings.autoSpeakReplies,
                        onCheckedChange = { enabled ->
                            scope.launch {
                                container.settingsRepository.update { it.copy(autoSpeakReplies = enabled) }
                            }
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Voice uses the system speech service. Lucent does not keep recordings, raw audio, or " +
                        "synthesized-speech files. Side-effecting actions still need an on-screen confirmation.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(
                title = "Wake word",
                subtitle = "Opt-in, fully on-device listening for “${WakeWordSpec.PHRASE}” with the screen on or off."
            ) {
                VoiceSettingRow(
                    title = "Listen for “${WakeWordSpec.PHRASE}”",
                    description = when {
                        !settings.wakeWordEnabled ->
                            "Off. Requires always-on microphone consent, notification permission and a persistent notification."
                        wakeStatus.listening ->
                            "Listening on-device for “${WakeWordSpec.PHRASE}”. Audio is processed in memory only and never stored."
                        wakeStatus.enabled && wakeStatus.pauseReason != null &&
                            wakeStatus.pauseReason != WakePauseReason.DISABLED ->
                            "On, but paused: ${wakeStatus.pauseReason!!.label.lowercase()}."
                        else ->
                            "On. Starting the on-device listener…"
                    },
                    icon = Icons.Outlined.Mic
                ) {
                    Switch(
                        checked = settings.wakeWordEnabled,
                        onCheckedChange = { enabled ->
                            if (!enabled) {
                                scope.launch {
                                    container.settingsRepository.update { it.copy(wakeWordEnabled = false) }
                                    WakeWordService.stop(context)
                                    container.wakeRuntime.setListening(false, false, WakePauseReason.DISABLED)
                                    notice = "Wake word is off. The microphone is no longer used in the background."
                                }
                            } else {
                                showWakeDisclosure = true
                            }
                        }
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Any voice can trigger it. The bundled open-source detector runs on this device; no account, " +
                        "API key or network call is used. Listening pauses during calls, while another app uses the " +
                        "microphone, and while the assistant is open. If the device is locked, Lucent shows " +
                        "“Unlock to continue” and captures no command audio. After wake, speech recognition runs " +
                        "on-device only and fails closed if unavailable.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(12.dp))

            SectionCard(
                title = "Assistant presentation",
                subtitle = "How the assistant appears when another app asks for it."
            ) {
                VoiceSettingRow(
                    title = "Show over other apps",
                    description = when {
                        settings.assistantOverOtherApps && canDrawOverlays ->
                            "When another app invokes the assistant, the sheet appears over that app. " +
                                "Android keeps a small ongoing notification while the overlay is open."
                        settings.assistantOverOtherApps ->
                            "Android's Display over other apps permission is missing, so the assistant " +
                                "opens inside Lucent for now."
                        else ->
                            "Off. The assistant opens inside Lucent and the app behind is never drawn. " +
                                "Android needs the Display over other apps permission to enable this."
                    },
                    icon = Icons.Outlined.PictureInPictureAlt
                ) {
                    Switch(
                        checked = settings.assistantOverOtherApps,
                        onCheckedChange = { enabled ->
                            when {
                                !enabled -> {
                                    scope.launch {
                                        container.settingsRepository.update {
                                            it.copy(assistantOverOtherApps = false)
                                        }
                                        notice = "The assistant opens inside Lucent again."
                                    }
                                }

                                Settings.canDrawOverlays(context) -> {
                                    scope.launch {
                                        container.settingsRepository.update {
                                            it.copy(assistantOverOtherApps = true)
                                        }
                                        notice = "The sheet may now appear over another app when it invokes the assistant."
                                    }
                                }

                                else -> {
                                    pendingOverlayEnable = true
                                    notice = "Grant Display over other apps to finish enabling this."
                                    runCatching {
                                        overlayLauncher.launch(
                                            Intent(
                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:${context.packageName}")
                                            )
                                        )
                                    }.onFailure {
                                        pendingOverlayEnable = false
                                        notice = "Android did not open the Display over other apps screen."
                                    }
                                }
                            }
                        }
                    )
                }
                if (settings.assistantOverOtherApps && !canDrawOverlays) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                pendingOverlayEnable = true
                                runCatching {
                                    overlayLauncher.launch(
                                        Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                    )
                                }.onFailure {
                                    pendingOverlayEnable = false
                                    notice = "Android did not open the Display over other apps screen."
                                }
                            }
                        ) { Text("Grant permission") }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "This does not grant Lucent access to the other app. Screen context stays a separate, " +
                        "explicit permission and text is read only when you ask about the screen. " +
                        "A screenshot goes to cloud vision only after its own one-time approval. " +
                        "The overlay is FLAG_SECURE, so chat content stays out of screenshots and recents.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                subtitle = "End “this chat” permissions and any active voice session."
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PrivacyPill(
                        when {
                            micLive -> "Microphone live"
                            voiceActive -> "Voice session active"
                            else -> "No microphone session"
                        },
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
                            notice = "Session grants revoked. Close the assistant or Live screen to release the " +
                                "microphone. Always-grants remain until you revoke them in Privacy Hub."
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
                StatusLine("Screen context", "Accessibility text locally · cloud vision per request")
                StatusLine("Cloud vision", "Screen/camera/image only after a one-time approval")
                StatusLine(
                    "Digital assistant",
                    if (roleHeld) "Default assistant · system gesture" else "In-app only · assistant role not set"
                )
                StatusLine("Local actions", "Apps, reminders, alarms, timers, search, maps, dialer")
                StatusLine("AISeal", "Integration point · requires Android 17+ / OEM support")
                StatusLine("At-rest encryption", "AES-256-GCM · Android Keystore")
                StatusLine(
                    "Cloud provider",
                    if (settings.cloudProvider == com.lucent.assistant.core.model.CloudProvider.RELAY) {
                        when {
                            settings.relayBaseUrl.isBlank() -> "Relay · not configured"
                            settings.relayAuthToken.isBlank() -> "Relay · token missing"
                            else -> {
                                val host = runCatching { java.net.URI(settings.relayBaseUrl).host }.getOrNull() ?: "unknown"
                                "Relay · $host · token saved"
                            }
                        }
                    } else {
                        val label = com.lucent.assistant.core.inference.CloudProviders.spec(settings.cloudProvider).label
                        if (settings.apiKey.isBlank()) "$label · no key saved" else "$label · key saved"
                    }
                )
                StatusLine("Cloud transport", "TLS only · relay token and direct keys encrypted at rest")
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

    if (showWakeDisclosure) {
        AlertDialog(
            onDismissRequest = { showWakeDisclosure = false },
            title = { Text("Turn on wake word?") },
            text = {
                Column {
                    PrivacySummaryLine(
                        "Always listening",
                        "Lucent will listen for “${WakeWordSpec.PHRASE}” in a foreground service while the screen is on or off. " +
                            "Android keeps a persistent notification visible the whole time."
                    )
                    PrivacySummaryLine(
                        "On-device only",
                        "The wake detector is bundled in the app and processed in memory. No recording is stored, " +
                            "logged or sent. Any voice can trigger it."
                    )
                    PrivacySummaryLine(
                        "Pauses",
                        "Listening stops during calls, while another app uses the microphone, and while Lucent's assistant is open."
                    )
                    PrivacySummaryLine(
                        "After wake",
                        "Lucent opens the assistant and listens for one turn using Android's on-device speech recognizer only. " +
                            "If on-device recognition is unavailable it fails closed instead of using the network."
                    )
                    PrivacySummaryLine(
                        "Locked",
                        "If the device is locked, Lucent shows “Unlock to continue” and captures no command audio."
                    )
                    PrivacySummaryLine(
                        "Permissions",
                        "You will be asked for microphone and notification permission. Microphone consent is kept as " +
                            "Allow always until you revoke it in Privacy Hub or turn wake word off."
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showWakeDisclosure = false
                    requestWakePermissions()
                }) { Text("Turn on") }
            },
            dismissButton = {
                TextButton(onClick = { showWakeDisclosure = false }) { Text("Cancel") }
            }
        )
    }

    if (showPrivacySummary) {
        AlertDialog(
            onDismissRequest = { showPrivacySummary = false },
            title = { Text("Privacy summary") },
            text = {
                Column {
                    PrivacySummaryLine("Collection", "No account and no ad ID. Only your chats, encrypted on-device, and minimal metadata if history is on.")
                    PrivacySummaryLine("On-device", "Screen text, attachments and sensitive summaries stay local by default. Screen shots, camera frames and images go to cloud only with a separate one-time vision approval.")
                    PrivacySummaryLine("Cloud", "Opt-in. General requests may use your relay; sensitive requests and every visual payload require a new approval. TLS only.")
                    PrivacySummaryLine("Training", "Never. No training pipeline, no telemetry SDKs, no sale of data.")
                    PrivacySummaryLine("Retention", "Auto-delete 3/36 months or manual. Deleting removes encrypted files and attachments.")
                    PrivacySummaryLine("Control", "Per-use / this-chat / always scopes, revocable in Privacy Hub. End session stops Live and this-chat grants.")
                    PrivacySummaryLine("Limits", "AISeal is not in this alpha. Relay and upstream retention depend on your server and model provider.")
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
private fun VoiceSettingRow(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    control: @Composable () -> Unit
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        control()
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
