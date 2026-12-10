package com.lucent.assistant.ui.live

import android.Manifest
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lucent.assistant.AppContainer
import com.lucent.assistant.core.privacy.Capability
import com.lucent.assistant.core.privacy.GrantScope
import com.lucent.assistant.core.voice.VoicePhase
import com.lucent.assistant.ui.components.BrandMark
import com.lucent.assistant.ui.components.ConsentScopeDialog
import com.lucent.assistant.ui.components.LucentGradient
import com.lucent.assistant.ui.components.PrivacyPill
import com.lucent.assistant.ui.components.RouteBadge
import com.lucent.assistant.ui.components.SectionCard
import com.lucent.assistant.ui.components.SimpleTopBar
import com.lucent.assistant.ui.components.VoiceRecognizer
import com.lucent.assistant.ui.components.rememberSpeechPlayback
import com.lucent.assistant.ui.components.rememberVoiceRecognizer
import com.lucent.assistant.ui.theme.PrivacyGreen
import com.lucent.assistant.ui.theme.PrivacyRed
import kotlinx.coroutines.launch

@Composable
fun LiveScreen(
    container: AppContainer,
    onOpenSettings: () -> Unit
) {
    val viewModel: LiveViewModel = viewModel(factory = LiveViewModel.factory(container))
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val speech = rememberSpeechPlayback()
    val listState = rememberLazyListState()
    val lifecycleOwner = LocalLifecycleOwner.current

    var showMicConsent by remember { mutableStateOf(false) }
    var pendingGrantScope by remember { mutableStateOf(GrantScope.SESSION) }
    var permissionNotice by remember { mutableStateOf<String?>(null) }
    var typed by remember { mutableStateOf("") }

    val voice = rememberVoiceRecognizer(object : VoiceRecognizer.Listener {
        override fun onReady() = Unit
        override fun onEndOfSpeech() = Unit
        override fun onPartial(text: String) = viewModel.onPartial(text)
        override fun onFinal(text: String) = viewModel.onFinalTranscript(text)
        override fun onError(code: Int) = viewModel.onRecognitionError(code)
        override fun onRmsChanged(level: Float) = Unit
    })

    fun startSessionNow() {
        permissionNotice = null
        viewModel.startSession()
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scope.launch {
                container.consentManager.grant(Capability.MICROPHONE, pendingGrantScope)
                if (pendingGrantScope == GrantScope.ONCE) {
                    container.consentManager.consumeOnce(Capability.MICROPHONE)
                }
                startSessionNow()
            }
        } else {
            permissionNotice = "Microphone permission is required for a voice conversation."
        }
    }

    val startLive: () -> Unit = {
        if (container.consentManager.canUse(Capability.MICROPHONE)) {
            startSessionNow()
        } else {
            showMicConsent = true
        }
    }

    // Listening is driven by the ViewModel phase. Any non-listening phase stops
    // the recognizer so TTS is never fed back into the microphone.
    LaunchedEffect(state.sessionActive, state.phase, state.listenNonce) {
        if (state.sessionActive && state.phase == VoicePhase.LISTENING) {
            if (!voice.start()) viewModel.onRecognizerUnavailable()
        } else {
            voice.cancel()
        }
    }

    LaunchedEffect(state.speechRequest?.turnId) {
        val request = state.speechRequest ?: return@LaunchedEffect
        val started = speech.speak(request.text, request.turnId) { success ->
            viewModel.onSpeechFinished(success)
        }
        if (!started) viewModel.onSpeechUnavailable(speech.error)
    }

    // A new turn, a typed interrupt, or the end of a session clears the request.
    LaunchedEffect(state.speechRequest) {
        if (state.speechRequest == null) speech.stop()
    }

    LaunchedEffect(state.sessionActive) {
        if (!state.sessionActive) speech.stop()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                speech.stop()
                viewModel.pauseForBackground()
                voice.cancel()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        onDispose {
            voice.cancel()
            speech.stop()
            viewModel.endSession()
        }
    }

    LaunchedEffect(state.turns.size, state.partialTranscript.isNotEmpty(), state.phase) {
        val count = listState.layoutInfo.totalItemsCount
        if (count > 0) listState.scrollToItem(count - 1)
    }

    val active = state.sessionActive
    val saving = settings.historyEnabled && settings.saveVoiceConversations
    val cloudLabel = when {
        !settings.cloudAssistantEnabled -> "Cloud off · local replies only"
        settings.voiceCloudAutoApprove -> "Hands-free cloud · no per-turn prompts"
        else -> "Cloud asks before sensitive sends"
    }

    Column(Modifier.fillMaxSize()) {
        SimpleTopBar(
            title = "Live",
            subtitle = when {
                active -> phaseLabel(state.phase)
                state.phase == VoicePhase.PAUSED -> "Voice conversation paused"
                state.phase == VoicePhase.ENDED -> "Conversation ended"
                else -> "Hands-free voice · STT + TTS"
            },
            leading = { BrandMark(36.dp) },
            actions = {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.turns.isEmpty()) {
                item("hero") {
                    LiveHero(
                        active = active,
                        saving = saving,
                        cloudLabel = cloudLabel,
                        onStart = startLive
                    )
                }
                item("meta") {
                    LiveMeta(
                        saving = saving,
                        cloudLabel = cloudLabel,
                        onOpenSettings = onOpenSettings
                    )
                }
            } else {
                item("status") {
                    VoiceStatusCard(
                        phase = state.phase,
                        partial = state.partialTranscript,
                        saved = saving
                    )
                }
                items(state.turns, key = { it.id }) { turn ->
                    LiveTurnBubble(turn)
                }
                if (state.partialTranscript.isNotBlank()) {
                    item("partial") {
                        LivePartialBubble(state.partialTranscript)
                    }
                }
            }

            state.notice?.let { notice ->
                item("notice") {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                notice,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = viewModel::dismissNotice) { Text("Dismiss") }
                        }
                    }
                }
            }

            permissionNotice?.let { notice ->
                item("permission") {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            notice,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            state.pendingConsent?.let { pending ->
                item("consent") {
                    CloudConsentCard(
                        disclosure = pending.disclosure,
                        categories = pending.categories.map { it.label },
                        onApprove = viewModel::approveCloudConsent,
                        onDecline = viewModel::declineCloudConsent
                    )
                }
            }

            state.pendingAction?.let { action ->
                item("action") {
                    ActionConfirmCard(
                        title = action.title,
                        description = action.description,
                        onRun = viewModel::confirmAction,
                        onCancel = viewModel::cancelAction
                    )
                }
            }
        }

        LiveControls(
            state = state,
            typed = typed,
            onTypedChange = { typed = it },
            onSendTyped = {
                val text = typed
                typed = ""
                viewModel.submitTyped(text)
            },
            onStart = startLive,
            onResume = viewModel::resumeSession,
            onEnd = viewModel::endSession,
            onSkipSpeech = viewModel::skipSpeech
        )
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
                        if (chosen == GrantScope.ONCE) {
                            container.consentManager.consumeOnce(Capability.MICROPHONE)
                        }
                        startSessionNow()
                    }
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        )
    }
}

@Composable
private fun LiveHero(
    active: Boolean,
    saving: Boolean,
    cloudLabel: String,
    onStart: () -> Unit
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
                    tint = Color.White
                )
                Spacer(Modifier.weight(1f))
                Icon(Icons.Outlined.GraphicEq, contentDescription = null, tint = Color.White.copy(alpha = 0.85f))
            }
            Spacer(Modifier.height(22.dp))
            Text(
                "Talk, don't type.",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )
            Spacer(Modifier.height(7.dp))
            Text(
                "Lucent listens with Android's default speech service, answers with your normal privacy router, " +
                    "and reads the reply aloud. Audio and synthesized speech are never stored.",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.88f)
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrivacyPill(
                    if (saving) "Saved to Chat" else "Temporary",
                    icon = Icons.Outlined.Lock,
                    tint = Color.White
                )
                PrivacyPill(
                    "No recording",
                    icon = Icons.Outlined.CloudOff,
                    tint = Color.White
                )
            }
            Spacer(Modifier.height(18.dp))
            Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Start conversation")
            }
        }
    }
}

@Composable
private fun LiveMeta(
    saving: Boolean,
    cloudLabel: String,
    onOpenSettings: () -> Unit
) {
    SectionCard(
        title = "How this session works",
        subtitle = "Continuous turns with a tap to interrupt."
    ) {
        MetaLine(
            icon = Icons.Outlined.Mic,
            title = "Turn-taking",
            detail = "Speak one turn at a time. After the reply finishes speaking, Lucent listens again automatically."
        )
        MetaLine(
            icon = Icons.Outlined.Lock,
            title = "Retention",
            detail = if (saving) {
                "This conversation is appended to encrypted Chat history. Change this in Settings."
            } else {
                "Temporary. Turns disappear when the session or screen ends. Change this in Settings."
            }
        )
        MetaLine(
            icon = Icons.Outlined.Shield,
            title = "Cloud policy",
            detail = "$cloudLabel. The global cloud opt-in still controls whether cloud is used at all."
        )
        Spacer(Modifier.height(4.dp))
        FilledTonalButton(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
            Text("Open voice settings")
        }
    }
}

@Composable
private fun MetaLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(17.dp)
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun VoiceStatusCard(
    phase: VoicePhase,
    partial: String,
    saved: Boolean
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(
                        when (phase) {
                            VoicePhase.ERROR -> PrivacyRed.copy(alpha = 0.14f)
                            VoicePhase.PAUSED -> MaterialTheme.colorScheme.surfaceVariant
                            else -> PrivacyGreen.copy(alpha = 0.14f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                when (phase) {
                    VoicePhase.THINKING -> CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = PrivacyGreen
                    )
                    VoicePhase.SPEAKING -> Icon(
                        Icons.Outlined.GraphicEq,
                        contentDescription = null,
                        tint = PrivacyGreen
                    )
                    VoicePhase.ERROR -> Icon(
                        Icons.Outlined.Stop,
                        contentDescription = null,
                        tint = PrivacyRed
                    )
                    VoicePhase.PAUSED -> Icon(
                        Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> Icon(Icons.Outlined.Mic, contentDescription = null, tint = PrivacyGreen)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(phaseLabel(phase), style = MaterialTheme.typography.titleMedium)
                Text(
                    partial.ifBlank { phaseDetail(phase) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    if (saved) "Saving to encrypted Chat" else "Temporary · in memory only",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun LiveTurnBubble(turn: LiveTurn) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (turn.fromUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = if (turn.fromUser) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
            } else {
                MaterialTheme.colorScheme.surface
            },
            shape = RoundedCornerShape(
                topStart = if (turn.fromUser) 18.dp else 6.dp,
                topEnd = if (turn.fromUser) 6.dp else 18.dp,
                bottomStart = 18.dp,
                bottomEnd = 18.dp
            )
        ) {
            Column(Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
                Text(
                    turn.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (turn.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                if (!turn.fromUser && (turn.route != null || turn.streaming)) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (turn.streaming) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(11.dp),
                                strokeWidth = 1.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                "Receiving…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (turn.route != null) {
                            RouteBadge(turn.route)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LivePartialBubble(text: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
        Surface(
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
            shape = RoundedCornerShape(18.dp)
        ) {
            Column(Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
                Text("Listening…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(text, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun LiveControls(
    state: LiveUiState,
    typed: String,
    onTypedChange: (String) -> Unit,
    onSendTyped: () -> Unit,
    onStart: () -> Unit,
    onResume: () -> Unit,
    onEnd: () -> Unit,
    onSkipSpeech: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.97f),
        tonalElevation = 3.dp
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (state.sessionActive) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.phase == VoicePhase.PAUSED) {
                        Button(onClick = onResume, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Resume")
                        }
                    }
                    if (state.speechRequest != null) {
                        OutlinedButton(onClick = onSkipSpeech, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Stop speaking")
                        }
                    }
                    OutlinedButton(onClick = onEnd, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("End")
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = typed,
                    onValueChange = onTypedChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Type instead…") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSendTyped() }),
                    trailingIcon = {
                        FilledIconButton(
                            onClick = onSendTyped,
                            enabled = typed.isNotBlank()
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send typed turn")
                        }
                    }
                )
            } else {
                Button(onClick = onStart, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (state.phase == VoicePhase.ENDED) "Start another conversation" else "Start conversation")
                }
            }
        }
    }
}

@Composable
private fun CloudConsentCard(
    disclosure: String,
    categories: List<String>,
    onApprove: () -> Unit,
    onDecline: () -> Unit
) {
    SectionCard(
        title = "Approve this cloud turn",
        subtitle = "A sensitive request needs your approval before it leaves the device."
    ) {
        if (categories.isNotEmpty()) {
            Text(
                "Categories: ${categories.joinToString()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
        }
        Text(disclosure, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onApprove, modifier = Modifier.weight(1f)) { Text("Approve once") }
            OutlinedButton(onClick = onDecline, modifier = Modifier.weight(1f)) { Text("Keep local") }
        }
    }
}

@Composable
private fun ActionConfirmCard(
    title: String,
    description: String,
    onRun: () -> Unit,
    onCancel: () -> Unit
) {
    SectionCard(
        title = "Confirm on screen",
        subtitle = "Voice cannot run a side-effecting action without this check."
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(4.dp))
        Text(
            description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onRun, modifier = Modifier.weight(1f)) { Text("Run") }
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancel") }
        }
    }
}

private fun phaseLabel(phase: VoicePhase): String = when (phase) {
    VoicePhase.IDLE -> "Not listening"
    VoicePhase.LISTENING -> "Listening"
    VoicePhase.THINKING -> "Thinking"
    VoicePhase.SPEAKING -> "Speaking"
    VoicePhase.AWAITING_CONSENT -> "Cloud approval needed"
    VoicePhase.AWAITING_ACTION -> "Confirmation needed"
    VoicePhase.PAUSED -> "Paused"
    VoicePhase.ENDED -> "Conversation ended"
    VoicePhase.ERROR -> "Needs attention"
}

private fun phaseDetail(phase: VoicePhase): String = when (phase) {
    VoicePhase.LISTENING -> "Speak naturally. After the reply, the microphone opens again."
    VoicePhase.THINKING -> "Preparing a reply through the same privacy router as text chat."
    VoicePhase.SPEAKING -> "Tap Stop speaking to interrupt and take the next turn."
    VoicePhase.AWAITING_CONSENT -> "Review the disclosure below."
    VoicePhase.AWAITING_ACTION -> "Review the action below."
    VoicePhase.PAUSED -> "Tap Resume to continue, or End to finish."
    VoicePhase.ENDED -> "Start another conversation when you're ready."
    VoicePhase.ERROR -> "End this session and try again."
    VoicePhase.IDLE -> "Start a conversation to begin."
}
