package com.lucent.assistant.ui.live

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardHide
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.automirrored.outlined.ScreenShare
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucent.assistant.core.model.ActionProposal
import com.lucent.assistant.core.model.ProcessingKind
import com.lucent.assistant.core.privacy.permissionNoticeOffersSettings
import com.lucent.assistant.core.voice.VoicePhase
import com.lucent.assistant.ui.components.BrandMark
import kotlinx.coroutines.delay

/** Presentation callbacks for the Live surface. Host owns all behaviour. */
internal data class LiveSheetCallbacks(
    val onStart: () -> Unit,
    val onEnd: () -> Unit,
    val onToggleMute: () -> Unit,
    val onInterrupt: () -> Unit,
    val onOpenSettings: () -> Unit,
    val onToggleCamera: () -> Unit,
    val onFlipCamera: () -> Unit,
    val onAskCamera: (com.lucent.assistant.core.media.EncodedImage) -> Unit,
    val onToggleScreenShare: () -> Unit,
    val onOpenScreenSettings: () -> Unit,
    val onDismissScreenInfo: () -> Unit,
    val onToggleTextMode: () -> Unit,
    val onSendTyped: (String) -> Unit,
    val onApproveConsent: () -> Unit,
    val onDeclineConsent: () -> Unit,
    val onAcknowledgeFirstDisclosure: () -> Unit,
    val onDeclineFirstDisclosure: () -> Unit,
    val onRunAction: () -> Unit,
    val onCancelAction: () -> Unit,
    val onDismissNotice: () -> Unit,
    val onOpenAppSettings: () -> Unit
)

/**
 * Dark ambient stage used behind the floating Live sheet. It deliberately
 * suggests a screen underneath without drawing app content or locking the page
 * into an opaque full-screen conversation.
 */
@Composable
internal fun LiveStageBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF0A0910),
                    Color(0xFF121019),
                    Color(0xFF08080C)
                )
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(LivePalette.Violet.copy(alpha = 0.20f), Color.Transparent),
                center = Offset(size.width * 0.14f, size.height * 0.16f),
                radius = size.minDimension * 0.78f
            ),
            radius = size.minDimension * 0.78f,
            center = Offset(size.width * 0.14f, size.height * 0.16f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(LivePalette.Magenta.copy(alpha = 0.13f), Color.Transparent),
                center = Offset(size.width * 0.92f, size.height * 0.48f),
                radius = size.minDimension * 0.62f
            ),
            radius = size.minDimension * 0.62f,
            center = Offset(size.width * 0.92f, size.height * 0.48f)
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(LivePalette.Blue.copy(alpha = 0.12f), Color.Transparent),
                center = Offset(size.width * 0.46f, size.height * 0.96f),
                radius = size.minDimension * 0.72f
            ),
            radius = size.minDimension * 0.72f,
            center = Offset(size.width * 0.46f, size.height * 0.96f)
        )

        val step = 34.dp.toPx()
        val dot = 0.9.dp.toPx()
        var x = step / 2f
        while (x < size.width) {
            var y = step / 2f
            while (y < size.height) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.025f),
                    radius = dot,
                    center = Offset(x, y)
                )
                y += step
            }
            x += step
        }
    }
}

@Composable
internal fun LiveTopBar(
    subtitle: String,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandMark(32.dp)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Live",
                color = LivePalette.Text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                subtitle,
                color = LivePalette.Muted,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = onOpenSettings,
            modifier = Modifier
                .clip(CircleShape)
                .background(LivePalette.Panel.copy(alpha = 0.72f))
                .border(1.dp, LivePalette.Border, CircleShape)
        ) {
            Icon(
                Icons.Outlined.Settings,
                contentDescription = "Open voice settings",
                tint = LivePalette.Text,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
internal fun LiveSharingPill(
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(LivePalette.Panel.copy(alpha = 0.94f))
            .border(1.dp, LivePalette.Blue.copy(alpha = 0.34f), RoundedCornerShape(50))
            .padding(start = 13.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(LivePalette.Blue)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "Sharing screen when asked",
            color = LivePalette.Text,
            style = MaterialTheme.typography.labelMedium
        )
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = onStop, modifier = Modifier.size(42.dp)) {
            Icon(
                Icons.Outlined.Close,
                contentDescription = "Stop sharing screen",
                tint = LivePalette.Muted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * The floating sheet. Collapsed it is a compact voice pill; expanded it shows a
 * scrollable local transcript above the same pinned controls.
 */
@Composable
internal fun LiveSessionSheet(
    state: LiveUiState,
    saving: Boolean,
    cloudLabel: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    textMode: Boolean,
    cameraOn: Boolean,
    lensFacing: Int,
    micLevel: Float,
    localNotice: String?,
    showScreenInfo: Boolean,
    callbacks: LiveSheetCallbacks,
    modifier: Modifier = Modifier
) {
    val visual = liveVisualFor(state.phase, state.sessionActive, state.muted)
    var elapsed by remember { mutableLongStateOf(0L) }

    LaunchedEffect(state.sessionActive) {
        if (!state.sessionActive) {
            elapsed = 0L
            return@LaunchedEffect
        }
        val startedAt = SystemClock.elapsedRealtime()
        while (true) {
            elapsed = liveElapsedFromMillis(SystemClock.elapsedRealtime() - startedAt)
            delay(1000)
        }
    }

    LaunchedEffect(state.pendingConsent, state.pendingFirstDisclosure, state.pendingAction) {
        if (state.pendingConsent != null ||
            state.pendingFirstDisclosure != null ||
            state.pendingAction != null
        ) {
            onExpandedChange(true)
        }
    }

    val sheetShape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = Spring.StiffnessMediumLow
                )
            ),
        shape = sheetShape,
        color = LivePalette.Charcoal.copy(alpha = 0.97f),
        border = BorderStroke(1.dp, LivePalette.Border),
        shadowElevation = 26.dp
    ) {
        Column(Modifier.padding(bottom = 13.dp)) {
            SheetHandle(
                expanded = expanded,
                onToggle = { onExpandedChange(!expanded) }
            )

            if (state.sessionActive) {
                ActiveLiveContent(
                    state = state,
                    visual = visual,
                    elapsedSeconds = elapsed,
                    saving = saving,
                    cloudLabel = cloudLabel,
                    expanded = expanded,
                    onExpandedChange = onExpandedChange,
                    textMode = textMode,
                    cameraOn = cameraOn,
                    lensFacing = lensFacing,
                    micLevel = micLevel,
                    localNotice = localNotice,
                    showScreenInfo = showScreenInfo,
                    callbacks = callbacks
                )
            } else {
                IdleLiveContent(
                    state = state,
                    visual = visual,
                    saving = saving,
                    cloudLabel = cloudLabel,
                    expanded = expanded,
                    onExpandedChange = onExpandedChange,
                    localNotice = localNotice,
                    callbacks = callbacks
                )
            }
        }
    }
}

@Composable
private fun SheetHandle(
    expanded: Boolean,
    onToggle: () -> Unit
) {
    var drag by remember { mutableFloatStateOf(0f) }
    val currentExpanded by rememberUpdatedState(expanded)
    Box(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(currentExpanded) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (drag < -42f) onToggle()
                        if (drag > 42f && currentExpanded) onToggle()
                        drag = 0f
                    },
                    onDragCancel = { drag = 0f }
                ) { _, delta ->
                    drag += delta
                }
            }
            .clickable(
                role = Role.Button,
                onClickLabel = if (expanded) "Collapse transcript" else "Expand transcript",
                onClick = onToggle
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .width(44.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.White.copy(alpha = 0.26f))
        )
    }
}

@Composable
private fun ActiveLiveContent(
    state: LiveUiState,
    visual: LiveVisual,
    elapsedSeconds: Long,
    saving: Boolean,
    cloudLabel: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    textMode: Boolean,
    cameraOn: Boolean,
    lensFacing: Int,
    micLevel: Float,
    localNotice: String?,
    showScreenInfo: Boolean,
    callbacks: LiveSheetCallbacks
) {
    val accent = visual.accentColor()
    val preview = state.partialTranscript.ifBlank {
        state.turns.lastOrNull()?.text.orEmpty()
    }
    Column(Modifier.padding(horizontal = 17.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                liveVisualLabel(visual),
                color = LivePalette.Text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                formatLiveElapsed(elapsedSeconds),
                color = LivePalette.Muted,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace
            )
        }
        Spacer(Modifier.height(3.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                liveVisualHint(visual),
                color = LivePalette.Muted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            SheetPrivacyChip(
                text = if (saving) "Saving" else "Temporary",
                tint = if (saving) LivePalette.Amber else LivePalette.Green
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column {
                Spacer(Modifier.height(10.dp))
                LiveTranscript(
                    state = state,
                    saving = saving,
                    cloudLabel = cloudLabel,
                    localNotice = localNotice,
                    callbacks = callbacks,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 246.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(LivePalette.Panel.copy(alpha = 0.72f))
                        .border(1.dp, LivePalette.Border, RoundedCornerShape(20.dp))
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    TextButton(onClick = { onExpandedChange(false) }) {
                        Icon(
                            Icons.Outlined.KeyboardArrowDown,
                            contentDescription = null,
                            tint = LivePalette.Muted,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            "Collapse",
                            color = LivePalette.Muted,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
        if (!expanded && preview.isNotBlank()) {
            Spacer(Modifier.height(7.dp))
            Text(
                text = if (state.partialTranscript.isNotBlank()) "“$preview”" else preview,
                color = LivePalette.Text.copy(alpha = 0.90f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (cameraOn) {
            Spacer(Modifier.height(11.dp))
            LiveCameraPreview(
                lensFacing = lensFacing,
                onFlip = callbacks.onFlipCamera,
                onClose = callbacks.onToggleCamera,
                onAskCamera = callbacks.onAskCamera,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(188.dp)
            )
        }

        if (showScreenInfo) {
            Spacer(Modifier.height(11.dp))
            ScreenShareInfoCard(
                onOpenSettings = callbacks.onOpenScreenSettings,
                onDismiss = callbacks.onDismissScreenInfo
            )
        }

        val notice = localNotice ?: state.notice
        if (!expanded && !notice.isNullOrBlank()) {
            Spacer(Modifier.height(9.dp))
            NoticeCard(
                text = notice,
                onDismiss = callbacks.onDismissNotice,
                onOpenSettings = if (localNotice != null && permissionNoticeOffersSettings(localNotice)) {
                    callbacks.onOpenAppSettings
                } else {
                    null
                }
            )
        }

        Spacer(Modifier.height(8.dp))
        if (textMode) {
            LiveTextComposer(
                onSend = callbacks.onSendTyped,
                onClose = callbacks.onToggleTextMode
            )
        } else {
            val waveformLevel = when (visual) {
                LiveVisual.LISTENING -> micLevel
                LiveVisual.SPEAKING -> 0.82f
                LiveVisual.THINKING -> 0.42f
                LiveVisual.ATTENTION -> 0.30f
                else -> 0.12f
            }
            LiveWaveform(
                visual = visual,
                level = waveformLevel,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp),
                onInterrupt = if (visual == LiveVisual.SPEAKING) {
                    callbacks.onInterrupt
                } else {
                    null
                }
            )
        }

        Spacer(Modifier.height(9.dp))
        LiveControlBar(
            state = state,
            visual = visual,
            textMode = textMode,
            cameraOn = cameraOn,
            callbacks = callbacks
        )
    }
}

@Composable
private fun IdleLiveContent(
    state: LiveUiState,
    visual: LiveVisual,
    saving: Boolean,
    cloudLabel: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    localNotice: String?,
    callbacks: LiveSheetCallbacks
) {
    val ended = state.phase == VoicePhase.ENDED
    val error = state.phase == VoicePhase.ERROR
    Column(
        Modifier.padding(horizontal = 17.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LiveWaveform(
            visual = if (error) LiveVisual.ERROR else LiveVisual.IDLE,
            level = 0.08f,
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            when {
                error -> "Let's try that again"
                ended -> "Conversation ended"
                else -> "Talk, don't type."
            },
            color = LivePalette.Text,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                error -> "Speech stopped unexpectedly. Start a new session when you're ready."
                ended -> "Turns from this session are gone unless you chose to save voice conversations."
                else -> "A real-time voice loop with Android speech recognition and spoken replies. " +
                    "Audio is never recorded, and your normal privacy router still decides every answer."
            },
            color = LivePalette.Muted,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        Spacer(Modifier.height(13.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            SheetPrivacyChip(
                text = if (saving) "Saved to Chat" else "Temporary",
                tint = if (saving) LivePalette.Amber else LivePalette.Green
            )
            SheetPrivacyChip(text = "No recording", tint = LivePalette.Blue)
        }
        Spacer(Modifier.height(14.dp))
        StartConversationButton(
            label = if (ended || error) "Start another conversation" else "Start conversation",
            onClick = callbacks.onStart
        )

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column {
                Spacer(Modifier.height(12.dp))
                HowItWorksCard(
                    saving = saving,
                    cloudLabel = cloudLabel,
                    onOpenSettings = callbacks.onOpenSettings
                )
            }
        }

        val notice = localNotice ?: state.notice
        if (!notice.isNullOrBlank()) {
            Spacer(Modifier.height(10.dp))
            NoticeCard(
                text = notice,
                onDismiss = callbacks.onDismissNotice,
                onOpenSettings = if (localNotice != null && permissionNoticeOffersSettings(localNotice)) {
                    callbacks.onOpenAppSettings
                } else {
                    null
                }
            )
        }

        TextButton(
            onClick = { onExpandedChange(!expanded) },
            modifier = Modifier.padding(top = 2.dp)
        ) {
            Text(
                if (expanded) "Hide details" else "How this works",
                color = LivePalette.Muted,
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
private fun StartConversationButton(
    label: String,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(50))
            .background(
                Brush.horizontalGradient(
                    listOf(LivePalette.Blue, LivePalette.Violet, LivePalette.Magenta)
                )
            )
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Outlined.Mic,
            contentDescription = null,
            tint = Color(0xFF101018),
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            color = Color(0xFF101018),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun LiveTranscript(
    state: LiveUiState,
    saving: Boolean,
    cloudLabel: String,
    localNotice: String?,
    callbacks: LiveSheetCallbacks,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.turns.size, state.partialTranscript) {
        val count = listState.layoutInfo.totalItemsCount
        if (count > 0) listState.animateScrollToItem(count - 1)
    }
    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (state.turns.isEmpty() && state.partialTranscript.isBlank()) {
            item("empty") {
                Text(
                    "Your turns appear here while this session lasts.",
                    color = LivePalette.Muted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        items(state.turns, key = { it.id }) { turn ->
            LiveTurnRow(turn)
        }
        if (state.partialTranscript.isNotBlank()) {
            item("partial") {
                LiveTurnRow(
                    LiveTurn(
                        id = "partial",
                        fromUser = true,
                        text = state.partialTranscript
                    ),
                    label = "Listening…"
                )
            }
        }
        state.pendingFirstDisclosure?.let { pending ->
            item("first-disclosure") {
                LiveFirstCloudDisclosureCard(
                    disclosure = pending.disclosure,
                    categories = pending.categories.map { it.label },
                    onAcknowledge = callbacks.onAcknowledgeFirstDisclosure,
                    onDecline = callbacks.onDeclineFirstDisclosure
                )
            }
        }
        state.pendingConsent?.let { pending ->
            item("consent") {
                CloudConsentCard(
                    disclosure = pending.disclosure,
                    categories = pending.categories.map { it.label },
                    isVision = pending.visionKind != null,
                    onApprove = callbacks.onApproveConsent,
                    onDecline = callbacks.onDeclineConsent
                )
            }
        }
        state.pendingAction?.let { action ->
            item("action") {
                ActionConfirmCard(
                    action = action,
                    onRun = callbacks.onRunAction,
                    onCancel = callbacks.onCancelAction
                )
            }
        }
        val notice = localNotice ?: state.notice
        if (!notice.isNullOrBlank()) {
            item("notice") {
                NoticeCard(
                    text = notice,
                    onDismiss = callbacks.onDismissNotice,
                    onOpenSettings = if (localNotice != null && permissionNoticeOffersSettings(localNotice)) {
                        callbacks.onOpenAppSettings
                    } else {
                        null
                    }
                )
            }
        }
        item("privacy") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = LivePalette.Faint,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    if (saving) "Saved to encrypted Chat · $cloudLabel" else "Temporary · $cloudLabel",
                    color = LivePalette.Faint,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

@Composable
private fun LiveTurnRow(
    turn: LiveTurn,
    label: String? = null
) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (turn.fromUser) Alignment.End else Alignment.Start
    ) {
        Text(
            label ?: if (turn.fromUser) "You" else "Lucent",
            color = if (turn.fromUser) LivePalette.Blue else LivePalette.Violet,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
        )
        Surface(
            color = if (turn.fromUser) {
                LivePalette.Blue.copy(alpha = 0.11f)
            } else {
                LivePalette.PanelStrong.copy(alpha = 0.86f)
            },
            shape = RoundedCornerShape(
                topStart = if (turn.fromUser) 16.dp else 5.dp,
                topEnd = if (turn.fromUser) 5.dp else 16.dp,
                bottomStart = 16.dp,
                bottomEnd = 16.dp
            )
        ) {
            Column(Modifier.padding(horizontal = 11.dp, vertical = 8.dp)) {
                Text(
                    turn.text,
                    color = if (turn.isError) LivePalette.Red else LivePalette.Text,
                    style = MaterialTheme.typography.bodySmall
                )
                if (turn.streaming) {
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(10.dp),
                            strokeWidth = 1.5.dp,
                            color = LivePalette.Violet
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "Receiving…",
                            color = LivePalette.Muted,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                } else if (!turn.fromUser && turn.route != null && turn.route.kind == ProcessingKind.CLOUD) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        turn.route.label,
                        color = LivePalette.Faint,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveFirstCloudDisclosureCard(
    disclosure: com.lucent.assistant.core.inference.CloudFirstUseDisclosure,
    categories: List<String>,
    onAcknowledge: () -> Unit,
    onDecline: () -> Unit
) {
    Surface(
        color = LivePalette.PanelStrong.copy(alpha = 0.9f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, LivePalette.Amber.copy(alpha = 0.28f))
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                "Before your first cloud request",
                color = LivePalette.Text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "Cloud assistance is on, but nothing has been sent yet. Acknowledge this one-time disclosure to continue.",
                color = LivePalette.Muted,
                style = MaterialTheme.typography.labelSmall
            )
            Spacer(Modifier.height(7.dp))
            Text(
                "Destination",
                color = LivePalette.Text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "${disclosure.destination} ${disclosure.transport}.",
                color = LivePalette.Text.copy(alpha = 0.86f),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "What is sent",
                color = LivePalette.Text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                disclosure.whatIsSent,
                color = LivePalette.Text.copy(alpha = 0.86f),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Retention",
                color = LivePalette.Text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                disclosure.retention,
                color = LivePalette.Text.copy(alpha = 0.86f),
                style = MaterialTheme.typography.bodySmall
            )
            if (disclosure.destinationNote.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    disclosure.destinationNote,
                    color = LivePalette.Muted,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            if (categories.isNotEmpty()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    "This request includes: ${categories.joinToString()}",
                    color = LivePalette.Muted,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            if (disclosure.requiresPerRequestConsent) {
                Spacer(Modifier.height(5.dp))
                Text(
                    "A separate one-time approval card still follows. Acknowledging sends nothing yet.",
                    color = LivePalette.Muted,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onAcknowledge,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LivePalette.Blue,
                        contentColor = Color(0xFF07121A)
                    )
                ) {
                    Text(
                        if (disclosure.requiresPerRequestConsent) {
                            "Acknowledge & continue"
                        } else {
                            "Acknowledge & send"
                        }
                    )
                }
                TextButton(onClick = onDecline) {
                    Text("Keep local", color = LivePalette.Muted)
                }
            }
        }
    }
}

@Composable
private fun CloudConsentCard(
    disclosure: String,
    categories: List<String>,
    isVision: Boolean,
    onApprove: () -> Unit,
    onDecline: () -> Unit
) {
    Surface(
        color = LivePalette.PanelStrong.copy(alpha = 0.9f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, LivePalette.Amber.copy(alpha = 0.28f))
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                if (isVision) "Approve this cloud vision turn" else "Approve this cloud turn",
                color = LivePalette.Text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            if (categories.isNotEmpty()) {
                Text(
                    "Categories: ${categories.joinToString()}",
                    color = LivePalette.Muted,
                    style = MaterialTheme.typography.labelSmall
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(
                disclosure,
                color = LivePalette.Text.copy(alpha = 0.86f),
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onApprove,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LivePalette.Blue,
                        contentColor = Color(0xFF07121A)
                    )
                ) { Text(if (isVision) "Send image once" else "Approve once") }
                TextButton(onClick = onDecline) {
                    Text("Keep local", color = LivePalette.Muted)
                }
            }
        }
    }
}

@Composable
private fun ActionConfirmCard(
    action: ActionProposal,
    onRun: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        color = LivePalette.PanelStrong.copy(alpha = 0.9f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, LivePalette.Amber.copy(alpha = 0.28f))
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                "Confirm on screen",
                color = LivePalette.Text,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                action.title,
                color = LivePalette.Text,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(3.dp))
            Text(
                action.description,
                color = LivePalette.Muted,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRun,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LivePalette.Amber,
                        contentColor = Color(0xFF181006)
                    )
                ) { Text("Run") }
                TextButton(onClick = onCancel) {
                    Text("Cancel", color = LivePalette.Muted)
                }
            }
        }
    }
}

@Composable
private fun NoticeCard(
    text: String,
    onDismiss: () -> Unit,
    onOpenSettings: (() -> Unit)? = null
) {
    Surface(
        color = LivePalette.Red.copy(alpha = 0.12f),
        shape = RoundedCornerShape(15.dp),
        border = BorderStroke(1.dp, LivePalette.Red.copy(alpha = 0.24f))
    ) {
        Row(
            Modifier.padding(start = 11.dp, end = 3.dp, top = 3.dp, bottom = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text,
                color = LivePalette.Text.copy(alpha = 0.9f),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            if (onOpenSettings != null) {
                TextButton(onClick = onOpenSettings) {
                    Text(
                        "Open settings",
                        color = LivePalette.Text,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            TextButton(onClick = onDismiss) {
                Text("Dismiss", color = LivePalette.Muted, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun ScreenShareInfoCard(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        color = LivePalette.PanelStrong.copy(alpha = 0.9f),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, LivePalette.Blue.copy(alpha = 0.28f))
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.AutoMirrored.Outlined.ScreenShare,
                    contentDescription = null,
                    tint = LivePalette.Blue,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    "Share this screen",
                    color = LivePalette.Text,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(
                "Lucent reads visible text once per turn and processes it on this device. " +
                    "Nothing is recorded, stored, or uploaded. Screen access is granted in Android Accessibility settings.",
                color = LivePalette.Muted,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onOpenSettings,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LivePalette.Blue,
                        contentColor = Color(0xFF07121A)
                    )
                ) { Text("Open Accessibility") }
                TextButton(onClick = onDismiss) {
                    Text("Not now", color = LivePalette.Muted)
                }
            }
        }
    }
}

@Composable
private fun LiveControlBar(
    state: LiveUiState,
    visual: LiveVisual,
    textMode: Boolean,
    cameraOn: Boolean,
    callbacks: LiveSheetCallbacks
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        LiveRoundButton(
            icon = if (cameraOn) Icons.Outlined.Videocam else Icons.Outlined.VideocamOff,
            label = if (cameraOn) "Turn off camera preview" else "Turn on camera preview",
            active = cameraOn,
            activeColor = LivePalette.Blue,
            onClick = callbacks.onToggleCamera
        )
        LiveRoundButton(
            icon = Icons.AutoMirrored.Outlined.ScreenShare,
            label = if (state.screenShare) "Stop sharing screen" else "Share this screen",
            active = state.screenShare,
            activeColor = LivePalette.Blue,
            onClick = callbacks.onToggleScreenShare
        )
        LiveMicButton(
            visual = visual,
            muted = state.muted,
            onClick = {
                if (visual == LiveVisual.SPEAKING) {
                    callbacks.onInterrupt()
                } else {
                    callbacks.onToggleMute()
                }
            }
        )
        LiveRoundButton(
            icon = if (textMode) Icons.Outlined.KeyboardHide else Icons.Outlined.Keyboard,
            label = if (textMode) "Switch back to voice" else "Type instead",
            active = textMode,
            activeColor = LivePalette.Violet,
            onClick = callbacks.onToggleTextMode
        )
        LiveRoundButton(
            icon = Icons.Outlined.Close,
            label = "End Live conversation",
            active = false,
            danger = true,
            onClick = callbacks.onEnd
        )
    }
}

@Composable
private fun LiveRoundButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    activeColor: Color = LivePalette.Violet,
    danger: Boolean = false
) {
    val background = when {
        danger -> LivePalette.Red.copy(alpha = 0.92f)
        active -> activeColor.copy(alpha = 0.20f)
        else -> LivePalette.PanelElevated.copy(alpha = 0.92f)
    }
    val tint = when {
        danger -> Color.White
        active -> activeColor
        else -> LivePalette.Text
    }
    val border = when {
        danger -> LivePalette.Red
        active -> activeColor.copy(alpha = 0.38f)
        else -> LivePalette.Border
    }
    Box(
        Modifier
            .size(50.dp)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, border, CircleShape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
private fun LiveMicButton(
    visual: LiveVisual,
    muted: Boolean,
    onClick: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "live-mic")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "live-mic-pulse"
    )
    val listening = visual == LiveVisual.LISTENING && !muted
    val paused = visual == LiveVisual.PAUSED
    val accent = when (visual) {
        LiveVisual.SPEAKING -> LivePalette.Magenta
        LiveVisual.THINKING -> LivePalette.Violet
        LiveVisual.MUTED -> LivePalette.Muted
        LiveVisual.PAUSED -> LivePalette.Muted
        LiveVisual.ERROR -> LivePalette.Red
        else -> LivePalette.Blue
    }
    val label = when {
        visual == LiveVisual.SPEAKING -> "Interrupt and listen"
        muted || visual == LiveVisual.MUTED -> "Unmute microphone"
        paused -> "Resume listening"
        else -> "Mute microphone"
    }
    val icon = when {
        visual == LiveVisual.SPEAKING -> Icons.Outlined.Mic
        muted || visual == LiveVisual.MUTED -> Icons.Outlined.MicOff
        visual == LiveVisual.THINKING -> Icons.Outlined.GraphicEq
        else -> Icons.Outlined.Mic
    }

    Box(
        Modifier
            .size(68.dp)
            .drawBehind {
                if (listening) {
                    drawCircle(
                        color = accent.copy(alpha = (1f - pulse) * 0.22f),
                        radius = size.minDimension / 2f + 10.dp.toPx() * pulse
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(60.dp)
                .clip(CircleShape)
                .background(
                    if (listening) {
                        Brush.linearGradient(listOf(LivePalette.Blue, LivePalette.Violet))
                    } else {
                        SolidColor(LivePalette.PanelStrong.copy(alpha = 0.96f))
                    }
                )
                .border(
                    1.dp,
                    if (listening) Color.Transparent else LivePalette.Border,
                    CircleShape
                )
                .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (listening) Color(0xFF0B1018) else accent,
                modifier = Modifier.size(25.dp)
            )
        }
    }
}

@Composable
private fun LiveTextComposer(
    onSend: (String) -> Unit,
    onClose: () -> Unit
) {
    var text by rememberSaveable { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    fun send() {
        val value = text.trim()
        if (value.isBlank()) return
        onSend(value)
        text = ""
        keyboard?.show()
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(LivePalette.PanelElevated.copy(alpha = 0.94f))
            .border(1.dp, LivePalette.Border, RoundedCornerShape(28.dp))
            .padding(start = 15.dp, end = 5.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicTextField(
            value = text,
            onValueChange = { text = it.take(600) },
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .padding(vertical = 9.dp),
            textStyle = TextStyle(color = LivePalette.Text, fontSize = 15.sp),
            cursorBrush = SolidColor(LivePalette.Blue),
            maxLines = 4,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            decorationBox = { inner ->
                Box {
                    if (text.isBlank()) {
                        Text(
                            "Message Lucent…",
                            color = LivePalette.Muted,
                            fontSize = 15.sp
                        )
                    }
                    inner()
                }
            }
        )
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(38.dp)
        ) {
            Icon(
                Icons.Outlined.Close,
                contentDescription = "Switch back to voice",
                tint = LivePalette.Muted,
                modifier = Modifier.size(18.dp)
            )
        }
        FilledIconButton(
            onClick = { send() },
            enabled = text.isNotBlank(),
            modifier = Modifier.size(42.dp),
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = LivePalette.Blue,
                contentColor = Color(0xFF07121A),
                disabledContainerColor = LivePalette.PanelStrong,
                disabledContentColor = LivePalette.Faint
            )
        ) {
            Icon(
                Icons.AutoMirrored.Outlined.Send,
                contentDescription = "Send typed turn",
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun SheetPrivacyChip(
    text: String,
    tint: Color
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.11f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(tint)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text,
            color = tint,
            style = MaterialTheme.typography.labelSmall
        )
    }
}

@Composable
private fun HowItWorksCard(
    saving: Boolean,
    cloudLabel: String,
    onOpenSettings: () -> Unit
) {
    Surface(
        color = LivePalette.Panel.copy(alpha = 0.72f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, LivePalette.Border)
    ) {
        Column(Modifier.padding(14.dp)) {
            LiveMetaLine(
                icon = Icons.Outlined.Mic,
                title = "Turn-taking",
                detail = "Speak one turn at a time. After a reply finishes, Lucent listens again automatically."
            )
            LiveMetaLine(
                icon = Icons.Outlined.Lock,
                title = "Retention",
                detail = if (saving) {
                    "Turns are appended to encrypted Chat history."
                } else {
                    "Temporary. Turns disappear when the session or screen ends."
                }
            )
            LiveMetaLine(
                icon = Icons.Outlined.Shield,
                title = "Cloud policy",
                detail = "$cloudLabel. The global cloud opt-in still controls whether cloud is used at all."
            )
            LiveMetaLine(
                icon = Icons.Outlined.CloudOff,
                title = "No audio storage",
                detail = "Speech recognition and speech output use Android's services. Lucent records nothing."
            )
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = onOpenSettings) {
                Icon(
                    Icons.Outlined.Settings,
                    contentDescription = null,
                    tint = LivePalette.Violet,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "Open voice settings",
                    color = LivePalette.Violet,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun LiveMetaLine(
    icon: ImageVector,
    title: String,
    detail: String
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = LivePalette.Violet,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(16.dp)
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = LivePalette.Text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                detail,
                color = LivePalette.Muted,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
