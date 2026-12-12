package com.lucent.assistant.ui.live

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * A 60fps multi-bar waveform. State changes switch color and motion; the
 * listening state scales with real microphone RMS, while speaking uses a
 * synthetic speech envelope so no audio is retained.
 */
@Composable
internal fun LiveWaveform(
    visual: LiveVisual,
    level: Float,
    modifier: Modifier = Modifier,
    barCount: Int = 31,
    onInterrupt: (() -> Unit)? = null
) {
    val transition = rememberInfiniteTransition(label = "live-waveform")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (visual) {
                    LiveVisual.SPEAKING -> 2100
                    LiveVisual.THINKING -> 6200
                    LiveVisual.LISTENING -> 3600
                    else -> 7200
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "live-waveform-phase"
    )
    val breathe by transition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "live-waveform-breathe"
    )

    val accent = visual.accentColor()
    val secondary = visual.secondaryColor()
    val label = liveVisualLabel(visual)
    val interruptible = visual == LiveVisual.SPEAKING && onInterrupt != null

    val description = "Voice waveform, $label"
    val interaction = if (interruptible) {
        Modifier.clickable(
            role = Role.Button,
            onClickLabel = "Interrupt Lucent",
            onClick = { onInterrupt?.invoke() }
        )
    } else {
        Modifier
    }

    Box(
        modifier
            .semantics { contentDescription = description }
            .then(interaction)
    ) {
        Canvas(Modifier.matchParentSize()) {
            val width = size.width
            val height = size.height
            if (width <= 0f || height <= 0f) return@Canvas
            val centerY = height / 2f
            val amplitude = liveAmplitude(visual, level) * breathe

            if (visual != LiveVisual.MUTED && visual != LiveVisual.ERROR &&
                visual != LiveVisual.ENDED
            ) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.20f),
                            accent.copy(alpha = 0.06f),
                            Color.Transparent
                        ),
                        center = Offset(width / 2f, centerY),
                        radius = width * 0.52f
                    ),
                    radius = width * 0.52f,
                    center = Offset(width / 2f, centerY)
                )
            }

            if (visual == LiveVisual.MUTED || visual == LiveVisual.ERROR ||
                visual == LiveVisual.ENDED
            ) {
                val lineColor = if (visual == LiveVisual.ERROR) {
                    LivePalette.Red.copy(alpha = 0.7f)
                } else {
                    LivePalette.Muted.copy(alpha = 0.5f)
                }
                drawLine(
                    color = lineColor,
                    start = Offset(width * 0.12f, centerY),
                    end = Offset(width * 0.88f, centerY),
                    strokeWidth = 2.dp.toPx()
                )
                if (visual == LiveVisual.MUTED) {
                    drawCircle(
                        color = LivePalette.Muted.copy(alpha = 0.8f),
                        radius = 2.dp.toPx(),
                        center = Offset(width / 2f, centerY)
                    )
                }
                return@Canvas
            }

            val gap = width * 0.0055f
            val barWidth = (width - gap * (barCount - 1)) / barCount
            val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
            val brush = Brush.horizontalGradient(
                colors = listOf(
                    secondary.copy(alpha = 0.55f),
                    accent,
                    secondary.copy(alpha = 0.55f)
                ),
                startX = 0f,
                endX = width
            )
            val angle = (phase * 2f * PI).toFloat()
            val minBar = height * if (visual == LiveVisual.IDLE) 0.025f else 0.035f
            val maxBar = height * if (visual == LiveVisual.SPEAKING) 0.96f else 0.80f

            for (index in 0 until barCount) {
                val position = if (barCount <= 1) 0.5f else index / (barCount - 1f)
                val edge = 1f - abs(position - 0.5f) * 1.72f
                val envelope = edge.coerceIn(0.10f, 1f)
                val waveA = sin(angle * if (visual == LiveVisual.SPEAKING) 3.1f else 1.7f +
                    index * 0.63f) * 0.5f + 0.5f
                val waveB = sin(angle * 2.4f - index * 0.42f) * 0.5f + 0.5f
                val energy = when (visual) {
                    LiveVisual.LISTENING -> 0.22f + amplitude * (0.30f + 0.70f * waveA)
                    LiveVisual.SPEAKING ->
                        amplitude * (0.34f + 0.66f * waveA * (0.45f + 0.55f * waveB))
                    LiveVisual.THINKING -> 0.10f + amplitude * (0.48f + 0.52f * waveA)
                    LiveVisual.ATTENTION -> 0.16f + amplitude * (0.55f + 0.45f * waveA)
                    else -> 0.08f + amplitude * (0.35f + 0.65f * waveA)
                }.coerceIn(0f, 1f)

                val barHeight = (minBar + (maxBar - minBar) * energy * envelope)
                    .coerceIn(minBar, maxBar)
                val left = index * (barWidth + gap)
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(left, centerY - barHeight / 2f),
                    size = Size(barWidth, barHeight),
                    cornerRadius = radius
                )
            }
        }
    }
}
