package com.auralis.audio.ui.studio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralis.audio.artwork.AlbumArtworkManager
import com.auralis.audio.domain.model.ArtVisSwitchStyle
import com.auralis.audio.domain.model.CustomizableScreenId
import com.auralis.audio.domain.model.HeroPresentationMode
import com.auralis.audio.domain.model.HeroSizePreset
import com.auralis.audio.domain.model.NavTabId
import com.auralis.audio.domain.model.PreampPlacement
import com.auralis.audio.domain.model.UiButtonStyle
import com.auralis.audio.domain.model.UiComponentId
import com.auralis.audio.domain.model.UiConfig
import com.auralis.audio.domain.model.UiFontFamilyOption
import com.auralis.audio.domain.model.UiNavBarPosition
import com.auralis.audio.domain.model.UiNavBarStyle
import com.auralis.audio.ui.components.PowerampHardwarePanel
import com.auralis.audio.ui.components.PowerampMetricBadge
import com.auralis.audio.ui.components.rememberTrackArtwork
import com.auralis.audio.ui.design.AuralisBackdropLayer
import com.auralis.audio.ui.design.AuralisColorResolver
import com.auralis.audio.ui.design.AuralisSemanticColors
import com.auralis.audio.ui.viewmodel.AuralisUiState

/**
 * Pure-Compose interactive visual editor stage for Auralis UI Studio 2.0.
 * Never spawns a secondary GLSurfaceView, supports all 12 customizable screens,
 * and allows users to tap any rendered component block to inspect and edit it.
 */
@Composable
fun UiStudioInteractivePreviewCard(
    draft: UiConfig,
    selectedScreen: CustomizableScreenId,
    selectedComponentId: UiComponentId?,
    uiState: AuralisUiState,
    artworkManager: AlbumArtworkManager,
    onSelectScreen: (CustomizableScreenId) -> Unit,
    onSelectComponent: (UiComponentId) -> Unit,
    showScreenSelector: Boolean = true,
    modifier: Modifier = Modifier
) {
    val activeTrack = uiState.playback.currentTrack
    val resolvedArt = if (activeTrack != null) {
        rememberTrackArtwork(
            track = activeTrack,
            artworkManager = artworkManager,
            artworkRevision = uiState.library.artworkRevision,
            maxDimensionPx = 220
        )
    } else {
        null
    }
    val artBitmap = remember(resolvedArt?.bitmap) {
        resolvedArt?.bitmap?.takeIf { !it.isRecycled }?.asImageBitmap()
    }

    val resolvedPalette = remember(
        draft.colors,
        draft.designSystem,
        uiState.settings.dynamicAccentEnabled,
        uiState.settings.manualAccentPreset
    ) {
        AuralisColorResolver.resolve(
            uiConfig = draft,
            useDarkTheme = true,
            dynamicAccentEnabled = uiState.settings.dynamicAccentEnabled,
            manualAccentPreset = uiState.settings.manualAccentPreset,
            extractedAccentPalette = null
        )
    }
    val palette = remember(resolvedPalette) { AuralisSemanticColors.fromResolved(resolvedPalette) }
    val surfaceColor = palette.cardBackground.copy(alpha = draft.colors.surfaceAlpha)
    val surfaceVar = palette.elevatedSurface.copy(alpha = draft.colors.surfaceAlpha)
    val cardCorner = (draft.componentStyle.cornerRadiusDp * 0.72f).coerceIn(2f, 20f).dp
    val fontFamily = when (draft.typography.fontFamily) {
        UiFontFamilyOption.DEFAULT -> FontFamily.Default
        UiFontFamilyOption.SANS_SERIF, UiFontFamilyOption.ROUNDED -> FontFamily.SansSerif
        UiFontFamilyOption.SERIF -> FontFamily.Serif
        UiFontFamilyOption.MONOSPACE -> FontFamily.Monospace
    }

    PowerampHardwarePanel(contentPadding = 10.dp, modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "LIVE STAGE · ${selectedScreen.displayName.uppercase()}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Tap any element inside the preview to customize it",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            PowerampMetricBadge(text = draft.designSystem.displayName, highlighted = true)
        }

        if (showScreenSelector) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CustomizableScreenId.entries.forEach { screen ->
                    FilterChip(
                        selected = screen == selectedScreen,
                        onClick = { onSelectScreen(screen) },
                        label = { Text(screen.displayName, maxLines = 1) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(256.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.surfaceBackground)
                .border(1.dp, palette.border, RoundedCornerShape(14.dp))
        ) {
            AuralisBackdropLayer(
                uiConfig = draft,
                albumArtBitmap = artBitmap,
                isPlaying = uiState.playback.isPlaying,
                spectrumEnergy = 0.48f,
                modifier = Modifier.fillMaxSize()
            )

            val layout = draft.layoutFor(selectedScreen)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (draft.navigation.navBarPosition == UiNavBarPosition.TOP &&
                    selectedScreen != CustomizableScreenId.FULLSCREEN_VISUALIZER &&
                    draft.layoutFor(CustomizableScreenId.BOTTOM_NAVIGATION).isVisible(UiComponentId.NAV_TAB_BAR)
                ) {
                    PreviewSelectableBlock(
                        isSelected = selectedComponentId == UiComponentId.NAV_TAB_BAR,
                        accent = palette.primaryAccent,
                        onClick = { onSelectComponent(UiComponentId.NAV_TAB_BAR) }
                    ) {
                        MiniPreviewNavBar(draft, palette, surfaceVar)
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (selectedScreen) {
                        CustomizableScreenId.NOW_PLAYING -> {
                            PreviewNowPlayingStage(
                                draft = draft,
                                layoutSlots = layout.slots.filter { it.visible },
                                activeTrackTitle = activeTrack?.title ?: "Auralis Reference Master",
                                activeTrackSubtitle = activeTrack?.artist ?: "24-bit · 96 kHz Studio DSP",
                                artBitmap = artBitmap,
                                palette = palette,
                                surfaceColor = surfaceColor,
                                surfaceVar = surfaceVar,
                                cardCorner = cardCorner,
                                fontFamily = fontFamily,
                                selectedComponentId = selectedComponentId,
                                onSelectComponent = onSelectComponent
                            )
                        }

                        CustomizableScreenId.LIBRARY -> {
                            PreviewLibraryStage(
                                layoutSlots = layout.slots.filter { it.visible },
                                palette = palette,
                                surfaceColor = surfaceColor,
                                surfaceVar = surfaceVar,
                                cardCorner = cardCorner,
                                fontFamily = fontFamily,
                                selectedComponentId = selectedComponentId,
                                onSelectComponent = onSelectComponent
                            )
                        }

                        CustomizableScreenId.NAVIGATION_DRAWER -> {
                            PreviewDrawerStage(
                                draft = draft,
                                layoutSlots = layout.slots.filter { it.visible },
                                trackTitle = activeTrack?.title ?: "Auralis Master Track",
                                palette = palette,
                                surfaceColor = surfaceColor,
                                surfaceVar = surfaceVar,
                                cardCorner = cardCorner,
                                fontFamily = fontFamily,
                                selectedComponentId = selectedComponentId,
                                onSelectComponent = onSelectComponent
                            )
                        }

                        CustomizableScreenId.MINI_PLAYER -> {
                            PreviewMiniPlayerStage(
                                draft = draft,
                                layoutSlots = layout.slots.filter { it.visible },
                                trackTitle = activeTrack?.title ?: "Auralis Lossless Stream",
                                artBitmap = artBitmap,
                                palette = palette,
                                surfaceColor = surfaceColor,
                                cardCorner = cardCorner,
                                fontFamily = fontFamily,
                                selectedComponentId = selectedComponentId,
                                onSelectComponent = onSelectComponent
                            )
                        }

                        CustomizableScreenId.BOTTOM_NAVIGATION -> {
                            PreviewBottomNavFocusStage(
                                draft = draft,
                                palette = palette,
                                surfaceColor = surfaceColor,
                                surfaceVar = surfaceVar,
                                cardCorner = cardCorner,
                                fontFamily = fontFamily,
                                selectedComponentId = selectedComponentId,
                                onSelectComponent = onSelectComponent
                            )
                        }

                        CustomizableScreenId.GRAPHIC_EQ,
                        CustomizableScreenId.PARAMETRIC_EQ,
                        CustomizableScreenId.TONE,
                        CustomizableScreenId.EFFECTS -> {
                            PreviewAudioDspStage(
                                screen = selectedScreen,
                                draft = draft,
                                layoutSlots = layout.slots.filter { it.visible },
                                palette = palette,
                                surfaceColor = surfaceColor,
                                surfaceVar = surfaceVar,
                                cardCorner = cardCorner,
                                fontFamily = fontFamily,
                                selectedComponentId = selectedComponentId,
                                onSelectComponent = onSelectComponent
                            )
                        }

                        CustomizableScreenId.VISUALIZER_BROWSER -> {
                            PreviewVisualizerBrowserStage(
                                layoutSlots = layout.slots.filter { it.visible },
                                palette = palette,
                                surfaceColor = surfaceColor,
                                surfaceVar = surfaceVar,
                                cardCorner = cardCorner,
                                fontFamily = fontFamily,
                                selectedComponentId = selectedComponentId,
                                onSelectComponent = onSelectComponent
                            )
                        }

                        CustomizableScreenId.FULLSCREEN_VISUALIZER -> {
                            PreviewFullscreenVisualizerStage(
                                layoutSlots = layout.slots.filter { it.visible },
                                visName = uiState.visualizer.activeVisualizationName,
                                palette = palette,
                                surfaceColor = surfaceColor,
                                cardCorner = cardCorner,
                                fontFamily = fontFamily,
                                selectedComponentId = selectedComponentId,
                                onSelectComponent = onSelectComponent
                            )
                        }

                        CustomizableScreenId.SETTINGS -> {
                            PreviewSettingsStage(
                                layoutSlots = layout.slots.filter { it.visible },
                                palette = palette,
                                surfaceColor = surfaceColor,
                                surfaceVar = surfaceVar,
                                cardCorner = cardCorner,
                                fontFamily = fontFamily,
                                selectedComponentId = selectedComponentId,
                                onSelectComponent = onSelectComponent
                            )
                        }
                    }
                }

                if (draft.navigation.navBarPosition != UiNavBarPosition.TOP &&
                    selectedScreen != CustomizableScreenId.FULLSCREEN_VISUALIZER &&
                    selectedScreen != CustomizableScreenId.BOTTOM_NAVIGATION &&
                    draft.layoutFor(CustomizableScreenId.BOTTOM_NAVIGATION).isVisible(UiComponentId.NAV_TAB_BAR)
                ) {
                    PreviewSelectableBlock(
                        isSelected = selectedComponentId == UiComponentId.NAV_TAB_BAR,
                        accent = palette.primaryAccent,
                        onClick = { onSelectComponent(UiComponentId.NAV_TAB_BAR) }
                    ) {
                        MiniPreviewNavBar(draft, palette, surfaceVar)
                    }
                }
            }
        }

        // Quick tap-to-inspect strip matching the screen's components for precise selection
        Spacer(modifier = Modifier.height(6.dp))
        val screenComponents = remember(selectedScreen) { UiComponentId.componentsFor(selectedScreen) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            screenComponents.forEach { comp ->
                val isSel = comp == selectedComponentId
                FilterChip(
                    selected = isSel,
                    onClick = { onSelectComponent(comp) },
                    label = { Text(comp.displayName, maxLines = 1, fontSize = 11.sp) }
                )
            }
        }
    }
}

@Composable
private fun PreviewSelectableBlock(
    isSelected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) accent else Color.Transparent,
        animationSpec = tween(180),
        label = "preview_select_border"
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .then(
                if (isSelected) {
                    Modifier.border(1.5.dp, borderColor, RoundedCornerShape(8.dp))
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
    ) {
        content()
    }
}

@Composable
private fun PreviewNowPlayingStage(
    draft: UiConfig,
    layoutSlots: List<com.auralis.audio.domain.model.ScreenComponentSlot>,
    activeTrackTitle: String,
    activeTrackSubtitle: String,
    artBitmap: ImageBitmap?,
    palette: AuralisSemanticColors,
    surfaceColor: Color,
    surfaceVar: Color,
    cardCorner: Dp,
    fontFamily: FontFamily,
    selectedComponentId: UiComponentId?,
    onSelectComponent: (UiComponentId) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        layoutSlots.take(6).forEach { slot ->
            val isSel = selectedComponentId == slot.componentId
            when (slot.componentId) {
                UiComponentId.PLAYER_HERO_STAGE -> {
                    val heroH = when (draft.playerHero.sizePreset) {
                        HeroSizePreset.COMPACT -> 66.dp
                        HeroSizePreset.STANDARD -> 84.dp
                        HeroSizePreset.LARGE -> 98.dp
                        HeroSizePreset.WIDE -> 76.dp
                    }
                    val heroW = if (draft.playerHero.sizePreset == HeroSizePreset.WIDE) 1.0f else 0.56f
                    PreviewSelectableBlock(
                        isSelected = isSel,
                        accent = palette.primaryAccent,
                        onClick = { onSelectComponent(slot.componentId) }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(heroW)
                                .height(heroH)
                                .clip(RoundedCornerShape((draft.playerHero.cornerRadiusDp * 0.6f).dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            palette.primaryAccent.copy(alpha = 0.30f),
                                            palette.secondaryAccent.copy(alpha = 0.24f)
                                        )
                                    )
                                )
                                .border(
                                    width = if (draft.playerHero.showBorder) 1.dp else 0.dp,
                                    color = if (draft.playerHero.showBorder) palette.primaryAccent.copy(alpha = 0.65f) else Color.Transparent,
                                    shape = RoundedCornerShape((draft.playerHero.cornerRadiusDp * 0.6f).dp)
                                )
                                .padding(6.dp)
                        ) {
                            if (artBitmap != null && draft.playerHero.presentationMode != HeroPresentationMode.ALWAYS_VISUALIZER) {
                                Image(
                                    bitmap = artBitmap,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(8.dp))
                                )
                            } else {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val cy = size.height * 0.55f
                                    val path = Path().apply {
                                        moveTo(0f, cy)
                                        cubicTo(
                                            size.width * 0.25f, cy - 22f,
                                            size.width * 0.55f, cy + 22f,
                                            size.width, cy - 6f
                                        )
                                    }
                                    drawPath(path, palette.primaryAccent, style = Stroke(width = 3f, cap = StrokeCap.Round))
                                }
                            }
                            if (draft.playerHero.presentationMode == HeroPresentationMode.FOLLOW_SWITCH) {
                                val badgeLabel = when (draft.playerHero.artVisSwitchStyle) {
                                    ArtVisSwitchStyle.PILL -> "ART | VIS"
                                    ArtVisSwitchStyle.ICON -> "A/V"
                                    ArtVisSwitchStyle.MINIMAL_TEXT -> "VIS"
                                }
                                Text(
                                    text = badgeLabel,
                                    fontSize = 9.sp,
                                    fontFamily = fontFamily,
                                    color = palette.primaryText,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(palette.surfaceBackground.copy(alpha = 0.78f))
                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                            if (draft.playerHero.showOverlayHint) {
                                Text(
                                    text = if (draft.playerHero.expandOnTap) "Aurora Flow · Tap" else "Aurora Flow",
                                    fontSize = 9.sp,
                                    color = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color.Black.copy(alpha = 0.45f))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }

                UiComponentId.PLAYER_TRACK_INFO -> {
                    PreviewSelectableBlock(
                        isSelected = isSel,
                        accent = palette.primaryAccent,
                        onClick = { onSelectComponent(slot.componentId) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeTrackTitle,
                                    color = palette.primaryText,
                                    fontFamily = fontFamily,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = activeTrackSubtitle,
                                    color = palette.secondaryText,
                                    fontFamily = fontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                            Icon(
                                Icons.Outlined.FavoriteBorder,
                                contentDescription = null,
                                tint = palette.primaryIcon,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                UiComponentId.PLAYER_AUDIO_BADGES -> {
                    PreviewSelectableBlock(
                        isSelected = isSel,
                        accent = palette.primaryAccent,
                        onClick = { onSelectComponent(slot.componentId) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            MiniPreviewChip("FLAC 24/96", palette.primaryAccent, surfaceColor)
                            MiniPreviewChip("EQ ACTIVE", palette.secondaryAccent, surfaceColor)
                        }
                    }
                }

                UiComponentId.PLAYER_SPECTRUM_STRIP -> {
                    PreviewSelectableBlock(
                        isSelected = isSel,
                        accent = palette.primaryAccent,
                        onClick = { onSelectComponent(slot.componentId) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(14.dp)
                                .padding(horizontal = 4.dp)
                        ) {
                            val bars = 18
                            val bw = size.width / (bars * 1.4f)
                            for (i in 0 until bars) {
                                val h = size.height * (0.28f + 0.65f * ((i * 37 % 10) / 10f))
                                drawRoundRect(
                                    color = palette.primaryAccent.copy(alpha = 0.85f),
                                    topLeft = Offset(i * bw * 1.4f, size.height - h),
                                    size = Size(bw, h),
                                    cornerRadius = CornerRadius(2f, 2f)
                                )
                            }
                        }
                    }
                }

                UiComponentId.PLAYER_SEEKBAR -> {
                    PreviewSelectableBlock(
                        isSelected = isSel,
                        accent = palette.primaryAccent,
                        onClick = { onSelectComponent(slot.componentId) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(palette.sliderTrack)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.58f)
                                    .height(4.dp)
                                    .background(palette.sliderProgress)
                            )
                        }
                    }
                }

                UiComponentId.PLAYER_TRANSPORT_CONTROLS -> {
                    PreviewSelectableBlock(
                        isSelected = isSel,
                        accent = palette.primaryAccent,
                        onClick = { onSelectComponent(slot.componentId) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.SkipPrevious,
                                contentDescription = null,
                                tint = palette.primaryIcon,
                                modifier = Modifier.size(16.dp)
                            )
                            val btnShape = if (draft.componentStyle.buttonStyle == UiButtonStyle.PILL) {
                                RoundedCornerShape(14.dp)
                            } else {
                                RoundedCornerShape(cardCorner)
                            }
                            val btnFill = when (draft.componentStyle.buttonStyle) {
                                UiButtonStyle.OUTLINED -> Color.Transparent
                                UiButtonStyle.GLASS -> palette.primaryAccent.copy(alpha = 0.24f)
                                UiButtonStyle.TONAL -> palette.primaryAccent.copy(alpha = 0.26f)
                                UiButtonStyle.FILLED, UiButtonStyle.PILL -> palette.buttonBackground
                            }
                            val btnContent = when (draft.componentStyle.buttonStyle) {
                                UiButtonStyle.OUTLINED, UiButtonStyle.GLASS, UiButtonStyle.TONAL -> palette.primaryAccent
                                UiButtonStyle.FILLED, UiButtonStyle.PILL -> palette.buttonContent
                            }
                            Box(
                                modifier = Modifier
                                    .size(width = if (draft.componentStyle.buttonStyle == UiButtonStyle.PILL) 34.dp else 26.dp, height = 26.dp)
                                    .clip(btnShape)
                                    .background(btnFill)
                                    .border(
                                        width = if (draft.componentStyle.buttonStyle == UiButtonStyle.OUTLINED) 1.dp else 0.dp,
                                        color = palette.primaryAccent,
                                        shape = btnShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Outlined.Pause,
                                    contentDescription = null,
                                    tint = btnContent,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Icon(
                                Icons.Outlined.SkipNext,
                                contentDescription = null,
                                tint = palette.primaryIcon,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                UiComponentId.PLAYER_ACTION_DOCK,
                UiComponentId.PLAYER_LIBRARY_PROMPT -> {
                    PreviewSelectableBlock(
                        isSelected = isSel,
                        accent = palette.primaryAccent,
                        onClick = { onSelectComponent(slot.componentId) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        MiniPreviewPanel(surfaceVar, palette.border, cardCorner) {
                            Text(
                                text = slot.componentId.displayName,
                                color = palette.secondaryText,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }

                else -> Unit
            }
        }
    }
}

@Composable
private fun PreviewLibraryStage(
    layoutSlots: List<com.auralis.audio.domain.model.ScreenComponentSlot>,
    palette: AuralisSemanticColors,
    surfaceColor: Color,
    surfaceVar: Color,
    cardCorner: Dp,
    fontFamily: FontFamily,
    selectedComponentId: UiComponentId?,
    onSelectComponent: (UiComponentId) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        layoutSlots.forEach { slot ->
            val isSel = selectedComponentId == slot.componentId
            PreviewSelectableBlock(
                isSelected = isSel,
                accent = palette.primaryAccent,
                onClick = { onSelectComponent(slot.componentId) },
                modifier = Modifier.fillMaxWidth()
            ) {
                when (slot.componentId) {
                    UiComponentId.LIB_CATEGORY_TABS -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MiniPreviewChip("Songs", palette.primaryAccent, surfaceVar)
                            MiniPreviewChip("Albums", palette.secondaryText, surfaceColor)
                            MiniPreviewChip("Artists", palette.secondaryText, surfaceColor)
                        }
                    }
                    UiComponentId.LIB_SEARCH_AND_SORT -> {
                        MiniPreviewPanel(surfaceVar, palette.border, cardCorner) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Search tracks & folders…", color = palette.secondaryText, fontFamily = fontFamily, style = MaterialTheme.typography.labelSmall)
                                Icon(Icons.Outlined.Search, contentDescription = null, tint = palette.secondaryIcon, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                    UiComponentId.LIB_QUICK_ACTIONS -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MiniPreviewChip("Play All", palette.primaryAccent, surfaceColor)
                            MiniPreviewChip("Shuffle", palette.secondaryAccent, surfaceColor)
                        }
                    }
                    UiComponentId.LIB_CONTENT_LIST -> {
                        MiniPreviewPanel(surfaceColor, palette.border, cardCorner) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf("Midnight Horizon · FLAC", "Velvet Static · 24/96", "Subharmonic Drift · WAV").forEachIndexed { idx, row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = row,
                                            color = if (idx == 0) palette.primaryAccent else palette.primaryText,
                                            fontFamily = fontFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                        Text("04:12", color = palette.secondaryText, fontSize = 9.sp)
                                    }
                                }
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun PreviewDrawerStage(
    draft: UiConfig,
    layoutSlots: List<com.auralis.audio.domain.model.ScreenComponentSlot>,
    trackTitle: String,
    palette: AuralisSemanticColors,
    surfaceColor: Color,
    surfaceVar: Color,
    cardCorner: Dp,
    fontFamily: FontFamily,
    selectedComponentId: UiComponentId?,
    onSelectComponent: (UiComponentId) -> Unit
) {
    Row(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .clip(RoundedCornerShape(10.dp))
                .background(surfaceColor)
                .border(1.dp, palette.border, RoundedCornerShape(10.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            layoutSlots.forEach { slot ->
                PreviewSelectableBlock(
                    isSelected = selectedComponentId == slot.componentId,
                    accent = palette.primaryAccent,
                    onClick = { onSelectComponent(slot.componentId) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    when (slot.componentId) {
                        UiComponentId.DRAWER_BRAND_HEADER -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Outlined.GraphicEq, contentDescription = null, tint = palette.primaryAccent, modifier = Modifier.size(16.dp))
                                Text("AURALIS AUDIO", color = palette.primaryText, fontWeight = FontWeight.Bold, fontFamily = fontFamily, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        UiComponentId.DRAWER_NOW_PLAYING_CARD -> {
                            MiniPreviewPanel(surfaceVar, palette.border, cardCorner) {
                                Text(trackTitle, color = palette.primaryText, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                        UiComponentId.DRAWER_NAV_ITEMS -> {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                listOf("Dashboard", "Library", "Equalizer", "Audio Effects", "UI Studio", "Settings").forEachIndexed { idx, label ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            when (idx) {
                                                1 -> Icons.Outlined.LibraryMusic
                                                2 -> Icons.Outlined.Equalizer
                                                5 -> Icons.Outlined.Settings
                                                else -> Icons.Outlined.Menu
                                            },
                                            contentDescription = null,
                                            tint = if (idx == 0) palette.selectedState else palette.secondaryIcon,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = label,
                                            color = if (idx == 0) palette.selectedState else palette.primaryText,
                                            style = MaterialTheme.typography.labelSmall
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
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(palette.surfaceBackground.copy(alpha = 0.4f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = draft.designSystem.displayName,
                color = palette.secondaryText,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun PreviewMiniPlayerStage(
    draft: UiConfig,
    layoutSlots: List<com.auralis.audio.domain.model.ScreenComponentSlot>,
    trackTitle: String,
    artBitmap: ImageBitmap?,
    palette: AuralisSemanticColors,
    surfaceColor: Color,
    cardCorner: Dp,
    fontFamily: FontFamily,
    selectedComponentId: UiComponentId?,
    onSelectComponent: (UiComponentId) -> Unit
) {
    val visibleSet = remember(layoutSlots) { layoutSlots.map { it.componentId }.toSet() }
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Bottom
    ) {
        Text(
            text = "Mini-player docks directly above primary navigation",
            color = palette.secondaryText,
            style = MaterialTheme.typography.labelSmall
        )
        Spacer(modifier = Modifier.height(10.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(cardCorner),
            color = surfaceColor,
            border = BorderStroke(1.dp, palette.border)
        ) {
            Column {
                if (UiComponentId.MINI_PROGRESS_BAR in visibleSet) {
                    PreviewSelectableBlock(
                        isSelected = selectedComponentId == UiComponentId.MINI_PROGRESS_BAR,
                        accent = palette.primaryAccent,
                        onClick = { onSelectComponent(UiComponentId.MINI_PROGRESS_BAR) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(palette.sliderTrack)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.45f)
                                    .height(3.dp)
                                    .background(palette.sliderProgress)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = if (draft.componentStyle.compactDensity) 6.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (UiComponentId.MINI_ARTWORK in visibleSet) {
                        PreviewSelectableBlock(
                            isSelected = selectedComponentId == UiComponentId.MINI_ARTWORK,
                            accent = palette.primaryAccent,
                            onClick = { onSelectComponent(UiComponentId.MINI_ARTWORK) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(palette.primaryAccent.copy(alpha = 0.25f))
                            ) {
                                if (artBitmap != null) {
                                    Image(bitmap = artBitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                }
                            }
                        }
                    }
                    PreviewSelectableBlock(
                        isSelected = selectedComponentId == UiComponentId.MINI_TRACK_INFO,
                        accent = palette.primaryAccent,
                        onClick = { onSelectComponent(UiComponentId.MINI_TRACK_INFO) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 2.dp)) {
                            Text(trackTitle, color = palette.primaryText, fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            Text("01:42 · 04:10", color = palette.secondaryText, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (UiComponentId.MINI_PREV_BUTTON in visibleSet) {
                        PreviewSelectableBlock(
                            isSelected = selectedComponentId == UiComponentId.MINI_PREV_BUTTON,
                            accent = palette.primaryAccent,
                            onClick = { onSelectComponent(UiComponentId.MINI_PREV_BUTTON) }
                        ) {
                            Icon(Icons.Outlined.SkipPrevious, contentDescription = null, tint = palette.primaryIcon, modifier = Modifier.size(18.dp))
                        }
                    }
                    PreviewSelectableBlock(
                        isSelected = selectedComponentId == UiComponentId.MINI_PLAY_PAUSE_BUTTON,
                        accent = palette.primaryAccent,
                        onClick = { onSelectComponent(UiComponentId.MINI_PLAY_PAUSE_BUTTON) }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(palette.buttonBackground),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = palette.buttonContent, modifier = Modifier.size(16.dp))
                        }
                    }
                    if (UiComponentId.MINI_NEXT_BUTTON in visibleSet) {
                        PreviewSelectableBlock(
                            isSelected = selectedComponentId == UiComponentId.MINI_NEXT_BUTTON,
                            accent = palette.primaryAccent,
                            onClick = { onSelectComponent(UiComponentId.MINI_NEXT_BUTTON) }
                        ) {
                            Icon(Icons.Outlined.SkipNext, contentDescription = null, tint = palette.primaryIcon, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewBottomNavFocusStage(
    draft: UiConfig,
    palette: AuralisSemanticColors,
    surfaceColor: Color,
    surfaceVar: Color,
    cardCorner: Dp,
    fontFamily: FontFamily,
    selectedComponentId: UiComponentId?,
    onSelectComponent: (UiComponentId) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        MiniPreviewPanel(surfaceColor, palette.border, cardCorner) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "${draft.navigation.navBarPosition.displayName} · ${draft.navigation.navBarStyle.displayName}",
                    color = palette.primaryText,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelMedium
                )
                Text(
                    text = "Visible tabs: ${draft.navigation.visibleBottomTabs().joinToString(" · ") { draft.navigation.labelFor(it) }}",
                    color = palette.secondaryText,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
        PreviewSelectableBlock(
            isSelected = selectedComponentId == UiComponentId.NAV_TAB_BAR,
            accent = palette.primaryAccent,
            onClick = { onSelectComponent(UiComponentId.NAV_TAB_BAR) },
            modifier = Modifier.fillMaxWidth()
        ) {
            MiniPreviewNavBar(draft, palette, surfaceVar)
        }
    }
}

@Composable
private fun PreviewAudioDspStage(
    screen: CustomizableScreenId,
    draft: UiConfig,
    layoutSlots: List<com.auralis.audio.domain.model.ScreenComponentSlot>,
    palette: AuralisSemanticColors,
    surfaceColor: Color,
    surfaceVar: Color,
    cardCorner: Dp,
    fontFamily: FontFamily,
    selectedComponentId: UiComponentId?,
    onSelectComponent: (UiComponentId) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val headerComp = layoutSlots.firstOrNull()?.componentId ?: UiComponentId.EQ_HEADER_AND_TABS
        PreviewSelectableBlock(
            isSelected = selectedComponentId == headerComp,
            accent = palette.primaryAccent,
            onClick = { onSelectComponent(headerComp) },
            modifier = Modifier.fillMaxWidth()
        ) {
            MiniPreviewPanel(surfaceColor, palette.border, cardCorner) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${screen.displayName} Rack", color = palette.primaryText, fontFamily = fontFamily, style = MaterialTheme.typography.labelLarge)
                    Text("Preamp: ${draft.componentStyle.preampPlacement.displayName}", color = palette.primaryAccent, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        val mainComp = when (screen) {
            CustomizableScreenId.GRAPHIC_EQ -> UiComponentId.EQ_GRAPHIC_SLIDERS
            CustomizableScreenId.PARAMETRIC_EQ -> UiComponentId.PEQ_FREQUENCY_GRAPH
            CustomizableScreenId.TONE -> UiComponentId.TONE_ROTARY_DIALS
            else -> UiComponentId.FX_STEREO_MATRIX
        }
        PreviewSelectableBlock(
            isSelected = selectedComponentId == mainComp,
            accent = palette.primaryAccent,
            onClick = { onSelectComponent(mainComp) },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (draft.componentStyle.preampPlacement == PreampPlacement.LEFT && screen == CustomizableScreenId.GRAPHIC_EQ) {
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(92.dp)
                            .clip(RoundedCornerShape(cardCorner))
                            .background(palette.secondaryAccent.copy(alpha = 0.25f))
                            .border(1.dp, palette.secondaryAccent, RoundedCornerShape(cardCorner))
                    )
                }
                MiniPreviewPanel(surfaceVar, palette.border, cardCorner, modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        listOf(0.45f, 0.72f, 0.56f, 0.35f, 0.68f, 0.82f, 0.60f).forEach { lvl ->
                            Box(
                                modifier = Modifier
                                    .width(10.dp)
                                    .height((72 * lvl).dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(palette.primaryAccent.copy(alpha = 0.85f))
                            )
                        }
                    }
                }
                if (draft.componentStyle.preampPlacement == PreampPlacement.RIGHT && screen == CustomizableScreenId.GRAPHIC_EQ) {
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height(92.dp)
                            .clip(RoundedCornerShape(cardCorner))
                            .background(palette.secondaryAccent.copy(alpha = 0.25f))
                            .border(1.dp, palette.secondaryAccent, RoundedCornerShape(cardCorner))
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewVisualizerBrowserStage(
    layoutSlots: List<com.auralis.audio.domain.model.ScreenComponentSlot>,
    palette: AuralisSemanticColors,
    surfaceColor: Color,
    surfaceVar: Color,
    cardCorner: Dp,
    fontFamily: FontFamily,
    selectedComponentId: UiComponentId?,
    onSelectComponent: (UiComponentId) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        layoutSlots.forEach { slot ->
            PreviewSelectableBlock(
                isSelected = selectedComponentId == slot.componentId,
                accent = palette.primaryAccent,
                onClick = { onSelectComponent(slot.componentId) },
                modifier = Modifier.fillMaxWidth()
            ) {
                when (slot.componentId) {
                    UiComponentId.VIS_BROWSER_SEARCH -> {
                        MiniPreviewPanel(surfaceVar, palette.border, cardCorner) {
                            Text("Search 300 visualizations…", color = palette.secondaryText, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    UiComponentId.VIS_BROWSER_CATEGORIES -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            MiniPreviewChip("All (300)", palette.primaryAccent, surfaceColor)
                            MiniPreviewChip("Oscilloscope", palette.secondaryAccent, surfaceColor)
                            MiniPreviewChip("3D", palette.secondaryText, surfaceColor)
                        }
                    }
                    UiComponentId.VIS_BROWSER_PRESETS -> {
                        MiniPreviewPanel(surfaceColor, palette.border, cardCorner) {
                            Text("Curated Visual Presets Row", color = palette.primaryText, fontFamily = fontFamily, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    UiComponentId.VIS_BROWSER_GRID -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("Aurora Flow", "Stereo XY Scope").forEachIndexed { idx, title ->
                                MiniPreviewPanel(
                                    surface = if (idx == 0) surfaceVar else surfaceColor,
                                    border = if (idx == 0) palette.primaryAccent else palette.border,
                                    corner = cardCorner,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(title, color = palette.primaryText, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun PreviewFullscreenVisualizerStage(
    layoutSlots: List<com.auralis.audio.domain.model.ScreenComponentSlot>,
    visName: String,
    palette: AuralisSemanticColors,
    surfaceColor: Color,
    cardCorner: Dp,
    fontFamily: FontFamily,
    selectedComponentId: UiComponentId?,
    onSelectComponent: (UiComponentId) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black.copy(alpha = 0.65f))
            .padding(8.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        if (layoutSlots.any { it.componentId == UiComponentId.FS_VIS_TOP_HUD }) {
            PreviewSelectableBlock(
                isSelected = selectedComponentId == UiComponentId.FS_VIS_TOP_HUD,
                accent = palette.primaryAccent,
                onClick = { onSelectComponent(UiComponentId.FS_VIS_TOP_HUD) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(visName, color = Color.White, fontFamily = fontFamily, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    Text("60 FPS · GLES 3.0", color = palette.primaryAccent, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (layoutSlots.any { it.componentId == UiComponentId.FS_VIS_ENGINE_CONTROLS }) {
            PreviewSelectableBlock(
                isSelected = selectedComponentId == UiComponentId.FS_VIS_ENGINE_CONTROLS,
                accent = palette.primaryAccent,
                onClick = { onSelectComponent(UiComponentId.FS_VIS_ENGINE_CONTROLS) },
                modifier = Modifier.fillMaxWidth()
            ) {
                MiniPreviewPanel(surfaceColor.copy(alpha = 0.65f), palette.border, cardCorner) {
                    Text("Quick Scope & Palette Tuning Drawer", color = palette.primaryText, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (layoutSlots.any { it.componentId == UiComponentId.FS_VIS_TRANSPORT_HUD }) {
            PreviewSelectableBlock(
                isSelected = selectedComponentId == UiComponentId.FS_VIS_TRANSPORT_HUD,
                accent = palette.primaryAccent,
                onClick = { onSelectComponent(UiComponentId.FS_VIS_TRANSPORT_HUD) },
                modifier = Modifier.fillMaxWidth()
            ) {
                MiniPreviewPanel(surfaceColor.copy(alpha = 0.72f), palette.primaryAccent.copy(alpha = 0.5f), cardCorner) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.SkipPrevious, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Icon(Icons.Outlined.Pause, contentDescription = null, tint = palette.primaryAccent, modifier = Modifier.size(18.dp))
                        Icon(Icons.Outlined.SkipNext, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewSettingsStage(
    layoutSlots: List<com.auralis.audio.domain.model.ScreenComponentSlot>,
    palette: AuralisSemanticColors,
    surfaceColor: Color,
    surfaceVar: Color,
    cardCorner: Dp,
    fontFamily: FontFamily,
    selectedComponentId: UiComponentId?,
    onSelectComponent: (UiComponentId) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        layoutSlots.take(4).forEachIndexed { idx, slot ->
            PreviewSelectableBlock(
                isSelected = selectedComponentId == slot.componentId,
                accent = palette.primaryAccent,
                onClick = { onSelectComponent(slot.componentId) },
                modifier = Modifier.fillMaxWidth()
            ) {
                MiniPreviewPanel(
                    surface = if (idx == 0) surfaceVar else surfaceColor,
                    border = if (idx == 0) palette.primaryAccent.copy(alpha = 0.6f) else palette.border,
                    corner = cardCorner
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = slot.componentId.displayName,
                            color = palette.primaryText,
                            fontFamily = fontFamily,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(slot.sizePreset.displayName, color = palette.primaryAccent, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPreviewPanel(
    surface: Color,
    border: Color,
    corner: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(corner),
        color = surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, border)
    ) {
        Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            content()
        }
    }
}

@Composable
private fun MiniPreviewChip(text: String, accent: Color, surface: Color) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = surface,
        contentColor = accent,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.6f))
    ) {
        Text(
            text = text,
            color = accent,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
        )
    }
}

@Composable
private fun MiniPreviewNavBar(
    draft: UiConfig,
    palette: AuralisSemanticColors,
    surfaceVar: Color
) {
    val tabs = draft.navigation.visibleBottomTabs()
    val corner = if (draft.navigation.navBarPosition == UiNavBarPosition.FLOATING ||
        draft.navigation.navBarStyle == UiNavBarStyle.LIQUID_CAPSULE
    ) 18.dp else 8.dp
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(corner),
        color = surfaceVar,
        contentColor = palette.primaryText,
        border = BorderStroke(
            1.dp,
            if (draft.navigation.navBarStyle == UiNavBarStyle.NEON_EDGE) palette.selectedState else palette.border
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            tabs.forEachIndexed { i, tabId ->
                Text(
                    text = if (draft.navigation.showNavLabels) draft.navigation.labelFor(tabId) else "•",
                    color = if (i == 1) palette.selectedState else palette.secondaryIcon,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (i == 1) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}
