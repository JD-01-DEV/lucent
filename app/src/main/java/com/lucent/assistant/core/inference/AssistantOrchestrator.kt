package com.lucent.assistant.core.inference

import com.lucent.assistant.core.data.PrivacySettingsRepository
import com.lucent.assistant.core.model.ActionKind
import com.lucent.assistant.core.model.ActionProposal
import com.lucent.assistant.core.model.Attachment
import com.lucent.assistant.core.model.ChatMessage
import com.lucent.assistant.core.model.DataCategory
import com.lucent.assistant.core.model.MessageRole
import com.lucent.assistant.core.model.ProcessingKind
import com.lucent.assistant.core.model.RichBlock
import com.lucent.assistant.core.model.RichBlockKind
import com.lucent.assistant.core.model.RichItem
import com.lucent.assistant.core.model.RouteInfo
import com.lucent.assistant.core.model.Source
import com.lucent.assistant.core.screen.ScreenCaptureResult
import com.lucent.assistant.core.screen.ScreenContextSource
import com.lucent.assistant.core.screen.ScreenSnapshot
import kotlinx.coroutines.flow.collect

data class AssistantRequest(
    val prompt: String,
    val history: List<ChatMessage> = emptyList(),
    val includeScreen: Boolean = false,
    val attachment: Attachment? = null
)

data class PendingCloudConsent(
    val request: AssistantRequest,
    val categories: Set<DataCategory>,
    val disclosure: String
)

data class AssistantReply(
    val text: String,
    val route: RouteInfo,
    val blocks: List<RichBlock> = emptyList(),
    val sources: List<Source> = emptyList(),
    val proposal: ActionProposal? = null,
    val isError: Boolean = false,
    val cloudSafe: Boolean = true,
    val categories: Set<DataCategory> = emptySet(),
    /** Provider-supplied reasoning; never synthesized locally. */
    val reasoning: String? = null
)

sealed interface OrchestrationResult {
    data class Complete(val reply: AssistantReply) : OrchestrationResult
    data class NeedsCloudConsent(val pending: PendingCloudConsent) : OrchestrationResult
}

/**
 * Coordinates the privacy invariants with response generation. Neither the UI
 * nor the engines decide where data goes; this class and InferenceRouter do.
 */
class AssistantOrchestrator(
    private val settings: PrivacySettingsRepository,
    private val router: InferenceRouter,
    private val nano: OnDeviceEngine,
    private val local: OnDeviceEngine,
    private val cloud: CloudGateway,
    private val screen: ScreenContextSource
) {

    suspend fun begin(
        request: AssistantRequest,
        onDelta: (suspend (CloudStreamDelta) -> Unit)? = null
    ): OrchestrationResult {
        val categories = buildSet {
            addAll(SensitivityClassifier.classify(request.prompt))
            if (request.attachment != null) add(DataCategory.IMAGE)
            if (request.includeScreen) add(DataCategory.SCREEN_CONTENT)
        }
        val localTask = SensitivityClassifier.localTask(request.prompt)
        val actionIntent = SensitivityClassifier.actionIntent(request.prompt)

        if (request.includeScreen) {
            val screenResult = screen.capture()
            if (screenResult is ScreenCaptureResult.Unavailable) {
                return OrchestrationResult.Complete(
                    blockedReply(
                        screenResult.reason,
                        categories,
                        title = "Screen context not shared"
                    )
                )
            }
            val snapshot = (screenResult as ScreenCaptureResult.Success).snapshot
            return OrchestrationResult.Complete(
                localScreenReply(request, snapshot, categories)
            )
        }

        if (request.attachment != null) {
            return OrchestrationResult.Complete(localAttachmentReply(request.attachment, categories))
        }

        if (actionIntent != null) {
            return OrchestrationResult.Complete(actionProposalReply(request.prompt, actionIntent, categories))
        }

        return when (val decision = router.decide(
            prompt = request.prompt,
            categories = categories,
            includeScreen = false,
            hasAttachment = false,
            localTask = localTask
        )) {
            is RoutingDecision.Local -> OrchestrationResult.Complete(
                localReply(request, categories, decision.task ?: localTask, decision.reason)
            )

            is RoutingDecision.Cloud -> OrchestrationResult.Complete(
                cloudReply(request, categories, onDelta)
            )

            is RoutingDecision.CloudConsentRequired -> OrchestrationResult.NeedsCloudConsent(
                PendingCloudConsent(
                    request = request,
                    categories = decision.categories,
                    disclosure = decision.disclosure
                )
            )

            is RoutingDecision.Blocked -> OrchestrationResult.Complete(
                blockedReply(decision.message, categories)
            )
        }
    }

    suspend fun approveCloud(
        pending: PendingCloudConsent,
        onDelta: (suspend (CloudStreamDelta) -> Unit)? = null
    ): AssistantReply =
        cloudReply(pending.request, pending.categories, onDelta)

    /**
     * Called only after the UI has displayed the proposal and received an
     * explicit tap on "Confirm". This scaffold has no connected integrations, so
     * it refuses to act rather than simulating a send/payment/deletion.
     */
    suspend fun executeApprovedAction(proposal: ActionProposal): AssistantReply {
        return AssistantReply(
            text = "No app integration is connected in this build, so the approved " +
                "\"${proposal.title}\" action was not executed. Nothing was sent, paid, or deleted.",
            route = RouteInfo(
                ProcessingKind.LOCAL_ONLY,
                "Action blocked",
                "Safety gate checked; integration unavailable."
            ),
            cloudSafe = false,
            isError = false
        )
    }

    private suspend fun localReply(
        request: AssistantRequest,
        categories: Set<DataCategory>,
        localTask: LocalTask?,
        reason: String
    ): AssistantReply {
        if (nano.isAvailable() && nano.canGenerate() && localTask == null) {
            val generated = runCatching { nano.generate(request.prompt, categories) }.getOrNull()
            if (!generated.isNullOrBlank()) {
                return AssistantReply(
                    text = generated,
                    route = RouteInfo(ProcessingKind.ON_DEVICE, "On-device • Gemini Nano", reason),
                    cloudSafe = false,
                    categories = categories
                )
            }
        }

        if (localTask != null) {
            val content = SensitivityClassifier.localContent(request.prompt, request.history)
                ?: return AssistantReply(
                    text = "I can do that entirely on this device. Paste the notes or text you want me to work on, then ask again.",
                    route = RouteInfo(ProcessingKind.ON_DEVICE, "On-device • waiting for text", reason),
                    blocks = listOf(
                        RichBlock(
                            kind = RichBlockKind.NOTE,
                            title = "Nothing was sent",
                            body = "Local summarization and quizzes need the source text to be included in this chat or pasted into the composer."
                        )
                    ),
                    cloudSafe = false,
                    categories = categories
                )

            return when (localTask) {
                LocalTask.SUMMARIZE -> {
                    val summary = local.summarize(content)
                    if (summary == null) {
                        AssistantReply(
                            text = "That text was too short to summarize locally. Add a little more and try again.",
                            route = RouteInfo(ProcessingKind.ON_DEVICE, "On-device • extractive", reason),
                            cloudSafe = false,
                            categories = categories
                        )
                    } else {
                        AssistantReply(
                            text = "Here is a local extractive summary. It was produced without a network request or a generative model.",
                            route = RouteInfo(
                                ProcessingKind.ON_DEVICE,
                                "On-device • extractive",
                                "No prompt or source text left this device."
                            ),
                            blocks = listOf(
                                RichBlock(
                                    kind = RichBlockKind.SUMMARY,
                                    title = "Summary",
                                    body = summary.summary,
                                    items = summary.keyPoints.map { RichItem(it.take(180)) },
                                    footer = "Extractive summary; sentences are selected from your text, not rewritten."
                                )
                            ),
                            cloudSafe = false,
                            categories = categories
                        )
                    }
                }

                LocalTask.QUIZ -> {
                    val questions = local.makeQuiz(content, 3)
                    if (questions.isEmpty()) {
                        AssistantReply(
                            text = "I need at least two full sentences to build a useful quiz. Add more text and try again.",
                            route = RouteInfo(ProcessingKind.ON_DEVICE, "On-device • quiz", reason),
                            cloudSafe = false,
                            categories = categories
                        )
                    } else {
                        AssistantReply(
                            text = "Here is a practice quiz made from your text on this device. Nothing was uploaded.",
                            route = RouteInfo(ProcessingKind.ON_DEVICE, "On-device • quiz", reason),
                            blocks = listOf(
                                RichBlock(
                                    kind = RichBlockKind.QUIZ,
                                    title = "Practice quiz",
                                    questions = questions,
                                    footer = "Generated locally. Tap an option in the UI to check yourself."
                                )
                            ),
                            cloudSafe = false,
                            categories = categories
                        )
                    }
                }
            }
        }

        // Local demo: honest about the absence of an LLM. Never invents facts.
        return AssistantReply(
            text = "Local mode is active, so I won't pretend to be a cloud model. I can still summarize or quiz text on-device, and I can show you what is on screen locally.",
            route = RouteInfo(ProcessingKind.DEMO, "Local demo • no LLM", reason),
            blocks = listOf(
                RichBlock(
                    kind = RichBlockKind.NOTE,
                    title = "What works right now",
                    body = "Screen context (local), on-device extractive summaries, local quizzes, encrypted chat history, and the privacy controls. Cloud answers need an opt-in relay or a direct API key in Settings; Gemini Nano needs the AICore adapter to be built.",
                    items = listOf(
                        RichItem("Summarize notes", "Paste the text, then ask to summarize."),
                        RichItem("Create a quiz", "Paste study material and ask for a quiz."),
                        RichItem("Ask about this screen", "Enable screen context in Privacy Hub, then use the chip above the composer.")
                    )
                )
            ),
            cloudSafe = false,
            categories = categories
        )
    }

    private fun localScreenReply(
        request: AssistantRequest,
        snapshot: ScreenSnapshot,
        categories: Set<DataCategory>
    ): AssistantReply {
        val preview = snapshot.preview.take(10)
        val truncatedNote = if (snapshot.truncated) " The snapshot was truncated to protect memory and privacy." else ""
        val text = "I read ${snapshot.elementCount} visible interface elements from ${snapshot.packageName.ifBlank { "the current app" }} on this device. " +
            "Screen content is local-only and is not included in future cloud context.$truncatedNote"
        return AssistantReply(
            text = text,
            route = RouteInfo(
                ProcessingKind.LOCAL_ONLY,
                "Screen • local only",
                "Processed in-memory by the AccessibilityService; no network path exists for this data."
            ),
            blocks = listOf(
                RichBlock(
                    kind = RichBlockKind.SCREEN,
                    title = "What I can see",
                    body = if (preview.isEmpty()) {
                        "The screen had no readable text, but its controls were inspected locally."
                    } else {
                        "A privacy-filtered snapshot of visible text and controls."
                    },
                    items = preview,
                    footer = "Password fields are redacted. Lucent's own UI is excluded. Raw window data is discarded after this reply."
                )
            ),
            cloudSafe = false,
            categories = categories
        )
    }

    private fun localAttachmentReply(
        attachment: Attachment,
        categories: Set<DataCategory>
    ): AssistantReply {
        return AssistantReply(
            text = "I saved this ${attachment.kind.name.lowercase()} in encrypted app storage. Visual reasoning is not enabled in this build, so I can't describe or upload it. Nothing was sent to a cloud service.",
            route = RouteInfo(
                ProcessingKind.LOCAL_ONLY,
                "Attachment • local only",
                "Stored with AES-GCM using a key held by Android Keystore."
            ),
            blocks = listOf(
                RichBlock(
                    kind = RichBlockKind.IMAGE,
                    title = attachment.displayName,
                    body = "Visual understanding requires an on-device vision model or an explicit cloud path, neither of which is compiled into this alpha.",
                    footer = "No image bytes were included in any network request."
                )
            ),
            cloudSafe = false,
            categories = categories
        )
    }

    private fun actionProposalReply(
        prompt: String,
        intent: ActionIntent,
        categories: Set<DataCategory>
    ): AssistantReply {
        val (kind, title) = when (intent) {
            ActionIntent.SEND_MESSAGE -> ActionKind.SEND_MESSAGE to "Send a message"
            ActionIntent.DELETE_DATA -> ActionKind.DELETE_DATA to "Delete data"
            ActionIntent.PAYMENT -> ActionKind.PAYMENT to "Make a payment"
        }
        return AssistantReply(
            text = "I can prepare that, but I will not execute it without your explicit confirmation. Review the action below.",
            route = RouteInfo(
                ProcessingKind.LOCAL_ONLY,
                "Safety gate • confirmation required",
                "No integration was called and no side effect occurred."
            ),
            blocks = listOf(
                RichBlock(
                    kind = RichBlockKind.NOTE,
                    title = "Agentic actions are gated",
                    body = "Sends, payments and deletions always require a separate confirmation step. The Stop control cancels the current turn."
                )
            ),
            proposal = ActionProposal(
                kind = kind,
                title = title,
                description = "This would be executed by a connected app integration after you confirm. Integrations are not connected in this alpha.",
                payloadPreview = prompt.take(180)
            ),
            cloudSafe = false,
            categories = categories
        )
    }

    private suspend fun cloudReply(
        request: AssistantRequest,
        categories: Set<DataCategory>,
        onDelta: (suspend (CloudStreamDelta) -> Unit)? = null
    ): AssistantReply {
        val settingsValue = settings.settings.value
        val messages = buildCloudMessages(request)
        val result = if (onDelta == null) {
            cloud.complete(
                settings = settingsValue,
                messages = messages,
                categories = categories
            )
        } else {
            var terminal: CloudResult? = null
            cloud.stream(
                settings = settingsValue,
                messages = messages,
                categories = categories
            ).collect { event ->
                when (event) {
                    is CloudStreamEvent.Delta -> onDelta(event.delta)
                    is CloudStreamEvent.Done -> terminal = CloudResult.Success(
                        text = event.text,
                        model = event.model,
                        mock = event.mock,
                        providerLabel = event.providerLabel,
                        reasoning = event.reasoning,
                        sources = event.sources
                    )

                    is CloudStreamEvent.Failure -> terminal = CloudResult.Failure(event.userMessage)
                }
            }
            terminal ?: CloudResult.Failure(
                "The cloud request ended before a reply was produced. Nothing was retried."
            )
        }
        return when (result) {
            is CloudResult.Success -> AssistantReply(
                text = result.text,
                route = RouteInfo(
                    ProcessingKind.CLOUD,
                    when {
                        result.mock -> "Cloud relay • mock upstream"
                        result.providerLabel != null -> "Cloud • ${result.providerLabel}"
                        else -> "Cloud via relay"
                    },
                    buildString {
                        append(result.model ?: "Cloud model")
                        if (result.mock) append(" • mock response, no real model configured")
                        if (!result.mock && result.providerLabel != null) {
                            append(
                                if (settingsValue.cloudProvider.spec.custom &&
                                    settingsValue.apiKey.isBlank()
                                ) {
                                    " • direct provider; no API key used"
                                } else {
                                    " • direct provider; key stored encrypted on-device"
                                }
                            )
                        }
                        if (result.sources.isNotEmpty()) append(" • web search")
                    }
                ),
                blocks = if (result.mock) {
                    listOf(
                        RichBlock(
                            kind = RichBlockKind.NOTE,
                            title = "Relay mock mode",
                            body = "The self-hosted relay is running without an upstream API key, so this text is a placeholder. Configure the relay secret on the server, or choose a direct API provider in Settings."
                        )
                    )
                } else {
                    emptyList()
                },
                cloudSafe = true,
                categories = categories,
                reasoning = result.reasoning,
                sources = result.sources
            )

            is CloudResult.Failure -> AssistantReply(
                text = result.userMessage,
                route = RouteInfo(ProcessingKind.BLOCKED, "Cloud • not completed"),
                isError = true,
                cloudSafe = true,
                categories = categories
            )
        }
    }

    /**
     * Only cloud-safe history is included. The current prompt is explicitly
     * included because the person just consented to send it. Local-only screen
     * data and on-device sensitive summaries are structurally excluded.
     */
    private fun buildCloudMessages(request: AssistantRequest): List<CloudMessage> {
        val safe = request.history
            .filter { it.role != MessageRole.SYSTEM && it.cloudSafe && it.text.isNotBlank() }
            .takeLast(12)
            .map {
                CloudMessage(
                    role = if (it.role == MessageRole.USER) "user" else "model",
                    text = it.text
                )
            }
            .toMutableList()
        if (safe.lastOrNull()?.text != request.prompt) {
            safe += CloudMessage("user", request.prompt)
        }
        return safe.takeLast(16)
    }

    private fun blockedReply(
        message: String,
        categories: Set<DataCategory>,
        title: String = "Not sent"
    ): AssistantReply = AssistantReply(
        text = message,
        route = RouteInfo(ProcessingKind.BLOCKED, title),
        cloudSafe = false,
        categories = categories,
        isError = true
    )
}
