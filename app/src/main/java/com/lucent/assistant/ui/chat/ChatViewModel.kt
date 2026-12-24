package com.lucent.assistant.ui.chat

import android.graphics.Bitmap
import android.net.Uri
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
import com.lucent.assistant.core.model.ActionProposal
import com.lucent.assistant.core.model.ActivityEntry
import com.lucent.assistant.core.model.ActivityEventType
import com.lucent.assistant.core.model.Attachment
import com.lucent.assistant.core.model.ChatArchive
import com.lucent.assistant.core.model.ChatMessage
import com.lucent.assistant.core.model.ChatThread
import com.lucent.assistant.core.model.DataCategory
import com.lucent.assistant.core.model.MessageRole
import com.lucent.assistant.core.model.ProcessingKind
import com.lucent.assistant.core.model.RouteInfo
import com.lucent.assistant.core.model.normalizeThreadTitle
import com.lucent.assistant.core.model.orphanAttachmentIds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class ChatUiState(
    val loaded: Boolean = false,
    val threads: List<ChatThread> = emptyList(),
    val activeThread: ChatThread? = null,
    val isGenerating: Boolean = false,
    val composer: String = "",
    val pendingAttachment: Attachment? = null,
    val attachmentBusy: Boolean = false,
    val pendingCloudConsent: PendingCloudConsent? = null,
    val pendingFirstCloudDisclosure: PendingFirstCloudDisclosure? = null,
    val actionToConfirm: ActionProposal? = null,
    val historyOpen: Boolean = false,
    val notice: String? = null
)

class ChatViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    private var generationJob: Job? = null
    private var streamingMessageId: String? = null
    private var initialized = false

    init {
        viewModelScope.launch {
            container.chatRepository.load()
            val archive = container.chatRepository.archive.value
            val active = archive.threads.firstOrNull { it.id == archive.activeThreadId }
                ?: archive.threads.maxByOrNull { it.updatedAt }
            _state.update {
                it.copy(
                    loaded = true,
                    threads = archive.threads,
                    activeThread = active
                )
            }
            initialized = true
        }
        viewModelScope.launch {
            container.dataDeletionEvents.collect {
                _state.update {
                    it.copy(
                        threads = emptyList(),
                        activeThread = null,
                        pendingAttachment = null,
                        pendingCloudConsent = null,
                        pendingFirstCloudDisclosure = null,
                        isGenerating = false,
                        historyOpen = false
                    )
                }
            }
        }
    }

    fun onComposerChange(value: String) {
        _state.update { it.copy(composer = value) }
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = null) }
    }

    fun setHistoryOpen(open: Boolean) {
        _state.update { it.copy(historyOpen = open) }
    }

    fun startNewChat() {
        generationJob?.cancel()
        stopStreamingPlaceholder()
        viewModelScope.launch { container.consentManager.endSession() }
        _state.update {
            it.copy(
                activeThread = null,
                composer = "",
                pendingAttachment = null,
                pendingCloudConsent = null,
                pendingFirstCloudDisclosure = null,
                isGenerating = false,
                historyOpen = false
            )
        }
    }

    fun selectThread(threadId: String) {
        val thread = _state.value.threads.firstOrNull { it.id == threadId } ?: return
        generationJob?.cancel()
        stopStreamingPlaceholder()
        _state.update {
            it.copy(
                activeThread = thread,
                pendingCloudConsent = null,
                pendingFirstCloudDisclosure = null,
                isGenerating = false,
                historyOpen = false
            )
        }
    }

    /**
     * Renames a conversation in place. The encrypted archive is updated too,
     * even if history saving was switched off after the thread was created.
     */
    fun renameThread(threadId: String, newTitle: String) {
        val title = normalizeThreadTitle(newTitle) ?: return
        val current = _state.value
        val target = current.threads.firstOrNull { it.id == threadId }
            ?: current.activeThread?.takeIf { it.id == threadId }
        _state.update { state ->
            state.copy(
                threads = state.threads.map { thread ->
                    if (thread.id == threadId) thread.copy(title = title) else thread
                },
                activeThread = if (state.activeThread?.id == threadId) {
                    state.activeThread.copy(title = title)
                } else {
                    state.activeThread
                }
            )
        }
        if (target != null) {
            viewModelScope.launch { container.chatRepository.renameThread(threadId, title) }
        }
    }

    /**
     * Deletes one message from the active conversation. Any in-flight
     * generation and pending cloud consent/disclosure for that turn are
     * cancelled first. If the thread becomes empty it is removed like a
     * deleted conversation, and attachments no longer referenced anywhere are
     * removed from encrypted storage.
     */
    fun deleteMessage(messageId: String) {
        val current = _state.value
        val thread = current.activeThread ?: return
        if (thread.messages.none { it.id == messageId }) return
        generationJob?.cancel()
        generationJob = null
        streamingMessageId = null
        val removedMessages = thread.messages.filter { it.id == messageId || it.streaming }
        val remainingMessages = thread.messages.filterNot { it.id == messageId || it.streaming }
        val clearsActiveThread = remainingMessages.isEmpty()
        val otherThreads = current.threads.filterNot { it.id == thread.id }
        val updatedThread = thread.copy(
            messages = remainingMessages,
            updatedAt = System.currentTimeMillis()
        )
        val remainingThreads = if (clearsActiveThread) {
            otherThreads
        } else {
            (otherThreads + updatedThread).sortedByDescending { it.updatedAt }
        }
        val pendingToDelete = if (clearsActiveThread) current.pendingAttachment?.id else null
        _state.update { state ->
            state.copy(
                threads = remainingThreads,
                activeThread = if (clearsActiveThread) null else updatedThread,
                composer = if (clearsActiveThread) "" else state.composer,
                pendingAttachment = if (clearsActiveThread) null else state.pendingAttachment,
                pendingCloudConsent = null,
                pendingFirstCloudDisclosure = null,
                actionToConfirm = null,
                isGenerating = false
            )
        }
        viewModelScope.launch {
            if (clearsActiveThread) {
                container.chatRepository.deleteThread(thread.id)
            } else {
                container.chatRepository.deleteMessage(thread.id, messageId)
            }
            if (clearsActiveThread) container.consentManager.endSession()
            deleteOrphanAttachments(removedMessages, remainingThreads, pendingToDelete)
        }
    }

    /**
     * Deletes a conversation and its orphaned encrypted attachments. Deleting
     * the active conversation cancels generation, clears pending state and
     * resets the composer.
     */
    fun deleteThread(threadId: String) {
        val current = _state.value
        val thread = current.threads.firstOrNull { it.id == threadId }
            ?: current.activeThread?.takeIf { it.id == threadId }
            ?: return
        val deletingActive = current.activeThread?.id == threadId
        if (deletingActive) {
            generationJob?.cancel()
            generationJob = null
            streamingMessageId = null
        }
        val remainingThreads = current.threads.filterNot { it.id == threadId }
        val pendingToDelete = if (deletingActive) current.pendingAttachment?.id else null
        _state.update { state ->
            state.copy(
                threads = remainingThreads,
                activeThread = if (deletingActive) null else state.activeThread,
                composer = if (deletingActive) "" else state.composer,
                pendingAttachment = if (deletingActive) null else state.pendingAttachment,
                pendingCloudConsent = if (deletingActive) null else state.pendingCloudConsent,
                pendingFirstCloudDisclosure = if (deletingActive) {
                    null
                } else {
                    state.pendingFirstCloudDisclosure
                },
                actionToConfirm = if (deletingActive) null else state.actionToConfirm,
                isGenerating = if (deletingActive) false else state.isGenerating
            )
        }
        viewModelScope.launch {
            container.chatRepository.deleteThread(threadId)
            if (deletingActive) container.consentManager.endSession()
            deleteOrphanAttachments(thread.messages, remainingThreads, pendingToDelete)
        }
    }

    /**
     * Adds a passphrase-decrypted, detached conversation as a new encrypted
     * thread without overwriting existing chats. Returns false when the local
     * conversation limit is full so nothing is silently evicted.
     */
    fun importConversation(thread: ChatThread): Boolean {
        val current = _state.value
        if (current.threads.size >= MAX_THREADS) {
            _state.update {
                it.copy(
                    historyOpen = false,
                    notice = "Conversation limit ($MAX_THREADS) reached. Delete a conversation before importing."
                )
            }
            return false
        }
        generationJob?.cancel()
        generationJob = null
        streamingMessageId = null
        val threads = (current.threads.filterNot { it.id == thread.id } + thread)
            .sortedByDescending { it.updatedAt }
            .take(MAX_THREADS)
        _state.update {
            it.copy(
                activeThread = thread,
                threads = threads,
                pendingCloudConsent = null,
                pendingFirstCloudDisclosure = null,
                actionToConfirm = null,
                isGenerating = false,
                historyOpen = false,
                notice = "Imported “${thread.title}” (${thread.messages.size} messages). Attachment files were not restored."
            )
        }
        viewModelScope.launch {
            container.chatRepository.mutate { archive ->
                ChatArchive(
                    activeThreadId = thread.id,
                    threads = (archive.threads.filterNot { it.id == thread.id } + thread)
                        .sortedByDescending { it.updatedAt }
                        .take(MAX_THREADS)
                )
            }
        }
        return true
    }

    /**
     * Removes encrypted attachment blobs that are no longer referenced by any
     * remaining thread. Runs only after the thread state was updated.
     */
    private suspend fun deleteOrphanAttachments(
        removedMessages: List<ChatMessage>,
        remainingThreads: List<ChatThread>,
        pendingAttachmentId: String? = null
    ) {
        val kept = remainingThreads
            .asSequence()
            .flatMap { it.messages.asSequence() }
            .mapNotNull { it.attachment?.id }
            .toSet()
        val orphans = buildSet {
            addAll(orphanAttachmentIds(removedMessages, remainingThreads))
            pendingAttachmentId?.let { add(it) }
            removeAll(kept)
        }
        orphans.forEach { id -> container.attachmentManager.delete(id) }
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

    fun attachCameraBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            _state.update { it.copy(attachmentBusy = true, notice = null) }
            val result = container.attachmentManager.saveBitmap(bitmap)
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

    fun sendScreenContextQuestion() {
        send(includeScreen = true)
    }

    fun sendPrompt(text: String) {
        if (text.isBlank() || _state.value.isGenerating ||
            _state.value.pendingFirstCloudDisclosure != null
        ) return
        onComposerChange(text)
        send()
    }

    fun send() {
        if (_state.value.isGenerating || _state.value.attachmentBusy ||
            _state.value.pendingFirstCloudDisclosure != null
        ) return
        val state = _state.value
        val prompt = state.composer.trim()
        val attachment = state.pendingAttachment
        if (prompt.isBlank() && attachment == null) return
        val displayText = prompt.ifBlank { "Shared an image" }
        val categories = buildSet {
            addAll(SensitivityClassifier.classify(displayText))
            if (attachment != null) add(DataCategory.IMAGE)
        }
        val cloudSafeUserMessage = attachment == null &&
            !SensitivityClassifier.isSensitive(categories)
        val userMessage = ChatMessage(
            role = MessageRole.USER,
            text = displayText,
            attachment = attachment,
            cloudSafe = cloudSafeUserMessage,
            dataCategories = categories.toList()
        )

        var thread = state.activeThread ?: ChatThread(
            title = displayText.take(48).ifBlank { "New conversation" }
        )
        thread = thread.copy(
            title = if (thread.messages.isEmpty()) {
                displayText.take(48).ifBlank { "New conversation" }
            } else {
                thread.title
            },
            messages = thread.messages + userMessage,
            updatedAt = System.currentTimeMillis()
        )
        val threads = (state.threads.filterNot { it.id == thread.id } + thread)
            .sortedByDescending { it.updatedAt }
            .take(MAX_THREADS)
        _state.update {
            it.copy(
                activeThread = thread,
                threads = threads,
                composer = "",
                pendingAttachment = null,
                isGenerating = true,
                notice = null
            )
        }
        persistThread(thread)
        recordActivity(
            type = ActivityEventType.CHAT,
            label = "Chat turn",
            route = null,
            categories = categories,
            disclosure = null
        )

        launchReply(thread, displayText, attachment)
    }

    /**
     * Replaces a user prompt and discards everything after it, then resubmits the
     * edited text through the same routing and streaming path as a normal send.
     */
    fun editAndResend(messageId: String, newText: String) {
        if (_state.value.isGenerating || _state.value.attachmentBusy ||
            _state.value.pendingFirstCloudDisclosure != null
        ) return
        val text = newText.trim()
        if (text.isBlank()) return
        val state = _state.value
        val thread = state.activeThread ?: return
        val index = thread.messages.indexOfFirst { it.id == messageId }
        if (index < 0) return
        val original = thread.messages[index]
        if (original.role != MessageRole.USER) return

        val attachment = original.attachment
        val categories = buildSet {
            addAll(SensitivityClassifier.classify(text))
            if (attachment != null) add(DataCategory.IMAGE)
        }
        val cloudSafeUserMessage = attachment == null &&
            !SensitivityClassifier.isSensitive(categories)
        val edited = original.copy(
            text = text,
            createdAt = System.currentTimeMillis(),
            cloudSafe = cloudSafeUserMessage,
            dataCategories = categories.toList()
        )
        val updatedThread = thread.copy(
            title = if (thread.messages.isEmpty()) text.take(48) else thread.title,
            messages = thread.messages.take(index) + edited,
            updatedAt = System.currentTimeMillis()
        )
        val threads = (state.threads.filterNot { it.id == updatedThread.id } + updatedThread)
            .sortedByDescending { it.updatedAt }
            .take(MAX_THREADS)
        _state.update {
            it.copy(
                activeThread = updatedThread,
                threads = threads,
                composer = "",
                pendingAttachment = null,
                pendingCloudConsent = null,
                pendingFirstCloudDisclosure = null,
                isGenerating = true,
                notice = null
            )
        }
        persistThread(updatedThread)
        recordActivity(
            type = ActivityEventType.CHAT,
            label = "Chat turn (edited)",
            route = null,
            categories = categories,
            disclosure = null
        )
        launchReply(updatedThread, text, attachment)
    }

    /**
     * Shared reply path for a normal send and an edited-and-resubmitted prompt.
     * [thread] already contains the user turn; streaming deltas target its id.
     */
    private fun launchReply(
        thread: ChatThread,
        prompt: String,
        attachment: Attachment?
    ) {
        streamingMessageId = null
        generationJob = viewModelScope.launch {
            try {
                val result = container.orchestrator.begin(
                    AssistantRequest(
                        prompt = prompt,
                        history = thread.messages,
                        includeScreen = false,
                        attachment = attachment
                    ),
                    onDelta = { delta -> onStreamDelta(thread.id, delta) }
                )
                when (result) {
                    is OrchestrationResult.Complete ->
                        applyReply(thread.id, result.reply, streamingMessageId)

                    is OrchestrationResult.NeedsCloudConsent -> {
                        streamingMessageId = null
                        _state.update {
                            it.copy(
                                isGenerating = false,
                                pendingCloudConsent = result.pending
                            )
                        }
                    }

                    is OrchestrationResult.NeedsFirstCloudDisclosure -> {
                        streamingMessageId = null
                        _state.update {
                            it.copy(
                                isGenerating = false,
                                pendingFirstCloudDisclosure = result.pending
                            )
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                applyReply(
                    thread.id,
                    AssistantReply(
                        text = "Something went wrong before a response could be produced. Nothing was retried automatically.",
                        route = RouteInfo(ProcessingKind.BLOCKED, "Local failure"),
                        isError = true,
                        cloudSafe = false
                    ),
                    streamingMessageId
                )
            } finally {
                _state.update { it.copy(isGenerating = false) }
            }
        }
    }

    /**
     * Screen-question flow. The baseline send() deliberately doesn't support
     * screen context to keep routing explicit; this is the only caller that
     * sets includeScreen. The orchestrator reads the screen locally and only
     * offers cloud vision after an explicit per-request approval.
     */
    private fun send(includeScreen: Boolean) {
        if (!includeScreen) {
            send()
            return
        }
        if (_state.value.isGenerating || _state.value.pendingCloudConsent != null ||
            _state.value.pendingFirstCloudDisclosure != null
        ) return
        val state = _state.value
        val prompt = state.composer.trim().ifBlank { "What is on my screen?" }
        val categories = SensitivityClassifier.classify(prompt) + DataCategory.SCREEN_CONTENT
        val userMessage = ChatMessage(
            role = MessageRole.USER,
            text = prompt,
            cloudSafe = false,
            dataCategories = categories.toList()
        )
        var thread = state.activeThread ?: ChatThread(title = "Screen question")
        thread = thread.copy(
            title = if (thread.messages.isEmpty()) "Screen question" else thread.title,
            messages = thread.messages + userMessage,
            updatedAt = System.currentTimeMillis()
        )
        val threads = (state.threads.filterNot { it.id == thread.id } + thread)
            .sortedByDescending { it.updatedAt }
            .take(MAX_THREADS)
        _state.update {
            it.copy(
                activeThread = thread,
                threads = threads,
                composer = "",
                pendingAttachment = null,
                isGenerating = true,
                notice = null
            )
        }
        persistThread(thread)

        streamingMessageId = null
        generationJob = viewModelScope.launch {
            try {
                val result = container.orchestrator.begin(
                    AssistantRequest(
                        prompt = prompt,
                        history = thread.messages,
                        includeScreen = true,
                        attachment = null
                    )
                )
                when (result) {
                    is OrchestrationResult.Complete -> {
                        applyReply(thread.id, result.reply)
                        recordActivity(
                            type = ActivityEventType.SCREEN_CONTEXT,
                            label = "Screen context request",
                            route = result.reply.route.kind,
                            categories = categories,
                            disclosure = null
                        )
                    }

                    is OrchestrationResult.NeedsCloudConsent -> {
                        streamingMessageId = null
                        _state.update {
                            it.copy(
                                isGenerating = false,
                                pendingCloudConsent = result.pending
                            )
                        }
                    }

                    is OrchestrationResult.NeedsFirstCloudDisclosure -> {
                        streamingMessageId = null
                        _state.update {
                            it.copy(
                                isGenerating = false,
                                pendingFirstCloudDisclosure = result.pending
                            )
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                applyReply(
                    thread.id,
                    AssistantReply(
                        text = "Screen context could not be processed. Nothing was sent anywhere.",
                        route = RouteInfo(ProcessingKind.BLOCKED, "Screen • failed"),
                        isError = true,
                        cloudSafe = false
                    )
                )
            } finally {
                _state.update { it.copy(isGenerating = false) }
            }
        }
    }

    fun approveCloudConsent() {
        val pending = _state.value.pendingCloudConsent ?: return
        val threadId = _state.value.activeThread?.id
        streamingMessageId = null
        _state.update { it.copy(pendingCloudConsent = null, isGenerating = true) }
        generationJob = viewModelScope.launch {
            try {
                val reply = container.orchestrator.approveCloud(
                    pending,
                    onDelta = { delta ->
                        if (threadId != null) onStreamDelta(threadId, delta)
                    }
                )
                applyReply(threadId, reply, streamingMessageId)
                recordActivity(
                    type = ActivityEventType.CHAT,
                    label = "Cloud request (explicit consent)",
                    route = reply.route.kind,
                    categories = pending.categories,
                    disclosure = pending.disclosure
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                _state.update { it.copy(notice = "The cloud request could not be completed.") }
            } finally {
                _state.update { it.copy(isGenerating = false) }
            }
        }
    }

    /**
     * Explicit on-screen acknowledgement of the one-time first-cloud
     * disclosure. This is the only place the acknowledgement flag is set; the
     * request then either goes to cloud (general) or stops at the existing
     * per-request consent card (sensitive/vision).
     */
    fun acknowledgeFirstCloudDisclosure() {
        val pending = _state.value.pendingFirstCloudDisclosure ?: return
        val threadId = _state.value.activeThread?.id
        streamingMessageId = null
        _state.update { it.copy(pendingFirstCloudDisclosure = null, isGenerating = true) }
        generationJob = viewModelScope.launch {
            try {
                container.settingsRepository.update {
                    it.copy(firstCloudDisclosureAcknowledged = true)
                }
                val result = container.orchestrator.continueAfterFirstCloudDisclosure(
                    pending,
                    onDelta = { delta ->
                        if (threadId != null) onStreamDelta(threadId, delta)
                    }
                )
                when (result) {
                    is OrchestrationResult.Complete -> {
                        applyReply(threadId, result.reply, streamingMessageId)
                        recordActivity(
                            type = ActivityEventType.CHAT,
                            label = "Cloud request (first-use disclosed)",
                            route = result.reply.route.kind,
                            categories = pending.categories,
                            disclosure = pending.perRequestDisclosure
                        )
                    }

                    is OrchestrationResult.NeedsCloudConsent -> {
                        streamingMessageId = null
                        _state.update {
                            it.copy(
                                isGenerating = false,
                                pendingCloudConsent = result.pending
                            )
                        }
                    }

                    is OrchestrationResult.NeedsFirstCloudDisclosure -> {
                        streamingMessageId = null
                        _state.update {
                            it.copy(
                                isGenerating = false,
                                pendingFirstCloudDisclosure = result.pending
                            )
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                _state.update { it.copy(notice = "The cloud request could not be completed.") }
            } finally {
                _state.update { it.copy(isGenerating = false) }
            }
        }
    }

    fun declineFirstCloudDisclosure() {
        val pending = _state.value.pendingFirstCloudDisclosure ?: return
        streamingMessageId = null
        _state.update { it.copy(pendingFirstCloudDisclosure = null, isGenerating = false) }
        val reply = AssistantReply(
            text = "Cloud sharing was declined. Nothing was sent. The request stays on this device.",
            route = RouteInfo(ProcessingKind.BLOCKED, "Cloud • declined by you"),
            cloudSafe = false,
            categories = pending.categories
        )
        applyReply(_state.value.activeThread?.id, reply)
    }

    fun declineCloudConsent() {
        val pending = _state.value.pendingCloudConsent ?: return
        streamingMessageId = null
        _state.update { it.copy(pendingCloudConsent = null, isGenerating = false) }
        val reply = AssistantReply(
            text = "Cloud sharing was declined. Nothing was sent. The request stays on this device.",
            route = RouteInfo(ProcessingKind.BLOCKED, "Cloud • declined by you"),
            cloudSafe = false,
            categories = pending.categories
        )
        applyReply(_state.value.activeThread?.id, reply)
    }

    fun requestActionConfirmation(proposal: ActionProposal) {
        _state.update { it.copy(actionToConfirm = proposal) }
    }

    fun dismissActionConfirmation() {
        _state.update { it.copy(actionToConfirm = null) }
    }

    fun confirmAction(proposal: ActionProposal) {
        _state.update { it.copy(actionToConfirm = null) }
        viewModelScope.launch {
            val reply = container.orchestrator.executeApprovedAction(proposal)
            applyReply(_state.value.activeThread?.id, reply)
            recordActivity(
                type = ActivityEventType.ACTION,
                label = "Action confirmed: ${proposal.kind.name.lowercase()}",
                route = reply.route.kind,
                categories = emptySet(),
                disclosure = null
            )
        }
    }

    fun stopGeneration() {
        generationJob?.cancel()
        generationJob = null
        _state.update {
            it.copy(
                isGenerating = false,
                pendingCloudConsent = null,
                pendingFirstCloudDisclosure = null
            )
        }
        stopStreamingPlaceholder()
        val stopped = ChatMessage(
            role = MessageRole.ASSISTANT,
            text = "Stopped. No further processing will continue for this turn.",
            route = RouteInfo(ProcessingKind.LOCAL_ONLY, "Stopped by you"),
            cloudSafe = false
        )
        appendMessageToActive(stopped)
    }

    private suspend fun onStreamDelta(threadId: String, delta: CloudStreamDelta) {
        if (delta.text.isEmpty() && delta.reasoning.isEmpty()) return
        val id = streamingMessageId ?: UUID.randomUUID().toString().also { streamingMessageId = it }
        val current = _state.value
        val thread = current.threads.firstOrNull { it.id == threadId }
            ?: current.activeThread?.takeIf { it.id == threadId }
            ?: return
        val existing = thread.messages.firstOrNull { it.id == id }
        val updatedMessage = if (existing == null) {
            ChatMessage(
                id = id,
                role = MessageRole.ASSISTANT,
                text = delta.text,
                reasoning = delta.reasoning.takeIf { it.isNotBlank() },
                streaming = true,
                route = RouteInfo(ProcessingKind.CLOUD, "Cloud • receiving"),
                cloudSafe = false
            )
        } else {
            existing.copy(
                text = existing.text + delta.text,
                reasoning = ((existing.reasoning ?: "") + delta.reasoning)
                    .takeIf { it.isNotBlank() },
                streaming = true
            )
        }
        val messages = if (existing == null) {
            (thread.messages + updatedMessage).takeLast(MAX_MESSAGES)
        } else {
            thread.messages.map { if (it.id == id) updatedMessage else it }
        }
        val updatedThread = thread.copy(
            messages = messages,
            updatedAt = System.currentTimeMillis()
        )
        _state.update { state ->
            state.copy(
                activeThread = if (state.activeThread?.id == threadId) {
                    updatedThread
                } else {
                    state.activeThread
                },
                threads = state.threads.map {
                    if (it.id == threadId) updatedThread else it
                }
            )
        }
    }

    private fun stopStreamingPlaceholder() {
        val id = streamingMessageId ?: return
        markStreamingStopped(id)
        streamingMessageId = null
    }

    private fun markStreamingStopped(id: String) {
        _state.update { current ->
            val containing = current.threads.firstOrNull { thread ->
                thread.messages.any { it.id == id }
            } ?: current.activeThread?.takeIf { thread -> thread.messages.any { it.id == id } }
                ?: return@update current
            val updated = containing.copy(
                messages = containing.messages.map {
                    if (it.id == id) {
                        it.copy(
                            streaming = false,
                            route = RouteInfo(ProcessingKind.LOCAL_ONLY, "Stopped by you")
                        )
                    } else {
                        it
                    }
                }
            )
            current.copy(
                activeThread = if (current.activeThread?.id == updated.id) {
                    updated
                } else {
                    current.activeThread
                },
                threads = current.threads.map { if (it.id == updated.id) updated else it }
            )
        }
    }

    private fun applyReply(
        threadId: String?,
        reply: AssistantReply,
        streamingId: String? = null
    ) {
        val assistant = ChatMessage(
            role = MessageRole.ASSISTANT,
            text = reply.text,
            route = reply.route,
            blocks = reply.blocks,
            sources = reply.sources,
            proposal = reply.proposal,
            isError = reply.isError,
            reasoning = reply.reasoning,
            cloudSafe = reply.cloudSafe && reply.route.kind == ProcessingKind.CLOUD && !reply.isError,
            dataCategories = reply.categories.toList()
        )
        if (streamingId != null) streamingMessageId = null
        val targetId = threadId ?: _state.value.activeThread?.id ?: return
        val current = _state.value
        val thread = current.threads.firstOrNull { it.id == targetId } ?: current.activeThread
            ?: return
        val existingStreaming = streamingId != null &&
            thread.messages.any { it.id == streamingId }
        val messages = if (existingStreaming) {
            thread.messages.map {
                if (it.id == streamingId) assistant.copy(id = streamingId ?: assistant.id) else it
            }
        } else {
            (thread.messages + assistant).takeLast(MAX_MESSAGES)
        }
        val updated = thread.copy(
            messages = messages,
            updatedAt = System.currentTimeMillis()
        )
        val threads = (current.threads.filterNot { it.id == updated.id } + updated)
            .sortedByDescending { it.updatedAt }
            .take(MAX_THREADS)
        _state.update {
            it.copy(activeThread = updated, threads = threads, isGenerating = false)
        }
        persistThread(updated)
    }

    private fun appendMessageToActive(message: ChatMessage) {
        val current = _state.value
        val thread = current.activeThread ?: return
        val updated = thread.copy(
            messages = (thread.messages + message).takeLast(MAX_MESSAGES),
            updatedAt = System.currentTimeMillis()
        )
        _state.update {
            it.copy(
                activeThread = updated,
                threads = (current.threads.filterNot { t -> t.id == updated.id } + updated)
                    .sortedByDescending { t -> t.updatedAt }
            )
        }
        persistThread(updated)
    }

    private fun persistThread(thread: ChatThread) {
        if (!container.settingsRepository.settings.value.historyEnabled) return
        viewModelScope.launch {
            val current = _state.value.threads
            container.chatRepository.mutate {
                ChatArchive(
                    activeThreadId = _state.value.activeThread?.id ?: thread.id,
                    // In-flight placeholders are display state only; the final
                    // message replaces them before anything is archived.
                    threads = current.take(MAX_THREADS).map { saved ->
                        saved.copy(messages = saved.messages.filterNot { it.streaming })
                    }
                )
            }
        }
    }

    private fun recordActivity(
        type: ActivityEventType,
        label: String,
        route: ProcessingKind?,
        categories: Set<DataCategory>,
        disclosure: String?
    ) {
        if (!container.settingsRepository.settings.value.historyEnabled) return
        viewModelScope.launch {
            container.activityRepository.add(
                ActivityEntry(
                    type = type,
                    label = label,
                    routeKind = route,
                    categories = categories.toList(),
                    cloudDisclosure = disclosure
                )
            )
        }
    }

    companion object {
        private const val MAX_THREADS = 40
        private const val MAX_MESSAGES = 200

        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ChatViewModel(container) as T
            }
    }
}
