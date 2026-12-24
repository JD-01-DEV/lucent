package com.lucent.assistant.ui.chat

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lucent.assistant.AppContainer
import com.lucent.assistant.core.export.ChatExportFormat
import com.lucent.assistant.core.export.ChatExporter
import com.lucent.assistant.core.export.DecryptChatResult
import com.lucent.assistant.core.export.EncryptChatResult
import com.lucent.assistant.core.export.EncryptedChatExport
import com.lucent.assistant.core.export.EncryptedChatFile
import com.lucent.assistant.core.export.ExportedChat
import com.lucent.assistant.core.export.ImportedConversation
import com.lucent.assistant.core.export.PassphraseIssue
import com.lucent.assistant.core.export.validateNewPassphrase
import com.lucent.assistant.core.model.ActionKind
import com.lucent.assistant.core.model.ActionProposal
import com.lucent.assistant.core.model.Attachment
import com.lucent.assistant.core.model.ChatMessage
import com.lucent.assistant.core.model.ChatThread
import com.lucent.assistant.core.model.MessageRole
import com.lucent.assistant.core.model.QuizQuestion
import com.lucent.assistant.core.model.RichBlock
import com.lucent.assistant.core.model.RichBlockKind
import com.lucent.assistant.core.model.RichItem
import com.lucent.assistant.core.privacy.Capability
import com.lucent.assistant.core.privacy.GrantScope
import com.lucent.assistant.core.privacy.isPermissionPermanentlyDenied
import com.lucent.assistant.core.privacy.openAppSettings
import com.lucent.assistant.core.privacy.permissionNoticeOffersSettings
import com.lucent.assistant.core.screen.ScreenAccess
import com.lucent.assistant.core.screen.ScreenContextProvider
import com.lucent.assistant.ui.components.AutoSpeakEffect
import com.lucent.assistant.ui.components.AutoSpeakToggle
import com.lucent.assistant.ui.components.BrandMark
import com.lucent.assistant.ui.components.ConsentScopeDialog
import com.lucent.assistant.ui.components.EditMessageDialog
import com.lucent.assistant.ui.components.ExplicitCloudDialog
import com.lucent.assistant.ui.components.FirstCloudDisclosureDialog
import com.lucent.assistant.ui.components.LucentGradient
import com.lucent.assistant.ui.components.MarkdownText
import com.lucent.assistant.ui.components.MessageActions
import com.lucent.assistant.ui.components.ReasoningSection
import com.lucent.assistant.ui.components.PrivacyDot
import com.lucent.assistant.ui.components.PrivacyPill
import com.lucent.assistant.ui.components.RouteBadge
import com.lucent.assistant.ui.components.ScreenConsentInfoDialog
import com.lucent.assistant.ui.components.VoiceInputDialog
import com.lucent.assistant.ui.components.copyTextToClipboard
import com.lucent.assistant.ui.components.relativeTime
import com.lucent.assistant.ui.components.rememberSpeechPlayback
import com.lucent.assistant.ui.theme.LucentViolet
import com.lucent.assistant.ui.theme.PrivacyGreen
import com.lucent.assistant.ui.theme.PrivacyRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    container: AppContainer,
    onOpenPrivacy: () -> Unit,
    onOpenAssistant: () -> Unit = {}
) {
    val viewModel: ChatViewModel = viewModel(factory = ChatViewModel.factory(container))
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    val speech = rememberSpeechPlayback()
    var copiedMessageId by remember { mutableStateOf<String?>(null) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var renamingThread by remember { mutableStateOf<ChatThread?>(null) }
    var deletingThread by remember { mutableStateOf<ChatThread?>(null) }
    var exportingThread by remember { mutableStateOf<ChatThread?>(null) }
    var pendingEncryptedExport by remember { mutableStateOf<EncryptedChatFile?>(null) }
    var pendingImport by remember { mutableStateOf<PendingImport?>(null) }
    var importPreview by remember { mutableStateOf<ImportPreview?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            // Best-effort wipe of transient export/import bytes when this screen
            // leaves composition. Files are only written via system pickers.
            pendingEncryptedExport?.bytes?.fill(0)
            pendingImport?.bytes?.fill(0)
            importPreview?.pending?.bytes?.fill(0)
        }
    }

    LaunchedEffect(copiedMessageId) {
        if (copiedMessageId != null) {
            delay(1_600)
            copiedMessageId = null
        }
    }

    val autoSpeakMessage = state.activeThread?.messages?.lastOrNull {
        it.role == MessageRole.ASSISTANT && !it.streaming && !it.isError && it.text.isNotBlank()
    }
    AutoSpeakEffect(
        enabled = settings.autoSpeakReplies,
        playback = speech,
        conversationKey = state.activeThread?.id,
        messageId = autoSpeakMessage?.id,
        text = autoSpeakMessage?.text,
        busy = state.isGenerating
    )

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val screenConnected by ScreenContextProvider.connected.collectAsStateWithLifecycle()
    var screenAvailable by remember {
        mutableStateOf(ScreenContextProvider.isAvailable() || ScreenAccess.isEnabled(context))
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                screenAvailable = ScreenAccess.isEnabled(context) || ScreenContextProvider.isAvailable()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showVoice by remember { mutableStateOf(false) }
    var showScreenInfo by remember { mutableStateOf(false) }
    var inlineNotice by remember { mutableStateOf<String?>(null) }
    var protectedFeature by remember { mutableStateOf<ProtectedFeature?>(null) }
    var pendingPermissionFeature by remember { mutableStateOf<ProtectedFeature?>(null) }
    var pendingCapability by remember { mutableStateOf<Capability?>(null) }
    var pendingGrantScope by remember { mutableStateOf(GrantScope.SESSION) }

    LaunchedEffect(state.notice) {
        state.notice?.let {
            inlineNotice = it
            viewModel.dismissNotice()
        }
    }

    val createEncryptedExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(EncryptedChatExport.MIME_TYPE)
    ) { uri ->
        val pending = pendingEncryptedExport
        pendingEncryptedExport = null
        if (pending != null) {
            if (uri == null) {
                pending.bytes.fill(0)
                inlineNotice = "Encrypted export canceled. Nothing was saved."
            } else {
                scope.launch {
                    val saved = withContext(Dispatchers.IO) {
                        runCatching {
                            val stream = context.contentResolver.openOutputStream(uri, "w")
                                ?: error("No output stream")
                            stream.use { it.write(pending.bytes) }
                        }.isSuccess
                    }
                    pending.bytes.fill(0)
                    inlineNotice = if (saved) {
                        "Encrypted export saved as ${pending.filename}. Keep your passphrase safe; Lucent cannot recover it."
                    } else {
                        "Couldn’t save the encrypted export. Nothing was written to app storage."
                    }
                }
            }
        }
    }

    val importDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        // A null result means the system picker was canceled: change nothing.
        if (uri != null) {
            val fileName = queryImportDisplayName(context, uri)
            scope.launch {
                when (val read = withContext(Dispatchers.IO) {
                    readEncryptedImport(context, uri)
                }) {
                    is ImportRead.Success -> pendingImport = PendingImport(fileName, read.bytes)
                    is ImportRead.Failure -> inlineNotice = read.message
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) viewModel.attachCameraBitmap(bitmap)
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.attachImage(uri)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val capability = pendingCapability
        val feature = pendingPermissionFeature
        val grantScope = pendingGrantScope
        pendingCapability = null
        pendingPermissionFeature = null
        if (!granted) {
            val permission = capability?.permission
            val permanentlyDenied = permission != null &&
                isPermissionPermanentlyDenied(context, permission)
            inlineNotice = if (permanentlyDenied) {
                "Permission was not granted. Nothing was captured. Android will not ask again; enable it in settings."
            } else {
                "Permission was not granted. Nothing was captured."
            }
        } else if (capability != null && feature != null) {
            scope.launch {
                container.consentManager.grant(capability, grantScope)
                if (grantScope == GrantScope.ONCE) container.consentManager.consumeOnce(capability)
                when (feature) {
                    ProtectedFeature.VOICE -> showVoice = true
                    ProtectedFeature.CAMERA -> cameraLauncher.launch(null)
                }
            }
        }
    }

    fun requestFeature(feature: ProtectedFeature) {
        val capability = when (feature) {
            ProtectedFeature.VOICE -> Capability.MICROPHONE
            ProtectedFeature.CAMERA -> Capability.CAMERA
        }
        if (container.consentManager.canUse(capability)) {
            when (feature) {
                ProtectedFeature.VOICE -> showVoice = true
                ProtectedFeature.CAMERA -> cameraLauncher.launch(null)
            }
        } else {
            protectedFeature = feature
        }
    }

    Column(Modifier.fillMaxSize()) {
        ChatTopBar(
            screenConnected = screenConnected,
            cloudEnabled = settings.cloudAssistantEnabled,
            onHistory = { viewModel.setHistoryOpen(true) },
            onNewChat = viewModel::startNewChat,
            onPrivacy = onOpenPrivacy,
            onAssistant = onOpenAssistant
        )

        Box(Modifier.weight(1f)) {
            if (!state.loaded) {
                CircularProgressIndicator(
                    Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                val messages = state.activeThread?.messages.orEmpty()
                val streamingLength = messages.lastOrNull()?.let {
                    it.text.length + (it.reasoning?.length ?: 0)
                } ?: 0
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = 20.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (messages.isEmpty()) {
                        item("welcome") {
                            WelcomeContent(
                                onSummarize = {
                                    viewModel.sendPrompt("Summarize these notes:\n")
                                },
                                onQuiz = {
                                    viewModel.sendPrompt("Make a quiz from these notes:\n")
                                },
                                onScreen = {
                                    if (screenAvailable) viewModel.sendScreenContextQuestion()
                                    else showScreenInfo = true
                                },
                                onCapabilities = {
                                    viewModel.sendPrompt("What stays on this device?")
                                }
                            )
                        }
                    }
                    items(messages, key = { it.id }) { message ->
                        MessageBubble(
                            message = message,
                            loadAttachment = viewModel::loadAttachment,
                            onReviewAction = viewModel::requestActionConfirmation,
                            isSpeaking = speech.speakingId == message.id,
                            copied = copiedMessageId == message.id,
                            canEdit = !state.isGenerating &&
                                message.role == MessageRole.USER &&
                                message.text.isNotBlank(),
                            onCopy = {
                                copyTextToClipboard(context, "Lucent message", message.text)
                                copiedMessageId = message.id
                            },
                            onEdit = { editingMessage = message },
                            onSpeak = {
                                if (!speech.toggle(message.text, message.id)) {
                                    Toast.makeText(
                                        context,
                                        speech.error ?: "Speech output is unavailable.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onDelete = { viewModel.deleteMessage(message.id) }
                        )
                    }
                    if (state.isGenerating && messages.none { it.streaming }) {
                        item("typing") { TypingIndicator() }
                    }
                    item("tail") { Spacer(Modifier.height(4.dp)) }
                }
                LaunchedEffect(
                    messages.size,
                    streamingLength,
                    state.isGenerating,
                    listState.layoutInfo.totalItemsCount
                ) {
                    val count = listState.layoutInfo.totalItemsCount
                    if (count > 0) {
                        if (state.isGenerating) {
                            listState.scrollToItem(count - 1)
                        } else {
                            listState.animateScrollToItem(count - 1)
                        }
                    }
                }
            }
        }

        ComposerBar(
            composer = state.composer,
            pendingAttachment = state.pendingAttachment,
            attachmentBusy = state.attachmentBusy,
            isGenerating = state.isGenerating,
            screenAvailable = screenAvailable,
            notice = inlineNotice,
            autoSpeak = settings.autoSpeakReplies,
            loadAttachment = viewModel::loadAttachment,
            onComposerChange = viewModel::onComposerChange,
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
            onSend = {
                focusManager.clearFocus()
                viewModel.send()
            },
            onStop = viewModel::stopGeneration,
            onPickPhoto = {
                photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onCamera = { requestFeature(ProtectedFeature.CAMERA) },
            onMic = { requestFeature(ProtectedFeature.VOICE) },
            onRemoveAttachment = viewModel::removePendingAttachment,
            onScreenQuestion = {
                if (screenAvailable) viewModel.sendScreenContextQuestion() else showScreenInfo = true
            },
            onDismissNotice = { inlineNotice = null },
            onOpenSettings = if (permissionNoticeOffersSettings(inlineNotice)) {
                { openAppSettings(context) }
            } else {
                null
            }
        )
    }

    editingMessage?.let { message ->
        EditMessageDialog(
            initialText = message.text,
            onDismiss = { editingMessage = null },
            onSave = { text ->
                editingMessage = null
                viewModel.editAndResend(message.id, text)
            }
        )
    }

    protectedFeature?.let { feature ->
        val capability = when (feature) {
            ProtectedFeature.VOICE -> Capability.MICROPHONE
            ProtectedFeature.CAMERA -> Capability.CAMERA
        }
        ConsentScopeDialog(
            capability = capability,
            onDismiss = { protectedFeature = null },
            onChooseScope = { chosen ->
                protectedFeature = null
                pendingCapability = capability
                pendingGrantScope = chosen
                if (container.consentManager.hasSystemPermission(capability)) {
                    pendingCapability = null
                    scope.launch {
                        container.consentManager.grant(capability, chosen)
                        if (chosen == GrantScope.ONCE) container.consentManager.consumeOnce(capability)
                        when (feature) {
                            ProtectedFeature.VOICE -> showVoice = true
                            ProtectedFeature.CAMERA -> cameraLauncher.launch(null)
                        }
                    }
                } else {
                    pendingPermissionFeature = feature
                    val permission = capability.permission
                    if (permission != null) permissionLauncher.launch(permission)
                }
            }
        )
    }

    if (showVoice) {
        VoiceInputDialog(
            onDismiss = { showVoice = false },
            onUseText = { text ->
                val current = state.composer
                viewModel.onComposerChange(if (current.isBlank()) text else "$current $text")
            }
        )
    }

    if (showScreenInfo) {
        ScreenConsentInfoDialog(
            onDismiss = { showScreenInfo = false },
            onOpenSettings = {
                showScreenInfo = false
                ScreenAccess.openSettings(context)
            }
        )
    }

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

    state.actionToConfirm?.let { proposal ->
        ActionConfirmationDialog(
            proposal = proposal,
            onDismiss = viewModel::dismissActionConfirmation,
            onConfirm = { viewModel.confirmAction(proposal) }
        )
    }

    if (state.historyOpen) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.setHistoryOpen(false) },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Conversations", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    IconButton(onClick = {
                        viewModel.startNewChat()
                    }) {
                        Icon(Icons.Outlined.AddComment, contentDescription = "New conversation")
                    }
                }
                Text(
                    "Encrypted on this device. Starting a new chat also ends “this chat” permissions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                HorizontalDivider()
                if (state.threads.isEmpty()) {
                    Text(
                        "No saved conversations. You're in a fresh one.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(Modifier.heightIn(max = 420.dp)) {
                        items(state.threads, key = { it.id }) { thread ->
                            ThreadRow(
                                thread = thread,
                                selected = thread.id == state.activeThread?.id,
                                onClick = { viewModel.selectThread(thread.id) },
                                onRename = { renamingThread = thread },
                                onExport = { exportingThread = thread },
                                onDelete = { deletingThread = thread }
                            )
                        }
                    }
                }
                TextButton(
                    onClick = {
                        viewModel.setHistoryOpen(false)
                        importDocumentLauncher.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import encrypted conversation")
                }
                TextButton(
                    onClick = { viewModel.startNewChat() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.AddComment, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Start a new conversation")
                }
            }
        }
    }

    renamingThread?.let { thread ->
        RenameConversationDialog(
            initialTitle = thread.title,
            onDismiss = { renamingThread = null },
            onSave = { title ->
                renamingThread = null
                viewModel.renameThread(thread.id, title)
            }
        )
    }

    deletingThread?.let { thread ->
        DeleteConversationDialog(
            thread = thread,
            onDismiss = { deletingThread = null },
            onConfirm = {
                deletingThread = null
                viewModel.deleteThread(thread.id)
            }
        )
    }

    exportingThread?.let { thread ->
        ExportConversationDialog(
            thread = thread,
            onDismiss = { exportingThread = null },
            onShare = { format ->
                exportingThread = null
                shareExportedChat(context, ChatExporter.export(thread, format))
            },
            onEncrypt = { passphrase ->
                exportingThread = null
                val chars = passphrase.toCharArray()
                scope.launch {
                    val result = withContext(Dispatchers.Default) {
                        try {
                            EncryptedChatExport.encrypt(thread, chars)
                        } finally {
                            chars.fill('\u0000')
                        }
                    }
                    when (result) {
                        is EncryptChatResult.Success -> {
                            pendingEncryptedExport?.bytes?.fill(0)
                            pendingEncryptedExport = result.file
                            createEncryptedExportLauncher.launch(result.file.filename)
                        }
                        EncryptChatResult.EmptyPassphrase -> {
                            inlineNotice = "Enter a passphrase to encrypt the export."
                        }
                        is EncryptChatResult.Failure -> {
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        )
    }

    pendingImport?.let { pending ->
        ImportPassphraseDialog(
            pending = pending,
            onDismiss = {
                pending.bytes.fill(0)
                pendingImport = null
            },
            onUnlocked = { conversation ->
                pendingImport = null
                importPreview = ImportPreview(pending, conversation)
            },
            onDecrypt = { chars ->
                withContext(Dispatchers.Default) {
                    EncryptedChatExport.decrypt(pending.bytes, chars)
                }
            }
        )
    }

    importPreview?.let { preview ->
        ImportPreviewDialog(
            preview = preview,
            onDismiss = {
                preview.pending.bytes.fill(0)
                importPreview = null
            },
            onImport = {
                preview.pending.bytes.fill(0)
                importPreview = null
                viewModel.importConversation(preview.conversation.thread)
            }
        )
    }
}

private enum class ProtectedFeature { VOICE, CAMERA }

@Composable
private fun ChatTopBar(
    screenConnected: Boolean,
    cloudEnabled: Boolean,
    onHistory: () -> Unit,
    onNewChat: () -> Unit,
    onPrivacy: () -> Unit,
    onAssistant: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandMark(38.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Lucent", style = MaterialTheme.typography.titleLarge)
            PrivacyDot(
                active = screenConnected,
                label = if (screenConnected) "Screen on" else "Screen off"
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(13.dp))
                Text(
                    if (cloudEnabled) "Cloud opt-in" else "Local-first",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        IconButton(onClick = onAssistant) {
            Icon(
                Icons.Outlined.AutoAwesome,
                contentDescription = "Open digital assistant",
                tint = MaterialTheme.colorScheme.primary
            )
        }
        IconButton(onClick = onHistory) {
            Icon(Icons.Outlined.History, contentDescription = "Conversation history")
        }
        IconButton(onClick = onPrivacy) {
            Icon(Icons.Outlined.Shield, contentDescription = "Privacy Hub")
        }
        IconButton(onClick = onNewChat) {
            Icon(Icons.Outlined.AddComment, contentDescription = "New chat")
        }
    }
}

@Composable
private fun WelcomeContent(
    onSummarize: () -> Unit,
    onQuiz: () -> Unit,
    onScreen: () -> Unit,
    onCapabilities: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(top = 22.dp)) {
        Box(
            Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(LucentGradient),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Shield, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(
            "A private place\nto think.",
            style = MaterialTheme.typography.headlineLarge
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Screen text is read locally. Cloud is opt-in, disclosed per request, and never used for training. Screenshots and camera frames need separate one-time approval before cloud vision.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SuggestionCard(
                icon = Icons.Outlined.Lock,
                title = "What stays local?",
                subtitle = "See the privacy model",
                modifier = Modifier.weight(1f),
                onClick = onCapabilities
            )
            SuggestionCard(
                icon = Icons.Outlined.PhoneAndroid,
                title = "This screen",
                subtitle = "Screen + vision",
                modifier = Modifier.weight(1f),
                onClick = onScreen
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SuggestionCard(
                icon = Icons.Outlined.AutoAwesome,
                title = "Summarize",
                subtitle = "On-device extractive",
                modifier = Modifier.weight(1f),
                onClick = onSummarize
            )
            SuggestionCard(
                icon = Icons.Outlined.CheckCircle,
                title = "Quiz me",
                subtitle = "Practice from notes",
                modifier = Modifier.weight(1f),
                onClick = onQuiz
            )
        }
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.GraphicEq, contentDescription = null, tint = LucentViolet, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(9.dp))
            Text(
                "Voice and Live audio are ephemeral. Chat history is encrypted with Android Keystore.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SuggestionCard(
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
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large
    ) {
        Column(Modifier.padding(14.dp)) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.height(10.dp))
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
private fun MessageBubble(
    message: ChatMessage,
    loadAttachment: suspend (String) -> ByteArray?,
    onReviewAction: (ActionProposal) -> Unit,
    isSpeaking: Boolean,
    copied: Boolean,
    canEdit: Boolean,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onSpeak: () -> Unit,
    onDelete: () -> Unit
) {
    val isUser = message.role == MessageRole.USER
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        if (isUser) {
            Column(
                Modifier
                    .fillMaxWidth(0.88f)
                    .clip(MaterialTheme.shapes.large)
                    .background(LucentGradient)
                    .padding(14.dp)
            ) {
                message.attachment?.let { attachment ->
                    EncryptedAttachmentImage(
                        attachment = attachment,
                        loadAttachment = loadAttachment,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(MaterialTheme.shapes.medium)
                    )
                    if (message.text.isNotBlank()) Spacer(Modifier.height(10.dp))
                }
                if (message.text.isNotBlank()) {
                    Text(
                        message.text,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (message.text.isNotBlank() && !message.streaming) {
                    MessageActions(
                        copied = copied,
                        isSpeaking = isSpeaking,
                        canEdit = canEdit,
                        canSpeak = false,
                        onCopy = onCopy,
                        onEdit = onEdit,
                        onSpeak = onSpeak,
                        onDelete = onDelete
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    relativeTime(message.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
        } else {
            Row(Modifier.fillMaxWidth()) {
                BrandMark(26.dp)
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = if (message.isError) {
                            androidx.compose.foundation.BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                            )
                        } else {
                            null
                        }
                    ) {
                        Column(Modifier.padding(15.dp)) {
                            message.attachment?.let { attachment ->
                                EncryptedAttachmentImage(
                                    attachment = attachment,
                                    loadAttachment = loadAttachment,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(200.dp)
                                        .clip(MaterialTheme.shapes.medium)
                                )
                                if (message.text.isNotBlank()) Spacer(Modifier.height(10.dp))
                            }
                            message.reasoning?.takeIf { it.isNotBlank() }?.let { reasoning ->
                                ReasoningSection(reasoning = reasoning, streaming = message.streaming)
                                Spacer(Modifier.height(10.dp))
                            }
                            if (message.text.isNotBlank()) {
                                MarkdownText(
                                    markdown = message.text,
                                    color = if (message.isError) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                            message.blocks.forEach { block ->
                                Spacer(Modifier.height(12.dp))
                                RichBlockCard(block)
                            }
                            if (message.sources.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                HorizontalDivider()
                                Spacer(Modifier.height(10.dp))
                                Text("Sources", style = MaterialTheme.typography.labelMedium)
                                message.sources.forEach { source ->
                                    Text(
                                        "• ${source.title}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            message.proposal?.let { proposal ->
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = { onReviewAction(proposal) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Outlined.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(7.dp))
                                    Text("Review action")
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (message.text.isNotBlank() && !message.streaming) {
                            MessageActions(
                                copied = copied,
                                isSpeaking = isSpeaking,
                                canEdit = false,
                                canSpeak = true,
                                onCopy = onCopy,
                                onEdit = onEdit,
                                onSpeak = onSpeak,
                                onDelete = onDelete
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        message.route?.let { RouteBadge(it) }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            relativeTime(message.createdAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    message.route?.detail?.let { detail ->
                        Text(
                            detail,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 3.dp, end = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RichBlockCard(block: RichBlock) {
    when (block.kind) {
        RichBlockKind.QUIZ -> QuizBlock(block)
        RichBlockKind.NOTE -> NoteBlock(block)
        RichBlockKind.SCREEN -> ScreenBlock(block)
        RichBlockKind.IMAGE -> GradientNoteBlock(block, Icons.Outlined.Image)
        else -> StandardBlock(block)
    }
}

@Composable
private fun StandardBlock(block: RichBlock) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(Modifier.padding(13.dp)) {
            Text(block.title, style = MaterialTheme.typography.titleMedium)
            if (block.body.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    block.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            block.items.forEach { item ->
                Spacer(Modifier.height(8.dp))
                Row {
                    Box(
                        Modifier
                            .padding(top = 7.dp)
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(item.title, style = MaterialTheme.typography.bodyMedium)
                        item.detail?.let {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            block.footer?.let {
                Spacer(Modifier.height(9.dp))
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
private fun NoteBlock(block: RichBlock) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
    ) {
        Column(Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text(block.title, style = MaterialTheme.typography.titleMedium)
            }
            if (block.body.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    block.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            block.items.forEach { item ->
                Spacer(Modifier.height(6.dp))
                Text("• ${item.title}", style = MaterialTheme.typography.bodySmall)
            }
            block.footer?.let {
                Spacer(Modifier.height(7.dp))
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun GradientNoteBlock(block: RichBlock, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(16.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(block.title, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                block.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            block.footer?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ScreenBlock(block: RichBlock) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Column(Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.PhoneAndroid, contentDescription = null, tint = PrivacyGreen, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text(block.title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f))
                PrivacyPill("Local", icon = Icons.Outlined.Lock)
            }
            if (block.body.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(block.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            block.items.forEach { item ->
                Spacer(Modifier.height(8.dp))
                Row {
                    Text(
                        item.detail ?: "Element",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.width(78.dp)
                    )
                    Text(
                        item.title,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            block.footer?.let {
                Spacer(Modifier.height(9.dp))
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun QuizBlock(block: RichBlock) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Column(Modifier.padding(13.dp)) {
            Text(block.title, style = MaterialTheme.typography.titleMedium)
            block.questions.forEachIndexed { index, question ->
                Spacer(Modifier.height(12.dp))
                QuizQuestionCard(index + 1, question)
            }
            block.footer?.let {
                Spacer(Modifier.height(9.dp))
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun QuizQuestionCard(number: Int, question: QuizQuestion) {
    var selected by remember(question) { mutableStateOf<Int?>(null) }
    Column {
        Text("$number. ${question.question}", style = MaterialTheme.typography.bodyMedium)
        question.options.forEachIndexed { index, option ->
            val isSelected = selected == index
            val isCorrect = question.answerIndex == index
            val background = when {
                selected == null -> MaterialTheme.colorScheme.surface
                isSelected && isCorrect -> PrivacyGreen.copy(alpha = 0.16f)
                isSelected -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                selected != null && isCorrect -> PrivacyGreen.copy(alpha = 0.08f)
                else -> MaterialTheme.colorScheme.surface
            }
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = selected == null) { selected = index },
                color = background,
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(Modifier.padding(horizontal = 11.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        option,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    if (selected != null && isCorrect) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = PrivacyGreen, modifier = Modifier.size(16.dp))
                    } else if (isSelected) {
                        Icon(Icons.Outlined.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        if (selected != null) {
            Text(
                if (selected == question.answerIndex) "Correct." else "The answer is: ${question.options[question.answerIndex]}",
                style = MaterialTheme.typography.labelSmall,
                color = if (selected == question.answerIndex) PrivacyGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun TypingIndicator() {
    Row(Modifier.fillMaxWidth()) {
        BrandMark(26.dp)
        Spacer(Modifier.width(9.dp))
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface
        ) {
            Row(Modifier.padding(horizontal = 15.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(15.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    "Working privately…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ComposerBar(
    composer: String,
    pendingAttachment: Attachment?,
    attachmentBusy: Boolean,
    isGenerating: Boolean,
    screenAvailable: Boolean,
    notice: String?,
    autoSpeak: Boolean,
    loadAttachment: suspend (String) -> ByteArray?,
    onComposerChange: (String) -> Unit,
    onToggleAutoSpeak: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onPickPhoto: () -> Unit,
    onCamera: () -> Unit,
    onMic: () -> Unit,
    onRemoveAttachment: () -> Unit,
    onScreenQuestion: () -> Unit,
    onDismissNotice: () -> Unit,
    onOpenSettings: (() -> Unit)? = null
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 2.dp
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            notice?.let { message ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f))
                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    if (onOpenSettings != null) {
                        TextButton(onClick = onOpenSettings) {
                            Text("Open settings", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    IconButton(onClick = onDismissNotice, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.height(7.dp))
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onScreenQuestion),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.PhoneAndroid, contentDescription = null, tint = PrivacyGreen, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        if (screenAvailable) "Ask about this screen" else "Set up screen context",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (screenAvailable) "On" else "Off",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (screenAvailable) PrivacyGreen else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(7.dp))

            pendingAttachment?.let { attachment ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    EncryptedAttachmentImage(
                        attachment = attachment,
                        loadAttachment = loadAttachment,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Spacer(Modifier.width(9.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            attachment.displayName,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Encrypted on-device",
                            style = MaterialTheme.typography.labelSmall,
                            color = PrivacyGreen
                        )
                    }
                    IconButton(onClick = onRemoveAttachment, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Remove attachment", modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.height(7.dp))
            }

            Row(verticalAlignment = Alignment.Bottom) {
                IconButton(onClick = onPickPhoto, enabled = !attachmentBusy) {
                    if (attachmentBusy) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Attach image")
                    }
                }
                IconButton(onClick = onCamera, enabled = !attachmentBusy) {
                    Icon(Icons.Outlined.CameraAlt, contentDescription = "Take photo")
                }
                OutlinedTextField(
                    value = composer,
                    onValueChange = onComposerChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Message Lucent", style = MaterialTheme.typography.bodyMedium) },
                    shape = RoundedCornerShape(22.dp),
                    maxLines = 5,
                    textStyle = MaterialTheme.typography.bodyMedium,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                    keyboardActions = KeyboardActions(onSend = { onSend() })
                )
                IconButton(onClick = onMic) {
                    Icon(Icons.Outlined.Mic, contentDescription = "Voice input")
                }
                if (isGenerating) {
                    FilledTonalIconButton(onClick = onStop) {
                        Icon(Icons.Outlined.Stop, contentDescription = "Stop generating")
                    }
                } else {
                    FilledIconButton(
                        onClick = onSend,
                        enabled = composer.isNotBlank() || pendingAttachment != null
                    ) {
                        Icon(Icons.Outlined.Send, contentDescription = "Send")
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, start = 4.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(11.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(4.dp))
                Text(
                    "History encrypted · training off · cloud opt-in",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                AutoSpeakToggle(
                    checked = autoSpeak,
                    onCheckedChange = { onToggleAutoSpeak() },
                    modifier = Modifier.padding(start = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun EncryptedAttachmentImage(
    attachment: Attachment,
    loadAttachment: suspend (String) -> ByteArray?,
    modifier: Modifier = Modifier
) {
    var bitmap by remember(attachment.id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(attachment.id) {
        bitmap = withContext(Dispatchers.IO) {
            loadAttachment(attachment.id)?.let { decodeSampledBitmap(it, 1400) }
        }
    }
    val bmp = bitmap
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = attachment.displayName,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(Icons.Outlined.Image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun decodeSampledBitmap(bytes: ByteArray, maxDimension: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
}

@Composable
private fun ThreadRow(
    thread: ChatThread,
    selected: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.09f) else Color.Transparent,
        shape = MaterialTheme.shapes.medium
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 2.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    thread.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    thread.preview(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    relativeTime(thread.updatedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(
                    onClick = { menuOpen = true },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Outlined.MoreVert,
                        contentDescription = "Conversation actions",
                        modifier = Modifier.size(20.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Rename") },
                        leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onRename()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Export") },
                        leadingIcon = { Icon(Icons.Outlined.FileDownload, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            onExport()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            menuOpen = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun RenameConversationDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename conversation") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Title") }
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(title) },
                enabled = title.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun DeleteConversationDialog(
    thread: ChatThread,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete conversation?") },
        text = {
            Text(
                "This permanently removes “${thread.title}” and any encrypted attachments used only by it " +
                    "from this device. This cannot be undone."
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Delete", color = PrivacyRed)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private data class PendingImport(
    val fileName: String,
    val bytes: ByteArray
)

private data class ImportPreview(
    val pending: PendingImport,
    val conversation: ImportedConversation
)

private sealed interface ImportRead {
    data class Success(val bytes: ByteArray) : ImportRead
    data class Failure(val message: String) : ImportRead
}

private enum class ExportMode { ENCRYPTED, PLAINTEXT }

@Composable
private fun ExportConversationDialog(
    thread: ChatThread,
    onDismiss: () -> Unit,
    onShare: (ChatExportFormat) -> Unit,
    onEncrypt: (String) -> Unit
) {
    var mode by remember { mutableStateOf(ExportMode.ENCRYPTED) }
    var selected by remember { mutableStateOf(ChatExportFormat.MARKDOWN) }
    var passphrase by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    val issue = if (mode == ExportMode.ENCRYPTED) {
        validateNewPassphrase(passphrase, confirm)
    } else {
        null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export conversation") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Choose how to save “${thread.title}”.",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { mode = ExportMode.ENCRYPTED }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = mode == ExportMode.ENCRYPTED,
                        onClick = { mode = ExportMode.ENCRYPTED }
                    )
                    Column {
                        Text("Encrypted file (recommended)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Passphrase-protected .lucent file · AES-256-GCM",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { mode = ExportMode.PLAINTEXT }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = mode == ExportMode.PLAINTEXT,
                        onClick = { mode = ExportMode.PLAINTEXT }
                    )
                    Column {
                        Text("Share as text", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Unencrypted Markdown, JSON or plain text",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (mode == ExportMode.ENCRYPTED) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            "Lucent does not store this passphrase and cannot recover it. If you lose it, this file cannot be opened.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Passphrase") },
                        visualTransformation = if (showPassphrase) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showPassphrase = !showPassphrase }) {
                                Icon(
                                    if (showPassphrase) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = if (showPassphrase) "Hide passphrase" else "Show passphrase"
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = confirm,
                        onValueChange = { confirm = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("Confirm passphrase") },
                        visualTransformation = if (showPassphrase) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        isError = confirm.isNotEmpty() && passphrase != confirm,
                        supportingText = {
                            Text(
                                when {
                                    confirm.isNotEmpty() && passphrase != confirm -> "Passphrases don’t match."
                                    passphrase.isBlank() -> "Enter a passphrase."
                                    confirm.isEmpty() -> "Re-enter the same passphrase to confirm."
                                    else -> "Use a longer, unique passphrase for better protection."
                                }
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "You choose where to save the file in Android's file picker. Attachments are not included — only their names and sizes.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                    ) {
                        Text(
                            "Exports are not encrypted. Sharing hands an unencrypted copy to the app or person " +
                                "you choose, outside Lucent's encrypted storage. Attachments are not included — " +
                                "only their names and sizes.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text("Format", style = MaterialTheme.typography.labelLarge)
                    ChatExporter.supportedFormats.forEach { format ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { selected = format }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected == format,
                                onClick = { selected = format }
                            )
                            Column {
                                Text(format.label, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "lucent-….${format.extension} · ${format.mimeType}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (mode == ExportMode.ENCRYPTED) {
                TextButton(
                    onClick = { onEncrypt(passphrase) },
                    enabled = issue == null
                ) { Text("Encrypt & save") }
            } else {
                TextButton(onClick = { onShare(selected) }) { Text("Share") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ImportPassphraseDialog(
    pending: PendingImport,
    onDismiss: () -> Unit,
    onUnlocked: (ImportedConversation) -> Unit,
    onDecrypt: suspend (CharArray) -> DecryptChatResult
) {
    var passphrase by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun attemptDecrypt() {
        val entered = passphrase
        if (busy || entered.isBlank()) return
        busy = true
        error = null
        scope.launch {
            val chars = entered.toCharArray()
            val result = try {
                onDecrypt(chars)
            } finally {
                chars.fill('\u0000')
            }
            passphrase = ""
            busy = false
            when (result) {
                is DecryptChatResult.Success -> onUnlocked(result.conversation)
                is DecryptChatResult.Failure -> error = result.failure.message
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Unlock encrypted export") },
        text = {
            Column {
                Text(
                    "File: ${pending.fileName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        "Enter the passphrase used when this file was exported. Decryption happens only on this device. Lucent cannot recover a forgotten passphrase.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = {
                        passphrase = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    enabled = !busy,
                    label = { Text("Passphrase") },
                    visualTransformation = if (visible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }, enabled = !busy) {
                            Icon(
                                if (visible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = if (visible) "Hide passphrase" else "Show passphrase"
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { attemptDecrypt() })
                )
                error?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Decrypting…", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { attemptDecrypt() },
                enabled = !busy && passphrase.isNotBlank()
            ) { Text("Unlock") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancel") }
        }
    )
}

@Composable
private fun ImportPreviewDialog(
    preview: ImportPreview,
    onDismiss: () -> Unit,
    onImport: () -> Unit
) {
    val conversation = preview.conversation
    val messagesLabel = if (conversation.messageCount == 1) {
        "1 message"
    } else {
        "${conversation.messageCount} messages"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import conversation?") },
        text = {
            Column {
                Text(
                    "Import “${conversation.thread.title}” — $messagesLabel.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        "It will be added as a new encrypted conversation on this device. Existing chats " +
                            "are not overwritten. " + if (conversation.attachmentCount > 0) {
                            "Attachments won’t be restored because the export contains metadata only."
                        } else {
                            "The export contains no attachment files."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Imported messages stay on this device and are not included in future cloud context.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "File: ${preview.pending.fileName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onImport) { Text("Import") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun queryImportDisplayName(context: Context, uri: Uri): String =
    runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0) cursor.getString(index) else null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Selected file"

private fun readEncryptedImport(context: Context, uri: Uri): ImportRead = try {
    val stream = context.contentResolver.openInputStream(uri)
        ?: return ImportRead.Failure("Couldn’t open the selected file.")
    stream.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > EncryptedChatExport.MAX_FILE_BYTES) {
                return ImportRead.Failure("This file is too large to be a Lucent export.")
            }
            out.write(buffer, 0, read)
        }
        val bytes = out.toByteArray()
        if (bytes.isEmpty()) {
            ImportRead.Failure("The selected file is empty.")
        } else {
            ImportRead.Success(bytes)
        }
    }
} catch (_: Exception) {
    ImportRead.Failure("Couldn’t read the selected file.")
}

private fun shareExportedChat(context: Context, exported: ExportedChat) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = exported.mimeType
        putExtra(Intent.EXTRA_SUBJECT, exported.filename)
        putExtra(Intent.EXTRA_TITLE, exported.filename)
        putExtra(Intent.EXTRA_TEXT, exported.content)
    }
    val chooser = Intent.createChooser(send, "Export conversation").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(chooser) }.onFailure {
        Toast.makeText(
            context,
            "No app is available to share the export.",
            Toast.LENGTH_SHORT
        ).show()
    }
}

@Composable
private fun ActionConfirmationDialog(
    proposal: ActionProposal,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(proposal.title) },
        text = {
            Column {
                Text(proposal.description, style = MaterialTheme.typography.bodyMedium)
                proposal.payloadPreview?.let { preview ->
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            preview,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    when (proposal.kind) {
                        ActionKind.PAYMENT -> "Payments are high-risk. Confirm that you trust this action."
                        ActionKind.DELETE_DATA -> "Deletion is permanent. Confirm only if you understand what will be removed."
                        ActionKind.SEND_MESSAGE -> "This would send content as you. Nothing is sent automatically."
                        else -> "Only confirm if you understand this action."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (proposal.kind == ActionKind.PAYMENT || proposal.kind == ActionKind.DELETE_DATA) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "The Stop control cancels the current turn. This build has no connected integration, so the action will not execute.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    "Confirm",
                    color = if (proposal.kind == ActionKind.PAYMENT || proposal.kind == ActionKind.DELETE_DATA) {
                        PrivacyRed
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
