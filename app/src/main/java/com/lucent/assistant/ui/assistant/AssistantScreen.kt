package com.lucent.assistant.ui.assistant

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.graphics.BitmapFactory
import android.os.Build
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lucent.assistant.AppContainer
import com.lucent.assistant.core.assistant.AssistantAction
import com.lucent.assistant.core.assistant.LaunchableApp
import com.lucent.assistant.core.assistant.Reminder
import com.lucent.assistant.core.assistant.formatTrigger
import com.lucent.assistant.core.assistant.systemControlGuidance
import com.lucent.assistant.core.model.Attachment
import com.lucent.assistant.core.model.RichBlock
import com.lucent.assistant.core.privacy.Capability
import com.lucent.assistant.core.privacy.GrantScope
import com.lucent.assistant.core.privacy.isPermissionPermanentlyDenied
import com.lucent.assistant.core.privacy.openAppSettings
import com.lucent.assistant.core.privacy.permissionNoticeOffersSettings
import com.lucent.assistant.core.screen.ScreenAccess
import com.lucent.assistant.core.screen.ScreenContextProvider
import com.lucent.assistant.core.voice.VoiceConsentDecision
import com.lucent.assistant.core.voice.VoiceConsentPolicy
import com.lucent.assistant.core.voice.VoicePhase
import com.lucent.assistant.core.voice.VoiceSessionBus
import com.lucent.assistant.core.voice.VoiceSessionState
import com.lucent.assistant.core.wake.WakeTurnStart
import com.lucent.assistant.core.wake.WakeWordPolicy
import com.lucent.assistant.ui.components.AutoSpeakEffect
import com.lucent.assistant.ui.components.BrandMark
import com.lucent.assistant.ui.components.ConsentScopeDialog
import com.lucent.assistant.ui.components.EditMessageDialog
import com.lucent.assistant.ui.components.ExplicitCloudDialog
import com.lucent.assistant.ui.components.FirstCloudDisclosureDialog
import com.lucent.assistant.ui.components.FirstCloudDisclosureSections
import com.lucent.assistant.ui.components.LucentGradient
import com.lucent.assistant.ui.components.MarkdownText
import com.lucent.assistant.ui.components.MessageActions
import com.lucent.assistant.ui.components.ReasoningSection
import com.lucent.assistant.ui.components.RouteBadge
import com.lucent.assistant.ui.components.ScreenConsentInfoDialog
import com.lucent.assistant.ui.components.VoiceRecognizer
import com.lucent.assistant.ui.components.VoiceReplyEffect
import com.lucent.assistant.ui.components.copyTextToClipboard
import com.lucent.assistant.ui.components.rememberSpeechPlayback
import com.lucent.assistant.ui.components.rememberVoiceRecognizer
import com.lucent.assistant.ui.theme.LucentAssistantTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssistantScreen(
    container: AppContainer,
    onClose: () -> Unit,
    overApps: Boolean = false,
    overlayHost: AssistantOverlayHost? = null,
    wakeRequest: Long = 0L
) {
    val inOverlay = overlayHost != null
    val viewModel: AssistantViewModel = viewModel(factory = AssistantViewModel.factory(container))
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val speech = rememberSpeechPlayback()
    val lifecycleOwner = LocalLifecycleOwner.current

    var stop by remember { mutableStateOf(AssistantSheetStop.PEEK) }
    var copiedTurnId by remember { mutableStateOf<String?>(null) }
    var editingTurn by remember { mutableStateOf<AssistantTurn?>(null) }
    var voiceActive by remember { mutableStateOf(false) }
    var voicePaused by remember { mutableStateOf(false) }
    var voiceSpeaking by remember { mutableStateOf(false) }
    var voicePartial by remember { mutableStateOf("") }
    var voiceNonce by remember { mutableStateOf(0) }
    var voiceRetries by remember { mutableStateOf(0) }
    var voiceSuspended by remember { mutableStateOf(false) }
    // A wake-word session uses Android's on-device recognizer for every turn.
    // It never falls back to a network speech service.
    var voiceOnDeviceOnly by remember { mutableStateOf(false) }
    var wakeInitiated by remember { mutableStateOf(false) }
    var consumedWakeRequest by rememberSaveable { mutableLongStateOf(0L) }
    val keyguardManager = remember(context) { context.getSystemService(KeyguardManager::class.java) }
    var dictating by remember { mutableStateOf(false) }
    var dictationBase by remember { mutableStateOf("") }
    var inlineNotice by remember { mutableStateOf<String?>(null) }
    var showMicConsent by remember { mutableStateOf(false) }
    var pendingMicScope by remember { mutableStateOf(GrantScope.SESSION) }
    var pendingMicUse by remember { mutableStateOf(MicUse.LIVE) }
    var showScreenInfo by remember { mutableStateOf(false) }
    var screenAvailable by remember {
        mutableStateOf(ScreenContextProvider.isAvailable() || ScreenAccess.isEnabled(context))
    }

    val hasConversation = state.turns.isNotEmpty() ||
        state.isWorking ||
        state.pendingAction != null ||
        state.pendingCloudConsent != null ||
        state.pendingFirstCloudDisclosure != null ||
        state.pendingClarification != null ||
        state.appChoices.isNotEmpty()

    LaunchedEffect(copiedTurnId) {
        if (copiedTurnId != null) {
            delay(1_600)
            copiedTurnId = null
        }
    }

    // Grow the sheet as soon as there is something to read, so the answer lands
    // inside the sheet instead of being hidden behind the peek position.
    LaunchedEffect(hasConversation) {
        if (hasConversation && stop == AssistantSheetStop.PEEK) {
            stop = AssistantSheetStop.HALF
        }
    }
    LaunchedEffect(voiceActive) {
        if (voiceActive && stop == AssistantSheetStop.PEEK) {
            stop = AssistantSheetStop.HALF
        }
    }
    LaunchedEffect(
        showMicConsent,
        showScreenInfo,
        state.pendingCloudConsent,
        state.pendingFirstCloudDisclosure
    ) {
        if (inOverlay &&
            (showMicConsent || showScreenInfo ||
                state.pendingCloudConsent != null ||
                state.pendingFirstCloudDisclosure != null) &&
            stop == AssistantSheetStop.PEEK
        ) {
            stop = AssistantSheetStop.HALF
        }
    }

    val baseAutoSpeakTurn = state.turns.lastOrNull {
        it.speaker == AssistantSpeaker.LUCENT && !it.streaming && !it.isError && it.text.isNotBlank()
    }
    AutoSpeakEffect(
        enabled = !voiceActive && settings.autoSpeakReplies,
        playback = speech,
        conversationKey = "assistant",
        messageId = baseAutoSpeakTurn?.id,
        text = baseAutoSpeakTurn?.text,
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
            if (state.pendingFirstCloudDisclosure != null) {
                voicePaused = true
                inlineNotice = VoiceConsentPolicy.FIRST_CLOUD_EXPLICIT_TAP_NOTICE
                return
            }
            val pending = state.pendingCloudConsent
            if (pending != null) {
                voicePaused = true
                when (VoiceConsentPolicy.voiceTranscriptConsentDecision(
                    handsFreeCloudEnabled = settings.voiceCloudAutoApprove,
                    pendingVisionKind = pending.visionKind,
                    firstCloudDisclosureAcknowledged = settings.firstCloudDisclosureAcknowledged
                )) {
                    VoiceConsentDecision.AutoApproveText -> viewModel.approveCloudConsent()
                    VoiceConsentDecision.RequireExplicitTap -> inlineNotice = if (pending.visionKind != null) {
                        VoiceConsentPolicy.VISION_EXPLICIT_TAP_NOTICE
                    } else {
                        "Review the cloud disclosure on screen."
                    }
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
            if (voiceOnDeviceOnly) {
                when (code) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                        voiceRetries++
                        if (voiceRetries >= 3) {
                            voicePaused = true
                            inlineNotice = "I didn't hear anything. Tap the sparkle to resume."
                        } else {
                            scope.launch {
                                delay(450)
                                voiceNonce++
                            }
                        }
                    }

                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                        voiceActive = false
                        voicePaused = false
                        voiceOnDeviceOnly = false
                        inlineNotice = "Microphone permission is not active. Nothing was captured."
                    }

                    else -> {
                        // Fail closed: the wake session is on-device only, so a
                        // recognizer failure never switches to a network service.
                        voiceActive = false
                        voicePaused = false
                        voiceOnDeviceOnly = false
                        voicePartial = ""
                        inlineNotice = "On-device speech recognition stopped. No network fallback was used; typing still works."
                    }
                }
                return
            }
            when (code) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    voiceRetries++
                    if (voiceRetries >= 3) {
                        voicePaused = true
                        inlineNotice = "I didn't hear anything. Tap the sparkle to resume Live mode."
                    } else {
                        scope.launch {
                            delay(450)
                            voiceNonce++
                        }
                    }
                }

                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    voiceActive = false
                    voicePaused = false
                    inlineNotice = "Microphone permission is not active."
                }

                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    voiceActive = false
                    voicePaused = false
                    inlineNotice = "The system speech service is unavailable. Typing still works."
                }

                else -> {
                    voiceRetries++
                    if (voiceRetries >= 3) {
                        voicePaused = true
                        inlineNotice = "Speech recognition paused. Tap the sparkle to resume."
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
        active = voiceActive && !voiceSuspended,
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
                voiceOnDeviceOnly = false
                inlineNotice = "Speech output stopped. Tap the sparkle to try again."
            }
        }
    )

    val canListen = voiceActive &&
        !voicePaused &&
        !voiceSpeaking &&
        !state.isWorking &&
        speech.speakingId == null &&
        state.pendingCloudConsent == null &&
        state.pendingFirstCloudDisclosure == null &&
        state.pendingAction == null &&
        state.appChoices.isEmpty()
    LaunchedEffect(canListen, voiceNonce, voiceActive, voiceOnDeviceOnly) {
        if (canListen) {
            if (!voice.start(voiceOnDeviceOnly)) {
                val failedOnDevice = voiceOnDeviceOnly
                voiceActive = false
                voicePaused = false
                voiceOnDeviceOnly = false
                inlineNotice = if (failedOnDevice) {
                    "On-device speech recognition is unavailable, so wake listening stopped. " +
                        "Nothing was sent to the network; typing still works."
                } else {
                    "Speech recognition is unavailable on this device."
                }
            }
        } else {
            voice.cancel()
        }
    }

    // Hands-free cloud: sensitive voice turns are approved automatically when
    // the global voice setting allows it. The base cloud opt-in, the one-time
    // first-cloud acknowledgement and non-vision status all still apply;
    // hands-free voice can never acknowledge the first-cloud disclosure itself.
    LaunchedEffect(
        state.pendingCloudConsent,
        state.pendingFirstCloudDisclosure,
        voiceActive,
        settings.voiceCloudAutoApprove,
        settings.firstCloudDisclosureAcknowledged
    ) {
        val pending = state.pendingCloudConsent
        if (voiceActive && pending != null &&
            state.pendingFirstCloudDisclosure == null &&
            VoiceConsentPolicy.canAutoApprovePendingCloud(
                handsFreeCloudEnabled = settings.voiceCloudAutoApprove,
                pendingVisionKind = pending.visionKind,
                firstCloudDisclosureAcknowledged = settings.firstCloudDisclosureAcknowledged
            )
        ) {
            voicePaused = true
            viewModel.approveCloudConsent()
        }
    }

    // If a turn fails without a speakable reply, reopen the microphone instead
    // of leaving the session silently paused.
    LaunchedEffect(state.isWorking, state.turns.size, voiceActive) {
        val last = state.turns.lastOrNull()
        if (voiceActive && !state.isWorking && voicePaused && last?.isError == true &&
            state.pendingCloudConsent == null &&
            state.pendingFirstCloudDisclosure == null &&
            state.pendingAction == null
        ) {
            voicePaused = false
            voiceNonce++
        }
    }

    LaunchedEffect(
        voiceActive,
        voicePaused,
        voiceSpeaking,
        state.isWorking,
        state.pendingCloudConsent,
        state.pendingFirstCloudDisclosure,
        state.pendingAction
    ) {
        if (!voiceActive) {
            VoiceSessionBus.clear("assistant")
            return@LaunchedEffect
        }
        val phase = when {
            state.pendingCloudConsent != null ||
                state.pendingFirstCloudDisclosure != null -> VoicePhase.AWAITING_CONSENT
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
        onDispose {
            VoiceSessionBus.clear("assistant")
            // Leaving the surface discards any pending in-memory image consent.
            viewModel.discardPendingVision()
        }
    }

    LaunchedEffect(Unit) {
        if (!wakeInitiated &&
            settings.voiceFirstAssistant &&
            container.consentManager.canUse(Capability.MICROPHONE)
        ) {
            delay(450)
            if (!voiceActive && !wakeInitiated) {
                voiceActive = true
                voicePaused = false
                voiceNonce++
            }
        }
    }

    // Dictation is a single utterance that fills the composer; it never speaks
    // and never sends automatically. Live mode owns the continuous loop.
    val dictation = rememberVoiceRecognizer(object : VoiceRecognizer.Listener {
        override fun onReady() = Unit
        override fun onEndOfSpeech() = Unit
        override fun onPartial(text: String) {
            viewModel.onInputChange(joinDictation(dictationBase, text))
        }

        override fun onFinal(text: String) {
            viewModel.onInputChange(joinDictation(dictationBase, text))
            dictating = false
        }

        override fun onError(code: Int) {
            dictating = false
            viewModel.onInputChange(dictationBase)
            inlineNotice = when (code) {
                SpeechRecognizer.ERROR_NO_MATCH -> "I didn't catch that. Tap the microphone to try again."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected. Tap the microphone to try again."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is not active."
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "The system speech service is unavailable. Typing still works."
                else -> "Dictation stopped. Tap the microphone to try again."
            }
        }

        override fun onRmsChanged(level: Float) = Unit
    })

    LaunchedEffect(dictating) {
        if (dictating) {
            if (!dictation.start()) {
                dictating = false
                inlineNotice = "Speech recognition is unavailable on this device."
            }
        } else {
            dictation.cancel()
        }
    }

    val lifecycleOwnerForScreen = lifecycleOwner
    DisposableEffect(lifecycleOwnerForScreen) {
        val runtime = container.wakeRuntime
        var markedVisible = false
        fun markAssistantVisible(visible: Boolean) {
            if (visible == markedVisible) return
            markedVisible = visible
            runtime.setAssistantVisible(visible)
        }
        if (lifecycleOwnerForScreen.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            markAssistantVisible(true)
        }
        fun stopVoiceIfMicRevoked() {
            if (!voiceActive && !dictating) return
            if (container.consentManager.hasSystemPermission(Capability.MICROPHONE)) return
            if (dictating) {
                dictating = false
                viewModel.onInputChange(dictationBase)
            }
            if (voiceActive) {
                voiceActive = false
                voicePaused = false
                voiceSuspended = false
                voiceOnDeviceOnly = false
                voicePartial = ""
                voice.cancel()
                inlineNotice = "Microphone permission was revoked. Voice session ended."
            } else {
                inlineNotice = "Microphone permission was revoked. Nothing was captured."
            }
            voiceSpeaking = false
            speech.stop()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    markAssistantVisible(true)
                    stopVoiceIfMicRevoked()
                }

                Lifecycle.Event.ON_STOP -> {
                    // The wake service only pauses while the assistant is
                    // actually on screen, not when Lucent is backgrounded.
                    markAssistantVisible(false)
                    if (dictating) {
                        dictating = false
                        viewModel.onInputChange(dictationBase)
                    }
                    // Stopping TTS clears its completion callback; never leave
                    // the sheet stuck in the Speaking state after backgrounding.
                    voiceSpeaking = false
                    speech.stop()
                    if (voiceActive) {
                        voiceSuspended = true
                        voicePaused = true
                        voicePartial = ""
                        voice.cancel()
                    }
                    if (viewModel.discardPendingVision()) {
                        inlineNotice = "The pending image approval was discarded when Lucent went to the background. Ask again."
                    }
                }

                Lifecycle.Event.ON_RESUME -> {
                    screenAvailable = ScreenContextProvider.isAvailable() || ScreenAccess.isEnabled(context)
                    stopVoiceIfMicRevoked()
                }

                else -> Unit
            }
        }
        lifecycleOwnerForScreen.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwnerForScreen.lifecycle.removeObserver(observer)
            markAssistantVisible(false)
        }
    }

    val imeVisible = WindowInsets.isImeVisible
    BackHandler(enabled = !imeVisible) {
        when (stop) {
            AssistantSheetStop.FULL -> stop = AssistantSheetStop.HALF
            AssistantSheetStop.HALF -> stop = AssistantSheetStop.PEEK
            AssistantSheetStop.PEEK -> onClose()
        }
    }

    if (!inOverlay) editingTurn?.let { turn ->
        EditMessageDialog(
            initialText = turn.text,
            onDismiss = { editingTurn = null },
            onSave = { text ->
                editingTurn = null
                viewModel.editAndResend(turn.id, text)
            }
        )
    }

    fun startVoiceSession() {
        dictating = false
        voiceOnDeviceOnly = false
        voiceActive = true
        voicePaused = false
        voiceSuspended = false
        voiceNonce++
        if (stop == AssistantSheetStop.PEEK) stop = AssistantSheetStop.HALF
    }

    fun startWakeVoiceSession() {
        dictating = false
        voicePartial = ""
        voiceOnDeviceOnly = true
        voiceActive = true
        voicePaused = false
        voiceSuspended = false
        voiceRetries = 0
        voiceNonce++
        if (stop == AssistantSheetStop.PEEK) stop = AssistantSheetStop.HALF
    }

    // “Hey Lucent” opens the sheet (or overlay) and starts one on-device turn.
    // The service already stopped wake capture; while this sheet is composed the
    // wake service stays paused. A locked device never starts capture here.
    LaunchedEffect(wakeRequest) {
        if (wakeRequest <= 0L || wakeRequest <= consumedWakeRequest) return@LaunchedEffect
        consumedWakeRequest = wakeRequest
        wakeInitiated = true
        container.wakeRuntime.ackAssistantStart()

        val locked = keyguardManager?.isKeyguardLocked == true
        val micConsent = container.consentManager.canUse(Capability.MICROPHONE)
        val onDeviceAvailable = VoiceRecognizer.isOnDeviceRecognitionAvailable(context)
        when (WakeWordPolicy.wakeTurn(locked, micConsent, onDeviceAvailable)) {
            WakeTurnStart.START_ON_DEVICE -> {
                focusManager.clearFocus()
                inlineNotice = null
                startWakeVoiceSession()
            }

            WakeTurnStart.SHOW_UNLOCK -> {
                voiceActive = false
                voicePaused = false
                voiceOnDeviceOnly = false
                inlineNotice = "Unlock to continue. Lucent does not capture commands while the device is locked."
            }

            WakeTurnStart.MICROPHONE_REQUIRED -> {
                voiceActive = false
                voicePaused = false
                voiceOnDeviceOnly = false
                inlineNotice = "Microphone access is off. Enable it in Privacy Hub or Android settings, then say “Hey Lucent” again. Nothing was captured."
            }

            WakeTurnStart.ON_DEVICE_STT_UNAVAILABLE -> {
                voiceActive = false
                voicePaused = false
                voiceOnDeviceOnly = false
                voicePartial = ""
                inlineNotice = "On-device speech recognition is unavailable, so wake listening stopped. " +
                    "Nothing was sent to the network; typing still works."
            }
        }
    }

    fun startDictation() {
        if (voiceActive) return
        dictationBase = state.input.trim()
        dictating = true
        stop = AssistantSheetStop.HALF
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
            voiceOnDeviceOnly = false
            voicePartial = ""
            voice.cancel()
            speech.stop()
            return
        }
        if (container.consentManager.canUse(Capability.MICROPHONE)) {
            startVoiceSession()
        } else {
            pendingMicUse = MicUse.LIVE
            showMicConsent = true
        }
    }

    fun requestDictation() {
        if (voiceActive) return
        if (dictating) {
            dictating = false
            return
        }
        if (container.consentManager.canUse(Capability.MICROPHONE)) {
            startDictation()
        } else {
            pendingMicUse = MicUse.DICTATE
            showMicConsent = true
        }
    }

    fun submitText(text: String) {
        focusManager.clearFocus()
        if (dictating) dictating = false
        if (voiceActive) voicePaused = true
        viewModel.submit(text)
    }

    fun askAboutScreen(prompt: String) {
        if (!screenAvailable) {
            showScreenInfo = true
            return
        }
        focusManager.clearFocus()
        if (dictating) dictating = false
        if (voiceActive) voicePaused = true
        viewModel.submitScreenQuery(prompt)
    }

    fun completeMicPermission(granted: Boolean) {
        if (!granted) {
            val permanentlyDenied = isPermissionPermanentlyDenied(
                context,
                Manifest.permission.RECORD_AUDIO
            )
            inlineNotice = if (permanentlyDenied) {
                "Microphone permission was not granted. Nothing was captured. Android will not ask again; enable it in settings."
            } else {
                "Microphone permission was not granted. Nothing was captured."
            }
            return
        }
        scope.launch {
            container.consentManager.grant(Capability.MICROPHONE, pendingMicScope)
            if (pendingMicScope == GrantScope.ONCE) {
                container.consentManager.consumeOnce(Capability.MICROPHONE)
            }
            if (pendingMicUse == MicUse.LIVE) startVoiceSession() else startDictation()
        }
    }

    // Activity result APIs need an Activity token. The overlay service uses a
    // transparent bridge activity instead, exposed through [overlayHost].
    val photoPicker = if (!inOverlay) {
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) viewModel.attachImage(uri)
        }
    } else {
        null
    }

    val micPermissionLauncher = if (!inOverlay) {
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            completeMicPermission(it)
        }
    } else {
        null
    }

    val notificationPermissionLauncher = if (!inOverlay) {
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Whether or not the OS grant succeeds, the reminder is still saved
            // and visible in Lucent. The executor reports the notification state.
            viewModel.confirmPendingAction()
        }
    } else {
        null
    }

    val streamingLength = state.turns.lastOrNull()?.let {
        it.text.length + (it.reasoning?.length ?: 0)
    } ?: 0
    LaunchedEffect(
        hasConversation,
        stop,
        state.turns.size,
        streamingLength,
        state.isWorking,
        state.pendingAction,
        state.pendingClarification,
        state.appChoices
    ) {
        if (stop == AssistantSheetStop.PEEK) return@LaunchedEffect
        val count = listState.layoutInfo.totalItemsCount
        if (count > 0) {
            if (state.isWorking) {
                listState.scrollToItem(count - 1)
            } else {
                listState.animateScrollToItem(count - 1)
            }
        }
    }

    LucentAssistantTheme {
        val view = LocalView.current
        val window = (view.context as? Activity)?.window ?: (context as? Activity)?.window
        DisposableEffect(window) {
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            val previousStatus = controller?.isAppearanceLightStatusBars
            val previousNavigation = controller?.isAppearanceLightNavigationBars
            controller?.isAppearanceLightStatusBars = false
            controller?.isAppearanceLightNavigationBars = false
            onDispose {
                if (previousStatus != null) controller.isAppearanceLightStatusBars = previousStatus
                if (previousNavigation != null) {
                    controller.isAppearanceLightNavigationBars = previousNavigation
                }
            }
        }

        AssistantSheetHost(
            stop = stop,
            onStopChange = { stop = it },
            onDismiss = onClose,
            header = {
                AssistantSheetHeader(
                    autoSpeak = settings.autoSpeakReplies,
                    expanded = stop != AssistantSheetStop.PEEK,
                    subtitle = if (overApps) {
                        "Over your app · nothing is read unless you ask"
                    } else {
                        "On-device actions · private by design"
                    },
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
                    },
                    onNew = {
                        viewModel.clearConversation()
                        stop = AssistantSheetStop.PEEK
                        focusManager.clearFocus()
                    },
                    onToggleExpand = {
                        stop = if (stop == AssistantSheetStop.FULL) {
                            AssistantSheetStop.HALF
                        } else {
                            AssistantSheetStop.FULL
                        }
                    },
                    onClose = onClose
                )
            },
            body = {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.turns.isEmpty()) {
                        item("welcome") {
                            AssistantWelcome(onSuggestion = ::submitText)
                        }
                    }
                    items(state.turns, key = { it.id }) { turn ->
                        AssistantTurnCard(
                            turn = turn,
                            loadAttachment = viewModel::loadAttachment,
                            onDeleteReminder = viewModel::deleteReminder,
                            isSpeaking = speech.speakingId == turn.id,
                            copied = copiedTurnId == turn.id,
                            canEdit = !inOverlay && !state.isWorking && !turn.streaming &&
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
                                    if (action is AssistantAction.SetReminder &&
                                        needsNotificationPermission(context)
                                    ) {
                                        if (overlayHost != null) {
                                            overlayHost.requestNotificationPermission {
                                                viewModel.confirmPendingAction()
                                            }
                                        } else {
                                            notificationPermissionLauncher?.launch(
                                                Manifest.permission.POST_NOTIFICATIONS
                                            )
                                        }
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
            },
            status = {
                inlineNotice?.let { message ->
                    AssistantInlineNotice(
                        message = message,
                        onDismiss = { inlineNotice = null },
                        onOpenSettings = if (permissionNoticeOffersSettings(message)) {
                            {
                                if (inOverlay) {
                                    overlayHost?.openAppSettings()
                                } else {
                                    openAppSettings(context)
                                }
                            }
                        } else {
                            null
                        }
                    )
                }
                if (inOverlay) {
                    state.pendingFirstCloudDisclosure?.let { pending ->
                        OverlayFirstCloudDisclosureCard(
                            disclosure = pending.disclosure,
                            categoryLabels = pending.categories.map { it.label },
                            onAcknowledge = viewModel::acknowledgeFirstCloudDisclosure,
                            onDecline = viewModel::declineFirstCloudDisclosure
                        )
                    }
                    state.pendingCloudConsent?.let { pending ->
                        OverlayCloudConsentCard(
                            disclosure = pending.disclosure,
                            categoryLabels = pending.categories.map { it.label },
                            onApprove = viewModel::approveCloudConsent,
                            onDecline = viewModel::declineCloudConsent,
                            isVision = pending.visionKind != null
                        )
                    }
                    if (showMicConsent) {
                        OverlayScopeCard(
                            onChooseScope = { chosen ->
                                showMicConsent = false
                                pendingMicScope = chosen
                                if (container.consentManager.hasSystemPermission(Capability.MICROPHONE)) {
                                    scope.launch {
                                        container.consentManager.grant(Capability.MICROPHONE, chosen)
                                        if (chosen == GrantScope.ONCE) {
                                            container.consentManager.consumeOnce(Capability.MICROPHONE)
                                        }
                                        if (pendingMicUse == MicUse.LIVE) startVoiceSession() else startDictation()
                                    }
                                } else {
                                    overlayHost?.requestMicPermission { granted ->
                                        completeMicPermission(granted)
                                    }
                                }
                            },
                            onDismiss = { showMicConsent = false }
                        )
                    }
                    if (showScreenInfo) {
                        OverlayScreenInfoCard(
                            onDismiss = { showScreenInfo = false },
                            onOpenSettings = {
                                showScreenInfo = false
                                overlayHost?.openScreenSettings()
                            }
                        )
                    }
                }
                if (voiceActive) {
                    AssistantSheetStatus(
                        title = when {
                            state.pendingFirstCloudDisclosure != null -> "Cloud disclosure needed"
                            state.pendingCloudConsent != null -> "Cloud approval needed"
                            state.pendingAction != null -> "Confirmation needed"
                            state.appChoices.isNotEmpty() -> "Choose an app on screen"
                            voiceSpeaking -> "Speaking reply"
                            state.isWorking -> "Thinking"
                            voicePaused -> "Live mode paused"
                            else -> "Listening"
                        },
                        detail = when {
                            state.pendingFirstCloudDisclosure != null ->
                                "Review the first-cloud disclosure on screen. Voice cannot acknowledge it."
                            state.pendingCloudConsent != null -> "Review the cloud disclosure on screen."
                            state.pendingAction != null -> "Side-effecting actions always need an on-screen check."
                            state.appChoices.isNotEmpty() -> "Pick one of the apps above to continue."
                            voiceSpeaking -> "Tap Stop to interrupt and take the next turn."
                            state.isWorking -> "Preparing a reply through the privacy router."
                            voicePaused -> "Tap the sparkle to resume, or type instead."
                            voicePartial.isNotBlank() -> voicePartial
                            else -> "Speak naturally. Lucent listens again after each reply."
                        },
                        leadingIcon = if (voiceSpeaking) Icons.Outlined.GraphicEq else Icons.Outlined.Mic,
                        onStopSpeech = if (voiceSpeaking) {
                            {
                                speech.stop()
                                voiceSpeaking = false
                                voicePaused = false
                                voiceNonce++
                            }
                        } else {
                            null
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
                }
            },
            chips = if (!hasConversation || stop == AssistantSheetStop.PEEK) {
                {
                    AssistantChipsRow(
                        onAskScreen = {
                            askAboutScreen(
                                "What's on this screen? Explain what I can do here."
                            )
                        },
                        onSummarize = {
                            askAboutScreen("Summarize this screen for me.")
                        },
                        onSelectArea = {
                            inlineNotice = "Area selection isn't available yet. " +
                                "\"Ask about this screen\" reads the visible UI and may capture one screenshot; " +
                                "a screenshot is sent to cloud only after a separate on-screen approval."
                        }
                    )
                }
            } else {
                null
            },
            composer = {
                AssistantComposerBar(
                    input = state.input,
                    busy = state.isWorking || state.attachmentBusy,
                    liveActive = voiceActive,
                    dictating = dictating,
                    attachmentName = state.pendingAttachment?.displayName,
                    attachmentBusy = state.attachmentBusy,
                    onInputChange = viewModel::onInputChange,
                    onSend = { submitText(state.input) },
                    onMic = ::requestDictation,
                    onLive = ::requestVoice,
                    onAttach = {
                        if (overlayHost != null) {
                            overlayHost.pickImage { uri ->
                                if (uri != null) viewModel.attachImage(uri)
                            }
                        } else {
                            photoPicker?.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    },
                    onRemoveAttachment = viewModel::removePendingAttachment,
                    onFocusChange = { focused ->
                        if (focused) stop = AssistantSheetStop.HALF
                    }
                )
            }
        )

        if (showMicConsent && !inOverlay) {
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
                            if (pendingMicUse == MicUse.LIVE) startVoiceSession() else startDictation()
                        }
                    } else {
                        micPermissionLauncher?.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            )
        }

        if (showScreenInfo && !inOverlay) {
            ScreenConsentInfoDialog(
                onDismiss = { showScreenInfo = false },
                onOpenSettings = {
                    showScreenInfo = false
                    ScreenAccess.openSettings(context)
                }
            )
        }

        if (!inOverlay) {
            state.pendingFirstCloudDisclosure?.let { pending ->
                FirstCloudDisclosureDialog(
                    disclosure = pending.disclosure,
                    categoryLabels = pending.categories.map { it.label },
                    onDecline = viewModel::declineFirstCloudDisclosure,
                    onAcknowledge = viewModel::acknowledgeFirstCloudDisclosure
                )
            }
            state.pendingCloudConsent?.let { pending ->
                ExplicitCloudDialog(
                    disclosure = pending.disclosure,
                    categoryLabels = pending.categories.map { it.label },
                    onDecline = viewModel::declineCloudConsent,
                    onApprove = viewModel::approveCloudConsent,
                    isVision = pending.visionKind != null
                )
            }
        }
    }
}

/** Inline first-cloud disclosure used in the overlay, where platform dialogs need an Activity token. */
@Composable
private fun OverlayFirstCloudDisclosureCard(
    disclosure: com.lucent.assistant.core.inference.CloudFirstUseDisclosure,
    categoryLabels: List<String>,
    onAcknowledge: () -> Unit,
    onDecline: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(Modifier.padding(14.dp)) {
            Text("Before your first cloud request", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(5.dp))
            Text(
                "Cloud assistance is on, but nothing has been sent yet. Acknowledge this one-time disclosure to continue.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier
                    .heightIn(max = 190.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                FirstCloudDisclosureSections(
                    disclosure = disclosure,
                    categoryLabels = categoryLabels
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDecline) { Text("Keep local") }
                TextButton(onClick = onAcknowledge) {
                    Text(
                        if (disclosure.requiresPerRequestConsent) {
                            "Acknowledge & continue"
                        } else {
                            "Acknowledge & send"
                        }
                    )
                }
            }
        }
    }
}

/** Inline cloud disclosure used in the overlay, where platform dialogs need an Activity token. */
@Composable
private fun OverlayCloudConsentCard(
    disclosure: String,
    categoryLabels: List<String>,
    onApprove: () -> Unit,
    onDecline: () -> Unit,
    isVision: Boolean = false
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                if (isVision) "Send this image to cloud?" else "Send this request to cloud?",
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(Modifier.height(5.dp))
            Text(
                disclosure,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .heightIn(max = 180.dp)
                    .verticalScroll(rememberScrollState())
            )
            if (categoryLabels.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Included: ${categoryLabels.joinToString()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (isVision) {
                    "One-time image approval. It is not added to future context. Declining sends nothing."
                } else {
                    "One-time approval. Declining keeps the request on this device."
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDecline) { Text("Keep local") }
                TextButton(onClick = onApprove) { Text(if (isVision) "Send image once" else "Send once") }
            }
        }
    }
}

/** Inline microphone scope choice for the overlay. */
@Composable
private fun OverlayScopeCard(
    onChooseScope: (GrantScope) -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(Modifier.padding(14.dp)) {
            Text("Allow microphone?", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(5.dp))
            Text(
                Capability.MICROPHONE.rationale,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            GrantScope.entries.forEach { scope ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onChooseScope(scope) },
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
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
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("Not now") }
            }
        }
    }
}

/** Inline screen-context disclosure for the overlay. */
@Composable
private fun OverlayScreenInfoCard(
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(Modifier.padding(14.dp)) {
            Text("Screen context is off", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(5.dp))
            Text(
                "Lucent can read the visible screen only when you ask. Text is processed in memory on this " +
                    "device and password fields are redacted. A one-shot screenshot can be sent to cloud " +
                    "only after a separate on-screen approval for that question.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                TextButton(onClick = onOpenSettings) { Text("Open settings") }
            }
        }
    }
}

private enum class MicUse { LIVE, DICTATE }

private fun joinDictation(base: String, addition: String): String =
    listOf(base.trim(), addition.trim())
        .filter { it.isNotEmpty() }
        .joinToString(" ")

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
    loadAttachment: suspend (String) -> ByteArray?,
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
                turn.attachment?.let { attachment ->
                    AssistantAttachmentImage(
                        attachment = attachment,
                        loadAttachment = loadAttachment,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                    if (turn.text.isNotBlank()) Spacer(Modifier.height(8.dp))
                }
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

/** Decrypts and shows a locally stored attachment; never uploads it. */
@Composable
private fun AssistantAttachmentImage(
    attachment: Attachment,
    loadAttachment: suspend (String) -> ByteArray?,
    modifier: Modifier = Modifier
) {
    var bitmap by remember(attachment.id) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(attachment.id) {
        val bytes = loadAttachment(attachment.id) ?: return@LaunchedEffect
        bitmap = runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }.getOrNull()
    }
    bitmap?.let {
        Image(
            bitmap = it,
            contentDescription = "Attached image",
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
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
    is AssistantAction.SetFlashlight ->
        if (action.on) {
            "Turn the camera torch on directly through Android. No preview, photo or extra permission prompt."
        } else {
            "Turn the camera torch off directly through Android."
        }
    is AssistantAction.SetSystemControl ->
        "${action.control.label}: ${systemControlGuidance(action.control, action.on)}"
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
