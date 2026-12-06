package com.lucent.assistant.ui.live

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lucent.assistant.AppContainer
import com.lucent.assistant.core.live.LiveSessionBus
import com.lucent.assistant.core.live.LiveStatus
import com.lucent.assistant.core.privacy.Capability
import com.lucent.assistant.core.privacy.GrantScope
import com.lucent.assistant.core.privacy.RelayUrlPolicy
import com.lucent.assistant.core.screen.ScreenContextProvider
import com.lucent.assistant.service.LiveSessionService
import com.lucent.assistant.ui.components.BrandMark
import com.lucent.assistant.ui.components.ConsentScopeDialog
import com.lucent.assistant.ui.components.LucentGradient
import com.lucent.assistant.ui.components.PrivacyDot
import com.lucent.assistant.ui.components.PrivacyPill
import com.lucent.assistant.ui.components.SectionCard
import com.lucent.assistant.ui.components.SimpleTopBar
import com.lucent.assistant.ui.theme.PrivacyGreen
import com.lucent.assistant.ui.theme.PrivacyRed
import kotlinx.coroutines.launch

@Composable
fun LiveScreen(
    container: AppContainer,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    val state by LiveSessionBus.state.collectAsStateWithLifecycle()
    val lines by LiveSessionBus.lines.collectAsStateWithLifecycle()
    val screenConnected by ScreenContextProvider.connected.collectAsStateWithLifecycle()

    val relayReady = settings.relayBaseUrl.isNotBlank() &&
        RelayUrlPolicy.normalizeBase(settings.relayBaseUrl).isSuccess
    val active = state.status == LiveStatus.CONNECTED || state.status == LiveStatus.CONNECTING
    var showMicConsent by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var pendingGrantScope by remember { mutableStateOf(GrantScope.SESSION) }

    fun startSessionNow() {
        LiveSessionBus.reset()
        LiveSessionService.start(context, settings.relayBaseUrl)
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        scope.launch {
            container.consentManager.grant(Capability.NOTIFICATIONS, GrantScope.SESSION)
        }
        if (!granted) {
            notice = "Live will start, but Android will hide the notification. The system still shows the microphone indicator."
        }
        startSessionNow()
    }

    fun beginSession() {
        val needsNotificationPermission = Build.VERSION.SDK_INT >= 33 &&
            !container.consentManager.hasSystemPermission(Capability.NOTIFICATIONS)
        if (needsNotificationPermission) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startSessionNow()
        }
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            scope.launch {
                container.consentManager.grant(Capability.MICROPHONE, pendingGrantScope)
                if (pendingGrantScope == GrantScope.ONCE) container.consentManager.consumeOnce(Capability.MICROPHONE)
                beginSession()
            }
        } else {
            notice = "Microphone permission is required for a Live session."
        }
    }

    val startLive: () -> Unit = {
        when {
            !relayReady -> {
                notice = "Live requires a relay. Direct API providers are used for chat only; add an HTTPS relay in Settings."
            }
            container.consentManager.canUse(Capability.MICROPHONE) -> {
                beginSession()
            }
            else -> showMicConsent = true
        }
    }

    Column(Modifier.fillMaxSize()) {
        SimpleTopBar(
            title = "Live",
            subtitle = if (active) "Session in progress" else "Real-time voice · ephemeral by default",
            leading = { BrandMark(36.dp) },
            actions = {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                }
            }
        )

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(LucentGradient)
                    .padding(22.dp)
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PrivacyPill(
                            text = if (active) "Microphone live" else "Not listening",
                            icon = Icons.Outlined.Mic,
                            tint = androidx.compose.ui.graphics.Color.White
                        )
                        Spacer(Modifier.weight(1f))
                        Icon(
                            Icons.Outlined.GraphicEq,
                            contentDescription = null,
                            tint = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f)
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                    Text(
                        if (active) "I'm listening." else "Talk, don't type.",
                        style = MaterialTheme.typography.headlineMedium,
                        color = androidx.compose.ui.graphics.Color.White
                    )
                    Spacer(Modifier.height(7.dp))
                    Text(
                        "Live streams ephemeral PCM audio to your self-hosted relay. Lucent never stores the audio or transcript on disk. Direct API providers in Settings are not used for Live.",
                        style = MaterialTheme.typography.bodySmall,
                        color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.85f)
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrivacyPill(
                            "On-device indicator",
                            icon = Icons.Outlined.Mic,
                            tint = androidx.compose.ui.graphics.Color.White
                        )
                        PrivacyPill(
                            "No recording",
                            icon = Icons.Outlined.CloudOff,
                            tint = androidx.compose.ui.graphics.Color.White
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrivacyDot(active = state.microphoneActive, label = "Mic")
                PrivacyDot(active = screenConnected, label = "Screen context")
                PrivacyDot(active = active, label = "Relay")
            }
            Spacer(Modifier.height(16.dp))

            when {
                !relayReady -> SetupCard(onOpenSettings = onOpenSettings)
                active -> ActiveSessionCard(
                    statusText = state.message,
                    lines = lines.map { it.text },
                    onStop = {
                        LiveSessionService.stop(context)
                        notice = null
                    }
                )
                else -> {
                    SectionCard(
                        title = "Start a private Live session",
                        subtitle = "Microphone audio begins only after you confirm."
                    ) {
                        Button(
                            onClick = startLive,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Start Live")
                        }
                        Spacer(Modifier.height(9.dp))
                        Text(
                            "If you choose “Allow once”, the microphone grant is consumed as soon as the session starts.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    state.message.takeIf { state.status == LiveStatus.ERROR || state.status == LiveStatus.STOPPED }?.let {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            color = if (state.status == LiveStatus.ERROR) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            notice?.let {
                Spacer(Modifier.height(12.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionCard(
                title = "What Live can access",
                subtitle = "Every capability is opt-in and visibly indicated."
            ) {
                CapabilityLine(Icons.Outlined.Mic, "Microphone", "Active during a session only; streamed for that session.")
                CapabilityLine(Icons.Outlined.Translate, "Languages", "The connected model handles translation; locale metadata is passed in-session.")
                CapabilityLine(Icons.Outlined.PhoneAndroid, "Screen context", "Local-only Accessibility snapshots; never sent on the Live audio path.")
                CapabilityLine(Icons.Outlined.CameraAlt, "Camera / screen share", "Not enabled in this alpha. Requires the AISeal-backed executor.", planned = true)
            }

            Spacer(Modifier.height(14.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.07f))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "The notification permission shows the required Live indicator. You can manage it in Privacy Hub.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (showMicConsent) {
        ConsentScopeDialog(
            capability = Capability.MICROPHONE,
            onDismiss = { showMicConsent = false },
            onChooseScope = { chosen ->
                showMicConsent = false
                pendingGrantScope = chosen
                if (container.consentManager.hasSystemPermission(Capability.MICROPHONE)) {
                    scope.launch {
                        container.consentManager.grant(Capability.MICROPHONE, chosen)
                        if (chosen == GrantScope.ONCE) container.consentManager.consumeOnce(Capability.MICROPHONE)
                        beginSession()
                    }
                } else {
                    pendingGrantScope = chosen
                    val permission = Capability.MICROPHONE.permission
                    if (permission != null) micLauncher.launch(permission)
                }
            }
        )
    }
}

@Composable
private fun SetupCard(onOpenSettings: () -> Unit) {
    SectionCard(
        title = "Connect your Live relay",
        subtitle = "Keys stay on the server. The app only knows the HTTPS endpoint."
    ) {
        Text(
            "Lucent does not ship an API key. Run the relay in /relay with your own server-side secret, expose it over TLS, and paste its HTTPS origin in Settings. Live always uses the relay; direct chat providers are configured separately. Until then, Live remains disabled.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        FilledTonalButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Text("Open Settings")
        }
    }
}

@Composable
private fun ActiveSessionCard(
    statusText: String,
    lines: List<String>,
    onStop: () -> Unit
) {
    SectionCard(
        title = "Session active",
        subtitle = statusText
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(PrivacyGreen.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(30.dp),
                    strokeWidth = 2.dp,
                    color = PrivacyGreen
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Microphone live", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(
                    "Audio is in memory only. Stop ends the stream immediately.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onStop,
            modifier = Modifier.fillMaxWidth(),
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = PrivacyRed
            )
        ) {
            Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Stop Live")
        }
        if (lines.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text("In-memory captions", style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.height(4.dp))
            Column {
                lines.takeLast(8).forEach { line ->
                    Text(
                        line,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 3.dp)
                    )
                }
            }
            Text(
                "Captions disappear when the process ends.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CapabilityLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String,
    planned: Boolean = false
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                if (planned) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Not in alpha",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
