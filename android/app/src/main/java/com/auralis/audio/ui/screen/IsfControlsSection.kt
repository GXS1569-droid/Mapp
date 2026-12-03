package com.auralis.audio.ui.screen

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.IsfCompatibilityStatus
import com.auralis.audio.domain.model.IsfInputDefinition
import com.auralis.audio.domain.model.IsfInputType
import com.auralis.audio.domain.model.IsfInputValue
import com.auralis.audio.domain.model.IsfPassDefinition
import com.auralis.audio.domain.model.ShaderDiagnostic
import com.auralis.audio.domain.model.VisualizerState
import com.auralis.audio.ui.components.SectionSurfaceCard
import kotlin.math.roundToInt

@Composable
fun IsfControlsPanel(
    vis: VisualizerState,
    onUpdateInputValue: (String, IsfInputValue) -> Unit,
    onSelectImageUri: (String, Uri) -> Unit,
    onTriggerEvent: (String) -> Unit,
    onResetInputs: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pendingImageInputName by remember { mutableStateOf<String?>(null) }
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val targetInput = pendingImageInputName
        pendingImageInputName = null
        if (uri != null && !targetInput.isNullOrBlank()) {
            onSelectImageUri(targetInput, uri)
        }
    }

    SectionSurfaceCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "ISF Controls & Metadata",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FormatPill(text = "ISF v2", isWarning = false, isError = false)
                    FormatPill(
                        text = vis.activeShaderCompatibility.displayName,
                        isWarning = vis.activeShaderCompatibility == IsfCompatibilityStatus.COMPATIBLE_WITH_WARNINGS,
                        isError = vis.activeShaderCompatibility == IsfCompatibilityStatus.UNSUPPORTED
                    )
                }
            }
            if (vis.activeIsfInputs.isNotEmpty()) {
                OutlinedButton(onClick = onResetInputs) {
                    Icon(
                        imageVector = Icons.Outlined.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset")
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        if (vis.activeShaderDescription.isNotBlank()) {
            Text(
                text = vis.activeShaderDescription,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
        }
        Text(
            text = "Author: ${vis.activeShaderAuthor} · License: ${vis.activeShaderLicense}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (vis.activeIsfPasses.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            IsfPassesSummaryRow(passes = vis.activeIsfPasses)
        }

        if (vis.activeShaderDiagnostics.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            IsfDiagnosticsBox(diagnostics = vis.activeShaderDiagnostics)
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 12.dp),
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
        )

        if (vis.activeIsfInputs.isEmpty()) {
            Text(
                text = "This ISF shader declares no dynamic INPUTS controls.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                vis.activeIsfInputs.forEach { input ->
                    val currentValue = vis.isfInputValues[input.name] ?: input.defaultValue()
                    IsfDynamicInputControl(
                        input = input,
                        currentValue = currentValue,
                        onUpdateValue = { newVal -> onUpdateInputValue(input.name, newVal) },
                        onRequestPickImage = {
                            pendingImageInputName = input.name
                            imagePickerLauncher.launch(arrayOf("image/*"))
                        },
                        onTriggerEvent = { onTriggerEvent(input.name) }
                    )
                }
            }
        }
    }
}

@Composable
fun IsfQuickControlsOverlay(
    vis: VisualizerState,
    onUpdateInputValue: (String, IsfInputValue) -> Unit,
    onTriggerEvent: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val quickInputs = vis.activeIsfInputs.filter {
        it.type == IsfInputType.FLOAT ||
            it.type == IsfInputType.BOOL ||
            it.type == IsfInputType.LONG ||
            it.type == IsfInputType.EVENT
    }.take(4)

    if (quickInputs.isEmpty()) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        quickInputs.forEach { input ->
            val currentVal = vis.isfInputValues[input.name] ?: input.defaultValue()
            when (input.type) {
                IsfInputType.FLOAT -> {
                    val v = (currentVal as? IsfInputValue.FloatValue)?.value ?: input.defaultFloat
                    val minV = input.minFloat
                    val maxV = if (input.maxFloat > input.minFloat) input.maxFloat else input.minFloat + 1f
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(input.label, style = MaterialTheme.typography.bodySmall, color = Color.White)
                            Text(
                                text = String.format("%.2f", v),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = v.coerceIn(minV, maxV),
                            onValueChange = { onUpdateInputValue(input.name, IsfInputValue.FloatValue(it)) },
                            valueRange = minV..maxV
                        )
                    }
                }
                IsfInputType.BOOL -> {
                    val b = (currentVal as? IsfInputValue.BoolValue)?.value ?: input.defaultBool
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(input.label, style = MaterialTheme.typography.bodySmall, color = Color.White)
                        Switch(
                            checked = b,
                            onCheckedChange = { onUpdateInputValue(input.name, IsfInputValue.BoolValue(it)) }
                        )
                    }
                }
                IsfInputType.EVENT -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(input.label, style = MaterialTheme.typography.bodySmall, color = Color.White)
                        OutlinedButton(onClick = { onTriggerEvent(input.name) }) {
                            Text("Trigger")
                        }
                    }
                }
                IsfInputType.LONG -> {
                    val currentLong = (currentVal as? IsfInputValue.LongValue)?.value ?: input.defaultLong
                    if (input.values.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            input.values.forEachIndexed { idx, enumVal ->
                                val chipLabel = input.labels.getOrNull(idx) ?: enumVal.toString()
                                FilterChip(
                                    selected = currentLong == enumVal,
                                    onClick = { onUpdateInputValue(input.name, IsfInputValue.LongValue(enumVal)) },
                                    label = { Text(chipLabel, maxLines = 1) }
                                )
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IsfDynamicInputControl(
    input: IsfInputDefinition,
    currentValue: IsfInputValue,
    onUpdateValue: (IsfInputValue) -> Unit,
    onRequestPickImage: () -> Unit,
    onTriggerEvent: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            when (input.type) {
                IsfInputType.FLOAT -> {
                    val v = (currentValue as? IsfInputValue.FloatValue)?.value ?: input.defaultFloat
                    val minV = input.minFloat
                    val maxV = if (input.maxFloat > input.minFloat) input.maxFloat else input.minFloat + 1f
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(input.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            input.identityFloat?.let { identity ->
                                FilterChip(
                                    selected = kotlin.math.abs(v - identity) < 0.005f,
                                    onClick = { onUpdateValue(IsfInputValue.FloatValue(identity.coerceIn(minV, maxV))) },
                                    label = { Text("Identity", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                            Text(
                                text = String.format("%.2f", v),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Slider(
                        value = v.coerceIn(minV, maxV),
                        onValueChange = { onUpdateValue(IsfInputValue.FloatValue(it)) },
                        valueRange = minV..maxV
                    )
                }

                IsfInputType.LONG -> {
                    val v = (currentValue as? IsfInputValue.LongValue)?.value ?: input.defaultLong
                    if (input.values.isNotEmpty()) {
                        Text(input.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            input.values.forEachIndexed { idx, enumVal ->
                                val label = input.labels.getOrNull(idx)?.takeIf { it.isNotBlank() }
                                    ?: enumVal.toString()
                                FilterChip(
                                    selected = v == enumVal,
                                    onClick = { onUpdateValue(IsfInputValue.LongValue(enumVal)) },
                                    label = { Text(label, maxLines = 1) }
                                )
                            }
                        }
                    } else {
                        val minL = input.minLong
                        val maxL = if (input.maxLong > input.minLong) input.maxLong else input.minLong + 1
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(input.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                text = "$v",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = v.coerceIn(minL, maxL).toFloat(),
                            onValueChange = { onUpdateValue(IsfInputValue.LongValue(it.roundToInt())) },
                            valueRange = minL.toFloat()..maxL.toFloat(),
                            steps = ((maxL - minL) - 1).coerceIn(0, 32)
                        )
                    }
                }

                IsfInputType.BOOL -> {
                    val b = (currentValue as? IsfInputValue.BoolValue)?.value ?: input.defaultBool
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(input.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                text = if (b) "Enabled" else "Disabled",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = b,
                            onCheckedChange = { onUpdateValue(IsfInputValue.BoolValue(it)) }
                        )
                    }
                }

                IsfInputType.POINT_2D -> {
                    val pt = (currentValue as? IsfInputValue.Point2DValue)
                        ?: IsfInputValue.Point2DValue(input.defaultPointX, input.defaultPointY)
                    val spanX = (input.maxPointX - input.minPointX).takeIf { it > 1e-4f } ?: 1f
                    val spanY = (input.maxPointY - input.minPointY).takeIf { it > 1e-4f } ?: 1f
                    val normX = ((pt.x - input.minPointX) / spanX).coerceIn(0f, 1f)
                    val normY = ((pt.y - input.minPointY) / spanY).coerceIn(0f, 1f)
                    val accentColor = MaterialTheme.colorScheme.primary

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(input.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            text = "(${String.format("%.2f", pt.x)}, ${String.format("%.2f", pt.y)})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0A101B))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                            .pointerInput(input.name, input.minPointX, input.maxPointX, input.minPointY, input.maxPointY) {
                                detectTapGestures { offset ->
                                    val nx = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val ny = (1f - (offset.y / size.height.toFloat())).coerceIn(0f, 1f)
                                    onUpdateValue(
                                        IsfInputValue.Point2DValue(
                                            x = input.minPointX + nx * spanX,
                                            y = input.minPointY + ny * spanY
                                        )
                                    )
                                }
                            }
                            .pointerInput(input.name, input.minPointX, input.maxPointX, input.minPointY, input.maxPointY) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    val nx = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    val ny = (1f - (change.position.y / size.height.toFloat())).coerceIn(0f, 1f)
                                    onUpdateValue(
                                        IsfInputValue.Point2DValue(
                                            x = input.minPointX + nx * spanX,
                                            y = input.minPointY + ny * spanY
                                        )
                                    )
                                }
                            }
                    ) {
                        val cx = normX * size.width
                        val cy = (1f - normY) * size.height
                        drawLine(
                            color = Color.White.copy(alpha = 0.14f),
                            start = Offset(size.width * 0.5f, 0f),
                            end = Offset(size.width * 0.5f, size.height),
                            strokeWidth = 1f
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.14f),
                            start = Offset(0f, size.height * 0.5f),
                            end = Offset(size.width, size.height * 0.5f),
                            strokeWidth = 1f
                        )
                        drawLine(
                            color = accentColor.copy(alpha = 0.5f),
                            start = Offset(cx, 0f),
                            end = Offset(cx, size.height),
                            strokeWidth = 1.5f
                        )
                        drawLine(
                            color = accentColor.copy(alpha = 0.5f),
                            start = Offset(0f, cy),
                            end = Offset(size.width, cy),
                            strokeWidth = 1.5f
                        )
                        drawCircle(
                            color = accentColor,
                            radius = 12f,
                            center = Offset(cx, cy)
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 5f,
                            center = Offset(cx, cy)
                        )
                    }
                }

                IsfInputType.COLOR -> {
                    val c = (currentValue as? IsfInputValue.ColorValue)
                        ?: IsfInputValue.ColorValue(
                            input.defaultColorR,
                            input.defaultColorG,
                            input.defaultColorB,
                            input.defaultColorA
                        )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(input.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(c.r.coerceIn(0f, 1f), c.g.coerceIn(0f, 1f), c.b.coerceIn(0f, 1f), c.a.coerceIn(0f, 1f)))
                                .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    ColorChannelRow("R", c.r) { onUpdateValue(c.copy(r = it)) }
                    ColorChannelRow("G", c.g) { onUpdateValue(c.copy(g = it)) }
                    ColorChannelRow("B", c.b) { onUpdateValue(c.copy(b = it)) }
                    ColorChannelRow("A", c.a) { onUpdateValue(c.copy(a = it)) }
                }

                IsfInputType.IMAGE -> {
                    val img = (currentValue as? IsfInputValue.ImageValue) ?: IsfInputValue.ImageValue()
                    val sourceLabel = when (img.uriString) {
                        null, "" -> "Empty (Black)"
                        IsfInputValue.AUDIO_TEXTURE_URI -> "Audio FFT / Waveform (512x2)"
                        IsfInputValue.NOISE_TEXTURE_URI -> "Procedural Noise (128x128)"
                        else -> img.displayName ?: "Selected SAF Image"
                    }
                    Text(input.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(
                        text = "Source: $sourceLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        OutlinedButton(onClick = onRequestPickImage) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pick Image")
                        }
                        FilterChip(
                            selected = img.uriString == IsfInputValue.AUDIO_TEXTURE_URI,
                            onClick = {
                                onUpdateValue(
                                    IsfInputValue.ImageValue(
                                        uriString = IsfInputValue.AUDIO_TEXTURE_URI,
                                        displayName = "Audio FFT"
                                    )
                                )
                            },
                            label = { Text("Audio FFT") }
                        )
                        FilterChip(
                            selected = img.uriString == IsfInputValue.NOISE_TEXTURE_URI,
                            onClick = {
                                onUpdateValue(
                                    IsfInputValue.ImageValue(
                                        uriString = IsfInputValue.NOISE_TEXTURE_URI,
                                        displayName = "Noise"
                                    )
                                )
                            },
                            label = { Text("Noise") }
                        )
                        if (!img.uriString.isNullOrBlank()) {
                            FilterChip(
                                selected = false,
                                onClick = { onUpdateValue(IsfInputValue.ImageValue(null, null)) },
                                label = { Text("Clear") }
                            )
                        }
                    }
                }

                IsfInputType.EVENT -> {
                    val ev = (currentValue as? IsfInputValue.EventValue) ?: IsfInputValue.EventValue(0L)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(input.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                text = if (ev.triggerCount == 0L) "Single-frame pulse event" else "Triggered ${ev.triggerCount}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(onClick = onTriggerEvent) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Trigger")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorChannelRow(
    channel: String,
    value: Float,
    onChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = channel,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(16.dp)
        )
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onChange,
            valueRange = 0f..1f,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = String.format("%.2f", value),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(34.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IsfPassesSummaryRow(passes: List<IsfPassDefinition>) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        passes.forEach { pass ->
            val label = buildString {
                append("Pass ${pass.index}: ")
                append(pass.target?.takeIf { it.isNotBlank() } ?: "Screen")
                if (pass.persistent) append(" (Persistent)")
                if (pass.floatTarget) append(" · Float")
            }
            FormatPill(text = label, isWarning = false, isError = false)
        }
    }
}

@Composable
private fun IsfDiagnosticsBox(diagnostics: List<ShaderDiagnostic>) {
    val hasErrors = diagnostics.any { it.isError }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = if (hasErrors) {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.30f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (hasErrors) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = if (hasErrors) "Compatibility Diagnostics" else "ISF Notes & Diagnostics",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (hasErrors) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
            diagnostics.take(6).forEach { diag ->
                val lineText = diag.lineNumber?.let { "L$it: " }.orEmpty()
                Text(
                    text = "• [${diag.stage}] $lineText${diag.message}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (diag.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun FormatPill(
    text: String,
    isWarning: Boolean,
    isError: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        isError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
        isWarning -> Color(0xFFFFB74D).copy(alpha = 0.18f)
        else -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    }
    val textColor = when {
        isError -> MaterialTheme.colorScheme.error
        isWarning -> Color(0xFFFFCC80)
        else -> MaterialTheme.colorScheme.primary
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = bgColor
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = textColor,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}
