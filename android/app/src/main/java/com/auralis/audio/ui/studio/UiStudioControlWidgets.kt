package com.auralis.audio.ui.studio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.auralis.audio.domain.model.AccentColorPreset
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.UiColorsConfig
import com.auralis.audio.domain.model.UiConfig
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.design.AuralisColorResolver
import com.auralis.audio.ui.design.AuralisSemanticColors
import kotlin.math.roundToInt

enum class StudioColorRoleItem(
    val settingId: StudioSettingId,
    val label: String,
    val usageDescription: String,
    val isAdvanced: Boolean
) {
    ACCENT(
        settingId = StudioSettingId.PRIMARY_ACCENT_COLOR,
        label = "Primary Accent",
        usageDescription = "Active tabs, switches, seekbar fill, and featured badges",
        isAdvanced = false
    ),
    SECONDARY(
        settingId = StudioSettingId.SECONDARY_ACCENT_COLOR,
        label = "Secondary Accent",
        usageDescription = "Preamp highlight, secondary meters, and gradient blend",
        isAdvanced = false
    ),
    BACKGROUND(
        settingId = StudioSettingId.BACKGROUND_COLOR,
        label = "Surface Background",
        usageDescription = "Base screen canvas behind track lists and racks",
        isAdvanced = false
    ),
    SURFACE(
        settingId = StudioSettingId.SURFACE_CARD_COLOR,
        label = "Card Background",
        usageDescription = "Panels, cards, mini-player bar, and navigation drawer",
        isAdvanced = false
    ),
    SURFACE_VARIANT(
        settingId = StudioSettingId.ELEVATED_SURFACE_COLOR,
        label = "Elevated Surface",
        usageDescription = "Chips, metric badges, and raised control wells",
        isAdvanced = true
    ),
    PRIMARY_TEXT(
        settingId = StudioSettingId.PRIMARY_TEXT_COLOR,
        label = "Primary Text & Icon",
        usageDescription = "Song titles, headings, and main transport icons",
        isAdvanced = false
    ),
    SECONDARY_TEXT(
        settingId = StudioSettingId.SECONDARY_TEXT_COLOR,
        label = "Secondary Text & Icon",
        usageDescription = "Artist subtitles, timestamps, captions, and idle icons",
        isAdvanced = true
    ),
    BUTTON_CONTAINER(
        settingId = StudioSettingId.BUTTON_BACKGROUND_COLOR,
        label = "Button Background",
        usageDescription = "Primary action button and filled Play/Pause button fill",
        isAdvanced = true
    ),
    BUTTON_CONTENT(
        settingId = StudioSettingId.BUTTON_TEXT_COLOR,
        label = "Button Content",
        usageDescription = "Icons and text inside primary filled buttons",
        isAdvanced = true
    ),
    ACTIVE_STATE(
        settingId = StudioSettingId.ACTIVE_STATE_COLOR,
        label = "Selected State",
        usageDescription = "Active navigation destination and selected control ring",
        isAdvanced = true
    ),
    INACTIVE_STATE(
        settingId = StudioSettingId.INACTIVE_STATE_COLOR,
        label = "Disabled / Idle State",
        usageDescription = "Unselected icons, idle tabs, and disabled buttons",
        isAdvanced = true
    ),
    BORDER(
        settingId = StudioSettingId.BORDER_COLOR,
        label = "Border & Divider",
        usageDescription = "Card outlines, hairline dividers, and slider tracks",
        isAdvanced = true
    ),
    GRADIENT_START(
        settingId = StudioSettingId.GRADIENT_COLORS,
        label = "Backdrop Top Gradient",
        usageDescription = "Upper gradient tint over app backgrounds",
        isAdvanced = true
    ),
    GRADIENT_END(
        settingId = StudioSettingId.GRADIENT_COLORS,
        label = "Backdrop Bottom Gradient",
        usageDescription = "Lower gradient tint fading into the screen base",
        isAdvanced = true
    );

    fun read(colors: UiColorsConfig): Long = when (this) {
        ACCENT -> colors.accentArgb
        SECONDARY -> colors.secondaryAccentArgb
        BACKGROUND -> colors.backgroundArgb
        SURFACE -> colors.surfaceArgb
        SURFACE_VARIANT -> colors.surfaceVariantArgb
        PRIMARY_TEXT -> colors.primaryTextArgb
        SECONDARY_TEXT -> colors.secondaryTextArgb
        BUTTON_CONTAINER -> colors.buttonContainerArgb
        BUTTON_CONTENT -> colors.buttonContentArgb
        ACTIVE_STATE -> colors.activeStateArgb
        INACTIVE_STATE -> colors.inactiveStateArgb
        BORDER -> colors.borderArgb
        GRADIENT_START -> colors.gradientStartArgb
        GRADIENT_END -> colors.gradientEndArgb
    }

    fun write(colors: UiColorsConfig, newArgb: Long): UiColorsConfig {
        val safe = UiColorsConfig.ensureOpaqueRgb(newArgb)
        return when (this) {
            ACCENT -> colors.copy(customColorsEnabled = true, accentArgb = safe)
            SECONDARY -> colors.copy(customColorsEnabled = true, secondaryAccentArgb = safe)
            BACKGROUND -> colors.copy(customColorsEnabled = true, backgroundArgb = safe)
            SURFACE -> colors.copy(customColorsEnabled = true, surfaceArgb = safe)
            SURFACE_VARIANT -> colors.copy(customColorsEnabled = true, surfaceVariantArgb = safe)
            PRIMARY_TEXT -> colors.copy(customColorsEnabled = true, primaryTextArgb = safe)
            SECONDARY_TEXT -> colors.copy(customColorsEnabled = true, secondaryTextArgb = safe)
            BUTTON_CONTAINER -> colors.copy(customColorsEnabled = true, buttonContainerArgb = safe)
            BUTTON_CONTENT -> colors.copy(customColorsEnabled = true, buttonContentArgb = safe)
            ACTIVE_STATE -> colors.copy(customColorsEnabled = true, activeStateArgb = safe)
            INACTIVE_STATE -> colors.copy(customColorsEnabled = true, inactiveStateArgb = safe)
            BORDER -> colors.copy(customColorsEnabled = true, borderArgb = safe)
            GRADIENT_START -> colors.copy(customColorsEnabled = true, gradientStartArgb = safe)
            GRADIENT_END -> colors.copy(customColorsEnabled = true, gradientEndArgb = safe)
        }
    }
}

val STUDIO_COLOR_SWATCHES: List<Long> = listOf(
    0xFF7AD7FFL,
    0xFF2BFF7CL,
    0xFF00E5FFL,
    0xFFA78BFAL,
    0xFFFF5E8EL,
    0xFFFFB347L,
    0xFFE53935L,
    0xFFF4F6FAL,
    0xFF121A26L,
    0xFF070B12L
)

@Composable
fun StudioSettingCard(
    settingId: StudioSettingId,
    draft: UiConfig,
    highlightedSettingId: StudioSettingId?,
    onUpdateDraft: ((UiConfig) -> UiConfig) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (StudioSettingDefinition) -> Unit
) {
    val definition = UiStudioSettingRegistry.byId(settingId) ?: return
    val isHighlighted = highlightedSettingId == settingId
    val bringIntoViewRequester = remember { BringIntoViewRequester() }

    LaunchedEffect(isHighlighted) {
        if (isHighlighted) {
            bringIntoViewRequester.bringIntoView()
        }
    }

    val borderColor by animateColorAsState(
        targetValue = if (isHighlighted) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
        },
        animationSpec = tween(250),
        label = "setting_card_border"
    )
    val bgColor by animateColorAsState(
        targetValue = if (isHighlighted) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = tween(250),
        label = "setting_card_bg"
    )

    val affectedScreensText = remember(definition.affectedScreens) {
        if (definition.affectedScreens.size == CustomizableScreenId.entries.size) {
            "All 12 screens"
        } else {
            definition.affectedScreens.joinToString(", ") { it.displayName }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoViewRequester),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(if (isHighlighted) 1.75.dp else 1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = definition.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (definition.isAdvanced) {
                            PowerampMetricBadge(text = "ADV", highlighted = isHighlighted)
                        }
                    }
                    Text(
                        text = definition.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = { onUpdateDraft { definition.resetAction(it) } }
                ) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Reset", style = MaterialTheme.typography.labelMedium)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Affects: $affectedScreensText · ${definition.affectedComponentsSummary}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                PowerampMetricBadge(
                    text = definition.currentValueFormatter(draft),
                    highlighted = true
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

            content(definition)
        }
    }
}

@Composable
fun StudioSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}

@Composable
fun StudioSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioColorRoleEditor(
    draft: UiConfig,
    editMode: StudioEditMode,
    highlightedSettingId: StudioSettingId?,
    onUpdateDraft: ((UiConfig) -> UiConfig) -> Unit
) {
    val visibleRoles = remember(editMode) {
        if (editMode == StudioEditMode.ADVANCED) {
            StudioColorRoleItem.entries
        } else {
            StudioColorRoleItem.entries.filter { !it.isAdvanced }
        }
    }
    var selectedRoleIdx by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(highlightedSettingId, visibleRoles) {
        val matchIdx = visibleRoles.indexOfFirst { it.settingId == highlightedSettingId }
        if (matchIdx >= 0) {
            selectedRoleIdx = matchIdx
        }
    }

    val safeIdx = selectedRoleIdx.coerceIn(0, visibleRoles.lastIndex.coerceAtLeast(0))
    val selectedRole = visibleRoles[safeIdx]
    val activeArgb = selectedRole.read(draft.colors)
    val activeColor = Color(activeArgb)
    var hexText by remember(selectedRole, activeArgb) {
        mutableStateOf(UiStudioSettingRegistry.formatHex(activeArgb))
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            visibleRoles.forEachIndexed { idx, role ->
                FilterChip(
                    selected = idx == safeIdx,
                    onClick = { selectedRoleIdx = idx },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(role.read(draft.colors)))
                                .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), CircleShape)
                        )
                    },
                    label = { Text(role.label, maxLines = 1) }
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = selectedRole.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = selectedRole.usageDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(activeColor)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                    )
                    OutlinedTextField(
                        value = hexText,
                        onValueChange = { raw ->
                            hexText = raw.take(7)
                            val clean = raw.trim().removePrefix("#")
                            if (clean.length == 6) {
                                clean.toLongOrNull(16)?.let { rgb ->
                                    onUpdateDraft { cfg -> cfg.copy(colors = selectedRole.write(cfg.colors, rgb or 0xFF000000L)) }
                                }
                            }
                        },
                        label = { Text("Hex (#RRGGBB)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = "Quick Swatches",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    STUDIO_COLOR_SWATCHES.forEach { swatch ->
                        val isMatch = (activeArgb and 0xFFFFFFL) == (swatch and 0xFFFFFFL)
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(swatch))
                                .border(
                                    width = if (isMatch) 2.5.dp else 1.dp,
                                    color = if (isMatch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = CircleShape
                                )
                                .clickable {
                                    onUpdateDraft { cfg -> cfg.copy(colors = selectedRole.write(cfg.colors, swatch)) }
                                }
                        )
                    }
                }

                if (editMode == StudioEditMode.ADVANCED) {
                    val r = (activeColor.red * 255f).roundToInt().toFloat()
                    val g = (activeColor.green * 255f).roundToInt().toFloat()
                    val b = (activeColor.blue * 255f).roundToInt().toFloat()

                    StudioSliderRow("Red Channel", "${r.roundToInt()}", r, 0f..255f) { nr ->
                        val next = android.graphics.Color.rgb(nr.roundToInt(), g.roundToInt(), b.roundToInt()).toLong() and 0xFFFFFFFFL
                        onUpdateDraft { cfg -> cfg.copy(colors = selectedRole.write(cfg.colors, next)) }
                    }
                    StudioSliderRow("Green Channel", "${g.roundToInt()}", g, 0f..255f) { ng ->
                        val next = android.graphics.Color.rgb(r.roundToInt(), ng.roundToInt(), b.roundToInt()).toLong() and 0xFFFFFFFFL
                        onUpdateDraft { cfg -> cfg.copy(colors = selectedRole.write(cfg.colors, next)) }
                    }
                    StudioSliderRow("Blue Channel", "${b.roundToInt()}", b, 0f..255f) { nb ->
                        val next = android.graphics.Color.rgb(r.roundToInt(), g.roundToInt(), nb.roundToInt()).toLong() and 0xFFFFFFFFL
                        onUpdateDraft { cfg -> cfg.copy(colors = selectedRole.write(cfg.colors, next)) }
                    }
                }
            }
        }
    }
}

@Composable
fun StudioContrastPreviewCard(
    draft: UiConfig,
    dynamicAccentEnabled: Boolean,
    manualAccentPreset: AccentColorPreset
) {
    var previewDarkMode by rememberSaveable { mutableStateOf(true) }
    val resolved = remember(draft.colors, draft.designSystem, previewDarkMode, dynamicAccentEnabled, manualAccentPreset) {
        AuralisColorResolver.resolve(
            uiConfig = draft,
            useDarkTheme = previewDarkMode,
            dynamicAccentEnabled = dynamicAccentEnabled,
            manualAccentPreset = manualAccentPreset,
            extractedAccentPalette = null
        )
    }
    val palette = remember(resolved) { AuralisSemanticColors.fromResolved(resolved) }
    val primaryTextRatio = remember(resolved) {
        AuralisColorResolver.contrastRatio(resolved.primaryTextArgb, resolved.cardBackgroundArgb)
    }
    val secondaryTextRatio = remember(resolved) {
        AuralisColorResolver.contrastRatio(resolved.secondaryTextArgb, resolved.cardBackgroundArgb)
    }
    val buttonContentRatio = remember(resolved) {
        AuralisColorResolver.contrastRatio(resolved.buttonContentArgb, resolved.buttonBackgroundArgb)
    }
    val allSafe = primaryTextRatio >= 4.5 && secondaryTextRatio >= 4.5 && buttonContentRatio >= 4.5

    PowerampHardwarePanel(contentPadding = 12.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "CONTRAST & READABILITY CHECK",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Verifies that text, icons, and buttons stay readable in both Light & Dark mode.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilterChip(
                selected = !previewDarkMode,
                onClick = { previewDarkMode = !previewDarkMode },
                label = { Text(if (previewDarkMode) "Dark Preview" else "Light Preview") }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(draft.componentStyle.cornerRadiusDp.coerceIn(4f, 24f).dp),
            color = palette.cardBackground,
            contentColor = palette.primaryText,
            border = BorderStroke(1.dp, palette.border)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Primary Title Sample",
                            color = palette.primaryText,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Artist Subtitle & Track Metadata",
                            color = palette.secondaryText,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Tune, contentDescription = null, tint = palette.secondaryIcon, modifier = Modifier.size(18.dp))
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(palette.buttonBackground),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = palette.buttonContent, modifier = Modifier.size(20.dp))
                        }
                        Icon(Icons.Outlined.SkipNext, contentDescription = null, tint = palette.primaryIcon, modifier = Modifier.size(20.dp))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(
                            imageVector = if (allSafe) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = if (allSafe) palette.primaryAccent else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (allSafe) "WCAG AA+ Safe" else "Auto-Guarded",
                            color = palette.primaryText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "Title ${String.format("%.1f", primaryTextRatio)}:1 · Sub ${String.format("%.1f", secondaryTextRatio)}:1 · Btn ${String.format("%.1f", buttonContentRatio)}:1",
                        color = palette.secondaryText,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }
    }
}

@Composable
fun StudioSearchResultsView(
    query: String,
    results: List<StudioSearchResult>,
    config: UiConfig,
    onSelectResult: (StudioSearchResult) -> Unit,
    onClearSearch: () -> Unit
) {
    if (results.isEmpty()) {
        PowerampHardwarePanel(contentPadding = 16.dp) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.SearchOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = "No matching customization settings for \"$query\"",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Try searching for keywords like \"Play button\", \"Accent\", \"Preamp\", \"Tabs\", \"Opacity\", \"Font\", or \"Now Playing\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = onClearSearch) {
                    Text("Clear Search")
                }
            }
        }
        return
    }

    val grouped = remember(results) { results.groupBy { it.groupLabel } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "${results.size} setting${if (results.size == 1) "" else "s"} matching \"$query\"",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        grouped.forEach { (groupLabel, groupItems) ->
            PowerampHardwarePanel(contentPadding = 10.dp) {
                Text(
                    text = groupLabel.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    groupItems.forEach { result ->
                        val def = result.definition
                        val affectedScreens = if (def.affectedScreens.size == CustomizableScreenId.entries.size) {
                            "All screens"
                        } else {
                            def.affectedScreens.joinToString(", ") { it.displayName }
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectResult(result) },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = def.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (def.isAdvanced) {
                                            PowerampMetricBadge(text = "ADVANCED")
                                        }
                                    }
                                    PowerampMetricBadge(
                                        text = def.currentValueFormatter(config),
                                        highlighted = true
                                    )
                                }
                                Text(
                                    text = def.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${def.section.title} · Affects $affectedScreens (${def.affectedComponentsSummary})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
