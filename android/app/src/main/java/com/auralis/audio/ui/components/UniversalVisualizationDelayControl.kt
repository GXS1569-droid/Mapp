package com.auralis.audio.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.VisualizationDelayConfig
import com.auralis.audio.ui.design.AuralisTouchTarget
import kotlin.math.roundToInt

/**
 * Shared manual visualization timing offset control (0..1000 ms, step 5 ms) for compensating
 * Bluetooth audio latency without delaying audio playback.
 */
@Composable
fun UniversalVisualizationDelayControl(
    delayMs: Int,
    onDelayChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    showSubtitle: Boolean = true
) {
    val sanitized = VisualizationDelayConfig.sanitizeDelayMs(delayMs)
    val stepCount =
        ((VisualizationDelayConfig.MAX_DELAY_MS - VisualizationDelayConfig.MIN_DELAY_MS) /
            VisualizationDelayConfig.STEP_MS) - 1

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Universal Visualization Delay",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            PowerampMetricBadge(
                text = "$sanitized ms",
                highlighted = sanitized > VisualizationDelayConfig.DEFAULT_DELAY_MS
            )
        }

        if (showSubtitle) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Offsets visuals relative to audio (e.g. Bluetooth latency) without delaying playback",
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor
            )
        }

        Slider(
            value = sanitized.toFloat(),
            onValueChange = { raw ->
                val snapped = VisualizationDelayConfig.sanitizeDelayMs(raw.roundToInt())
                if (snapped != sanitized) {
                    onDelayChange(snapped)
                }
            },
            valueRange = VisualizationDelayConfig.MIN_DELAY_MS.toFloat()..VisualizationDelayConfig.MAX_DELAY_MS.toFloat(),
            steps = stepCount
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    onDelayChange(
                        VisualizationDelayConfig.sanitizeDelayMs(
                            sanitized - VisualizationDelayConfig.STEP_MS
                        )
                    )
                },
                enabled = sanitized > VisualizationDelayConfig.MIN_DELAY_MS,
                modifier = Modifier.defaultMinSize(minHeight = AuralisTouchTarget.min),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "-${VisualizationDelayConfig.STEP_MS} ms",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }

            OutlinedButton(
                onClick = {
                    onDelayChange(
                        VisualizationDelayConfig.sanitizeDelayMs(
                            sanitized + VisualizationDelayConfig.STEP_MS
                        )
                    )
                },
                enabled = sanitized < VisualizationDelayConfig.MAX_DELAY_MS,
                modifier = Modifier.defaultMinSize(minHeight = AuralisTouchTarget.min),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "+${VisualizationDelayConfig.STEP_MS} ms",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            TextButton(
                onClick = { onDelayChange(VisualizationDelayConfig.DEFAULT_DELAY_MS) },
                enabled = sanitized != VisualizationDelayConfig.DEFAULT_DELAY_MS,
                modifier = Modifier.defaultMinSize(minHeight = AuralisTouchTarget.min)
            ) {
                Text(
                    text = "Reset",
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
