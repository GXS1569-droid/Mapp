package com.auralis.audio.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.UiKnobStyle
import com.auralis.audio.dsp.EqResponseAnalyzer
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin

/**
 * Precision rotary control knob driven by genuine circular angular rotation around the dial center
 * (clockwise increases, counterclockwise decreases) and double-tap reset to [defaultValue].
 */
@Composable
fun RotaryKnob(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    defaultValue: Float,
    formattedValue: String,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 68.dp,
    logarithmic: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onInteractiveDragChanged: (Boolean) -> Unit = {}
) {
    val uiConfig = LocalAuralisUiConfig.current
    val knobStyle = uiConfig.componentStyle.knobStyle
    val haptic = LocalHapticFeedback.current
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentOnDragChanged by rememberUpdatedState(onInteractiveDragChanged)

    var isDragging by remember { mutableStateOf(false) }

    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val dialSurfaceColor = when (knobStyle) {
        UiKnobStyle.GLASS -> MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
        UiKnobStyle.MINIMAL -> MaterialTheme.colorScheme.background
        UiKnobStyle.LIQUID -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val centerMarkerColor = when {
        isDragging -> accentColor
        knobStyle == UiKnobStyle.NEON_GLOW -> accentColor
        else -> MaterialTheme.colorScheme.onSurface
    }

    val normalized = valueToNormalized(value, valueRange, logarithmic)
    val defaultNormalized = valueToNormalized(defaultValue, valueRange, logarithmic)
    val sweepRad = 270.0 * PI / 180.0

    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = label
            stateDescription = formattedValue
            progressBarRangeInfo = ProgressBarRangeInfo(
                current = value.coerceIn(valueRange.start, valueRange.endInclusive),
                range = valueRange
            )
            setProgress { target ->
                currentOnChange(target.coerceIn(valueRange.start, valueRange.endInclusive))
                true
            }
        },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(
            modifier = Modifier
                .size(size)
                .pointerInput(valueRange, logarithmic) {
                    detectTapGestures(
                        onDoubleTap = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            currentOnChange(defaultValue.coerceIn(valueRange.start, valueRange.endInclusive))
                        }
                    )
                }
                .pointerInput(valueRange, logarithmic) {
                    val dragStartThresholdPx = (viewConfiguration.touchSlop * 0.45f).coerceAtLeast(3.dp.toPx())
                    val minDimPx = minOf(this.size.width, this.size.height).toFloat().coerceAtLeast(1f)
                    val deadZonePx = minOf(6.dp.toPx(), minDimPx * 0.14f)
                    val centerX = this.size.width / 2f
                    val centerY = this.size.height / 2f

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val pointerId = down.id
                        val downPos = down.position
                        var hasStartedDrag = false
                        var workingNorm = valueToNormalized(currentValue, valueRange, logarithmic)
                        var prevEmittedNorm = workingNorm
                        var hasAngleAnchor = false
                        var prevAngleRad = 0.0

                        val downDx = downPos.x - centerX
                        val downDy = downPos.y - centerY
                        if (hypot(downDx, downDy) >= deadZonePx) {
                            prevAngleRad = atan2(downDy.toDouble(), downDx.toDouble())
                            hasAngleAnchor = true
                        }

                        isDragging = true
                        currentOnDragChanged(true)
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

                                // Reject impossible cross-center flips
                                if (abs(deltaRad) > PI * 0.65) {
                                    continue
                                }

                                val nextNorm = (workingNorm + (deltaRad / sweepRad).toFloat()).coerceIn(0f, 1f)
                                if ((prevEmittedNorm < defaultNormalized && nextNorm >= defaultNormalized) ||
                                    (prevEmittedNorm > defaultNormalized && nextNorm <= defaultNormalized)
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                workingNorm = nextNorm
                                prevEmittedNorm = nextNorm
                                currentOnChange(normalizedToValue(nextNorm, valueRange, logarithmic))
                            }
                        } finally {
                            isDragging = false
                            currentOnDragChanged(false)
                        }
                    }
                }
        ) {
            val strokePx = when (knobStyle) {
                UiKnobStyle.MINIMAL -> 2.2.dp.toPx()
                UiKnobStyle.LIQUID -> 5.5.dp.toPx()
                else -> 4.dp.toPx()
            }
            val tickMargin = if (knobStyle == UiKnobStyle.MINIMAL) 2.5.dp.toPx() else 4.5.dp.toPx()
            val arcSize = Size(
                (this.size.width - (strokePx + tickMargin) * 2f).coerceAtLeast(4f),
                (this.size.height - (strokePx + tickMargin) * 2f).coerceAtLeast(4f)
            )
            val topLeft = Offset(strokePx + tickMargin, strokePx + tickMargin)
            val startAngle = 135f
            val totalSweep = 270f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)

            // Outer radial scale ticks (omitted in Minimal style)
            if (knobStyle != UiKnobStyle.MINIMAL) {
                val outerR = this.size.minDimension / 2f
                val tickInnerR = outerR - 3.dp.toPx()
                for (t in 0..10) {
                    val deg = startAngle + totalSweep * (t / 10f)
                    val rad = deg * PI / 180.0
                    drawLine(
                        color = trackColor.copy(alpha = if (t == 0 || t == 5 || t == 10) 0.85f else 0.45f),
                        start = Offset(
                            center.x + (tickInnerR * cos(rad)).toFloat(),
                            center.y + (tickInnerR * sin(rad)).toFloat()
                        ),
                        end = Offset(
                            center.x + (outerR * cos(rad)).toFloat(),
                            center.y + (outerR * sin(rad)).toFloat()
                        ),
                        strokeWidth = if (t == 0 || t == 5 || t == 10) 1.5.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Background arc
            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Active value arc (bipolar if range spans negative and positive)
            val isBipolar = valueRange.start < 0f && valueRange.endInclusive > 0f
            val arcStart = if (isBipolar) {
                val zeroNorm = valueToNormalized(0f, valueRange, false)
                startAngle + totalSweep * zeroNorm
            } else {
                startAngle
            }
            val arcSweep = if (isBipolar) {
                val zeroNorm = valueToNormalized(0f, valueRange, false)
                (normalized - zeroNorm) * totalSweep
            } else {
                totalSweep * normalized
            }

            if (knobStyle == UiKnobStyle.NEON_GLOW || isDragging) {
                drawArc(
                    color = accentColor.copy(alpha = if (isDragging) 0.34f else 0.28f),
                    startAngle = arcStart,
                    sweepAngle = arcSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx * 2.1f, cap = StrokeCap.Round)
                )
            }
            drawArc(
                color = accentColor,
                startAngle = arcStart,
                sweepAngle = arcSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Inner dial body
            val innerRadius = ((this.size.minDimension / 2f) - tickMargin - strokePx * 2.1f).coerceAtLeast(4f)
            if (isDragging) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.14f),
                    radius = innerRadius + 3.dp.toPx(),
                    center = center
                )
            }
            drawCircle(
                color = dialSurfaceColor,
                radius = innerRadius,
                center = center
            )
            drawCircle(
                color = when {
                    isDragging -> accentColor.copy(alpha = 0.92f)
                    knobStyle == UiKnobStyle.GLASS -> Color.White.copy(alpha = 0.22f)
                    knobStyle == UiKnobStyle.NEON_GLOW -> accentColor.copy(alpha = 0.48f)
                    else -> trackColor.copy(alpha = 0.72f)
                },
                radius = innerRadius,
                center = center,
                style = Stroke(width = if (isDragging) 1.5.dp.toPx() else 1.dp.toPx())
            )

            // Pointer line
            val angleRad = ((startAngle + totalSweep * normalized) * PI / 180.0)
            val pointerStart = Offset(
                center.x + (innerRadius * 0.28f * cos(angleRad)).toFloat(),
                center.y + (innerRadius * 0.28f * sin(angleRad)).toFloat()
            )
            val pointerEnd = Offset(
                center.x + (innerRadius * 0.85f * cos(angleRad)).toFloat(),
                center.y + (innerRadius * 0.85f * sin(angleRad)).toFloat()
            )
            drawLine(
                color = centerMarkerColor,
                start = pointerStart,
                end = pointerEnd,
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = if (isDragging) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = formattedValue,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            ),
            fontWeight = FontWeight.SemiBold,
            color = if (isDragging) accentColor else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Responsive multi-dial row that adapts dial sizes cleanly to available container width,
 * keeps 2 or 3 dials evenly balanced with centered labels, and wraps cleanly on narrow viewports.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResponsiveRotaryKnobRow(
    dialCount: Int,
    modifier: Modifier = Modifier,
    preferredSize: Dp = 68.dp,
    narrowWrapThresholdDp: Dp = 276.dp,
    content: @Composable (itemModifier: Modifier, adaptiveSize: Dp) -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val count = dialCount.coerceAtLeast(1)
        val gap = if (maxWidth < 320.dp) 6.dp else 10.dp
        val wrapRows = count > 2 && maxWidth < narrowWrapThresholdDp
        val columns = if (wrapRows) 2 else count
        val slotWidth = ((maxWidth - gap * (columns - 1)) / columns).coerceAtLeast(72.dp)
        val adaptiveSize = minOf(preferredSize, (slotWidth - 8.dp).coerceAtLeast(52.dp))
        val itemModifier = Modifier.width(slotWidth)

        if (wrapRows) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                maxItemsInEachRow = 2
            ) {
                content(itemModifier, adaptiveSize)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.Top
            ) {
                content(itemModifier, adaptiveSize)
            }
        }
    }
}

private fun valueToNormalized(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    logarithmic: Boolean
): Float {
    val clamped = value.coerceIn(range.start, range.endInclusive)
    if (!logarithmic || range.start <= 0f) {
        val span = range.endInclusive - range.start
        return if (span <= 0f) 0f else (clamped - range.start) / span
    }
    val minLog = ln(range.start.toDouble())
    val maxLog = ln(range.endInclusive.toDouble())
    return ((ln(clamped.toDouble()) - minLog) / (maxLog - minLog)).toFloat().coerceIn(0f, 1f)
}

private fun normalizedToValue(
    normalized: Float,
    range: ClosedFloatingPointRange<Float>,
    logarithmic: Boolean
): Float {
    val n = normalized.coerceIn(0f, 1f)
    if (!logarithmic || range.start <= 0f) {
        return range.start + (range.endInclusive - range.start) * n
    }
    val minLog = ln(range.start.toDouble())
    val maxLog = ln(range.endInclusive.toDouble())
    return exp(minLog + n * (maxLog - minLog)).toFloat()
}

/**
 * Interactive logarithmic 20 Hz - 20 kHz EQ frequency-response graph.
 * Renders real biquad transfer-function curves for Left, Right, and selected Parametric band,
 * and allows direct touch-drag editing of Parametric band frequency & gain.
 */
@Composable
fun InteractiveEqFrequencyGraph(
    equalizerState: EqualizerState,
    onSelectParametricBand: (String) -> Unit,
    onMoveParametricBand: (bandId: String, frequencyHz: Float, gainDb: Float) -> Unit,
    modifier: Modifier = Modifier,
    onInteractiveDragChanged: (Boolean) -> Unit = {}
) {
    val latestState by rememberUpdatedState(equalizerState)
    val latestSelect by rememberUpdatedState(onSelectParametricBand)
    val latestMove by rememberUpdatedState(onMoveParametricBand)
    val latestDragChanged by rememberUpdatedState(onInteractiveDragChanged)

    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
    val zeroLineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)
    val primaryCurveColor = MaterialTheme.colorScheme.primary
    val rightCurveColor = MaterialTheme.colorScheme.secondary
    val selectedBandFill = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    val surfaceBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)

    val points = remember(equalizerState) {
        EqResponseAnalyzer.computeResponseCurve(equalizerState, pointCount = 96)
    }
    val rangeDb = equalizerState.gainRangeDb

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .pointerInput(equalizerState.topology, equalizerState.gainRangeDb) {
                    detectTapGestures { offset ->
                        if (latestState.topology != EqualizerTopology.PARAMETRIC) return@detectTapGestures
                        val hit = findNearestBand(
                            offset = offset,
                            width = size.width.toFloat(),
                            height = size.height.toFloat(),
                            state = latestState
                        )
                        if (hit != null) {
                            latestSelect(hit.id)
                        }
                    }
                }
                .pointerInput(equalizerState.topology, equalizerState.gainRangeDb) {
                    val dragThresholdPx = (viewConfiguration.touchSlop * 0.45f).coerceAtLeast(3.dp.toPx())
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (latestState.topology != EqualizerTopology.PARAMETRIC) return@awaitEachGesture
                        val pointerId = down.id
                        val downPos = down.position
                        var hasStartedDrag = false
                        val activeBandId = findNearestBand(
                            offset = downPos,
                            width = size.width.toFloat(),
                            height = size.height.toFloat(),
                            state = latestState
                        )?.id ?: latestState.selectedParametricBandId

                        latestDragChanged(true)
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                if (!change.pressed || change.changedToUpIgnoreConsumed()) {
                                    break
                                }
                                if (!hasStartedDrag) {
                                    if (hypot(change.position.x - downPos.x, change.position.y - downPos.y) < dragThresholdPx) {
                                        continue
                                    }
                                    hasStartedDrag = true
                                    activeBandId?.let(latestSelect)
                                }
                                val id = activeBandId ?: break
                                change.consume()
                                val freq = xToFreq(change.position.x, size.width.toFloat())
                                val gain = yToGain(change.position.y, size.height.toFloat(), latestState.gainRangeDb)
                                latestMove(id, freq, gain)
                            }
                        } finally {
                            latestDragChanged(false)
                        }
                    }
                }
        ) {
            val w = size.width
            val h = size.height
            drawRect(color = surfaceBg)

            // Logarithmic vertical frequency grid lines
            val freqMarkers = listOf(20f, 50f, 100f, 200f, 500f, 1000f, 2000f, 5000f, 10000f, 20000f)
            freqMarkers.forEach { f ->
                val x = freqToX(f, w)
                drawLine(
                    color = gridColor,
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Horizontal dB grid lines
            val dbSteps = listOf(-rangeDb, -rangeDb / 2f, 0f, rangeDb / 2f, rangeDb)
            dbSteps.forEach { db ->
                val y = gainToY(db, h, rangeDb)
                drawLine(
                    color = if (db == 0f) zeroLineColor else gridColor,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = if (db == 0f) 1.5.dp.toPx() else 1.dp.toPx()
                )
            }

            if (points.isEmpty()) return@Canvas

            // Selected parametric band bell fill
            if (equalizerState.enabled && equalizerState.topology == EqualizerTopology.PARAMETRIC) {
                val bandPath = Path()
                val zeroY = gainToY(0f, h, rangeDb)
                points.forEachIndexed { idx, pt ->
                    val x = freqToX(pt.frequencyHz, w)
                    val y = gainToY(pt.selectedBandGainDb, h, rangeDb)
                    if (idx == 0) {
                        bandPath.moveTo(x, zeroY)
                        bandPath.lineTo(x, y)
                    } else {
                        bandPath.lineTo(x, y)
                    }
                }
                bandPath.lineTo(w, zeroY)
                bandPath.close()
                drawPath(path = bandPath, color = selectedBandFill)
            }

            // Left / Stereo response curve
            val leftPath = Path()
            val fillPath = Path()
            val zeroY = gainToY(0f, h, rangeDb)
            points.forEachIndexed { idx, pt ->
                val x = freqToX(pt.frequencyHz, w)
                val y = gainToY(pt.leftGainDb, h, rangeDb)
                if (idx == 0) {
                    leftPath.moveTo(x, y)
                    fillPath.moveTo(x, zeroY)
                    fillPath.lineTo(x, y)
                } else {
                    leftPath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(w, zeroY)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        primaryCurveColor.copy(alpha = 0.22f),
                        primaryCurveColor.copy(alpha = 0.02f)
                    )
                )
            )
            drawPath(
                path = leftPath,
                color = if (equalizerState.enabled) primaryCurveColor else gridColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // Separate Right channel curve when stereo link is off
            if (!equalizerState.stereoLinkEnabled && equalizerState.topology == EqualizerTopology.PARAMETRIC) {
                val rightPath = Path()
                points.forEachIndexed { idx, pt ->
                    val x = freqToX(pt.frequencyHz, w)
                    val y = gainToY(pt.rightGainDb, h, rangeDb)
                    if (idx == 0) rightPath.moveTo(x, y) else rightPath.lineTo(x, y)
                }
                drawPath(
                    path = rightPath,
                    color = if (equalizerState.enabled) rightCurveColor else gridColor,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Draw interactive handles
            if (equalizerState.topology == EqualizerTopology.PARAMETRIC) {
                equalizerState.parametricBands.forEachIndexed { idx, band ->
                    val cx = freqToX(band.frequencyHz, w)
                    val cy = gainToY(band.gainDb, h, rangeDb)
                    val isSelected = band.id == equalizerState.selectedParametricBandId
                    val bandTint = ParametricBandColorPalette.colorForIndex(idx)
                    val nodeColor = when {
                        !band.enabled -> gridColor
                        band.channel == EqChannelAssignment.RIGHT_ONLY -> rightCurveColor
                        else -> bandTint
                    }
                    drawCircle(
                        color = if (isSelected) nodeColor else nodeColor.copy(alpha = 0.78f),
                        radius = if (isSelected) 7.5.dp.toPx() else 5.5.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                    if (isSelected) {
                        drawCircle(
                            color = Color.White,
                            radius = 2.6.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                    }
                }
            } else {
                equalizerState.graphicBands.forEach { band ->
                    val cx = freqToX(band.centerFrequencyHz, w)
                    val cy = gainToY(band.gainDb, h, rangeDb)
                    drawCircle(
                        color = if (band.enabled) {
                            primaryCurveColor.copy(alpha = 0.85f)
                        } else {
                            gridColor
                        },
                        radius = 3.5.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }
            }
        }
    }
}

private fun freqToX(freqHz: Float, width: Float): Float {
    val minLog = ln(20.0)
    val maxLog = ln(20000.0)
    val clamped = freqHz.coerceIn(20f, 20000f).toDouble()
    val norm = ((ln(clamped) - minLog) / (maxLog - minLog)).toFloat()
    return (norm * width).coerceIn(0f, width)
}

private fun xToFreq(x: Float, width: Float): Float {
    val norm = (x / width.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val minLog = ln(20.0)
    val maxLog = ln(20000.0)
    return exp(minLog + norm * (maxLog - minLog)).toFloat()
}

private fun gainToY(gainDb: Float, height: Float, rangeDb: Float): Float {
    val norm = ((rangeDb - gainDb) / (2f * rangeDb)).coerceIn(0f, 1f)
    return norm * height
}

private fun yToGain(y: Float, height: Float, rangeDb: Float): Float {
    val norm = (y / height.coerceAtLeast(1f)).coerceIn(0f, 1f)
    return (rangeDb - norm * 2f * rangeDb).coerceIn(-rangeDb, rangeDb)
}

private fun findNearestBand(
    offset: Offset,
    width: Float,
    height: Float,
    state: EqualizerState
) = state.parametricBands.minByOrNull { band ->
    val dx = freqToX(band.frequencyHz, width) - offset.x
    val dy = gainToY(band.gainDb, height, state.gainRangeDb) - offset.y
    abs(dx) + abs(dy)
}
