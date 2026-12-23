package com.lucent.assistant.ui.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lucent.assistant.AppContainer
import com.lucent.assistant.core.inference.AssistantReply
import com.lucent.assistant.core.inference.AssistantRequest
import com.lucent.assistant.core.inference.CloudStreamDelta
import com.lucent.assistant.core.inference.OrchestrationResult
import com.lucent.assistant.core.inference.PendingCloudConsent
import com.lucent.assistant.core.inference.PendingFirstCloudDisclosure
import com.lucent.assistant.core.inference.SensitivityClassifier
import com.lucent.assistant.core.media.EncodedImage
import com.lucent.assistant.core.model.ActionProposal
import com.lucent.assistant.core.model.ActivityEntry
import com.lucent.assistant.core.model.ActivityEventType
import com.lucent.assistant.core.model.ChatMessage
import com.lucent.assistant.core.model.ChatThread
import com.lucent.assistant.core.model.DataCategory
import com.lucent.assistant.core.model.MessageRole
import com.lucent.assistant.core.model.ProcessingKind
import com.lucent.assistant.core.model.RouteInfo
import com.lucent.assistant.core.voice.VoiceConsentPolicy
import com.lucent.assistant.core.voice.VoicePhase
import com.lucent.assistant.core.voice.VoiceSessionBus
import com.lucent.assistant.core.voice.VoiceSessionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

data class LiveTurn(
    val id: String = UUID.randomUUID().toString(),
    val fromUser: Boolean,
    val text: String,
    val route: RouteInfo? = null,
    val isError: Boolean = false,
    val streaming: Boolean = false
)

data class LiveSpeechRequest(
    val turnId: String,
    val text: String
)

data class LiveUiState(
    val phase: VoicePhase = VoicePhase.IDLE,
    val sessionActive: Boolean = false,
    val turns: List<LiveTurn> = emptyList(),
    val partialTranscript: String = "",
    val pendingConsent: PendingCloudConsent? = null,
    val pendingFirstDisclosure: PendingFirstCloudDisclosure? = null,
    val pendingAction: ActionProposal? = null,
    val speechRequest: LiveSpeechRequest? = null,
    val notice: String? = null,
    val listenNonce: Int = 0,
    val savedThreadId: String? = null,
    val saving: Boolean = false,
    /** True while microphone capture is deliberately paused. */
    val muted: Boolean = false,
    /**
     * When true, the next turn includes an in-memory Accessibility snapshot.
     * Text stays local unless the request needs otherwise; a screenshot is
     * sent to cloud only after a separate per-request vision approval.
     */
    val screenShare: Boolean = false
)

/**
 * Hands-free Live conversation. One utterance is transcribed, routed through the
 * same privacy router as text chat, spoken, and then the microphone opens again.
 * Turns stay in memory unless the user enabled "Save voice conversations".
 */
class LiveViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(LiveUiState())
    val state: StateFlow<LiveUiState> = _state.asStateFlow()

    private val history = mutableListOf<ChatMessage>()
    private var requestJob: Job? = null
    private var streamingTurnId: String? = null
    private var threadTitle = "Voice conversation"
    private var firstPrompt: String? = null
    private var silenceRetries = 0
    private val persistMutex = Mutex()

    init {
        viewModelScope.launch {
            container.dataDeletionEvents.collect {
                requestJob?.cancel()
                history.clear()
                streamingTurnId = null
                _state.value = LiveUiState(phase = VoicePhase.IDLE)
                VoiceSessionBus.clear("live")
            }
        }
    }

    fun startSession() {
        requestJob?.cancel()
        streamingTurnId = null
        silenceRetries = 0
        history.clear()
        firstPrompt = null
        threadTitle = "Voice conversation"
        val settings = container.settingsRepository.settings.value
        val saving = settings.historyEnabled && settings.saveVoiceConversations
        _state.value = LiveUiState(
            phase = VoicePhase.LISTENING,
            sessionActive = true,
            listenNonce = 1,
            savedThreadId = if (saving) UUID.randomUUID().toString() else null,
            saving = saving,
            muted = false,
            screenShare = false
        )
        publishBus()
    }

    fun endSession() {
        requestJob?.cancel()
        requestJob = null
        streamingTurnId = null
        _state.update {
            it.copy(
                phase = if (it.turns.isEmpty()) VoicePhase.IDLE else VoicePhase.ENDED,
                sessionActive = false,
                partialTranscript = "",
                pendingConsent = null,
                pendingFirstDisclosure = null,
                pendingAction = null,
                speechRequest = null,
                notice = null,
                muted = false,
                screenShare = false,
                listenNonce = it.listenNonce + 1
            )
        }
        VoiceSessionBus.clear("live")
    }

    fun pauseForBackground() {
        if (!_state.value.sessionActive) return
        requestJob?.cancel()
        requestJob = null
        streamingTurnId = null
        val droppedVision = _state.value.pendingConsent?.visionKind != null ||
            _state.value.pendingFirstDisclosure?.visionKind != null
        _state.update {
            it.copy(
                phase = VoicePhase.PAUSED,
                // Drop any pending screenshot/camera frame when backgrounded.
                pendingConsent = null,
                pendingFirstDisclosure = null,
                speechRequest = null,
                partialTranscript = "",
                notice = if (droppedVision) {
                    "The pending image approval was discarded when Lucent went to the background. Ask again."
                } else {
                    null
                },
                listenNonce = it.listenNonce + 1
            )
        }
        publishBus()
    }

    fun resumeSession() {
        val current = _state.value
        if (!current.sessionActive) {
            startSession()
            return
        }
        val phase = when {
            current.pendingConsent != null ||
                current.pendingFirstDisclosure != null -> VoicePhase.AWAITING_CONSENT
            current.pendingAction != null -> VoicePhase.AWAITING_ACTION
            else -> VoicePhase.LISTENING
        }
        _state.update {
            it.copy(
                phase = phase,
                muted = false,
                notice = null,
                listenNonce = if (phase == VoicePhase.LISTENING) it.listenNonce + 1 else it.listenNonce
            )
        }
        publishBus()
    }

    /** Pause microphone capture without ending the session or stopping a reply. */
    fun muteSession() {
        val current = _state.value
        if (!current.sessionActive || current.muted) return
        _state.update {
            it.copy(
                muted = true,
                phase = if (it.phase == VoicePhase.LISTENING) VoicePhase.PAUSED else it.phase,
                partialTranscript = "",
                listenNonce = it.listenNonce + 1
            )
        }
        publishBus()
    }

    fun unmuteSession() {
        val current = _state.value
        if (!current.sessionActive || !current.muted) return
        val phase = when {
            current.pendingConsent != null ||
                current.pendingFirstDisclosure != null -> VoicePhase.AWAITING_CONSENT
            current.pendingAction != null -> VoicePhase.AWAITING_ACTION
            else -> VoicePhase.LISTENING
        }
        _state.update {
            it.copy(
                muted = false,
                phase = phase,
                notice = null,
                listenNonce = if (phase == VoicePhase.LISTENING) it.listenNonce + 1 else it.listenNonce
            )
        }
        publishBus()
    }

    fun toggleScreenShare() {
        if (!_state.value.sessionActive) return
        if (_state.value.screenShare) {
            stopScreenShare()
        } else {
            _state.update { it.copy(screenShare = true) }
        }
    }

    /** Explicitly clear sharing when Android Accessibility access is revoked. */
    fun stopScreenShare() {
        val current = _state.value
        if (!current.sessionActive || !current.screenShare) return
        _state.update { it.copy(screenShare = false) }
    }

    fun onPartial(text: String) {
        if (_state.value.phase != VoicePhase.LISTENING) return
        _state.update { it.copy(partialTranscript = text.take(500)) }
    }

    /** Accessibility and testing fallback; behaves like a final transcript. */
    fun submitTyped(text: String) {
        val prompt = text.trim()
        if (prompt.isBlank()) return
        val current = _state.value
        if (current.pendingConsent != null ||
            current.pendingFirstDisclosure != null ||
            current.pendingAction != null
        ) return
        if (current.sessionActive) {
            // Keep the live session: a typed turn replaces speech, cancels any
            // current utterance, and the microphone reopens after the reply.
            _state.update {
                it.copy(
                    partialTranscript = "",
                    speechRequest = null,
                    notice = null,
                    listenNonce = it.listenNonce + 1
                )
            }
            dispatchPrompt(prompt)
            return
        }
        // Without a session, typing still works but never turns the recognizer
        // on, so no audio consent is needed for a typed one-shot turn.
        _state.update {
            it.copy(
                phase = VoicePhase.THINKING,
                partialTranscript = "",
                speechRequest = null,
                notice = null,
                listenNonce = it.listenNonce + 1
            )
        }
        dispatchPrompt(prompt)
    }

    fun onFinalTranscript(text: String) {
        val prompt = text.trim()
        val current = _state.value
        if (!current.sessionActive || current.phase != VoicePhase.LISTENING) return
        if (prompt.isBlank()) {
            restartListening(delayMs = 350)
            return
        }
        dispatchPrompt(prompt)
    }

    /**
     * One camera frame captured on demand from the viewfinder. It is sent only
     * after an explicit cloud-vision approval card; otherwise it stays in
     * memory for this turn and is discarded. Frames are never stored.
     */
    fun submitCameraFrame(image: EncodedImage, prompt: String = "What do you see?") {
        val current = _state.value
        val question = prompt.trim().ifBlank { "What do you see?" }
        if (current.pendingConsent != null ||
            current.pendingFirstDisclosure != null ||
            current.pendingAction != null
        ) {
            _state.update {
                it.copy(notice = "Finish the open consent or confirmation card first. The camera frame was not sent.")
            }
            return
        }
        _state.update {
            it.copy(
                partialTranscript = "",
                speechRequest = null,
                notice = null,
                phase = VoicePhase.THINKING,
                listenNonce = it.listenNonce + 1
            )
        }
        publishBus()
        dispatchPrompt(question, cameraFrame = image)
    }

    private fun dispatchPrompt(prompt: String, cameraFrame: EncodedImage? = null) {
        silenceRetries = 0
        val categories = SensitivityClassifier.classify(prompt) +
            (if (cameraFrame != null) setOf(DataCategory.IMAGE) else emptySet())
        if (firstPrompt == null) firstPrompt = prompt
        val userTurn = LiveTurn(fromUser = true, text = prompt)
        val userMessage = ChatMessage(
            id = userTurn.id,
            role = MessageRole.USER,
            text = prompt,
            cloudSafe = !SensitivityClassifier.isSensitive(categories),
            dataCategories = categories.toList()
        )
        history += userMessage
        _state.update {
            it.copy(
                turns = it.turns + userTurn,
                partialTranscript = "",
                phase = VoicePhase.THINKING,
                notice = null,
                listenNonce = it.listenNonce + 1
            )
        }
        persistHistory()
        publishBus()
        ask(
            prompt = prompt,
            categories = categories,
            includeScreen = cameraFrame == null && _state.value.screenShare,
            cameraFrame = cameraFrame
        )
    }

    fun onRecognitionError(code: Int) {
        val current = _state.value
        if (!current.sessionActive || current.phase != VoicePhase.LISTENING) return
        when (code) {
            android.speech.SpeechRecognizer.ERROR_NO_MATCH,
            android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                silenceRetries++
                if (silenceRetries >= 3) {
                    _state.update {
                        it.copy(
                            phase = VoicePhase.PAUSED,
                            notice = "I didn't hear anything. Tap Resume when you're ready.",
                            listenNonce = it.listenNonce + 1
                        )
                    }
                    publishBus()
                } else {
                    _state.update {
                        it.copy(notice = "I didn't catch that. Listening again.")
                    }
                    restartListening(delayMs = 450)
                }
            }

            android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                fail("Microphone permission is not active. End the session and allow the microphone.")
            }

            android.speech.SpeechRecognizer.ERROR_NETWORK,
            android.speech.SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                fail("The system speech service is unavailable. Typing still works in Chat.")
            }

            android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            android.speech.SpeechRecognizer.ERROR_CLIENT -> {
                silenceRetries++
                if (silenceRetries >= 3) {
                    _state.update {
                        it.copy(
                            phase = VoicePhase.PAUSED,
                            notice = "Speech recognition paused. Tap Resume to try again.",
                            listenNonce = it.listenNonce + 1
                        )
                    }
                    publishBus()
                } else {
                    restartListening(delayMs = 550)
                }
            }

            else -> fail("Speech recognition stopped. End the session and try again.")
        }
    }

    /**
     * Explicit on-screen acknowledgement of the one-time first-cloud
     * disclosure. Hands-free voice cannot call this; after acknowledgement a
     * general request proceeds and a sensitive/vision request still uses the
     * existing per-request consent rules.
     */
    fun acknowledgeFirstCloudDisclosure() {
        val pending = _state.value.pendingFirstDisclosure ?: return
        _state.update {
            it.copy(
                pendingFirstDisclosure = null,
                phase = VoicePhase.THINKING,
                listenNonce = it.listenNonce + 1
            )
        }
        publishBus()
        requestJob = viewModelScope.launch {
            try {
                container.settingsRepository.update {
                    it.copy(firstCloudDisclosureAcknowledged = true)
                }
                when (val result = container.orchestrator.continueAfterFirstCloudDisclosure(
                    pending,
                    onDelta = { onStreamDelta(it) }
                )) {
                    is OrchestrationResult.Complete ->
                        finishReply(result.reply, pending.categories)

                    is OrchestrationResult.NeedsCloudConsent -> {
                        // A sensitive or visual request always shows its
                        // per-request approval card after the first-use
                        // acknowledgement, even with hands-free sends on.
                        _state.update {
                            it.copy(
                                phase = VoicePhase.AWAITING_CONSENT,
                                pendingConsent = result.pending,
                                listenNonce = it.listenNonce + 1
                            )
                        }
                        publishBus()
                    }

                    is OrchestrationResult.NeedsFirstCloudDisclosure -> {
                        _state.update {
                            it.copy(
                                phase = VoicePhase.AWAITING_CONSENT,
                                pendingFirstDisclosure = result.pending,
                                listenNonce = it.listenNonce + 1
                            )
                        }
                        publishBus()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                finishReply(cloudFailure(), pending.categories)
            }
        }
    }

    fun declineFirstCloudDisclosure() {
        val pending = _state.value.pendingFirstDisclosure ?: return
        _state.update { it.copy(pendingFirstDisclosure = null) }
        finishReply(
            AssistantReply(
                text = "Okay, I didn't send that to the cloud. Nothing left this device.",
                route = RouteInfo(ProcessingKind.BLOCKED, "Cloud • declined by you"),
                cloudSafe = false,
                categories = pending.categories
            ),
            pending.categories
        )
    }

    fun approveCloudConsent() {
        val pending = _state.value.pendingConsent ?: return
        _state.update {
            it.copy(
                pendingConsent = null,
                phase = VoicePhase.THINKING,
                listenNonce = it.listenNonce + 1
            )
        }
        publishBus()
        requestJob = viewModelScope.launch {
            try {
                val reply = container.orchestrator.approveCloud(
                    pending,
                    onDelta = { onStreamDelta(it) }
                )
                finishReply(reply, pending.categories)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                finishReply(cloudFailure(), pending.categories)
            }
        }
    }

    fun declineCloudConsent() {
        val pending = _state.value.pendingConsent ?: return
        _state.update { it.copy(pendingConsent = null) }
        finishReply(
            AssistantReply(
                text = "Okay, I didn't send that to the cloud. Nothing left this device.",
                route = RouteInfo(ProcessingKind.BLOCKED, "Cloud • declined by you"),
                cloudSafe = false,
                categories = pending.categories
            ),
            pending.categories
        )
    }

    fun confirmAction() {
        val action = _state.value.pendingAction ?: return
        _state.update {
            it.copy(
                pendingAction = null,
                phase = VoicePhase.THINKING,
                listenNonce = it.listenNonce + 1
            )
        }
        publishBus()
        requestJob = viewModelScope.launch {
            val reply = runCatching {
                container.orchestrator.executeApprovedAction(action)
            }.getOrElse {
                AssistantReply(
                    text = "That action could not be completed.",
                    route = RouteInfo(ProcessingKind.LOCAL_ONLY, "Action • failed"),
                    isError = true,
                    cloudSafe = false
                )
            }
            finishReply(reply, emptySet())
        }
    }

    fun cancelAction() {
        if (_state.value.pendingAction == null) return
        _state.update { it.copy(pendingAction = null) }
        finishReply(
            AssistantReply(
                text = "Cancelled. Nothing was run.",
                route = RouteInfo(ProcessingKind.LOCAL_ONLY, "Action • cancelled"),
                cloudSafe = false
            ),
            emptySet()
        )
    }

    fun onSpeechFinished(success: Boolean) {
        // A background pause/end clears speechRequest. Ignore any late TTS
        // callback so a stale completion can never reopen the microphone.
        if (_state.value.speechRequest == null) return
        if (!success) {
            fail("Speech output stopped unexpectedly. End the session and try again.")
            return
        }
        _state.update {
            val resumeListening = it.sessionActive && !it.muted && it.pendingAction == null
            it.copy(
                speechRequest = null,
                phase = when {
                    it.pendingAction != null -> VoicePhase.AWAITING_ACTION
                    resumeListening -> VoicePhase.LISTENING
                    it.sessionActive -> VoicePhase.PAUSED
                    else -> VoicePhase.ENDED
                },
                listenNonce = if (resumeListening) {
                    it.listenNonce + 1
                } else {
                    it.listenNonce
                }
            )
        }
        publishBus()
    }

    fun skipSpeech() {
        if (_state.value.speechRequest == null) return
        onSpeechFinished(success = true)
    }

    fun onSpeechUnavailable(message: String?) {
        fail(message ?: "Speech output is unavailable on this device.")
    }

    fun onRecognizerUnavailable() {
        fail("Speech recognition is unavailable on this device.")
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = null) }
    }

    private fun ask(
        prompt: String,
        categories: Set<DataCategory>,
        includeScreen: Boolean,
        cameraFrame: EncodedImage? = null
    ) {
        requestJob?.cancel()
        requestJob = viewModelScope.launch {
            try {
                val result = container.orchestrator.begin(
                    AssistantRequest(
                        prompt = prompt,
                        history = history.takeLast(40),
                        includeScreen = includeScreen,
                        attachment = null,
                        cameraFrame = cameraFrame
                    ),
                    onDelta = { onStreamDelta(it) }
                )
                when (result) {
                    is OrchestrationResult.Complete ->
                        finishReply(result.reply, categories)

                    is OrchestrationResult.NeedsCloudConsent -> {
                        val settings = container.settingsRepository.settings.value
                        // Hands-free auto-approval covers sensitive text only;
                        // a screenshot, camera frame or attachment always needs
                        // an explicit on-screen approval, and the first-cloud
                        // disclosure must already be acknowledged on screen.
                        if (VoiceConsentPolicy.canAutoApprovePendingCloud(
                                handsFreeCloudEnabled = settings.voiceCloudAutoApprove,
                                pendingVisionKind = result.pending.visionKind,
                                firstCloudDisclosureAcknowledged =
                                    settings.firstCloudDisclosureAcknowledged
                            )
                        ) {
                            val reply = container.orchestrator.approveCloud(
                                result.pending,
                                onDelta = { onStreamDelta(it) }
                            )
                            finishReply(reply, result.pending.categories)
                        } else {
                            _state.update {
                                it.copy(
                                    phase = VoicePhase.AWAITING_CONSENT,
                                    pendingConsent = result.pending,
                                    listenNonce = it.listenNonce + 1
                                )
                            }
                            publishBus()
                        }
                    }

                    is OrchestrationResult.NeedsFirstCloudDisclosure -> {
                        _state.update {
                            it.copy(
                                phase = VoicePhase.AWAITING_CONSENT,
                                pendingFirstDisclosure = result.pending,
                                listenNonce = it.listenNonce + 1
                            )
                        }
                        publishBus()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                finishReply(cloudFailure(), categories)
            }
        }
    }

    private suspend fun onStreamDelta(delta: CloudStreamDelta) {
        if (delta.text.isEmpty() && delta.reasoning.isEmpty()) return
        val current = _state.value
        val id = streamingTurnId ?: UUID.randomUUID().toString().also { streamingTurnId = it }
        val existing = current.turns.firstOrNull { it.id == id }
        val updated = if (existing == null) {
            LiveTurn(
                id = id,
                fromUser = false,
                text = delta.text,
                route = RouteInfo(ProcessingKind.CLOUD, "Cloud • receiving"),
                streaming = true
            )
        } else {
            existing.copy(text = existing.text + delta.text, streaming = true)
        }
        _state.update {
            it.copy(
                turns = if (existing == null) {
                    (it.turns + updated).takeLast(MAX_TURNS)
                } else {
                    it.turns.map { turn -> if (turn.id == id) updated else turn }
                }
            )
        }
        publishBus()
    }

    private fun finishReply(reply: AssistantReply, categories: Set<DataCategory>) {
        val current = _state.value
        val id = streamingTurnId ?: UUID.randomUUID().toString()
        val turn = LiveTurn(
            id = id,
            fromUser = false,
            text = reply.text,
            route = reply.route,
            isError = reply.isError,
            streaming = false
        )
        val turns = if (current.turns.any { it.id == id }) {
            current.turns.map { if (it.id == id) turn else it }
        } else {
            (current.turns + turn).takeLast(MAX_TURNS)
        }
        streamingTurnId = null

        val assistantMessage = ChatMessage(
            id = id,
            role = MessageRole.ASSISTANT,
            text = reply.text,
            route = reply.route,
            blocks = reply.blocks,
            sources = reply.sources,
            proposal = reply.proposal,
            isError = reply.isError,
            reasoning = reply.reasoning,
            cloudSafe = reply.cloudSafe &&
                reply.route.kind == ProcessingKind.CLOUD &&
                !reply.isError,
            dataCategories = reply.categories.toList()
        )
        history += assistantMessage
        persistHistory()
        recordActivity(reply, categories)

        val speak = reply.text.isNotBlank()
        _state.update {
            it.copy(
                turns = turns,
                phase = when {
                    speak -> VoicePhase.SPEAKING
                    reply.proposal != null -> VoicePhase.AWAITING_ACTION
                    it.sessionActive && !it.muted -> VoicePhase.LISTENING
                    it.sessionActive -> VoicePhase.PAUSED
                    else -> VoicePhase.ENDED
                },
                pendingAction = reply.proposal,
                partialTranscript = "",
                speechRequest = if (speak) LiveSpeechRequest(id, reply.text) else null,
                listenNonce = if (!speak && reply.proposal == null && it.sessionActive && !it.muted) {
                    it.listenNonce + 1
                } else {
                    it.listenNonce
                }
            )
        }
        publishBus()
    }

    private fun cloudFailure(): AssistantReply = AssistantReply(
        text = "The cloud request could not be completed. Nothing was retried automatically.",
        route = RouteInfo(ProcessingKind.BLOCKED, "Cloud • failed"),
        isError = true,
        cloudSafe = false
    )

    private fun fail(message: String) {
        _state.update {
            it.copy(
                phase = VoicePhase.ERROR,
                sessionActive = false,
                speechRequest = null,
                pendingConsent = null,
                pendingFirstDisclosure = null,
                pendingAction = null,
                muted = false,
                screenShare = false,
                notice = message,
                listenNonce = it.listenNonce + 1
            )
        }
        VoiceSessionBus.clear("live")
    }

    private fun restartListening(delayMs: Long) {
        viewModelScope.launch {
            if (delayMs > 0) delay(delayMs)
            val current = _state.value
            if (!current.sessionActive || current.phase != VoicePhase.LISTENING) return@launch
            _state.update { it.copy(listenNonce = it.listenNonce + 1) }
            publishBus()
        }
    }

    private fun persistHistory() {
        val settings = container.settingsRepository.settings.value
        if (!settings.historyEnabled || !settings.saveVoiceConversations) return
        val threadId = _state.value.savedThreadId
            ?: UUID.randomUUID().toString().also { id ->
                _state.update { it.copy(savedThreadId = id, saving = true) }
            }
        viewModelScope.launch {
            persistMutex.withLock {
                val title = firstPrompt?.let { "Voice: ${it.take(40)}" } ?: threadTitle
                val snapshot = history.filterNot { it.streaming }.takeLast(MAX_MESSAGES)
                container.chatRepository.mutate { archive ->
                    val existing = archive.threads.firstOrNull { it.id == threadId }
                    val now = System.currentTimeMillis()
                    val thread = (existing ?: ChatThread(
                        id = threadId,
                        title = title,
                        createdAt = now
                    )).copy(
                        title = existing?.title ?: title,
                        messages = snapshot,
                        updatedAt = now
                    )
                    val threads = (archive.threads.filterNot { it.id == threadId } + thread)
                        .sortedByDescending { it.updatedAt }
                        .take(MAX_THREADS)
                    archive.copy(threads = threads)
                }
            }
        }
    }

    private fun recordActivity(reply: AssistantReply, categories: Set<DataCategory>) {
        if (!container.settingsRepository.settings.value.historyEnabled) return
        viewModelScope.launch {
            container.activityRepository.add(
                ActivityEntry(
                    type = ActivityEventType.CHAT,
                    label = "Voice conversation",
                    routeKind = reply.route.kind,
                    categories = categories.toList(),
                    cloudDisclosure = null
                )
            )
        }
    }

    private fun publishBus() {
        val current = _state.value
        VoiceSessionBus.update(
            VoiceSessionState(
                active = current.sessionActive,
                phase = current.phase,
                source = "live",
                detail = current.partialTranscript.take(80)
            )
        )
    }

    companion object {
        private const val MAX_TURNS = 80
        private const val MAX_MESSAGES = 200
        private const val MAX_THREADS = 40

        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    LiveViewModel(container) as T
            }
    }
}
