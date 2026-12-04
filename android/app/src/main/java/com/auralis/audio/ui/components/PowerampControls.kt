package com.auralis.audio.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.auralis.audio.domain.model.AudioTrack
import com.auralis.audio.ui.viewmodel.AuralisMainViewModel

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
 * High-density obsidian matte hardware module panel matching Poweramp's rack aesthetic.
 */
@Composable
fun PowerampHardwarePanel(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
    cornerRadius: Dp = 12.dp,
    contentPadding: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(contentPadding), content = content)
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
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = if (highlighted) {
            accentColor.copy(alpha = 0.16f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (highlighted) {
                accentColor.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
            }
        )
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (highlighted) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

/**
 * Enthusiast-grade segmented tab switcher with crisp obsidian track and glowing active tab.
 */
@Composable
fun <T> PowerampSegmentedTabs(
    items: List<T>,
    selectedItem: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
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
                        .clip(RoundedCornerShape(7.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                            else Color.Transparent
                        )
                        .clickable { onSelect(item) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelFor(item),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Precision vertical hardware fader modelled after Poweramp's graphic EQ & Preamp sliders.
 * Drag vertically to adjust, double-tap to snap back to [defaultValue].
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
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentEnabled by rememberUpdatedState(enabled)

    val trackBg = MaterialTheme.colorScheme.background
    val railOutline = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
    val zeroTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val activeFill = if (enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    val knobSurface = if (enabled) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceVariant
    val knobRim = if (enabled) accentColor else MaterialTheme.colorScheme.outline

    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.01f)
    val normalized = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val zeroNorm = ((0f - valueRange.start) / span).coerceIn(0f, 1f)

    Column(
        modifier = modifier.width(42.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = topLabel,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (enabled && kotlin.math.abs(value) > 0.1f) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .width(36.dp)
                .height(trackHeight)
                .pointerInput(valueRange, enabled) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (currentEnabled) currentOnChange(defaultValue.coerceIn(valueRange.start, valueRange.endInclusive))
                        }
                    )
                }
                .pointerInput(valueRange, enabled) {
                    detectDragGestures { change, dragAmount ->
                        if (!currentEnabled) return@detectDragGestures
                        change.consume()
                        val usableH = (size.height - 20.dp.toPx()).coerceAtLeast(1f)
                        val deltaValue = (-dragAmount.y / usableH) * (valueRange.endInclusive - valueRange.start)
                        val next = (currentValue + deltaValue).coerceIn(valueRange.start, valueRange.endInclusive)
                        currentOnChange(next)
                    }
                }
        ) {
            val padY = 10.dp.toPx()
            val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
            val centerX = size.width / 2f
            val slotW = 5.dp.toPx()

            // Side hardware scale ticks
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
            val fillH = kotlin.math.abs(thumbY - zeroY)
            if (fillH > 0.5f) {
                drawRoundRect(
                    color = activeFill.copy(alpha = 0.85f),
                    topLeft = Offset(centerX - slotW / 2f, topFillY),
                    size = Size(slotW, fillH),
                    cornerRadius = CornerRadius(slotW / 2f, slotW / 2f)
                )
            }

            // Hardware thumb cap
            val thumbRadius = 8.5.dp.toPx()
            drawCircle(
                color = activeFill.copy(alpha = 0.22f),
                radius = thumbRadius + 3.dp.toPx(),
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
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.8.dp.toPx())
            )
            drawLine(
                color = activeFill,
                start = Offset(centerX - 4.dp.toPx(), thumbY),
                end = Offset(centerX + 4.dp.toPx(), thumbY),
                strokeWidth = 1.6.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = bottomLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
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
    DisposableEffect(viewModel, consumerToken) {
        viewModel.setSpectrumConsumerActive(consumerToken, true)
        onDispose {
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
