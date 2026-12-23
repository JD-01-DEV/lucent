package com.lucent.assistant.ui.assistant

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Subject
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lucent.assistant.ui.components.BrandMark
import com.lucent.assistant.ui.components.LucentGradient
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Snap positions for the bottom sheet. Fractions are of the available height. */
internal enum class AssistantSheetStop(val fraction: Float) {
    PEEK(0.34f),
    HALF(0.70f),
    FULL(1f)
}

private val SheetTop = Color(0xFF1D1829)
private val SheetBottom = Color(0xFF0D0A14)
private val AuraBlue = Color(0xFF3B82F6)
private val AuraViolet = Color(0xFF8B5CF6)
private val AuraMagenta = Color(0xFFF052C8)
private val SheetText = Color(0xFFF2EEFF)
private val SheetMuted = Color(0xFFB9B0CC)
private val SheetBorder = Color.White.copy(alpha = 0.13f)

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/**
 * Gemini-style translucent bottom sheet with spring snapping, a drag handle,
 * a dimmed backdrop and a glowing animated aura along the bottom edge.
 *
 * The host only owns presentation. All conversation state stays in
 * [AssistantViewModel]; the sheet can collapse without losing a turn.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AssistantSheetHost(
    stop: AssistantSheetStop,
    onStopChange: (AssistantSheetStop) -> Unit,
    onDismiss: () -> Unit,
    header: @Composable () -> Unit,
    body: @Composable ColumnScope.() -> Unit,
    status: @Composable ColumnScope.() -> Unit,
    chips: (@Composable () -> Unit)?,
    composer: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val fraction = remember { Animatable(stop.fraction) }
    val currentStop by rememberUpdatedState(stop)
    val expanded = stop != AssistantSheetStop.PEEK
    val imeVisible = WindowInsets.isImeVisible

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        val sheetHeight = (maxHeight * fraction.value).coerceAtMost(maxHeight)

        // Dim whatever is behind: either Lucent's own app shell or, with the
        // optional over-apps setting, the caller's app.
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = (0.30f + 0.28f * fraction.value).coerceIn(0f, 0.62f)))
                .pointerInput(Unit) {
                    detectTapGestures { onDismiss() }
                }
        )

        LaunchedEffect(stop) {
            fraction.animateTo(
                targetValue = stop.fraction,
                animationSpec = spring(
                    dampingRatio = 0.86f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }

        val handleDrag = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .pointerInput(maxHeight) {
                detectVerticalDragGestures(
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val delta = -dragAmount / with(density) { maxHeight.toPx() }
                        val next = (fraction.value + delta).coerceIn(0.05f, 1f)
                        scope.launch { fraction.snapTo(next) }
                    },
                    onDragEnd = {
                        val value = fraction.value
                        if (value < AssistantSheetStop.PEEK.fraction - 0.07f) {
                            scope.launch {
                                fraction.animateTo(0f, tween(180))
                                onDismiss()
                            }
                        } else {
                            val nearest = AssistantSheetStop.entries.minBy {
                                abs(it.fraction - value)
                            }
                            if (nearest != currentStop) {
                                onStopChange(nearest)
                            } else {
                                scope.launch {
                                    fraction.animateTo(
                                        currentStop.fraction,
                                        spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
                                    )
                                }
                            }
                        }
                    }
                )
            }

        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(sheetHeight)
                .clip(if (stop == AssistantSheetStop.FULL) RoundedCornerShape(0.dp) else SheetShape)
                .background(
                    Brush.verticalGradient(listOf(SheetTop, SheetBottom))
                )
                .drawBehindGlow()
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.02f))
                    ),
                    shape = if (stop == AssistantSheetStop.FULL) {
                        RoundedCornerShape(0.dp)
                    } else {
                        SheetShape
                    }
                )
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .then(if (stop == AssistantSheetStop.FULL) Modifier.statusBarsPadding() else Modifier)
                    .then(if (imeVisible) Modifier else Modifier.navigationBarsPadding())
            ) {
                // Drag handle
                Box(
                    handleDrag,
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        Modifier
                            .padding(top = 10.dp)
                            .width(38.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.26f))
                    )
                }

                header()

                if (expanded) {
                    body()
                } else {
                    Spacer(Modifier.weight(1f))
                }

                status(this)

                chips?.invoke()

                composer()

                Spacer(Modifier.height(if (imeVisible) 6.dp else 10.dp))
            }

            // Bottom aura: a soft glow plus a thin animated gradient line.
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(18.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                AuraBar(
                    modifier = Modifier
                        .blur(10.dp)
                        .alpha(0.75f)
                )
                AuraBar()
            }
        }
    }
}

private fun Modifier.drawBehindGlow(): Modifier = drawBehind {
    drawRect(
        Brush.radialGradient(
            colors = listOf(AuraViolet.copy(alpha = 0.20f), Color.Transparent),
            center = Offset(size.width / 2f, 0f),
            radius = size.width * 0.85f
        )
    )
}

@Composable
private fun AuraBar(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "aura")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "auraPhase"
    )
    val colors = listOf(AuraBlue, AuraViolet, AuraMagenta, AuraBlue)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(3.dp)
    ) {
        val shift = size.width * phase
        drawRect(
            brush = Brush.linearGradient(
                colors = colors,
                start = Offset(shift - size.width, 0f),
                end = Offset(shift, 0f)
            )
        )
    }
}

@Composable
internal fun AssistantSheetHeader(
    autoSpeak: Boolean,
    expanded: Boolean,
    subtitle: String,
    onToggleAutoSpeak: () -> Unit,
    onNew: () -> Unit,
    onToggleExpand: () -> Unit,
    onClose: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BrandMark(28.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Lucent",
                style = MaterialTheme.typography.titleMedium,
                color = SheetText
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = SheetMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onToggleAutoSpeak) {
            Icon(
                if (autoSpeak) Icons.AutoMirrored.Outlined.VolumeUp
                else Icons.AutoMirrored.Outlined.VolumeOff,
                contentDescription = if (autoSpeak) {
                    "Turn off auto-speak"
                } else {
                    "Turn on auto-speak"
                },
                tint = if (autoSpeak) MaterialTheme.colorScheme.primary else SheetMuted
            )
        }
        IconButton(onClick = onNew) {
            Icon(
                Icons.Outlined.AddComment,
                contentDescription = "New assistant session",
                tint = SheetMuted
            )
        }
        IconButton(onClick = onToggleExpand) {
            Icon(
                if (expanded) Icons.Outlined.CloseFullscreen else Icons.Outlined.OpenInFull,
                contentDescription = if (expanded) "Collapse assistant" else "Expand assistant",
                tint = SheetText
            )
        }
        IconButton(onClick = onClose) {
            Icon(
                Icons.Outlined.Close,
                contentDescription = "Close assistant",
                tint = SheetMuted
            )
        }
    }
}

@Composable
internal fun AssistantChipsRow(
    onAskScreen: () -> Unit,
    onSummarize: () -> Unit,
    onSelectArea: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AssistantChip(Icons.Outlined.Smartphone, "Ask about this screen", onAskScreen)
        AssistantChip(Icons.Outlined.Subject, "Summarize", onSummarize)
        AssistantChip(Icons.Outlined.CropFree, "Select area", onSelectArea)
    }
}

@Composable
private fun AssistantChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .height(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, SheetBorder)
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = Color(0xFFCFC4EA), modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                color = SheetText,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun AssistantComposerBar(
    input: String,
    busy: Boolean,
    liveActive: Boolean,
    dictating: Boolean,
    attachmentName: String?,
    attachmentBusy: Boolean,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onMic: () -> Unit,
    onLive: () -> Unit,
    onAttach: () -> Unit,
    onRemoveAttachment: () -> Unit,
    onFocusChange: (Boolean) -> Unit
) {
    val canSend = (input.isNotBlank() || attachmentName != null) && !busy
    Column {
        if (attachmentName != null || attachmentBusy) {
            Row(
                Modifier
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.07f))
                    .border(1.dp, SheetBorder, RoundedCornerShape(14.dp))
                    .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (attachmentBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Icon(
                        Icons.Outlined.Image,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    attachmentName ?: "Encrypting image…",
                    style = MaterialTheme.typography.labelMedium,
                    color = SheetText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                IconButton(onClick = onRemoveAttachment, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = "Remove attachment",
                        tint = SheetMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .clip(CircleShape),
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.07f),
            border = BorderStroke(1.dp, SheetBorder)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onAttach, enabled = !attachmentBusy) {
                    Icon(
                        Icons.Outlined.Add,
                        contentDescription = "Attach a photo",
                        tint = if (attachmentBusy) SheetMuted.copy(alpha = 0.4f) else SheetMuted
                    )
                }

                BasicTextField(
                    value = input,
                    onValueChange = onInputChange,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 2.dp),
                    singleLine = true,
                    textStyle = TextStyle(
                        color = SheetText,
                        fontSize = 16.sp,
                        lineHeight = 22.sp
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (input.isEmpty()) {
                                Text(
                                    "Ask Lucent",
                                    color = SheetMuted,
                                    fontSize = 16.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            inner()
                        }
                    }
                )

                if (canSend) {
                    FilledIconButton(
                        onClick = onSend,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.Send,
                            contentDescription = "Send",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else if (!liveActive) {
                    MicPulseButton(active = dictating, onClick = onMic)
                }

                Spacer(Modifier.width(4.dp))

                LiveSparkButton(active = liveActive, onClick = onLive)
            }
        }
    }
}

@Composable
private fun MicPulseButton(active: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        if (active) {
            val transition = rememberInfiniteTransition(label = "micPulse")
            val pulse by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1100, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "micPulsePhase"
            )
            Canvas(Modifier.size(44.dp)) {
                drawCircle(
                    color = AuraViolet.copy(alpha = (1f - pulse) * 0.45f),
                    radius = size.minDimension / 2f * (0.55f + pulse * 0.45f)
                )
            }
        }
        IconButton(onClick = onClick, modifier = Modifier.size(44.dp)) {
            Icon(
                Icons.Outlined.Mic,
                contentDescription = if (active) "Stop dictation" else "Dictate",
                tint = if (active) AuraViolet else SheetMuted
            )
        }
    }
}

@Composable
private fun LiveSparkButton(active: Boolean, onClick: () -> Unit) {
    val brush = if (active) {
        LucentGradient
    } else {
        Brush.linearGradient(
            listOf(
                AuraViolet.copy(alpha = 0.45f),
                AuraMagenta.copy(alpha = 0.45f)
            )
        )
    }
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(brush)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (active) {
            val transition = rememberInfiniteTransition(label = "livePulse")
            val pulse by transition.animateFloat(
                initialValue = 0.75f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(700, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "livePulsePhase"
            )
            Canvas(Modifier.size(30.dp)) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.28f * pulse),
                    radius = size.minDimension / 2f * pulse
                )
            }
        }
        Icon(
            Icons.Outlined.AutoAwesome,
            contentDescription = if (active) "Stop Live mode" else "Start Live mode",
            tint = Color.White,
            modifier = Modifier.size(21.dp)
        )
    }
}

/** A compact "what is happening" row shown above the composer. */
@Composable
internal fun AssistantSheetStatus(
    title: String,
    detail: String,
    leadingIcon: ImageVector,
    onStopSpeech: (() -> Unit)?,
    onEnd: (() -> Unit)?
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = Color.White.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, SheetBorder)
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                leadingIcon,
                contentDescription = null,
                tint = AuraViolet,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, color = SheetText)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = SheetMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            onStopSpeech?.let {
                androidx.compose.material3.TextButton(onClick = it) { Text("Stop") }
            }
            onEnd?.let {
                androidx.compose.material3.TextButton(onClick = it) { Text("End") }
            }
        }
    }
}

/** Inline notice card, kept above the composer so it cannot scroll away. */
@Composable
internal fun AssistantInlineNotice(
    message: String,
    onDismiss: () -> Unit,
    onOpenSettings: (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF3A1720),
        border = BorderStroke(1.dp, Color(0xFFFFB4AB).copy(alpha = 0.25f))
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFFFDAD6),
                modifier = Modifier.weight(1f)
            )
            if (onOpenSettings != null) {
                androidx.compose.material3.TextButton(onClick = onOpenSettings) {
                    Text(
                        "Open settings",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFFFDAD6)
                    )
                }
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = "Dismiss",
                    tint = Color(0xFFFFDAD6),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
