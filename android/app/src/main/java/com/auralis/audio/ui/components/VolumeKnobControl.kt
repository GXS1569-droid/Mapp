package com.auralis.audio.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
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
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

enum class VolumeKnobVariant {
    /**
     * Compact 48dp touch-target rotary dial designed for [MiniPlayerBar].
     * Rotate clockwise/counterclockwise around center to adjust gain; tap to toggle mute.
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
 * (`0f..1f` + remembered mute state) via genuine circular angular tracking around center.
 */
@Composable
fun RotaryVolumeKnob(
    volume: Float,
    isMuted: Boolean,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier,
    variant: VolumeKnobVariant = VolumeKnobVariant.EXPANDED,
    knobSize: Dp = if (variant == VolumeKnobVariant.COMPACT) 48.dp else 94.dp,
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
        UiKnobStyle.GLASS -> MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
        UiKnobStyle.MINIMAL -> MaterialTheme.colorScheme.background
        UiKnobStyle.LIQUID -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val pointerColor = when {
        isMuted -> MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
        knobStyle == UiKnobStyle.NEON_GLOW || isDragging -> semanticColors.primaryAccent
        else -> MaterialTheme.colorScheme.onSurface
    }
    val dialEdgeColor = MaterialTheme.colorScheme.background

    val stateLabel = if (isMuted) "Muted ($volumePct% saved)" else "$volumePct%"
    val sweepRad = 270.0 * PI / 180.0

    val dialCanvas: @Composable (Modifier) -> Unit = { canvasMod ->
        Box(
            modifier = canvasMod
                .size(knobSize)
                .semantics(mergeDescendants = true) {
                    contentDescription = "Output volume control"
                    stateDescription = stateLabel
                    progressBarRangeInfo = ProgressBarRangeInfo(clampedVolume, 0f..1f)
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
                    val dragStartThresholdPx = (viewConfiguration.touchSlop * 0.45f).coerceAtLeast(3.dp.toPx())
                    val minDimPx = minOf(size.width, size.height).toFloat().coerceAtLeast(1f)
                    val deadZonePx = minOf(7.dp.toPx(), minDimPx * 0.14f)
                    val centerX = size.width / 2f
                    val centerY = size.height / 2f

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val pointerId = down.id
                        val downPos = down.position
                        var hasStartedDrag = false
                        var workingFraction = latestVolume
                        var unmutedDuringGesture = !latestMuted
                        var hasAngleAnchor = false
                        var prevAngleRad = 0.0

                        val downDx = downPos.x - centerX
                        val downDy = downPos.y - centerY
                        if (hypot(downDx, downDy) >= deadZonePx) {
                            prevAngleRad = atan2(downDy.toDouble(), downDx.toDouble())
                            hasAngleAnchor = true
                        }
                        lastHapticBucket = (workingFraction * 10f).roundToInt()

                        isDragging = true
                        latestOnDragChanged(true)
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                if (!change.pressed || change.changedToUpIgnoreConsumed()) {
                                    break
                                }

                                val pos = change.position
                                if (!hasStartedDrag) {
                                    if (hypot(pos.x - downPos.x, pos.y - downPos.y) < dragStartThresholdPx) {
                                        continue
                                    }
                                    hasStartedDrag = true
                                }

                                change.consume()

                                val dx = pos.x - centerX
                                val dy = pos.y - centerY
                                val distFromCenter = hypot(dx, dy)
                                if (distFromCenter < deadZonePx) {
                                    hasAngleAnchor = false
                                    continue
                                }

                                val currentAngleRad = atan2(dy.toDouble(), dx.toDouble())
                                if (!hasAngleAnchor) {
                                    prevAngleRad = currentAngleRad
                                    hasAngleAnchor = true
                                    continue
                                }

                                var deltaRad = currentAngleRad - prevAngleRad
                                while (deltaRad > PI) deltaRad -= 2.0 * PI
                                while (deltaRad < -PI) deltaRad += 2.0 * PI
                                prevAngleRad = currentAngleRad

                                // Guard against instantaneous flips across dead center
                                if (abs(deltaRad) > PI * 0.65) {
                                    continue
                                }

                                val deltaFraction = (deltaRad / sweepRad).toFloat()
                                val nextValue = (workingFraction + deltaFraction).coerceIn(0f, 1f)
                                workingFraction = nextValue

                                val bucket = (nextValue * 10f).roundToInt()
                                if (bucket != lastHapticBucket && (bucket == 0 || bucket == 5 || bucket == 10)) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                lastHapticBucket = bucket

                                if (!unmutedDuringGesture && nextValue > 0.01f) {
                                    unmutedDuringGesture = true
                                    latestOnToggleMute()
                                }
                                latestOnVolumeChange(nextValue)
                            }
                        } finally {
                            isDragging = false
                            latestOnDragChanged(false)
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val isCompact = variant == VolumeKnobVariant.COMPACT
                val strokePx = when {
                    isCompact -> 3.dp.toPx()
                    knobStyle == UiKnobStyle.MINIMAL -> 2.4.dp.toPx()
                    knobStyle == UiKnobStyle.LIQUID -> 5.5.dp.toPx()
                    else -> 4.4.dp.toPx()
                }
                val outerPad = if (isCompact) 4.5.dp.toPx() else 6.dp.toPx()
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
                    val tickInnerR = outerR - 4.dp.toPx()
                    for (t in 0..12) {
                        val frac = t / 12f
                        val deg = startAngle + totalSweep * frac
                        val rad = deg * PI / 180.0
                        val isMajor = t == 0 || t == 6 || t == 12
                        val tickColor = if (frac <= displayedFraction + 0.01f && !isMuted) {
                            activeArcColor.copy(alpha = if (isMajor) 0.92f else 0.55f)
                        } else {
                            trackColor.copy(alpha = if (isMajor) 0.9f else 0.4f)
                        }
                        drawLine(
                            color = tickColor,
                            start = Offset(
                                center.x + (tickInnerR * cos(rad)).toFloat(),
                                center.y + (tickInnerR * sin(rad)).toFloat()
                            ),
                            end = Offset(
                                center.x + (outerR * cos(rad)).toFloat(),
                                center.y + (outerR * sin(rad)).toFloat()
                            ),
                            strokeWidth = if (isMajor) 1.7.dp.toPx() else 1.dp.toPx(),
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
                            color = activeArcColor.copy(alpha = if (isDragging) 0.34f else 0.24f),
                            startAngle = startAngle,
                            sweepAngle = activeSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx * 2.2f, cap = StrokeCap.Round)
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
                val innerRadius = (arcSpan / 2f) - strokePx * if (isCompact) 1.3f else 1.55f
                if (innerRadius > 4f) {
                    if (isDragging) {
                        drawCircle(
                            color = activeArcColor.copy(alpha = 0.14f),
                            radius = innerRadius + 3.5.dp.toPx(),
                            center = center
                        )
                    }
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                dialSurfaceColor.copy(alpha = 0.96f),
                                dialEdgeColor.copy(alpha = 0.88f)
                            ),
                            center = Offset(center.x - innerRadius * 0.22f, center.y - innerRadius * 0.22f),
                            radius = innerRadius * 1.45f
                        ),
                        radius = innerRadius,
                        center = center
                    )
                    drawCircle(
                        color = when {
                            isDragging -> activeArcColor.copy(alpha = 0.92f)
                            knobStyle == UiKnobStyle.GLASS -> Color.White.copy(alpha = 0.24f)
                            knobStyle == UiKnobStyle.NEON_GLOW -> activeArcColor.copy(alpha = 0.52f)
                            else -> trackColor.copy(alpha = 0.72f)
                        },
                        radius = innerRadius,
                        center = center,
                        style = Stroke(width = if (isDragging) 1.6.dp.toPx() else 1.dp.toPx())
                    )

                    // Pointer needle
                    val angleRad = (startAngle + totalSweep * displayedFraction.coerceIn(0f, 1f)) * PI / 180.0
                    val startRatio = if (isCompact) 0.44f else 0.56f
                    val endRatio = if (isCompact) 0.88f else 0.88f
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
                        strokeWidth = if (isCompact) 2.1.dp.toPx() else 2.6.dp.toPx(),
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
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum"
                    ),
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
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            dialCanvas(Modifier)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "OUTPUT VOLUME",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = semanticColors.secondaryText
                )
                Text(
                    text = if (isMuted) "Muted · Saved $volumePct%" else "$volumePct% Output",
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    fontWeight = FontWeight.SemiBold,
                    color = if (isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(role = Role.Button) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleMute()
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isMuted) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
                        } else {
                            semanticColors.primaryAccent.copy(alpha = 0.12f)
                        },
                        contentColor = if (isMuted) MaterialTheme.colorScheme.error else semanticColors.primaryAccent,
                        border = BorderStroke(
                            1.dp,
                            if (isMuted) {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                            } else {
                                semanticColors.primaryAccent.copy(alpha = 0.35f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                        text = "Rotate dial",
                        style = MaterialTheme.typography.labelSmall,
                        color = semanticColors.secondaryText
                    )
                }
            }
        }
    }
}
