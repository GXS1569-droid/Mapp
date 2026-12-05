package com.auralis.audio.ui.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.auralis.audio.domain.model.ComponentAlignment
import com.auralis.audio.domain.model.ComponentSizePreset
import com.auralis.audio.domain.model.ScreenComponentSlot
import com.auralis.audio.domain.model.UiAnimationConfig
import com.auralis.audio.domain.model.UiBackgroundMode
import com.auralis.audio.domain.model.UiConfig
import com.auralis.audio.domain.model.UiDesignSystem
import com.auralis.audio.domain.model.UiDesignSystemDefaults
import com.auralis.audio.domain.model.UiFontFamilyOption
import com.auralis.audio.domain.model.UiFontWeightPreset
import com.auralis.audio.domain.model.UiTransitionCurve
import com.auralis.audio.domain.model.UiTypographyConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

val LocalAuralisUiConfig = staticCompositionLocalOf {
    UiDesignSystemDefaults.presetFor(UiDesignSystem.MODERN_GLASS)
}

val LocalAuralisMotionReduced = staticCompositionLocalOf { false }

@Composable
fun rememberSystemReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1.0f
            ) == 0f
        }.getOrDefault(false)
    }
}

fun resolveTypography(config: UiTypographyConfig): Typography {
    val sanitized = config.sanitized()
    val fontFamily = when (sanitized.fontFamily) {
        UiFontFamilyOption.DEFAULT -> FontFamily.Default
        UiFontFamilyOption.SANS_SERIF -> FontFamily.SansSerif
        UiFontFamilyOption.ROUNDED -> FontFamily.SansSerif
        UiFontFamilyOption.SERIF -> FontFamily.Serif
        UiFontFamilyOption.MONOSPACE -> FontFamily.Monospace
    }
    val headingWeight = when (sanitized.weightPreset) {
        UiFontWeightPreset.LIGHT -> FontWeight.Medium
        UiFontWeightPreset.REGULAR -> FontWeight.Bold
        UiFontWeightPreset.BOLD -> FontWeight.ExtraBold
    }
    val titleWeight = when (sanitized.weightPreset) {
        UiFontWeightPreset.LIGHT -> FontWeight.Normal
        UiFontWeightPreset.REGULAR -> FontWeight.SemiBold
        UiFontWeightPreset.BOLD -> FontWeight.Bold
    }
    val bodyWeight = when (sanitized.weightPreset) {
        UiFontWeightPreset.LIGHT -> FontWeight.Light
        UiFontWeightPreset.REGULAR -> FontWeight.Normal
        UiFontWeightPreset.BOLD -> FontWeight.Medium
    }
    val labelWeight = when (sanitized.weightPreset) {
        UiFontWeightPreset.LIGHT -> FontWeight.Normal
        UiFontWeightPreset.REGULAR -> FontWeight.Medium
        UiFontWeightPreset.BOLD -> FontWeight.SemiBold
    }
    val features = if (sanitized.tabularNumerals) "tnum" else null
    val scale = sanitized.fontScale
    val trackingShift = sanitized.letterSpacingEm

    fun scaledStyle(
        baseSp: Float,
        lineHeightSp: Float,
        weight: FontWeight,
        baseTrackingSp: Float = 0f,
        familyOverride: FontFamily = fontFamily
    ): TextStyle = TextStyle(
        fontFamily = familyOverride,
        fontWeight = weight,
        fontSize = (baseSp * scale).sp,
        lineHeight = (lineHeightSp * scale).sp,
        letterSpacing = (baseTrackingSp + trackingShift * baseSp).sp,
        fontFeatureSettings = features
    )

    return Typography(
        displaySmall = scaledStyle(30f, 36f, headingWeight, -0.5f),
        headlineMedium = scaledStyle(24f, 30f, headingWeight, -0.3f),
        headlineSmall = scaledStyle(20f, 26f, headingWeight, -0.2f),
        titleLarge = scaledStyle(18f, 24f, titleWeight, -0.15f),
        titleMedium = scaledStyle(15.5f, 21f, titleWeight, 0f),
        titleSmall = scaledStyle(13.5f, 18f, titleWeight, 0f),
        bodyLarge = scaledStyle(14.5f, 20f, bodyWeight, 0f),
        bodyMedium = scaledStyle(13f, 18f, bodyWeight, 0f),
        bodySmall = scaledStyle(11.5f, 16f, bodyWeight, 0f),
        labelLarge = scaledStyle(12.5f, 16f, labelWeight, 0.15f),
        labelMedium = scaledStyle(
            baseSp = 11f,
            lineHeightSp = 14f,
            weight = labelWeight,
            baseTrackingSp = 0.2f,
            familyOverride = fontFamily
        ),
        labelSmall = scaledStyle(
            baseSp = 10f,
            lineHeightSp = 13f,
            weight = labelWeight,
            baseTrackingSp = 0.25f,
            familyOverride = fontFamily
        )
    )
}

object AuralisSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

object AuralisCornerRadius {
    val xs = 6.dp
    val sm = 10.dp
    val md = 14.dp
    val lg = 20.dp
    val xl = 28.dp
}

object AuralisIconSize {
    val xs = 14.dp
    val sm = 18.dp
    val md = 20.dp
    val lg = 24.dp
    val hero = 28.dp
}

object AuralisTouchTarget {
    val min = 48.dp
    val compactChip = 40.dp
}

@Composable
fun AuralisSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    leadingIcon: ImageVector? = null,
    badgeText: String? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leadingIcon != null) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.13f)
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.58f),
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.30f)
                                )
                            ),
                            shape = RoundedCornerShape(9.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!badgeText.isNullOrBlank()) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.defaultMinSize(minHeight = 36.dp)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun AuralisFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    countBadge: String? = null
) {
    val uiConfig = LocalAuralisUiConfig.current
    val semanticColors = LocalAuralisSemanticColors.current
    val reducedMotion = LocalAuralisMotionReduced.current
    val animMs = if (uiConfig.animation.enabled && !(uiConfig.animation.respectReducedMotion && reducedMotion)) {
        uiConfig.animation.durationMs(180)
    } else {
        0
    }
    val pillRadius = when (uiConfig.designSystem) {
        UiDesignSystem.MINIMAL_FUSION -> 4.dp
        UiDesignSystem.LIQUID_UI -> 22.dp
        else -> (uiConfig.componentStyle.cornerRadiusDp * 0.65f).coerceIn(8f, 18f).dp
    }
    val targetBg = if (selected) {
        semanticColors.selectedState.copy(alpha = if (uiConfig.designSystem == UiDesignSystem.NEON_FLOW) 0.22f else 0.16f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = uiConfig.colors.surfaceAlpha)
    }
    val targetBorder = if (selected) {
        semanticColors.selectedState.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)
    }
    val targetText = if (selected) semanticColors.selectedState else MaterialTheme.colorScheme.onSurfaceVariant

    val bg by animateColorAsState(targetBg, tween(animMs), label = "pill_bg")
    val borderColor by animateColorAsState(targetBorder, tween(animMs), label = "pill_border")
    val contentColor by animateColorAsState(targetText, tween(animMs), label = "pill_fg")

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = AuralisTouchTarget.compactChip)
            .clip(RoundedCornerShape(pillRadius))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(pillRadius),
        color = bg,
        contentColor = contentColor,
        border = BorderStroke(
            width = if (selected) 1.2.dp else uiConfig.componentStyle.borderWidthDp.coerceIn(0.6f, 1.2f).dp,
            color = borderColor
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (!countBadge.isNullOrBlank()) {
                Text(
                    text = countBadge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (selected) semanticColors.selectedState else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun AuralisArtworkPlayBadge(
    modifier: Modifier = Modifier,
    sizeDp: Dp = 28.dp
) {
    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.62f))
            .padding(2.dp),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.PlayArrow,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(sizeDp * 0.62f)
        )
    }
}

@Composable
fun AuralisEmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    primaryActionLabel: String? = null,
    onPrimaryAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null
) {
    AuralisStyledSurface(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                modifier = Modifier.size(52.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            val hasPrimary = primaryActionLabel != null && onPrimaryAction != null
            val hasSecondary = secondaryActionLabel != null && onSecondaryAction != null
            if (hasPrimary || hasSecondary) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = if (hasPrimary && hasSecondary) Modifier.fillMaxWidth() else Modifier,
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasPrimary) {
                        Button(
                            onClick = onPrimaryAction!!,
                            modifier = if (hasSecondary) Modifier.weight(1f) else Modifier
                        ) {
                            Text(
                                text = primaryActionLabel!!,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (hasSecondary) {
                        OutlinedButton(
                            onClick = onSecondaryAction!!,
                            modifier = if (hasPrimary) Modifier.weight(1f) else Modifier
                        ) {
                            Text(
                                text = secondaryActionLabel!!,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun rememberCustomBackdropBitmap(uriString: String?): ImageBitmap? {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = uriString) {
        value = if (uriString.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                loadDownsampledImageBitmap(context, uriString, maxDimension = 1080)
            }
        }
    }
    return bitmap
}

private fun loadDownsampledImageBitmap(
    context: Context,
    uriString: String,
    maxDimension: Int
): ImageBitmap? = runCatching {
    val uri = Uri.parse(uriString)
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input, null, bounds)
    }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sampleSize = 1
    while ((bounds.outWidth / sampleSize) > maxDimension || (bounds.outHeight / sampleSize) > maxDimension) {
        sampleSize *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val bmp = context.contentResolver.openInputStream(uri)?.use { input ->
        BitmapFactory.decodeStream(input, null, decodeOpts)
    } ?: return null
    bmp.asImageBitmap()
}.getOrNull()

/**
 * Full-bleed responsive design system backdrop layer rendering Solid, Gradient, Blurred Album Art,
 * or User Custom Image backgrounds overlaid with design-system-specific optical atmosphere
 * (Modern Glass frosted shimmer, Minimal Fusion flat discipline, Neon Flow cyber aura, or Liquid UI
 * organic flowing blobs).
 */
@Composable
fun AuralisBackdropLayer(
    uiConfig: UiConfig,
    albumArtBitmap: ImageBitmap?,
    isPlaying: Boolean,
    spectrumEnergy: Float,
    modifier: Modifier = Modifier
) {
    val reducedMotion = LocalAuralisMotionReduced.current
    val animationsActive = uiConfig.animation.enabled && !(uiConfig.animation.respectReducedMotion && reducedMotion)

    val bgPrimary = MaterialTheme.colorScheme.background
    val accent = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val gradStart = Color(uiConfig.colors.gradientStartArgb)
    val gradEnd = Color(uiConfig.colors.gradientEndArgb)

    val customImageBitmap = if (uiConfig.background.mode == UiBackgroundMode.CUSTOM_IMAGE) {
        rememberCustomBackdropBitmap(uiConfig.background.customImageUri)
    } else {
        null
    }

    val phase = if (animationsActive && uiConfig.designSystem == UiDesignSystem.LIQUID_UI) {
        val transition = rememberInfiniteTransition(label = "liquid_backdrop")
        val duration = uiConfig.animation.durationMs(9500).coerceAtLeast(3000)
        val animatedPhase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = duration, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "liquid_phase"
        )
        animatedPhase
    } else {
        0.65f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgPrimary)
    ) {
        // Base image backdrop when configured for Album Art or Custom Image
        val chosenBitmap: ImageBitmap? = when (uiConfig.background.mode) {
            UiBackgroundMode.ALBUM_ART -> albumArtBitmap
            UiBackgroundMode.CUSTOM_IMAGE -> customImageBitmap ?: albumArtBitmap
            else -> null
        }

        if (chosenBitmap != null) {
            val blurDp = uiConfig.background.backdropBlurDp
            val imageMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && blurDp > 0.5f) {
                Modifier
                    .fillMaxSize()
                    .blur(blurDp.dp)
            } else {
                Modifier.fillMaxSize()
            }
            Image(
                bitmap = chosenBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = imageMod.alpha(uiConfig.background.backdropAlpha)
            )
        }

        // Design-system atmospheric canvas layer
        val reactiveBoost = if (uiConfig.background.audioReactiveTint && uiConfig.animation.audioReactiveGlow && isPlaying) {
            spectrumEnergy.coerceIn(0f, 1f) * 0.16f
        } else {
            0f
        }

        when (uiConfig.designSystem) {
            UiDesignSystem.MODERN_GLASS -> {
                val baseOverlayAlpha = if (chosenBitmap != null) 0.56f else 0.94f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    gradStart.copy(alpha = (baseOverlayAlpha - 0.12f).coerceIn(0.3f, 0.95f)),
                                    bgPrimary.copy(alpha = (baseOverlayAlpha + 0.14f).coerceIn(0.55f, 0.98f))
                                )
                            )
                        )
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.13f + reactiveBoost),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.18f, size.height * 0.14f),
                            radius = size.width * 0.85f
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                secondary.copy(alpha = 0.11f + reactiveBoost * 0.6f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.85f, size.height * 0.72f),
                            radius = size.width * 0.8f
                        )
                    )
                }
            }

            UiDesignSystem.MINIMAL_FUSION -> {
                val veilAlpha = if (chosenBitmap != null) 0.84f else 1.0f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgPrimary.copy(alpha = veilAlpha))
                )
            }

            UiDesignSystem.NEON_FLOW -> {
                val veilAlpha = if (chosenBitmap != null) 0.72f else 0.96f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    gradStart.copy(alpha = veilAlpha),
                                    gradEnd.copy(alpha = 0.97f)
                                )
                            )
                        )
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.16f + reactiveBoost * 1.25f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.18f),
                            radius = size.width * 0.95f
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                secondary.copy(alpha = 0.12f + reactiveBoost * 0.8f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.2f, size.height * 0.82f),
                            radius = size.width * 0.75f
                        )
                    )
                }
            }

            UiDesignSystem.LIQUID_UI -> {
                val veilAlpha = if (chosenBitmap != null) 0.64f else 0.92f
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    gradStart.copy(alpha = veilAlpha),
                                    gradEnd.copy(alpha = 0.95f)
                                )
                            )
                        )
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx1 = size.width * (0.28f + 0.14f * cos(phase))
                    val cy1 = size.height * (0.20f + 0.08f * sin(phase * 0.9f))
                    val cx2 = size.width * (0.76f + 0.12f * sin(phase * 1.1f))
                    val cy2 = size.height * (0.58f + 0.10f * cos(phase * 0.8f))
                    val cx3 = size.width * (0.42f + 0.16f * cos(phase + 2.1f))
                    val cy3 = size.height * (0.85f + 0.06f * sin(phase + 1.4f))

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.22f + reactiveBoost),
                                Color.Transparent
                            ),
                            center = Offset(cx1, cy1),
                            radius = size.width * 0.78f
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                secondary.copy(alpha = 0.20f + reactiveBoost * 0.8f),
                                Color.Transparent
                            ),
                            center = Offset(cx2, cy2),
                            radius = size.width * 0.82f
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            center = Offset(cx3, cy3),
                            radius = size.width * 0.7f
                        )
                    )
                }
            }
        }
    }
}

/**
 * Design-system-aware container surface matching Modern Glass, Minimal Fusion, Neon Flow, or Liquid UI.
 */
@Composable
fun AuralisStyledSurface(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    cornerRadiusOverride: Dp? = null,
    contentPadding: Dp? = null,
    borderColorOverride: Color? = null,
    surfaceColorOverride: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val uiConfig = LocalAuralisUiConfig.current
    val style = uiConfig.componentStyle
    val radius = cornerRadiusOverride ?: style.cornerRadiusDp.dp
    val pad = contentPadding ?: style.cardPaddingDp.dp
    val surfaceAlpha = uiConfig.colors.surfaceAlpha.coerceIn(0.25f, 1.0f)

    val baseSurfaceColor = surfaceColorOverride ?: when (uiConfig.designSystem) {
        UiDesignSystem.MODERN_GLASS -> MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha)
        UiDesignSystem.MINIMAL_FUSION -> MaterialTheme.colorScheme.surface
        UiDesignSystem.NEON_FLOW -> MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha.coerceAtLeast(0.84f))
        UiDesignSystem.LIQUID_UI -> MaterialTheme.colorScheme.surface.copy(alpha = surfaceAlpha)
    }

    val borderColor = borderColorOverride ?: when {
        highlighted -> MaterialTheme.colorScheme.primary.copy(
            alpha = if (uiConfig.designSystem == UiDesignSystem.NEON_FLOW) 0.92f else 0.68f
        )
        uiConfig.designSystem == UiDesignSystem.MODERN_GLASS ->
            Color.White.copy(alpha = 0.14f)
        uiConfig.designSystem == UiDesignSystem.NEON_FLOW ->
            MaterialTheme.colorScheme.outline.copy(alpha = 0.72f)
        uiConfig.designSystem == UiDesignSystem.LIQUID_UI ->
            MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
        else ->
            MaterialTheme.colorScheme.outline.copy(alpha = 0.60f)
    }

    val borderWidth = if (style.borderWidthDp <= 0.05f) 0.dp else style.borderWidthDp.dp
    val elevation = if (uiConfig.designSystem == UiDesignSystem.MINIMAL_FUSION) {
        0.dp
    } else {
        style.shadowElevationDp.dp
    }

    val frostStrength = (uiConfig.colors.blurIntensityDp / 36f).coerceIn(0f, 1f)
    val primaryAccent = MaterialTheme.colorScheme.primary
    val secondaryAccent = MaterialTheme.colorScheme.secondary
    val modernGlassBorder = Brush.linearGradient(
        colors = if (highlighted) {
            listOf(
                primaryAccent.copy(alpha = 0.92f),
                secondaryAccent.copy(alpha = 0.58f),
                Color.White.copy(alpha = 0.20f)
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.20f),
                primaryAccent.copy(alpha = 0.30f),
                secondaryAccent.copy(alpha = 0.20f)
            )
        }
    )
    val resolvedBorder = when {
        borderWidth <= 0.dp -> null
        borderColorOverride != null -> BorderStroke(borderWidth, borderColorOverride)
        uiConfig.designSystem == UiDesignSystem.MODERN_GLASS ->
            BorderStroke(borderWidth, modernGlassBorder)
        else -> BorderStroke(borderWidth, borderColor)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(radius),
        color = baseSurfaceColor,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = if (uiConfig.designSystem == UiDesignSystem.MINIMAL_FUSION) 0.dp else 1.dp,
        shadowElevation = elevation,
        border = resolvedBorder
    ) {
        val innerModifier = when (uiConfig.designSystem) {
            UiDesignSystem.MODERN_GLASS -> Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.055f + frostStrength * 0.055f),
                            primaryAccent.copy(alpha = if (highlighted) 0.075f else 0.035f),
                            secondaryAccent.copy(alpha = 0.025f),
                            Color.Transparent
                        )
                    )
                )
                .padding(pad)

            UiDesignSystem.LIQUID_UI -> Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.06f + frostStrength * 0.06f),
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.03f + frostStrength * 0.04f)
                        )
                    )
                )
                .padding(pad)

            UiDesignSystem.NEON_FLOW -> Modifier
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = if (highlighted) 0.14f else 0.04f),
                            Color.Transparent
                        )
                    )
                )
                .padding(pad)

            UiDesignSystem.MINIMAL_FUSION -> Modifier.padding(pad)
        }
        Column(modifier = innerModifier, content = content)
    }
}

/**
 * Wraps an individual screen component slot, enforcing visibility, horizontal alignment, size factor,
 * and post-section spacing defined in the active [ScreenLayoutConfig].
 */
@Composable
fun AuralisSectionSlotWrapper(
    slot: ScreenComponentSlot,
    modifier: Modifier = Modifier,
    content: @Composable (sizePreset: ComponentSizePreset) -> Unit
) {
    if (!slot.visible) return
    val uiConfig = LocalAuralisUiConfig.current
    val compactAdjustment = if (uiConfig.componentStyle.compactDensity) -4 else 0
    val globalSpacingDelta = (uiConfig.componentStyle.sectionSpacingDp - 12f).toInt()
    val afterGap = (slot.spacingAfterDp + globalSpacingDelta + compactAdjustment).coerceIn(0, 36).dp

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val targetWidth = when (slot.alignment) {
            ComponentAlignment.STRETCH -> maxWidth
            ComponentAlignment.START,
            ComponentAlignment.CENTER,
            ComponentAlignment.END -> when (slot.sizePreset) {
                ComponentSizePreset.COMPACT -> maxWidth * 0.84f
                ComponentSizePreset.STANDARD -> maxWidth
                ComponentSizePreset.EXPANDED -> maxWidth
            }
        }
        val boxAlign = when (slot.alignment) {
            ComponentAlignment.STRETCH, ComponentAlignment.CENTER -> Alignment.TopCenter
            ComponentAlignment.START -> Alignment.TopStart
            ComponentAlignment.END -> Alignment.TopEnd
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = boxAlign
            ) {
                Box(modifier = Modifier.widthIn(max = targetWidth)) {
                    content(slot.sizePreset)
                }
            }
            if (afterGap > 0.dp) {
                Spacer(modifier = Modifier.height(afterGap))
            }
        }
    }
}

fun auralisEnterTransition(anim: UiAnimationConfig, reducedMotion: Boolean): EnterTransition {
    if (!anim.enabled || (anim.respectReducedMotion && reducedMotion)) {
        return EnterTransition.None
    }
    val ms = anim.durationMs(220)
    return when (anim.transitionCurve) {
        UiTransitionCurve.SNAPPY -> fadeIn(tween(ms, easing = FastOutSlowInEasing))
        UiTransitionCurve.SMOOTH -> fadeIn(tween(ms))
        UiTransitionCurve.SPRING -> fadeIn(tween(ms)) + scaleIn(
            initialScale = 0.965f,
            animationSpec = androidx.compose.animation.core.spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }
}

fun auralisExitTransition(anim: UiAnimationConfig, reducedMotion: Boolean): ExitTransition {
    if (!anim.enabled || (anim.respectReducedMotion && reducedMotion)) {
        return ExitTransition.None
    }
    val ms = anim.durationMs(180)
    return when (anim.transitionCurve) {
        UiTransitionCurve.SNAPPY -> fadeOut(tween(ms, easing = FastOutSlowInEasing))
        UiTransitionCurve.SMOOTH -> fadeOut(tween(ms))
        UiTransitionCurve.SPRING -> fadeOut(tween(ms)) + scaleOut(
            targetScale = 0.98f,
            animationSpec = tween(ms)
        )
    }
}
