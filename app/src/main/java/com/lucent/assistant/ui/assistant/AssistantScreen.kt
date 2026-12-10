package com.lucent.assistant.ui.assistant

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lucent.assistant.AppContainer
import com.lucent.assistant.core.assistant.AssistantAction
import com.lucent.assistant.core.assistant.LaunchableApp
import com.lucent.assistant.core.assistant.Reminder
import com.lucent.assistant.core.assistant.formatTrigger
import com.lucent.assistant.core.model.RichBlock
import com.lucent.assistant.core.privacy.Capability
import com.lucent.assistant.core.privacy.GrantScope
import com.lucent.assistant.core.voice.VoicePhase
import com.lucent.assistant.core.voice.VoiceSessionBus
import com.lucent.assistant.core.voice.VoiceSessionState
import com.lucent.assistant.ui.components.AutoSpeakEffect
import com.lucent.assistant.ui.components.AutoSpeakToggle
import com.lucent.assistant.ui.components.BrandMark
import com.lucent.assistant.ui.components.ConsentScopeDialog
import com.lucent.assistant.ui.components.EditMessageDialog
import com.lucent.assistant.ui.components.ExplicitCloudDialog
import com.lucent.assistant.ui.components.LucentGradient
import com.lucent.assistant.ui.components.MarkdownText
import com.lucent.assistant.ui.components.MessageActions
import com.lucent.assistant.ui.components.PrivacyPill
import com.lucent.assistant.ui.components.ReasoningSection
import com.lucent.assistant.ui.components.RouteBadge
import com.lucent.assistant.ui.components.VoiceRecognizer
import com.lucent.assistant.ui.components.VoiceReplyEffect
import com.lucent.assistant.ui.components.copyTextToClipboard
import com.lucent.assistant.ui.components.rememberSpeechPlayback
import com.lucent.assistant.ui.components.rememberVoiceRecognizer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AssistantScreen(
    container: AppContainer,
    onClose: () -> Unit
) {
    val viewModel: AssistantViewModel = viewModel(factory = AssistantViewModel.factory(container))
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val speech = rememberSpeechPlayback()
    var copiedTurnId by remember { mutableStateOf<String?>(null) }
    var editingTurn by remember { mutableStateOf<AssistantTurn?>(null) }
    var voiceActive by remember { mutableStateOf(false) }
    var voicePaused by remember { mutableStateOf(false) }
    var voiceSpeaking by remember { mutableStateOf(false) }
    var voicePartial by remember { mutableStateOf("") }
    var voiceNonce by remember { mutableStateOf(0) }
    var voiceRetries by remember { mutableStateOf(0) }
    var voiceSuspended by remember { mutableStateOf(false) }
    var inlineNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedTurnId) {
        if (copiedTurnId != null) {
            delay(1_600)
            copiedTurnId = null
        }
    }

    val autoSpeakTurn = state.turns.lastOrNull {
        it.speaker == AssistantSpeaker.LUCENT && !it.streaming && !it.isError && it.text.isNotBlank()
    }
    AutoSpeakEffect(
        enabled = !voiceActive && settings.autoSpeakReplies,
        playback = speech,
        conversationKey = "assistant",
        messageId = autoSpeakTurn?.id,
        text = autoSpeakTurn?.text,
        busy = state.isWorking
    )

    val voice = rememberVoiceRecognizer(object : VoiceRecognizer.Listener {
        override fun onReady() {
            voiceRetries = 0
        }

        override fun onEndOfSpeech() = Unit

        override fun onPartial(text: String) {
            voicePartial = text.take(500)
        }

        override fun onFinal(text: String) {
            voicePartial = ""
            val prompt = text.trim()
            if (prompt.isBlank()) {
                voiceNonce++
                return
            }
            val pending = state.pendingCloudConsent
            if (pending != null) {
                if (settings.voiceCloudAutoApprove) {
                    voicePaused = true
                    viewModel.approveCloudConsent()
                } else {
                    voicePaused = true
                    inlineNotice = "Review the cloud disclosure on screen."
                }
                return
            }
            if (state.pendingAction != null || state.appChoices.isNotEmpty()) {
                voicePaused = true
                inlineNotice = "Confirm the action on screen."
                return
            }
            if (state.isWorking) return
            voicePaused = true
            viewModel.submit(prompt)
        }

        override fun onError(code: Int) {
            when (code) {
                android.speech.SpeechRecognizer.ERROR_NO_MATCH,
                android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    voiceRetries++
                    if (voiceRetries >= 3) {
                        voicePaused = true
                        inlineNotice = "I didn't hear anything. Tap the microphone to resume."
                    } else {
                        scope.launch {
                            delay(450)
                            voiceNonce++
                        }
                    }
                }

                android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    voiceActive = false
                    voicePaused = false
                    inlineNotice = "Microphone permission is not active."
                }

                android.speech.SpeechRecognizer.ERROR_NETWORK,
                android.speech.SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    voiceActive = false
                    voicePaused = false
                    inlineNotice = "The system speech service is unavailable. Typing still works."
                }

                else -> {
                    voiceRetries++
                    if (voiceRetries >= 3) {
                        voicePaused = true
                        inlineNotice = "Speech recognition paused. Tap the microphone to resume."
                    } else {
                        scope.launch {
                            delay(500)
                            voiceNonce++
                        }
                    }
                }
            }
        }

        override fun onRmsChanged(level: Float) = Unit
    })

    val latestVoiceReply = state.turns.lastOrNull {
        it.speaker == AssistantSpeaker.LUCENT && !it.streaming && !it.isError && it.text.isNotBlank()
    }
    VoiceReplyEffect(
        active = voiceActive,
        playback = speech,
        replyId = latestVoiceReply?.id,
        replyText = latestVoiceReply?.text,
        busy = state.isWorking,
        onStart = { voiceSpeaking = true },
        onFinished = { success ->
            voiceSpeaking = false
            if (success) {
                voicePaused = false
                voiceNonce++
            } else {
                voiceActive = false
                voicePaused = false
                inlineNotice = "Speech output stopped. Tap the microphone to try again."
            }
        }
    )

    val canListen = voiceActive &&
        !voicePaused &&
        !voiceSpeaking &&
        !state.isWorking &&
        speech.speakingId == null &&
        state.pendingCloudConsent == null &&
        state.pendingAction == null &&
        state.appChoices.isEmpty()
    LaunchedEffect(canListen, voiceNonce, voiceActive) {
        if (canListen) {
            if (!voice.start()) {
                voiceActive = false
                voicePaused = false
                inlineNotice = "Speech recognition is unavailable on this device."
            }
        } else {
            voice.cancel()
        }
    }

    // Hands-free cloud: sensitive voice turns are approved automatically when
    // the global voice setting allows it. The base cloud opt-in still applies.
    LaunchedEffect(state.pendingCloudConsent, voiceActive, settings.voiceCloudAutoApprove) {
        if (voiceActive && settings.voiceCloudAutoApprove && state.pendingCloudConsent != null) {
            voicePaused = true
            viewModel.approveCloudConsent()
        }
    }

    // If a turn fails without a speakable reply, reopen the microphone instead
    // of leaving the session silently paused.
    LaunchedEffect(state.isWorking, state.turns.size, voiceActive) {
        val last = state.turns.lastOrNull()
        if (voiceActive && !state.isWorking && voicePaused && last?.isError == true &&
            state.pendingCloudConsent == null && state.pendingAction == null
        ) {
            voicePaused = false
            voiceNonce++
        }
    }

    LaunchedEffect(voiceActive, voicePaused, voiceSpeaking, state.isWorking, state.pendingCloudConsent, state.pendingAction) {
        if (!voiceActive) {
            VoiceSessionBus.clear("assistant")
            return@LaunchedEffect
        }
        val phase = when {
            state.pendingCloudConsent != null -> VoicePhase.AWAITING_CONSENT
            state.pendingAction != null -> VoicePhase.AWAITING_ACTION
            state.appChoices.isNotEmpty() -> VoicePhase.AWAITING_ACTION
            voiceSpeaking -> VoicePhase.SPEAKING
            state.isWorking -> VoicePhase.THINKING
            voicePaused -> VoicePhase.PAUSED
            else -> VoicePhase.LISTENING
        }
        VoiceSessionBus.update(
            VoiceSessionState(
                active = true,
                phase = phase,
                source = "assistant",
                detail = voicePartial.take(80)
            )
        )
    }

    DisposableEffect(Unit) {
        onDispose { VoiceSessionBus.clear("assistant") }
    }

    LaunchedEffect(Unit) {
        if (settings.voiceFirstAssistant && container.consentManager.canUse(Capability.MICROPHONE)) {
            delay(450)
            if (!voiceActive) {
                voiceActive = true
                voicePaused = false
                voiceNonce++
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && voiceActive) {
                voiceSuspended = true
                voicePaused = true
                voicePartial = ""
                voice.cancel()
                speech.stop()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showMicConsent by remember { mutableStateOf(false) }
    var pendingMicScope by remember { mutableStateOf(GrantScope.SESSION) }

    BackHandler(onBack = onClose)

    editingTurn?.let { turn ->
        EditMessageDialog(
            initialText = turn.text,
            onDismiss = { editingTurn = null },
            onSave = { text ->
                editingTurn = null
                viewModel.editAndResend(turn.id, text)
            }
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scope.launch {
                container.consentManager.grant(Capability.MICROPHONE, pendingMicScope)
                if (pendingMicScope == GrantScope.ONCE) {
                    container.consentManager.consumeOnce(Capability.MICROPHONE)
                }
                voiceActive = true
                voicePaused = false
                voiceSuspended = false
                voiceNonce++
            }
        } else {
            inlineNotice = "Microphone permission was not granted. Nothing was captured."
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        // Whether or not the OS grant succeeds, the reminder is still saved and
        // visible in Lucent. The executor reports the notification state.
        viewModel.confirmPendingAction()
    }

    val streamingLength = state.turns.lastOrNull()?.let {
        it.text.length + (it.reasoning?.length ?: 0)
    } ?: 0
    LaunchedEffect(
        state.turns.size,
        streamingLength,
        state.isWorking,
        state.pendingAction,
        state.pendingClarification,
        state.appChoices
    ) {
        val count = listState.layoutInfo.totalItemsCount
        if (count > 0) {
            if (state.isWorking) {
                listState.scrollToItem(count - 1)
            } else {
                listState.animateScrollToItem(count - 1)
            }
        }
    }

    fun requestVoice() {
        if (voiceActive) {
            if (voiceSuspended) {
                voiceSuspended = false
                voicePaused = false
                voiceNonce++
                return
            }
            voiceActive = false
            voicePaused = false
            voiceSuspended = false
            voicePartial = ""
            voice.cancel()
            speech.stop()
            return
        }
        if (container.consentManager.canUse(Capability.MICROPHONE)) {
            voiceActive = true
            voicePaused = false
            voiceSuspended = false
            voiceNonce++
        } else {
            showMicConsent = true
        }
    }

    fun submitText(text: String) {
        focusManager.clearFocus()
        if (voiceActive) voicePaused = true
        viewModel.submit(text)
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            AssistantTopBar(
                onClose = onClose,
                onNew = viewModel::clearConversation
            )

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = 18.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (state.turns.isEmpty()) {
                    item("welcome") {
                        AssistantWelcome(onSuggestion = ::submitText)
                    }
                }
                items(state.turns, key = { it.id }) { turn ->
                    AssistantTurnCard(
                        turn = turn,
                        onDeleteReminder = viewModel::deleteReminder,
                        isSpeaking = speech.speakingId == turn.id,
                        copied = copiedTurnId == turn.id,
                        canEdit = !state.isWorking && !turn.streaming &&
                            turn.speaker == AssistantSpeaker.USER,
                        onCopy = {
                            copyTextToClipboard(context, "Lucent message", turn.text)
                            copiedTurnId = turn.id
                        },
                        onEdit = { editingTurn = turn },
                        onSpeak = {
                            if (!speech.toggle(turn.text, turn.id)) {
                                Toast.makeText(
                                    context,
                                    speech.error ?: "Speech output is unavailable.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                }
                state.pendingAction?.let { action ->
                    item("confirm-action") {
                        ActionConfirmationCard(
                            action = action,
                            onConfirm = {
                                if (action is AssistantAction.SetReminder && needsNotificationPermission(context)) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.confirmPendingAction()
                                }
                            },
                            onCancel = viewModel::cancelPendingAction
                        )
                    }
                }
                state.pendingClarification?.let {
                    item("clarification") {
                        ClarificationCard(onCancel = viewModel::cancelClarification)
                    }
                }
                if (state.appChoices.isNotEmpty()) {
                    item("app-choice") {
                        AppChoiceCard(
                            choices = state.appChoices,
                            onChoose = viewModel::chooseApp,
                            onCancel = viewModel::cancelAppChoice
                        )
                    }
                }
                if (state.isWorking) {
                    item("working") { WorkingIndicator() }
                }
                item("tail") { Spacer(Modifier.height(2.dp)) }
            }

            inlineNotice?.let { message ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            message,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { inlineNotice = null }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            if (voiceActive) {
                AssistantVoiceBar(
                    phase = when {
                        state.pendingCloudConsent != null -> "Cloud approval needed"
                        state.pendingAction != null -> "Confirmation needed"
                        state.appChoices.isNotEmpty() -> "Choose an app on screen"
                        voiceSpeaking -> "Speaking reply"
                        state.isWorking -> "Thinking"
                        voicePaused -> "Voice paused"
                        else -> "Listening"
                    },
                    detail = when {
                        state.pendingCloudConsent != null -> "Review the cloud disclosure on screen."
                        state.pendingAction != null -> "Side-effecting actions always need an on-screen check."
                        state.appChoices.isNotEmpty() -> "Pick one of the apps above to continue."
                        voiceSpeaking -> "Tap Stop to interrupt and take the next turn."
                        state.isWorking -> "Preparing a reply through the privacy router."
                        voicePaused -> "Tap the microphone to resume, or type instead."
                        voicePartial.isNotBlank() -> voicePartial
                        else -> "Speak naturally. Lucent listens again after each reply."
                    },
                    speaking = voiceSpeaking,
                    onStopSpeech = {
                        speech.stop()
                        voiceSpeaking = false
                        voicePaused = false
                        voiceNonce++
                    },
                    onEnd = {
                        voiceActive = false
                        voicePaused = false
                        voiceSuspended = false
                        voicePartial = ""
                        voice.cancel()
                        speech.stop()
                    }
                )
                Spacer(Modifier.height(6.dp))
            }

            AssistantComposer(
                input = state.input,
                busy = state.isWorking,
                autoSpeak = settings.autoSpeakReplies,
                onInputChange = viewModel::onInputChange,
                onSend = { submitText(state.input) },
                onMic = ::requestVoice,
                onToggleAutoSpeak = {
                    scope.launch {
                        val next = container.settingsRepository.update {
                            it.copy(autoSpeakReplies = !it.autoSpeakReplies)
                        }
                        Toast.makeText(
                            context,
                            if (next.autoSpeakReplies) {
                                "Auto-speak on. New replies will be read aloud."
                            } else {
                                "Auto-speak off."
                            },
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            )
        }
    }

    if (showMicConsent) {
        ConsentScopeDialog(
            capability = Capability.MICROPHONE,
            onDismiss = { showMicConsent = false },
            onChooseScope = { chosen ->
                showMicConsent = false
                pendingMicScope = chosen
                if (container.consentManager.hasSystemPermission(Capability.MICROPHONE)) {
                    scope.launch {
                        container.consentManager.grant(Capability.MICROPHONE, chosen)
                        if (chosen == GrantScope.ONCE) {
                            container.consentManager.consumeOnce(Capability.MICROPHONE)
                        }
                        voiceActive = true
                        voicePaused = false
                        voiceSuspended = false
                        voiceNonce++
                    }
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        )
    }

    state.pendingCloudConsent?.let { pending ->
        ExplicitCloudDialog(
            disclosure = pending.disclosure,
            categoryLabels = pending.categories.map { it.label },
            onDecline = viewModel::declineCloudConsent,
            onApprove = viewModel::approveCloudConsent
        )
    }
}

@Composable
private fun AssistantVoiceBar(
    phase: String,
    detail: String,
    speaking: Boolean,
    onStopSpeech: () -> Unit,
    onEnd: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 2.dp),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (speaking) Icons.Outlined.GraphicEq else Icons.Outlined.Mic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(phase, style = MaterialTheme.typography.labelLarge)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (speaking) {
                TextButton(onClick = onStopSpeech) { Text("Stop") }
            }
            TextButton(onClick = onEnd) { Text("End") }
        }
    }
}

@Composable
private fun AssistantTopBar(onClose: () -> Unit, onNew: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandMark(36.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Lucent", style = MaterialTheme.typography.titleLarge)
            Text(
                "Digital assistant · local actions",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        PrivacyPill("On-device", icon = Icons.Outlined.Shield)
        IconButton(onClick = onNew) {
            Icon(Icons.Outlined.AddComment, contentDescription = "New assistant session")
        }
        IconButton(onClick = onClose) {
            Icon(Icons.Outlined.Close, contentDescription = "Close assistant")
        }
    }
}

@Composable
private fun AssistantWelcome(onSuggestion: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Box(
            Modifier
                .size(62.dp)
                .clip(RoundedCornerShape(21.dp))
                .background(LucentGradient),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(31.dp)
            )
        }
        Spacer(Modifier.height(16.dp))
        Text("Hi, I'm Lucent.", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            "Open apps, set reminders, start timers, and ask questions. Device actions run locally; " +
                "cloud answers still need your explicit approval.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SuggestionTile(
                icon = Icons.Outlined.Settings,
                title = "Open Settings",
                subtitle = "Jump to a setting",
                modifier = Modifier.weight(1f),
                onClick = { onSuggestion("Open Settings") }
            )
            SuggestionTile(
                icon = Icons.Outlined.NotificationsActive,
                title = "Remind me",
                subtitle = "Stretch in 20 minutes",
                modifier = Modifier.weight(1f),
                onClick = { onSuggestion("Remind me to stretch in 20 minutes") }
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SuggestionTile(
                icon = Icons.Outlined.Timer,
                title = "Set a timer",
                subtitle = "For 10 minutes",
                modifier = Modifier.weight(1f),
                onClick = { onSuggestion("Set a timer for 10 minutes") }
            )
            SuggestionTile(
                icon = Icons.Outlined.CalendarMonth,
                title = "What can you do?",
                subtitle = "See local abilities",
                modifier = Modifier.weight(1f),
                onClick = { onSuggestion("What can you do?") }
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.75f))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.Shield,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Reminders are encrypted on this device. Calls and alarms stay in Android's own apps.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SuggestionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        shape = MaterialTheme.shapes.large
    ) {
        Column(Modifier.padding(13.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AssistantTurnCard(
    turn: AssistantTurn,
    onDeleteReminder: (String) -> Unit,
    isSpeaking: Boolean,
    copied: Boolean,
    canEdit: Boolean,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onSpeak: () -> Unit
) {
    if (turn.speaker == AssistantSpeaker.USER) {
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End
        ) {
            Column(
                Modifier
                    .fillMaxWidth(0.86f)
                    .clip(MaterialTheme.shapes.large)
                    .background(LucentGradient)
                    .padding(14.dp)
            ) {
                Text(turn.text, style = MaterialTheme.typography.bodyLarge, color = Color.White)
            }
            if (turn.text.isNotBlank() && !turn.streaming) {
                MessageActions(
                    copied = copied,
                    isSpeaking = isSpeaking,
                    canEdit = canEdit,
                    canSpeak = false,
                    onCopy = onCopy,
                    onEdit = onEdit,
                    onSpeak = onSpeak
                )
            }
        }
        return
    }

    Row(Modifier.fillMaxWidth()) {
        BrandMark(26.dp)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = if (turn.isError) {
                    androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                    )
                } else {
                    null
                }
            ) {
                Column(Modifier.padding(15.dp)) {
                    turn.reasoning?.takeIf { it.isNotBlank() }?.let { reasoning ->
                        ReasoningSection(reasoning = reasoning, streaming = turn.streaming)
                        Spacer(Modifier.height(10.dp))
                    }
                    MarkdownText(
                        markdown = turn.text,
                        color = if (turn.isError) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    turn.detail?.let {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    turn.blocks.forEach { block ->
                        Spacer(Modifier.height(10.dp))
                        AssistantBlockCard(block)
                    }
                    if (turn.reminders.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        turn.reminders.forEach { reminder ->
                            ReminderRow(reminder, onDeleteReminder)
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (turn.text.isNotBlank() && !turn.streaming) {
                    MessageActions(
                        copied = copied,
                        isSpeaking = isSpeaking,
                        canEdit = false,
                        canSpeak = true,
                        onCopy = onCopy,
                        onEdit = onEdit,
                        onSpeak = onSpeak
                    )
                }
                turn.route?.let {
                    Spacer(Modifier.width(6.dp))
                    RouteBadge(it)
                }
            }
        }
    }
}

@Composable
private fun AssistantBlockCard(block: RichBlock) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(block.title, style = MaterialTheme.typography.titleSmall)
            if (block.body.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    block.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            block.items.take(6).forEach { item ->
                Spacer(Modifier.height(6.dp))
                Text("• ${item.title}", style = MaterialTheme.typography.bodySmall)
            }
            block.footer?.let {
                Spacer(Modifier.height(6.dp))
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ReminderRow(reminder: Reminder, onDelete: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Outlined.Alarm,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                reminder.text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                formatTrigger(reminder.triggerAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IconButton(onClick = { onDelete(reminder.id) }) {
            Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = "Delete reminder",
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ActionConfirmationCard(
    action: AssistantAction,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text("Confirm this action", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                actionSummary(action),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (action is AssistantAction.SetReminder) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Saved encrypted on this device. Android may ask for notification permission next.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onConfirm, modifier = Modifier.weight(1f)) {
                    Text("Run")
                }
                TextButton(onClick = onCancel, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
            }
        }
    }
}

@Composable
private fun ClarificationCard(onCancel: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Waiting for a time or duration…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    }
}

@Composable
private fun AppChoiceCard(
    choices: List<LaunchableApp>,
    onChoose: (LaunchableApp) -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text("Which app?", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(3.dp))
            Text(
                "More than one installed app matches. Choose one; Lucent will not guess.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            choices.take(8).forEach { app ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onChoose(app) }
                        .padding(horizontal = 4.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.Apps,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            app.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            app.packageName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onCancel) { Text("Cancel") }
            }
        }
    }
}

@Composable
private fun WorkingIndicator() {
    Row(Modifier.fillMaxWidth()) {
        BrandMark(26.dp)
        Spacer(Modifier.width(9.dp))
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
            Row(
                Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    "Working on this device…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AssistantComposer(
    input: String,
    busy: Boolean,
    autoSpeak: Boolean,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onMic: () -> Unit,
    onToggleAutoSpeak: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
        tonalElevation = 3.dp
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = onInputChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Ask Lucent or give a command…") },
                    maxLines = 4,
                    shape = RoundedCornerShape(18.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onSend() })
                )
                Spacer(Modifier.width(6.dp))
                FilledTonalIconButton(onClick = onMic, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Outlined.Mic, contentDescription = "Voice input")
                }
                Spacer(Modifier.width(6.dp))
                FilledIconButton(
                    onClick = onSend,
                    enabled = input.isNotBlank() && !busy,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Send")
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AutoSpeakToggle(
                    checked = autoSpeak,
                    onCheckedChange = { onToggleAutoSpeak() }
                )
            }
        }
    }
}

private fun needsNotificationPermission(context: android.content.Context): Boolean =
    Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        android.content.pm.PackageManager.PERMISSION_GRANTED

private fun actionSummary(action: AssistantAction): String = when (action) {
    is AssistantAction.SetReminder ->
        "Remind you to \"${action.text}\" at ${formatTrigger(action.triggerAt)}."
    is AssistantAction.SetAlarm ->
        "Set an alarm for ${formatTime(action.hour, action.minute)} in your clock app."
    is AssistantAction.SetTimer ->
        "Start a timer for ${formatDuration(action.seconds)} in your clock app."
    is AssistantAction.Dial ->
        "Open the dialer with ${action.query}. Lucent will not place the call."
    is AssistantAction.Navigate ->
        "Open maps with directions to \"${action.query}\". Lucent will not request your location."
    else -> "Run this action locally on your device."
}

private fun formatTime(hour: Int, minute: Int): String =
    java.time.LocalTime.of(hour, minute)
        .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT))

private fun formatDuration(seconds: Int): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val remaining = seconds % 60
    return buildList {
        if (hours > 0) add("$hours hour${if (hours == 1) "" else "s"}")
        if (minutes > 0) add("$minutes minute${if (minutes == 1) "" else "s"}")
        if (remaining > 0) add("$remaining second${if (remaining == 1) "" else "s"}")
    }.joinToString(" ").ifBlank { "$seconds seconds" }
}
