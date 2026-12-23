package com.lucent.assistant.ui.assistant

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lucent.assistant.AppContainer
import com.lucent.assistant.core.assistant.AssistantAction
import com.lucent.assistant.core.assistant.AssistantActionExecutor
import com.lucent.assistant.core.assistant.AssistantActionResult
import com.lucent.assistant.core.assistant.LaunchableApp
import com.lucent.assistant.core.assistant.Reminder
import com.lucent.assistant.core.assistant.formatTrigger
import com.lucent.assistant.core.assistant.systemControlGuidance
import com.lucent.assistant.core.assistant.parseAssistantCommand
import com.lucent.assistant.core.assistant.parseDurationSeconds
import com.lucent.assistant.core.assistant.parseTimeExpression
import com.lucent.assistant.core.inference.AssistantReply
import com.lucent.assistant.core.inference.AssistantRequest
import com.lucent.assistant.core.inference.CloudStreamDelta
import com.lucent.assistant.core.inference.OrchestrationResult
import com.lucent.assistant.core.inference.PendingCloudConsent
import com.lucent.assistant.core.inference.PendingFirstCloudDisclosure
import com.lucent.assistant.core.model.ActivityEntry
import com.lucent.assistant.core.model.Attachment
import com.lucent.assistant.core.model.ActivityEventType
import com.lucent.assistant.core.model.ChatMessage
import com.lucent.assistant.core.model.MessageRole
import com.lucent.assistant.core.model.ProcessingKind
import com.lucent.assistant.core.model.RichBlock
import com.lucent.assistant.core.model.RouteInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.UUID

enum class AssistantSpeaker { USER, LUCENT }

data class AssistantTurn(
    val id: String = UUID.randomUUID().toString(),
    val speaker: AssistantSpeaker,
    val text: String,
    val detail: String? = null,
    val isError: Boolean = false,
    val reminders: List<Reminder> = emptyList(),
    val blocks: List<RichBlock> = emptyList(),
    val route: RouteInfo? = null,
    /** Encrypted local image attached to this (user) turn, if any. */
    val attachment: Attachment? = null,
    /** Streamed provider reasoning, if any. Never invented locally. */
    val reasoning: String? = null,
    val streaming: Boolean = false,
    /** Local action turns are never included in a later cloud context window. */
    val includeInCloud: Boolean = false
)

sealed interface Clarification {
    data class Reminder(val text: String) : Clarification
    data object Alarm : Clarification
    data object Timer : Clarification
}

data class AssistantUiState(
    val input: String = "",
    val turns: List<AssistantTurn> = emptyList(),
    val pendingAttachment: Attachment? = null,
    val attachmentBusy: Boolean = false,
    val isWorking: Boolean = false,
    val pendingAction: AssistantAction? = null,
    val pendingCloudConsent: PendingCloudConsent? = null,
    val pendingFirstCloudDisclosure: PendingFirstCloudDisclosure? = null,
    val pendingClarification: Clarification? = null,
    val appChoices: List<LaunchableApp> = emptyList(),
    val notice: String? = null
)

class AssistantViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(AssistantUiState())
    val state: StateFlow<AssistantUiState> = _state.asStateFlow()

    private val executor = AssistantActionExecutor(
        context = container.appContext,
        reminders = container.reminderRepository,
        scheduler = container.reminderScheduler
    )

    private var requestJob: Job? = null
    private var pendingCloudTurnId: String? = null
    private var streamingTurnId: String? = null

    fun onInputChange(value: String) {
        _state.update {
            it.copy(
                input = value,
                // Starting a new command dismisses the old app chooser instead
                // of silently applying the choice to unrelated text.
                appChoices = if (value.isBlank()) it.appChoices else emptyList()
            )
        }
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = null) }
    }

    fun clearConversation() {
        requestJob?.cancel()
        pendingCloudTurnId = null
        streamingTurnId = null
        _state.value = AssistantUiState()
    }

    fun submit(
        text: String = _state.value.input,
        replacingTurnId: String? = null,
        includeScreen: Boolean = false
    ) {
        val prompt = text.trim()
        val pendingAttachment = _state.value.pendingAttachment
        // An image alone is a valid turn; everything else needs text.
        if ((prompt.isBlank() && pendingAttachment == null) || _state.value.isWorking) return
        if (_state.value.pendingCloudConsent != null ||
            _state.value.pendingFirstCloudDisclosure != null
        ) return
        if (prompt.isBlank() && (includeScreen || _state.value.pendingClarification != null)) return

        if (_state.value.appChoices.isNotEmpty() &&
            (prompt.equals("cancel", ignoreCase = true) || prompt.equals("never mind", ignoreCase = true))
        ) {
            addTurn(AssistantTurn(speaker = AssistantSpeaker.USER, text = prompt))
            _state.update { it.copy(input = "", appChoices = emptyList(), notice = null) }
            addLucent("Cancelled.", "No app was opened.")
            return
        }

        if (_state.value.pendingClarification != null) {
            resolveClarification(prompt)
            return
        }

        // A screen question or an attachment always goes to the local model path;
        // its text must never be reinterpreted as a device command.
        val action = if (includeScreen || pendingAttachment != null) {
            AssistantAction.AskAssistant(prompt)
        } else {
            parseAssistantCommand(prompt)
        }
        val displayText = prompt.ifBlank { "Shared an image" }
        val existing = replacingTurnId
            ?.let { id -> _state.value.turns.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 }
        val userTurn = if (existing != null) {
            _state.value.turns[existing].copy(text = displayText)
        } else {
            AssistantTurn(
                speaker = AssistantSpeaker.USER,
                text = displayText,
                attachment = pendingAttachment
            )
        }
        if (existing != null) {
            // Drop the edited turn and everything after it, then rerun from here.
            _state.update {
                it.copy(turns = it.turns.take(existing) + userTurn)
            }
        } else {
            addTurn(userTurn)
        }
        _state.update {
            it.copy(
                input = "",
                pendingAttachment = null,
                pendingAction = null,
                appChoices = emptyList(),
                notice = null
            )
        }

        when (action) {
            is AssistantAction.ReminderNeedsTime -> {
                _state.update { it.copy(pendingClarification = Clarification.Reminder(action.text)) }
                addLucent(
                    "When should I remind you?",
                    "Tell me a time like \"in 20 minutes\", \"at 5pm\", or \"tomorrow at 9\"."
                )
            }

            AssistantAction.AlarmNeedsTime -> {
                _state.update { it.copy(pendingClarification = Clarification.Alarm) }
                addLucent(
                    "What time should the alarm go off?",
                    "Tell me a time like \"7:30 am\" or \"in 20 minutes\"."
                )
            }

            AssistantAction.TimerNeedsTime -> {
                _state.update { it.copy(pendingClarification = Clarification.Timer) }
                addLucent(
                    "How long should the timer run?",
                    "Tell me a duration like \"10 minutes\" or \"1 hour 30 minutes\"."
                )
            }

            is AssistantAction.SetReminder,
            is AssistantAction.SetAlarm,
            is AssistantAction.SetTimer,
            is AssistantAction.Navigate,
            is AssistantAction.SetFlashlight,
            is AssistantAction.SetSystemControl -> {
                _state.update { it.copy(pendingAction = action) }
                addLucent("Ready when you are.", describeAction(action))
            }

            is AssistantAction.Dial -> {
                if (action.query.none { it.isDigit() }) {
                    addLucent(
                        "I need a phone number",
                        "I can open the dialer with a number, but I don't have a contacts integration to look up \"${action.query}\".",
                        isError = true
                    )
                } else {
                    _state.update { it.copy(pendingAction = action) }
                    addLucent("Ready when you are.", describeAction(action))
                }
            }

            is AssistantAction.AskAssistant -> askAssistant(
                prompt = displayText,
                userTurnId = userTurn.id,
                includeScreen = includeScreen,
                attachment = pendingAttachment
            )

            else -> runAction(action)
        }
    }

    fun submitScreenQuery(text: String) {
        if (text.isBlank()) return
        submit(text, includeScreen = true)
    }

    fun attachImage(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(attachmentBusy = true, notice = null) }
            val result = container.attachmentManager.saveImage(uri)
            _state.update {
                it.copy(
                    attachmentBusy = false,
                    pendingAttachment = result.getOrNull(),
                    notice = result.exceptionOrNull()?.message
                )
            }
        }
    }

    fun removePendingAttachment() {
        _state.update { it.copy(pendingAttachment = null) }
    }

    suspend fun loadAttachment(id: String): ByteArray? =
        container.attachmentManager.load(id)

    /** Edits a user turn in place and reruns the routing from that point. */
    fun editAndResend(turnId: String, newText: String) {
        val turn = _state.value.turns.firstOrNull { it.id == turnId } ?: return
        if (turn.speaker != AssistantSpeaker.USER) return
        // Editing abandons any pending clarification, consent or action card.
        _state.update {
            it.copy(
                pendingAction = null,
                pendingCloudConsent = null,
                pendingFirstCloudDisclosure = null,
                pendingClarification = null,
                appChoices = emptyList()
            )
        }
        submit(newText, replacingTurnId = turnId)
    }

    fun confirmPendingAction() {
        val action = _state.value.pendingAction ?: return
        _state.update { it.copy(pendingAction = null) }
        runAction(action)
    }

    fun cancelPendingAction() {
        if (_state.value.pendingAction == null) return
        _state.update { it.copy(pendingAction = null) }
        addLucent("Cancelled.", "Nothing was changed.")
    }

    fun cancelClarification() {
        if (_state.value.pendingClarification == null) return
        _state.update { it.copy(pendingClarification = null) }
        addLucent("Cancelled.", "No reminder, alarm, or timer was created.")
    }

    fun chooseApp(app: LaunchableApp) {
        if (_state.value.isWorking) return
        _state.update { it.copy(appChoices = emptyList()) }
        runAction(AssistantAction.OpenApp(app.label)) { executor.openAppChoice(app) }
    }

    fun cancelAppChoice() {
        if (_state.value.appChoices.isEmpty()) return
        _state.update { it.copy(appChoices = emptyList()) }
        addLucent("Cancelled.", "No app was opened.")
    }

    fun approveCloudConsent() {
        val pending = _state.value.pendingCloudConsent ?: return
        val turnId = pendingCloudTurnId
        pendingCloudTurnId = null
        _state.update { it.copy(pendingCloudConsent = null, isWorking = true) }
        streamingTurnId = null
        requestJob = viewModelScope.launch {
            try {
                val reply = container.orchestrator.approveCloud(
                    pending,
                    onDelta = { delta -> onStreamDelta(delta) }
                )
                if (reply.cloudSafe && !reply.isError) markTurnInCloud(turnId)
                addReply(reply, streamingTurnId)
                recordCloudActivity(reply, pending)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                val id = streamingTurnId
                if (id != null) {
                    addReply(
                        AssistantReply(
                            text = "The cloud request could not be completed. Nothing was retried.",
                            route = RouteInfo(ProcessingKind.BLOCKED, "Cloud • not completed"),
                            isError = true,
                            cloudSafe = false
                        ),
                        id
                    )
                } else {
                    _state.update {
                        it.copy(notice = "The cloud request could not be completed. Nothing was retried.")
                    }
                }
            } finally {
                _state.update { it.copy(isWorking = false) }
            }
        }
    }

    fun declineCloudConsent() {
        val pending = _state.value.pendingCloudConsent ?: return
        pendingCloudTurnId = null
        _state.update { it.copy(pendingCloudConsent = null, isWorking = false) }
        addLucent(
            "Cloud sharing was declined.",
            "Nothing was sent. This request stayed on this device.",
            isError = true
        )
    }

    /**
     * Explicit on-screen acknowledgement of the one-time first-cloud
     * disclosure. Hands-free voice, onboarding and the cloud toggle never call
     * this. General requests continue to cloud; sensitive/vision requests still
     * stop at the existing per-request consent card.
     */
    fun acknowledgeFirstCloudDisclosure() {
        val pending = _state.value.pendingFirstCloudDisclosure ?: return
        val turnId = pendingCloudTurnId
        _state.update { it.copy(pendingFirstCloudDisclosure = null, isWorking = true) }
        streamingTurnId = null
        requestJob = viewModelScope.launch {
            try {
                container.settingsRepository.update {
                    it.copy(firstCloudDisclosureAcknowledged = true)
                }
                when (val result = container.orchestrator.continueAfterFirstCloudDisclosure(
                    pending,
                    onDelta = { delta -> onStreamDelta(delta) }
                )) {
                    is OrchestrationResult.Complete -> {
                        pendingCloudTurnId = null
                        if (result.reply.cloudSafe && !result.reply.isError) {
                            markTurnInCloud(turnId)
                        }
                        addReply(result.reply, streamingTurnId)
                    }

                    is OrchestrationResult.NeedsCloudConsent -> {
                        streamingTurnId = null
                        pendingCloudTurnId = turnId
                        _state.update {
                            it.copy(isWorking = false, pendingCloudConsent = result.pending)
                        }
                    }

                    is OrchestrationResult.NeedsFirstCloudDisclosure -> {
                        streamingTurnId = null
                        pendingCloudTurnId = turnId
                        _state.update {
                            it.copy(
                                isWorking = false,
                                pendingFirstCloudDisclosure = result.pending
                            )
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                val id = streamingTurnId
                if (id != null) {
                    addReply(
                        AssistantReply(
                            text = "The cloud request could not be completed. Nothing was retried.",
                            route = RouteInfo(ProcessingKind.BLOCKED, "Cloud • not completed"),
                            isError = true,
                            cloudSafe = false
                        ),
                        id
                    )
                } else {
                    _state.update {
                        it.copy(notice = "The cloud request could not be completed. Nothing was retried.")
                    }
                }
            } finally {
                _state.update { it.copy(isWorking = false) }
            }
        }
    }

    fun declineFirstCloudDisclosure() {
        val pending = _state.value.pendingFirstCloudDisclosure ?: return
        pendingCloudTurnId = null
        _state.update { it.copy(pendingFirstCloudDisclosure = null, isWorking = false) }
        addLucent(
            "Cloud sharing was declined.",
            "Nothing was sent. This request stayed on this device.",
            isError = true
        )
    }

    /**
     * Discards a pending cloud vision card (including a visual request waiting
     * on the first-cloud disclosure) when the assistant leaves the screen or
     * goes to the background. The in-memory image is released without being
     * approved; text-only cards are left to the explicit tap flow.
     */
    fun discardPendingVision(): Boolean {
        val first = _state.value.pendingFirstCloudDisclosure
        if (first != null) {
            if (first.visionKind == null) return false
            pendingCloudTurnId = null
            _state.update { it.copy(pendingFirstCloudDisclosure = null) }
            return true
        }
        val pending = _state.value.pendingCloudConsent ?: return false
        if (pending.visionKind == null) return false
        pendingCloudTurnId = null
        _state.update { it.copy(pendingCloudConsent = null) }
        return true
    }

    fun deleteReminder(id: String) {
        viewModelScope.launch {
            runCatching { executor.deleteReminder(id) }
            _state.update { current ->
                current.copy(
                    turns = current.turns.map { turn ->
                        if (turn.reminders.any { it.id == id }) {
                            turn.copy(reminders = turn.reminders.filterNot { it.id == id })
                        } else {
                            turn
                        }
                    }
                )
            }
            addLucent("Reminder deleted.", "It will not notify you.")
        }
    }

    private fun resolveClarification(prompt: String) {
        addTurn(AssistantTurn(speaker = AssistantSpeaker.USER, text = prompt))
        _state.update { it.copy(input = "", notice = null) }

        if (prompt.equals("cancel", ignoreCase = true) || prompt.equals("never mind", ignoreCase = true)) {
            _state.update { it.copy(pendingClarification = null) }
            addLucent("Cancelled.", "Nothing was created.")
            return
        }

        val now = ZonedDateTime.now()
        when (val pending = _state.value.pendingClarification) {
            is Clarification.Reminder -> {
                val parsed = parseTimeExpression(prompt, now)
                if (parsed == null) {
                    addLucent(
                        "I still need a time.",
                        "Try \"in 20 minutes\", \"at 5pm\", or \"tomorrow at 9\". Say cancel to stop."
                    )
                    return
                }
                _state.update {
                    it.copy(
                        pendingClarification = null,
                        pendingAction = AssistantAction.SetReminder(pending.text, parsed.atMillis)
                    )
                }
                addLucent("Got it.", describeAction(AssistantAction.SetReminder(pending.text, parsed.atMillis)))
            }

            Clarification.Alarm -> {
                val parsed = parseTimeExpression(prompt, now)
                if (parsed == null) {
                    addLucent(
                        "I still need a time.",
                        "Try \"7:30 am\" or \"in 20 minutes\". Say cancel to stop."
                    )
                    return
                }
                val at = java.time.Instant.ofEpochMilli(parsed.atMillis).atZone(now.zone)
                val action = AssistantAction.SetAlarm(at.hour, at.minute, null)
                _state.update { it.copy(pendingClarification = null, pendingAction = action) }
                addLucent("Got it.", describeAction(action))
            }

            Clarification.Timer -> {
                val seconds = parseDurationSeconds(prompt)
                if (seconds == null) {
                    addLucent(
                        "I still need a duration.",
                        "Try \"10 minutes\" or \"1 hour 30 minutes\". Say cancel to stop."
                    )
                    return
                }
                val action = AssistantAction.SetTimer(seconds, null)
                _state.update { it.copy(pendingClarification = null, pendingAction = action) }
                addLucent("Got it.", describeAction(action))
            }

            null -> Unit
        }
    }

    private fun askAssistant(
        prompt: String,
        userTurnId: String,
        includeScreen: Boolean = false,
        attachment: Attachment? = null
    ) {
        // The current user turn is deliberately excluded: it is sent once as the
        // prompt, and is only added to future cloud context after a cloud reply
        // succeeds. A declined or failed request never becomes context.
        val history = _state.value.turns
            .filter { it.includeInCloud && it.text.isNotBlank() }
            .map {
                ChatMessage(
                    role = if (it.speaker == AssistantSpeaker.USER) MessageRole.USER else MessageRole.ASSISTANT,
                    text = it.text,
                    cloudSafe = true
                )
            }
        _state.update { it.copy(isWorking = true) }
        streamingTurnId = null
        requestJob = viewModelScope.launch {
            try {
                when (val result = container.orchestrator.begin(
                    AssistantRequest(
                        prompt = prompt,
                        history = history,
                        includeScreen = includeScreen,
                        attachment = attachment
                    ),
                    onDelta = { delta -> onStreamDelta(delta) }
                )) {
                    is OrchestrationResult.Complete -> {
                        if (result.reply.cloudSafe && !result.reply.isError) {
                            markTurnInCloud(userTurnId)
                        }
                        addReply(result.reply, streamingTurnId)
                    }
                    is OrchestrationResult.NeedsCloudConsent -> {
                        streamingTurnId = null
                        pendingCloudTurnId = userTurnId
                        _state.update {
                            it.copy(isWorking = false, pendingCloudConsent = result.pending)
                        }
                    }

                    is OrchestrationResult.NeedsFirstCloudDisclosure -> {
                        streamingTurnId = null
                        pendingCloudTurnId = userTurnId
                        _state.update {
                            it.copy(
                                isWorking = false,
                                pendingFirstCloudDisclosure = result.pending
                            )
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                val id = streamingTurnId
                if (id != null) {
                    addReply(
                        AssistantReply(
                            text = "Something went wrong before the reply finished. Nothing was retried automatically.",
                            route = RouteInfo(ProcessingKind.BLOCKED, "Cloud • not completed"),
                            isError = true,
                            cloudSafe = false
                        ),
                        id
                    )
                } else {
                    addLucent(
                        "Something went wrong.",
                        "No response was produced and nothing was retried automatically.",
                        isError = true
                    )
                }
            } finally {
                _state.update { it.copy(isWorking = false) }
            }
        }
    }

    private fun onStreamDelta(delta: CloudStreamDelta) {
        if (delta.text.isEmpty() && delta.reasoning.isEmpty()) return
        val id = streamingTurnId ?: UUID.randomUUID().toString().also { streamingTurnId = it }
        _state.update { current ->
            val existing = current.turns.firstOrNull { it.id == id }
            val updated = if (existing == null) {
                AssistantTurn(
                    id = id,
                    speaker = AssistantSpeaker.LUCENT,
                    text = delta.text,
                    reasoning = delta.reasoning.takeIf { it.isNotBlank() },
                    streaming = true,
                    route = RouteInfo(ProcessingKind.CLOUD, "Cloud • receiving")
                )
            } else {
                existing.copy(
                    text = existing.text + delta.text,
                    reasoning = ((existing.reasoning ?: "") + delta.reasoning)
                        .takeIf { it.isNotBlank() },
                    streaming = true
                )
            }
            val turns = if (existing == null) {
                (current.turns + updated).takeLast(MAX_TURNS)
            } else {
                current.turns.map { if (it.id == id) updated else it }
            }
            current.copy(turns = turns)
        }
    }

    private fun markTurnInCloud(id: String?) {
        if (id == null) return
        _state.update { current ->
            current.copy(
                turns = current.turns.map {
                    if (it.id == id) it.copy(includeInCloud = true) else it
                }
            )
        }
    }

    private fun runAction(
        action: AssistantAction,
        execute: suspend () -> AssistantActionResult = { executor.execute(action) }
    ) {
        _state.update { it.copy(isWorking = true) }
        requestJob = viewModelScope.launch {
            try {
                val result = execute()
                _state.update { it.copy(appChoices = result.appChoices) }
                addResult(result)
                if (result.appChoices.isEmpty()) recordAction(action)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                addLucent(
                    "That action could not be completed.",
                    "Nothing was retried. Check the app or permission it needs and try again.",
                    isError = true
                )
            } finally {
                _state.update { it.copy(isWorking = false) }
            }
        }
    }

    private fun addReply(reply: AssistantReply, streamingId: String? = null) {
        val turn = AssistantTurn(
            id = streamingId ?: UUID.randomUUID().toString(),
            speaker = AssistantSpeaker.LUCENT,
            text = reply.text,
            detail = reply.route.detail,
            isError = reply.isError,
            blocks = reply.blocks,
            route = reply.route,
            reasoning = reply.reasoning,
            includeInCloud = reply.cloudSafe && reply.route.kind == ProcessingKind.CLOUD && !reply.isError
        )
        if (streamingId != null && _state.value.turns.any { it.id == streamingId }) {
            streamingTurnId = null
            _state.update { current ->
                current.copy(
                    turns = current.turns.map { if (it.id == streamingId) turn else it }
                )
            }
        } else {
            addTurn(turn)
        }
    }

    private fun addResult(result: AssistantActionResult) {
        addTurn(
            AssistantTurn(
                speaker = AssistantSpeaker.LUCENT,
                text = result.title,
                detail = result.detail,
                isError = !result.ok,
                reminders = result.reminders,
                route = RouteInfo(
                    ProcessingKind.LOCAL_ONLY,
                    if (result.ok) "On-device action" else "Action not completed",
                    "Executed locally with Android intents. No network request was made."
                )
            )
        )
    }

    private fun addLucent(text: String, detail: String? = null, isError: Boolean = false) {
        addTurn(
            AssistantTurn(
                speaker = AssistantSpeaker.LUCENT,
                text = text,
                detail = detail,
                isError = isError
            )
        )
    }

    private fun addTurn(turn: AssistantTurn) {
        _state.update { it.copy(turns = (it.turns + turn).takeLast(MAX_TURNS)) }
    }

    private fun describeAction(action: AssistantAction): String = when (action) {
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
        else -> "This action runs locally on your device."
    }

    private fun formatTime(hour: Int, minute: Int): String =
        LocalTime.of(hour, minute)
            .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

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

    private fun recordAction(action: AssistantAction) {
        if (!container.settingsRepository.settings.value.historyEnabled) return
        val label = when (action) {
            is AssistantAction.OpenApp -> "Open app"
            is AssistantAction.OpenSettings -> "Open settings"
            AssistantAction.OpenCamera -> "Open camera"
            is AssistantAction.SetReminder -> "Set reminder"
            is AssistantAction.SetAlarm -> "Set alarm"
            is AssistantAction.SetTimer -> "Set timer"
            is AssistantAction.WebSearch -> "Web search"
            is AssistantAction.Navigate -> "Navigate"
            is AssistantAction.Dial -> "Open dialer"
            is AssistantAction.SetFlashlight -> "Flashlight"
            is AssistantAction.SetSystemControl -> "System control"
            AssistantAction.TellTime -> "Tell time"
            AssistantAction.TellDate -> "Tell date"
            AssistantAction.BatteryStatus -> "Battery status"
            AssistantAction.ShowReminders -> "Show reminders"
            else -> "Assistant action"
        }
        viewModelScope.launch {
            container.activityRepository.add(
                ActivityEntry(
                    type = ActivityEventType.ACTION,
                    label = "Assistant: $label",
                    routeKind = ProcessingKind.LOCAL_ONLY
                )
            )
        }
    }

    private fun recordCloudActivity(reply: AssistantReply, pending: PendingCloudConsent) {
        if (!container.settingsRepository.settings.value.historyEnabled) return
        viewModelScope.launch {
            container.activityRepository.add(
                ActivityEntry(
                    type = ActivityEventType.CHAT,
                    label = "Assistant cloud request (explicit consent)",
                    routeKind = reply.route.kind,
                    categories = pending.categories.toList(),
                    cloudDisclosure = pending.disclosure
                )
            )
        }
    }

    companion object {
        private const val MAX_TURNS = 120

        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    AssistantViewModel(container) as T
            }
    }
}
