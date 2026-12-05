package com.auralis.audio.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.UiEqSliderStyle
import com.auralis.audio.ui.design.AuralisStyledSurface
import com.auralis.audio.ui.design.LocalAuralisUiConfig
import com.auralis.audio.ui.viewmodel.AuralisMainViewModel
import kotlin.math.abs

object ParametricBandColorPalette {
    val palette = listOf(
        Color(0xFF2BFF7C), // Neon Green
        Color(0xFF38BDF8), // Electric Sky
        Color(0xFFF59E0B), // Studio Amber
        Color(0xFFE879F9), // Prism Magenta
        Color(0xFFA78BFA), // Deep Violet
        Color(0xFFFB7185), // Crimson Coral
        Color(0xFF34D399), // Mint Emerald
        Color(0xFFFACC15)  // Gold Yellow
    )

    fun colorForIndex(index: Int): Color = palette[index.mod(palette.size)]
}

/**
 * Design-system-aware container panel honoring the active [UiConfig] surface opacity, border width,
 * corner radius, and design architecture (Modern Glass, Minimal Fusion, Neon Flow, Liquid UI).
 */
@Composable
fun PowerampHardwarePanel(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
    cornerRadius: Dp = 12.dp,
    contentPadding: Dp = 12.dp,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val uiConfig = LocalAuralisUiConfig.current
    val resolvedRadius = if (cornerRadius == 12.dp) uiConfig.componentStyle.cornerRadiusDp.dp else cornerRadius
    val resolvedPadding = if (contentPadding == 12.dp) uiConfig.componentStyle.cardPaddingDp.dp else contentPadding
    if (containerColor == MaterialTheme.colorScheme.surface) {
        AuralisStyledSurface(
            modifier = modifier,
            highlighted = highlighted,
            cornerRadiusOverride = resolvedRadius,
            contentPadding = resolvedPadding,
            content = content
        )
    } else {
        val bw = uiConfig.componentStyle.borderWidthDp.coerceAtLeast(0f).dp
        val resolvedBorderColor = if (highlighted) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.68f)
        } else {
            borderColor
        }
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(resolvedRadius),
            color = containerColor.copy(alpha = uiConfig.colors.surfaceAlpha),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = if (bw > 0.dp) BorderStroke(bw, resolvedBorderColor) else null
        ) {
            Column(modifier = Modifier.padding(resolvedPadding), content = content)
        }
    }
}

/**
 * Compact monospace tabular spec badge (e.g. "FLAC · 48 kHz", "+3.5 dB", "ON").
 */
@Composable
fun PowerampMetricBadge(
    text: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val uiConfig = LocalAuralisUiConfig.current
    val badgeRadius = when (uiConfig.designSystem) {
        UiDesignSystem.MINIMAL_FUSION -> 2.dp
        UiDesignSystem.LIQUID_UI -> 999.dp
        UiDesignSystem.MODERN_GLASS -> 10.dp
        UiDesignSystem.NEON_FLOW -> 6.dp
    }
    val resolvedFg = if (highlighted) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
    val badgeBorderWidth = uiConfig.componentStyle.borderWidthDp.coerceIn(0.6f, 1.5f).dp
    val badgeBorder = if (uiConfig.designSystem == UiDesignSystem.MODERN_GLASS) {
        BorderStroke(
            badgeBorderWidth,
            Brush.linearGradient(
                colors = if (highlighted) {
                    listOf(
                        accentColor.copy(alpha = 0.82f),
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.52f)
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.20f),
                        accentColor.copy(alpha = 0.26f)
                    )
                }
            )
        )
    } else {
        BorderStroke(
            badgeBorderWidth,
            if (highlighted) {
                accentColor.copy(alpha = if (uiConfig.designSystem == UiDesignSystem.NEON_FLOW) 0.85f else 0.55f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            }
        )
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(badgeRadius),
        color = if (highlighted) {
            accentColor.copy(alpha = if (uiConfig.designSystem == UiDesignSystem.NEON_FLOW) 0.22f else 0.16f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = uiConfig.colors.surfaceAlpha)
        },
        contentColor = resolvedFg,
        border = badgeBorder
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontFeatureSettings = "tnum"
            ),
            fontWeight = FontWeight.SemiBold,
            color = resolvedFg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

/**
 * Enthusiast-grade segmented tab switcher adapting shape and indicator style to the active design system.
 */
@Composable
fun <T> PowerampSegmentedTabs(
    items: List<T>,
    selectedItem: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiConfig = LocalAuralisUiConfig.current
    val semanticColors = com.auralis.audio.ui.design.LocalAuralisSemanticColors.current
    val outerRadius = when (uiConfig.designSystem) {
        UiDesignSystem.MINIMAL_FUSION -> 3.dp
        UiDesignSystem.LIQUID_UI -> 22.dp
        else -> (uiConfig.componentStyle.cornerRadiusDp * 0.72f).coerceIn(6f, 18f).dp
    }
    val innerRadius = (outerRadius.value - 3f).coerceAtLeast(2f).dp
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(outerRadius),
        color = MaterialTheme.colorScheme.background.copy(alpha = uiConfig.colors.surfaceAlpha),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = uiConfig.componentStyle.borderWidthDp.coerceIn(0.6f, 1.5f).dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items.forEach { item ->
                val isSelected = item == selectedItem
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(innerRadius))
                        .background(
                            if (isSelected) {
                                semanticColors.selectedState.copy(
                                    alpha = if (uiConfig.designSystem == UiDesignSystem.NEON_FLOW) 0.22f else 0.16f
                                )
                            } else {
                                Color.Transparent
                            }
                        )
                        .clickable { onSelect(item) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelFor(item),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) semanticColors.selectedState else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Precision vertical hardware fader for graphic EQ & Preamp sliders with strict initial-touch
 * pointer locking, continuous zero-lag finger tracking, active-band highlight, and double-tap reset.
 */
@Composable
fun PowerampVerticalEqSlider(
    topLabel: String,
    bottomLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    defaultValue: Float = 0f,
    trackHeight: Dp = 196.dp,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    onInteractiveDragChanged: (Boolean) -> Unit = {},
    columnWidth: Dp = 42.dp
) {
    val uiConfig = LocalAuralisUiConfig.current
    val sliderStyle = uiConfig.componentStyle.eqSliderStyle
    val showNumeric = uiConfig.componentStyle.showNumericEqValues
    val haptic = LocalHapticFeedback.current

    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnDragChanged by rememberUpdatedState(onInteractiveDragChanged)

    var isLockedTouch by remember { mutableStateOf(false) }

    val trackBg = MaterialTheme.colorScheme.background
    val railOutline = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
    val zeroTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val activeFill = if (enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val knobSurface = if (enabled) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceVariant
    val knobRim = if (enabled) accentColor else MaterialTheme.colorScheme.outline

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.01f)
    val normalized = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val zeroNorm = ((0f - valueRange.start) / span).coerceIn(0f, 1f)

    val columnBg = if (isLockedTouch && enabled) {
        accentColor.copy(alpha = 0.11f)
    } else {
        Color.Transparent
    }
    val columnBorder = if (isLockedTouch && enabled) {
        accentColor.copy(alpha = 0.42f)
    } else {
        Color.Transparent
    }

    Column(
        modifier = modifier
            .width(columnWidth)
            .clip(RoundedCornerShape(10.dp))
            .background(columnBg)
            .border(1.dp, columnBorder, RoundedCornerShape(10.dp))
            .padding(vertical = 4.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "$bottomLabel band fader"
                stateDescription = topLabel
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = value.coerceIn(valueRange.start, valueRange.endInclusive),
                    range = valueRange
                )
                setProgress { target ->
                    if (!currentEnabled) return@setProgress false
                    currentOnChange(target.coerceIn(valueRange.start, valueRange.endInclusive))
                    true
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (showNumeric) {
            Text(
                text = topLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontFeatureSettings = "tnum"
                ),
                fontWeight = if (isLockedTouch) FontWeight.Bold else FontWeight.SemiBold,
                color = when {
                    isLockedTouch && enabled -> accentColor
                    enabled && abs(value) > 0.1f -> accentColor
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackHeight)
                .pointerInput(valueRange, enabled) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (currentEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnChange(defaultValue.coerceIn(valueRange.start, valueRange.endInclusive))
                            }
                        }
                    )
                }
                .pointerInput(valueRange, enabled) {
                    val padYPx = 10.dp.toPx()
                    val usableHPx = (size.height - padYPx * 2f).coerceAtLeast(1f)
                    val dragStartThresholdPx = 2.5.dp.toPx()
                    val clampedDefault = defaultValue.coerceIn(valueRange.start, valueRange.endInclusive)

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!currentEnabled) return@awaitEachGesture

                        val lockedPointerId = down.id
                        val downY = down.position.y
                        var prevY = downY
                        var workingValue = currentValue.coerceIn(valueRange.start, valueRange.endInclusive)
                        var prevEmittedValue = workingValue
                        var hasStartedDrag = false

                        isLockedTouch = true
                        currentOnDragChanged(true)
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == lockedPointerId } ?: break
                                if (!change.pressed || change.changedToUpIgnoreConsumed()) {
                                    break
                                }
                                val currentY = change.position.y
                                if (!hasStartedDrag) {
                                    if (abs(currentY - downY) < dragStartThresholdPx) {
                                        continue
                                    }
                                    hasStartedDrag = true
                                }

                                // Lock full pointer stream (x & y) to prevent pager/scroll/neighbor bleed
                                change.consume()

                                val dy = currentY - prevY
                                prevY = currentY
                                val deltaValue = (-dy / usableHPx) * (valueRange.endInclusive - valueRange.start)
                                val nextValue = (workingValue + deltaValue).coerceIn(
                                    valueRange.start,
                                    valueRange.endInclusive
                                )
                                workingValue = nextValue

                                if ((prevEmittedValue < clampedDefault && nextValue >= clampedDefault) ||
                                    (prevEmittedValue > clampedDefault && nextValue <= clampedDefault)
                                ) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                prevEmittedValue = nextValue
                                currentOnChange(nextValue)
                            }
                        } finally {
                            isLockedTouch = false
                            currentOnDragChanged(false)
                        }
                    }
                }
        ) {
            val padY = 10.dp.toPx()
            val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
            val centerX = size.width / 2f
            val slotW = when (sliderStyle) {
                UiEqSliderStyle.MINIMAL_LINE -> 2.dp.toPx()
                UiEqSliderStyle.LIQUID_CAPSULE -> 8.dp.toPx()
                UiEqSliderStyle.NEON_BAR -> 5.5.dp.toPx()
                UiEqSliderStyle.HARDWARE_RAIL -> 5.dp.toPx()
            }

            // Side scale ticks (hidden on minimal hairline)
            if (sliderStyle != UiEqSliderStyle.MINIMAL_LINE) {
                val tickCount = 6
                for (i in 0..tickCount) {
                    val ty = padY + usableH * (i / tickCount.toFloat())
                    val isCenter = i == tickCount / 2
                    val tickHalfLen = if (isCenter) 11.dp.toPx() else 7.dp.toPx()
                    drawLine(
                        color = if (isCenter) zeroTickColor else railOutline.copy(alpha = 0.45f),
                        start = Offset(centerX - tickHalfLen, ty),
                        end = Offset(centerX + tickHalfLen, ty),
                        strokeWidth = if (isCenter) 1.4.dp.toPx() else 1.dp.toPx()
                    )
                }
            }

            // Recessed track slot
            drawRoundRect(
                color = trackBg,
                topLeft = Offset(centerX - slotW / 2f, padY),
                size = Size(slotW, usableH),
                cornerRadius = CornerRadius(slotW / 2f, slotW / 2f)
            )

            // Bipolar active fill from 0 dB center notch
            val thumbY = padY + (1f - normalized) * usableH
            val zeroY = padY + (1f - zeroNorm) * usableH
            val topFillY = minOf(thumbY, zeroY)
            val fillH = abs(thumbY - zeroY)
            if (fillH > 0.5f) {
                if (sliderStyle == UiEqSliderStyle.NEON_BAR || isLockedTouch) {
                    drawRoundRect(
                        color = activeFill.copy(alpha = if (isLockedTouch) 0.3f else 0.25f),
                        topLeft = Offset(centerX - slotW, topFillY),
                        size = Size(slotW * 2f, fillH),
                        cornerRadius = CornerRadius(slotW, slotW)
                    )
                }
                drawRoundRect(
                    color = activeFill.copy(alpha = if (sliderStyle == UiEqSliderStyle.NEON_BAR || isLockedTouch) 0.98f else 0.85f),
                    topLeft = Offset(centerX - slotW / 2f, topFillY),
                    size = Size(slotW, fillH),
                    cornerRadius = CornerRadius(slotW / 2f, slotW / 2f)
                )
            }

            // Thumb cap style
            when (sliderStyle) {
                UiEqSliderStyle.MINIMAL_LINE -> {
                    if (isLockedTouch) {
                        drawCircle(
                            color = activeFill.copy(alpha = 0.22f),
                            radius = 11.dp.toPx(),
                            center = Offset(centerX, thumbY)
                        )
                    }
                    drawLine(
                        color = activeFill,
                        start = Offset(centerX - 8.dp.toPx(), thumbY),
                        end = Offset(centerX + 8.dp.toPx(), thumbY),
                        strokeWidth = if (isLockedTouch) 3.dp.toPx() else 2.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                UiEqSliderStyle.LIQUID_CAPSULE -> {
                    val pillW = if (isLockedTouch) 20.dp.toPx() else 18.dp.toPx()
                    val pillH = if (isLockedTouch) 13.dp.toPx() else 12.dp.toPx()
                    drawRoundRect(
                        color = activeFill.copy(alpha = if (isLockedTouch) 0.36f else 0.26f),
                        topLeft = Offset(centerX - pillW / 2f - 2.dp.toPx(), thumbY - pillH / 2f - 2.dp.toPx()),
                        size = Size(pillW + 4.dp.toPx(), pillH + 4.dp.toPx()),
                        cornerRadius = CornerRadius(pillH, pillH)
                    )
                    drawRoundRect(
                        color = knobSurface,
                        topLeft = Offset(centerX - pillW / 2f, thumbY - pillH / 2f),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
                    )
                    drawRoundRect(
                        color = activeFill,
                        topLeft = Offset(centerX - pillW / 2f, thumbY - pillH / 2f),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = if (isLockedTouch) 2.dp.toPx() else 1.6.dp.toPx())
                    )
                }
                UiEqSliderStyle.NEON_BAR, UiEqSliderStyle.HARDWARE_RAIL -> {
                    val thumbRadius = if (isLockedTouch) 9.5.dp.toPx() else 8.5.dp.toPx()
                    drawCircle(
                        color = activeFill.copy(
                            alpha = when {
                                isLockedTouch -> 0.42f
                                sliderStyle == UiEqSliderStyle.NEON_BAR -> 0.34f
                                else -> 0.22f
                            }
                        ),
                        radius = thumbRadius + if (isLockedTouch) 4.5.dp.toPx() else 3.dp.toPx(),
                        center = Offset(centerX, thumbY)
                    )
                    drawCircle(
                        color = knobSurface,
                        radius = thumbRadius,
                        center = Offset(centerX, thumbY)
                    )
                    drawCircle(
                        color = knobRim,
                        radius = thumbRadius,
                        center = Offset(centerX, thumbY),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = if (isLockedTouch) 2.2.dp.toPx() else 1.8.dp.toPx())
                    )
                    drawLine(
                        color = activeFill,
                        start = Offset(centerX - 4.dp.toPx(), thumbY),
                        end = Offset(centerX + 4.dp.toPx(), thumbY),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = bottomLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isLockedTouch) FontWeight.Bold else FontWeight.Medium,
            color = if (isLockedTouch && enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Isolated real-time 32-band FFT spectrum analyzer bar connected directly to the ViewModel's
 * post-DSP audio spectrum tap. Registers & unregisters its active consumer token automatically so
 * parent screens never recompose at 28 Hz.
 */
@Composable
fun LiveSpectrumAnalyzerBar(
    viewModel: AuralisMainViewModel,
    consumerToken: String,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    secondaryColor: Color = MaterialTheme.colorScheme.secondary
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(viewModel, consumerToken, lifecycleOwner) {
        val syncActive = {
            val resumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            viewModel.setSpectrumConsumerActive(consumerToken, resumed)
        }
        syncActive()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.setSpectrumConsumerActive(consumerToken, true)
                Lifecycle.Event.ON_PAUSE -> viewModel.setSpectrumConsumerActive(consumerToken, false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setSpectrumConsumerActive(consumerToken, false)
        }
    }

    val snapshot by viewModel.liveSpectrum.collectAsStateWithLifecycle()
    SpectrumBarCanvas(
        bands = snapshot.bands,
        modifier = modifier,
        height = height,
        accentColor = accentColor,
        secondaryColor = secondaryColor
    )
}

@Composable
fun SpectrumBarCanvas(
    bands: List<Float>,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    secondaryColor: Color = MaterialTheme.colorScheme.secondary
) {
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    val peakHoldState = remember(bands.size) { FloatArray(bands.size.coerceAtLeast(1)) }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val count = bands.size.coerceAtLeast(1)
        val gap = 2.5.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count.toFloat()).coerceAtLeast(2f)
        val totalBarsW = count * barWidth + (count - 1) * gap
        val startX = ((size.width - totalBarsW) * 0.5f).coerceAtLeast(0f)

        // Subtle baseline
        drawLine(
            color = trackColor,
            start = Offset(0f, size.height - 1f),
            end = Offset(size.width, size.height - 1f),
            strokeWidth = 1.dp.toPx()
        )

        for (i in 0 until count) {
            val level = bands[i].coerceIn(0f, 1f)
            val prevPeak = if (i < peakHoldState.size) peakHoldState[i] else 0f
            val peak = if (level >= prevPeak) level else (prevPeak - 0.025f).coerceAtLeast(0f)
            if (i < peakHoldState.size) peakHoldState[i] = peak

            val x = startX + i * (barWidth + gap)
            val barH = (level * (size.height - 4.dp.toPx())).coerceAtLeast(2.dp.toPx())
            val barTop = size.height - barH

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        secondaryColor.copy(alpha = 0.95f),
                        accentColor.copy(alpha = 0.85f),
                        accentColor.copy(alpha = 0.28f)
                    ),
                    startY = barTop,
                    endY = size.height
                ),
                topLeft = Offset(x, barTop),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )

            if (peak > 0.04f) {
                val peakY = (size.height - peak * (size.height - 4.dp.toPx()) - 2.dp.toPx()).coerceAtLeast(0f)
                drawRect(
                    color = accentColor,
                    topLeft = Offset(x, peakY),
                    size = Size(barWidth, 1.8.dp.toPx())
                )
            }
        }
    }
}

fun audioFormatSpecLabel(track: AudioTrack?): String {
    if (track == null) return "LOCAL AUDIO"
    val parts = mutableListOf<String>()
    val sr = track.sampleRateHz
    if (sr != null && sr > 0) {
        val khz = sr / 1000f
        parts += if (sr % 1000 == 0) "${sr / 1000} kHz" else "%.1f kHz".format(khz)
    }
    val bits = track.bitDepth
    if (bits != null && bits > 0) {
        parts += "${bits}-bit"
    }
    parts += when (track.channelCount) {
        1 -> "MONO"
        2 -> "STEREO"
        else -> "${track.channelCount}CH"
    }
    return parts.joinToString(" · ")
}
