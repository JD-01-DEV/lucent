package com.lucent.assistant.ui.live

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lucent.assistant.AppContainer
import com.lucent.assistant.core.privacy.Capability
import com.lucent.assistant.core.privacy.GrantScope
import com.lucent.assistant.core.privacy.isPermissionPermanentlyDenied
import com.lucent.assistant.core.privacy.openAppSettings
import com.lucent.assistant.core.screen.ScreenAccess
import com.lucent.assistant.core.screen.ScreenContextProvider
import com.lucent.assistant.core.voice.VoicePhase
import com.lucent.assistant.ui.components.ConsentScopeDialog
import com.lucent.assistant.ui.components.VoiceRecognizer
import com.lucent.assistant.ui.components.rememberSpeechPlayback
import com.lucent.assistant.ui.components.rememberVoiceRecognizer
import kotlinx.coroutines.delay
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
    val lifecycleOwner = LocalLifecycleOwner.current

    var showMicConsent by remember { mutableStateOf(false) }
    var pendingMicScope by remember { mutableStateOf(GrantScope.SESSION) }
    var showCameraConsent by remember { mutableStateOf(false) }
    var pendingCameraScope by remember { mutableStateOf(GrantScope.SESSION) }
    var localNotice by remember { mutableStateOf<String?>(null) }

    var textMode by rememberSaveable { mutableStateOf(false) }
    var mutedBeforeText by remember { mutableStateOf(false) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var cameraOn by rememberSaveable { mutableStateOf(false) }
    var lensFacing by rememberSaveable {
        mutableIntStateOf(CameraSelector.LENS_FACING_BACK)
    }
    val cameraPreviewActive by rememberUpdatedState(cameraOn)
    var showScreenInfo by remember { mutableStateOf(false) }
    var micLevel by remember { mutableFloatStateOf(0f) }

    val voice = rememberVoiceRecognizer(object : VoiceRecognizer.Listener {
        override fun onReady() {
            micLevel = 0f
        }

        override fun onEndOfSpeech() = Unit
        override fun onPartial(text: String) = viewModel.onPartial(text)
        override fun onFinal(text: String) = viewModel.onFinalTranscript(text)
        override fun onError(code: Int) = viewModel.onRecognitionError(code)
        override fun onRmsChanged(level: Float) {
            micLevel = normalizeMicLevel(level)
        }
    })

    fun startSessionNow() {
        localNotice = null
        showScreenInfo = false
        viewModel.startSession()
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
                startSessionNow()
            }
        } else {
            val permanentlyDenied = isPermissionPermanentlyDenied(
                context,
                Manifest.permission.RECORD_AUDIO
            )
            localNotice = if (permanentlyDenied) {
                "Microphone permission is required for a voice conversation. Android will not ask again; enable it in settings."
            } else {
                "Microphone permission is required for a voice conversation."
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scope.launch {
                // An ONCE camera grant lasts for this one preview session and
                // is consumed when the viewfinder closes, not before it starts.
                container.consentManager.grant(Capability.CAMERA, pendingCameraScope)
                cameraOn = true
            }
        } else {
            localNotice = "Camera permission was denied by Android. The viewfinder stays off. " +
                "Allow Camera for Lucent in Android Settings > Apps > Lucent > Permissions to use it."
        }
    }

    val startLive: () -> Unit = {
        if (container.consentManager.canUse(Capability.MICROPHONE)) {
            startSessionNow()
        } else {
            showMicConsent = true
        }
    }

    fun requestCamera() {
        if (cameraOn) {
            cameraOn = false
            container.consentManager.consumeOnce(Capability.CAMERA)
            return
        }
        if (container.consentManager.canUse(Capability.CAMERA)) {
            cameraOn = true
        } else {
            showCameraConsent = true
        }
    }

    fun setTextMode(enabled: Boolean) {
        if (!state.sessionActive || enabled == textMode) return
        if (enabled) {
            mutedBeforeText = state.muted
            textMode = true
            if (!state.muted) viewModel.muteSession()
        } else {
            textMode = false
            if (!mutedBeforeText) viewModel.unmuteSession()
        }
    }

    fun toggleScreenShare() {
        if (!state.sessionActive) return
        if (state.screenShare) {
            viewModel.toggleScreenShare()
            return
        }
        if (ScreenAccess.isEnabled(context) || ScreenContextProvider.isAvailable()) {
            showScreenInfo = false
            viewModel.toggleScreenShare()
        } else {
            showScreenInfo = true
        }
    }

    // Listening is driven by the ViewModel phase. Any non-listening phase stops
    // the recognizer so TTS is never fed back into the microphone.
    LaunchedEffect(state.sessionActive, state.phase, state.listenNonce) {
        if (state.sessionActive && state.phase == VoicePhase.LISTENING) {
            if (!voice.start()) viewModel.onRecognizerUnavailable()
        } else {
            voice.cancel()
            micLevel = 0f
        }
    }

    LaunchedEffect(state.speechRequest?.turnId) {
        val request = state.speechRequest ?: return@LaunchedEffect
        val started = speech.speak(request.text, request.turnId) { success ->
            viewModel.onSpeechFinished(success)
        }
        if (!started) viewModel.onSpeechUnavailable(speech.error)
    }

    LaunchedEffect(state.speechRequest) {
        if (state.speechRequest == null) speech.stop()
    }

    LaunchedEffect(state.sessionActive) {
        if (!state.sessionActive) {
            speech.stop()
            micLevel = 0f
            textMode = false
            if (cameraOn) container.consentManager.consumeOnce(Capability.CAMERA)
            cameraOn = false
            showScreenInfo = false
        }
    }

    // Screen access can be revoked while Live is open. Never leave the pill (or
    // the next turn's includeScreen flag) claiming a share that cannot happen.
    // AccessibilityManager can lag a moment behind the system when access is
    // first enabled, so require two consecutive misses before clearing.
    LaunchedEffect(state.sessionActive, state.screenShare) {
        if (!state.sessionActive || !state.screenShare) return@LaunchedEffect
        var misses = 0
        while (true) {
            delay(1500)
            val available = ScreenAccess.isEnabled(context) || ScreenContextProvider.isAvailable()
            misses = if (available) 0 else misses + 1
            if (misses >= 2) {
                viewModel.stopScreenShare()
                localNotice = "Screen access was turned off. Screen sharing stopped."
                break
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    speech.stop()
                    viewModel.pauseForBackground()
                    voice.cancel()
                    micLevel = 0f
                    if (cameraOn) container.consentManager.consumeOnce(Capability.CAMERA)
                    cameraOn = false
                }

                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> {
                    if (cameraPreviewActive && !container.consentManager.canUse(Capability.CAMERA)) {
                        cameraOn = false
                        localNotice = "Camera access was revoked. Preview stopped."
                    }
                    if (state.sessionActive &&
                        !container.consentManager.hasSystemPermission(Capability.MICROPHONE)
                    ) {
                        viewModel.endSession()
                        localNotice = "Microphone permission was revoked. The session ended."
                    }
                }

                else -> Unit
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

    val saving = settings.historyEnabled && settings.saveVoiceConversations
    val cloudLabel = when {
        !settings.cloudAssistantEnabled -> "Cloud off · local replies only"
        settings.voiceCloudAutoApprove -> "Hands-free cloud for text · vision always asks"
        else -> "Cloud asks before sensitive sends"
    }
    val visual = liveVisualFor(state.phase, state.sessionActive, state.muted)
    val subtitle = when {
        state.sessionActive -> liveVisualLabel(visual)
        state.phase == VoicePhase.ENDED -> "Conversation ended"
        state.phase == VoicePhase.ERROR -> "Needs attention"
        else -> "Hands-free voice · STT + TTS"
    }

    val callbacks = LiveSheetCallbacks(
        onStart = startLive,
        onEnd = {
            textMode = false
            if (cameraOn) container.consentManager.consumeOnce(Capability.CAMERA)
            cameraOn = false
            viewModel.endSession()
        },
        onToggleMute = {
            when {
                textMode -> setTextMode(false)
                state.muted -> viewModel.unmuteSession()
                state.phase == VoicePhase.PAUSED -> viewModel.resumeSession()
                else -> viewModel.muteSession()
            }
        },
        onInterrupt = {
            if (state.muted) viewModel.unmuteSession()
            viewModel.skipSpeech()
        },
        onOpenSettings = onOpenSettings,
        onToggleCamera = ::requestCamera,
        onFlipCamera = {
            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                CameraSelector.LENS_FACING_BACK
            } else {
                CameraSelector.LENS_FACING_FRONT
            }
        },
        onAskCamera = { frame -> viewModel.submitCameraFrame(frame) },
        onToggleScreenShare = ::toggleScreenShare,
        onOpenScreenSettings = { ScreenAccess.openSettings(context) },
        onDismissScreenInfo = { showScreenInfo = false },
        onToggleTextMode = { setTextMode(!textMode) },
        onSendTyped = viewModel::submitTyped,
        onApproveConsent = viewModel::approveCloudConsent,
        onDeclineConsent = viewModel::declineCloudConsent,
        onAcknowledgeFirstDisclosure = viewModel::acknowledgeFirstCloudDisclosure,
        onDeclineFirstDisclosure = viewModel::declineFirstCloudDisclosure,
        onRunAction = viewModel::confirmAction,
        onCancelAction = viewModel::cancelAction,
        onDismissNotice = {
            localNotice = null
            viewModel.dismissNotice()
        },
        onOpenAppSettings = { openAppSettings(context) }
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(LivePalette.Background)
    ) {
        LiveStageBackdrop(Modifier.fillMaxSize())

        Column(
            Modifier
                .fillMaxSize()
                .imePadding()
        ) {
            LiveTopBar(
                subtitle = subtitle,
                onOpenSettings = onOpenSettings
            )

            AnimatedVisibility(
                visible = state.screenShare,
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it }
            ) {
                Box(
                    Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    LiveSharingPill(
                        onStop = viewModel::toggleScreenShare
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            LiveSessionSheet(
                state = state,
                saving = saving,
                cloudLabel = cloudLabel,
                expanded = expanded,
                onExpandedChange = { expanded = it },
                textMode = textMode,
                cameraOn = cameraOn,
                lensFacing = lensFacing,
                micLevel = micLevel,
                localNotice = localNotice,
                showScreenInfo = showScreenInfo,
                callbacks = callbacks,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 10.dp)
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
                        startSessionNow()
                    }
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        )
    }

    if (showCameraConsent) {
        ConsentScopeDialog(
            capability = Capability.CAMERA,
            onDismiss = { showCameraConsent = false },
            onChooseScope = { chosen ->
                showCameraConsent = false
                pendingCameraScope = chosen
                if (container.consentManager.hasSystemPermission(Capability.CAMERA)) {
                    scope.launch {
                        container.consentManager.grant(Capability.CAMERA, chosen)
                        cameraOn = true
                    }
                } else {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            }
        )
    }
}
