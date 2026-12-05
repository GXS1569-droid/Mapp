package com.auralis.audio.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.UiKnobStyle
import com.auralis.audio.ui.design.LocalAuralisSemanticColors
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class VolumeKnobVariant {
    /**
     * Compact 48dp touch-target rotary dial designed for [MiniPlayerBar].
     * Drag vertically or around the arc to adjust gain; tap to toggle mute.
     */
    COMPACT,

    /**
     * Full audiophile hardware volume dial designed for [PlayerScreen] with
     * radial ticks, center percentage readout, and dedicated mute toggle chip.
     */
    EXPANDED
}

/**
 * Custom Canvas rotary volume knob that drives Auralis's single Media3 output volume path
 * (`0f..1f` + remembered mute state) without introducing any secondary DSP or modifying
 * system stream volume.
 */
@Composable
fun RotaryVolumeKnob(
    volume: Float,
    isMuted: Boolean,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier,
    variant: VolumeKnobVariant = VolumeKnobVariant.EXPANDED,
    knobSize: Dp = if (variant == VolumeKnobVariant.COMPACT) 48.dp else 88.dp,
    onInteractiveDragChanged: (Boolean) -> Unit = {}
) {
    val uiConfig = LocalAuralisUiConfig.current
    val semanticColors = LocalAuralisSemanticColors.current
    val knobStyle = uiConfig.componentStyle.knobStyle
    val haptic = LocalHapticFeedback.current

    val clampedVolume = volume.coerceIn(0f, 1f)
    val effectiveVolume = if (isMuted) 0f else clampedVolume
    val volumePct = (clampedVolume * 100f).roundToInt().coerceIn(0, 100)

    val latestVolume by rememberUpdatedState(clampedVolume)
    val latestMuted by rememberUpdatedState(isMuted)
    val latestOnVolumeChange by rememberUpdatedState(onVolumeChange)
    val latestOnToggleMute by rememberUpdatedState(onToggleMute)
    val latestOnDragChanged by rememberUpdatedState(onInteractiveDragChanged)

    var lastHapticBucket by remember { mutableIntStateOf((clampedVolume * 10f).roundToInt()) }
    var isDragging by remember { mutableStateOf(false) }

    val displayedFraction by animateFloatAsState(
        targetValue = if (isDragging) clampedVolume else effectiveVolume,
        animationSpec = tween(durationMillis = if (isDragging) 0 else 160),
        label = "volumeArcFraction"
    )
    val activeArcColor by animateColorAsState(
        targetValue = when {
            isMuted -> semanticColors.disabledState
            else -> semanticColors.primaryAccent
        },
        animationSpec = tween(durationMillis = 160),
        label = "volumeArcColor"
    )

    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
    val dialSurfaceColor = when (knobStyle) {
        UiKnobStyle.GLASS -> MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
        UiKnobStyle.MINIMAL -> MaterialTheme.colorScheme.background
        UiKnobStyle.LIQUID -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val pointerColor = when {
        isMuted -> MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
        knobStyle == UiKnobStyle.NEON_GLOW -> semanticColors.primaryAccent
        else -> MaterialTheme.colorScheme.onSurface
    }

    val stateLabel = if (isMuted) "Muted ($volumePct% saved)" else "$volumePct%"
    val dragSensitivityPx = if (variant == VolumeKnobVariant.COMPACT) 150f else 210f

    val dialCanvas: @Composable (Modifier) -> Unit = { canvasMod ->
        Box(
            modifier = canvasMod
                .size(knobSize)
                .semantics(mergeDescendants = true) {
                    contentDescription = "Output volume control"
                    stateDescription = stateLabel
                    setProgress { target ->
                        val next = target.coerceIn(0f, 1f)
                        latestOnVolumeChange(next)
                        true
                    }
                }
                .pointerInput(variant) {
                    detectTapGestures(
                        onTap = {
                            if (variant == VolumeKnobVariant.COMPACT) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                latestOnToggleMute()
                            }
                        },
                        onDoubleTap = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            latestOnToggleMute()
                        }
                    )
                }
                .pointerInput(variant) {
                    var startAngleRad = 0.0
                    var dragStartVal = 0f
                    var usedRadial = false
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            isDragging = true
                            latestOnDragChanged(true)
                            dragStartVal = latestVolume
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dist = kotlin.math.hypot(startOffset.x - cx, startOffset.y - cy)
                            val minDimensionPx = minOf(size.width, size.height).toFloat()
                            usedRadial = variant == VolumeKnobVariant.EXPANDED && dist > minDimensionPx * 0.24f
                            startAngleRad = atan2((startOffset.y - cy).toDouble(), (startOffset.x - cx).toDouble())
                            lastHapticBucket = (dragStartVal * 10f).roundToInt()
                        },
                        onDragEnd = {
                            isDragging = false
                            latestOnDragChanged(false)
                        },
                        onDragCancel = {
                            isDragging = false
                            latestOnDragChanged(false)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val nextValue = if (usedRadial) {
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val dx = change.position.x - cx
                                val dy = change.position.y - cy
                                val deg = ((atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI) + 360.0) % 360.0
                                // Map 135 deg -> 0.0, sweeping 270 deg clockwise through top (270 deg) to 45 deg -> 1.0
                                val rel = ((deg - 135.0) + 360.0) % 360.0
                                when {
                                    rel <= 270.0 -> (rel / 270.0).toFloat()
                                    rel <= 315.0 -> 1.0f
                                    else -> 0.0f
                                }
                            } else {
                                val delta = (-dragAmount.y + dragAmount.x * 0.35f) / dragSensitivityPx
                                (latestVolume + delta).coerceIn(0f, 1f)
                            }
                            val bucket = (nextValue * 10f).roundToInt()
                            if (bucket != lastHapticBucket && (bucket == 0 || bucket == 5 || bucket == 10)) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            lastHapticBucket = bucket
                            if (latestMuted && nextValue > 0.01f) {
                                latestOnToggleMute()
                            }
                            latestOnVolumeChange(nextValue)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val isCompact = variant == VolumeKnobVariant.COMPACT
                val strokePx = when {
                    isCompact -> 3.dp.toPx()
                    knobStyle == UiKnobStyle.MINIMAL -> 2.4.dp.toPx()
                    knobStyle == UiKnobStyle.LIQUID -> 5.5.dp.toPx()
                    else -> 4.2.dp.toPx()
                }
                val outerPad = if (isCompact) 5.dp.toPx() else 6.dp.toPx()
                val arcSpan = size.minDimension - (outerPad + strokePx) * 2f
                val arcOffset = outerPad + strokePx / 2f
                val arcSize = Size(
                    (size.width - arcOffset * 2f).coerceAtLeast(4f),
                    (size.height - arcOffset * 2f).coerceAtLeast(4f)
                )
                val topLeft = Offset(arcOffset, arcOffset)
                val startAngle = 135f
                val totalSweep = 270f
                val center = Offset(size.width / 2f, size.height / 2f)

                if (!isCompact && knobStyle != UiKnobStyle.MINIMAL) {
                    val outerR = size.minDimension / 2f
                    val tickInnerR = outerR - 3.5.dp.toPx()
                    for (t in 0..10) {
                        val deg = startAngle + totalSweep * (t / 10f)
                        val rad = deg * PI / 180.0
                        val isMajor = t == 0 || t == 5 || t == 10
                        drawLine(
                            color = if (isMajor) trackColor.copy(alpha = 0.9f) else trackColor.copy(alpha = 0.45f),
                            start = Offset(
                                center.x + (tickInnerR * cos(rad)).toFloat(),
                                center.y + (tickInnerR * sin(rad)).toFloat()
                            ),
                            end = Offset(
                                center.x + (outerR * cos(rad)).toFloat(),
                                center.y + (outerR * sin(rad)).toFloat()
                            ),
                            strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Background rail arc
                drawArc(
                    color = trackColor,
                    startAngle = startAngle,
                    sweepAngle = totalSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )

                // Active value sweep arc
                val activeSweep = totalSweep * displayedFraction.coerceIn(0f, 1f)
                if (activeSweep > 0.5f) {
                    if (knobStyle == UiKnobStyle.NEON_GLOW || isDragging) {
                        drawArc(
                            color = activeArcColor.copy(alpha = 0.28f),
                            startAngle = startAngle,
                            sweepAngle = activeSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx * 2.1f, cap = StrokeCap.Round)
                        )
                    }
                    drawArc(
                        color = activeArcColor,
                        startAngle = startAngle,
                        sweepAngle = activeSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }

                // Inner anodized dial body
                val innerRadius = (arcSpan / 2f) - strokePx * if (isCompact) 1.35f else 1.55f
                if (innerRadius > 4f) {
                    drawCircle(
                        color = dialSurfaceColor,
                        radius = innerRadius,
                        center = center
                    )
                    drawCircle(
                        color = when {
                            isDragging -> activeArcColor.copy(alpha = 0.85f)
                            knobStyle == UiKnobStyle.GLASS -> Color.White.copy(alpha = 0.22f)
                            knobStyle == UiKnobStyle.NEON_GLOW -> activeArcColor.copy(alpha = 0.45f)
                            else -> trackColor.copy(alpha = 0.7f)
                        },
                        radius = innerRadius,
                        center = center,
                        style = Stroke(width = if (isDragging) 1.5.dp.toPx() else 1.dp.toPx())
                    )

                    // Pointer needle
                    val angleRad = (startAngle + totalSweep * displayedFraction.coerceIn(0f, 1f)) * PI / 180.0
                    val startRatio = if (isCompact) 0.42f else 0.56f
                    val endRatio = if (isCompact) 0.86f else 0.88f
                    drawLine(
                        color = pointerColor,
                        start = Offset(
                            center.x + (innerRadius * startRatio * cos(angleRad)).toFloat(),
                            center.y + (innerRadius * startRatio * sin(angleRad)).toFloat()
                        ),
                        end = Offset(
                            center.x + (innerRadius * endRatio * cos(angleRad)).toFloat(),
                            center.y + (innerRadius * endRatio * sin(angleRad)).toFloat()
                        ),
                        strokeWidth = if (isCompact) 2.dp.toPx() else 2.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            if (variant == VolumeKnobVariant.COMPACT) {
                Icon(
                    imageVector = if (isMuted || clampedVolume <= 0.005f) {
                        Icons.AutoMirrored.Outlined.VolumeOff
                    } else {
                        Icons.AutoMirrored.Outlined.VolumeUp
                    },
                    contentDescription = null,
                    tint = if (isMuted) MaterialTheme.colorScheme.error else semanticColors.primaryIcon,
                    modifier = Modifier.size(14.dp)
                )
            } else {
                Text(
                    text = if (isMuted) "MUTE" else "$volumePct%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }

    if (variant == VolumeKnobVariant.COMPACT) {
        dialCanvas(modifier)
    } else {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            dialCanvas(Modifier)
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "OUTPUT VOLUME",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (isMuted) "Muted · Saved $volumePct%" else "$volumePct% Gain",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleMute()
                            },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isMuted) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                        },
                        contentColor = if (isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isMuted) "Unmute" else "Mute",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Text(
                        text = "Drag dial · 2x tap mute",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
