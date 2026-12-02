package com.auralis.audio.ui.theme

import android.graphics.Bitmap
import android.util.LruCache
import com.auralis.audio.domain.model.AccentColorPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Contrast-safe dynamic accent colors extracted from album artwork or chosen from Auralis presets.
 * Stores ARGB ints so core color derivation and contrast checks remain pure-Kotlin unit testable.
 */
data class ExtractedAccentPalette(
    val darkPrimaryArgb: Int,
    val darkOnPrimaryArgb: Int,
    val darkPrimaryContainerArgb: Int,
    val darkOnPrimaryContainerArgb: Int,
    val darkSecondaryArgb: Int,
    val darkOnSecondaryArgb: Int,
    val darkSecondaryContainerArgb: Int,
    val darkOnSecondaryContainerArgb: Int,
    val lightPrimaryArgb: Int,
    val lightOnPrimaryArgb: Int,
    val lightPrimaryContainerArgb: Int,
    val lightOnPrimaryContainerArgb: Int,
    val lightSecondaryArgb: Int,
    val lightOnSecondaryArgb: Int,
    val lightSecondaryContainerArgb: Int,
    val lightOnSecondaryContainerArgb: Int,
    val isFromArtwork: Boolean
)

object AlbumArtworkPaletteEngine {

    private const val DARK_SURFACE_ARGB = 0xFF11161E.toInt()
    private const val LIGHT_SURFACE_ARGB = 0xFFFFFFFF.toInt()
    private const val MIN_UI_CONTRAST = 4.5

    private val paletteCache = object : LruCache<String, ExtractedAccentPalette>(64) {}

    fun defaultCyanPalette(): ExtractedAccentPalette =
        fromPreset(AccentColorPreset.CYAN)

    fun fromPreset(preset: AccentColorPreset): ExtractedAccentPalette =
        derivePaletteFromHues(
            primaryArgb = preset.darkArgb.toInt(),
            secondaryArgb = shiftHueArgb(preset.darkArgb.toInt(), 36f),
            lightOverridePrimaryArgb = preset.lightArgb.toInt(),
            isFromArtwork = false
        )

    suspend fun extractPalette(
        cacheKey: String,
        bitmap: Bitmap?
    ): ExtractedAccentPalette? = withContext(Dispatchers.Default) {
        if (bitmap == null || bitmap.isRecycled) return@withContext null
        paletteCache.get(cacheKey)?.let { return@withContext it }

        val sampled = runCatching {
            if (bitmap.width <= 32 && bitmap.height <= 32) {
                bitmap
            } else {
                Bitmap.createScaledBitmap(bitmap, 28, 28, true)
            }
        }.getOrNull() ?: return@withContext null

        val extracted = try {
            val w = sampled.width
            val h = sampled.height
            val pixels = IntArray(w * h)
            sampled.getPixels(pixels, 0, w, 0, 0, w, h)
            derivePaletteFromArgbSamples(pixels)
        } finally {
            if (sampled !== bitmap && !sampled.isRecycled) {
                sampled.recycle()
            }
        }

        if (extracted != null) {
            paletteCache.put(cacheKey, extracted)
        }
        extracted
    }

    /**
     * Pure-Kotlin quantized hue-bucket extractor usable in JVM unit tests and runtime Android paths.
     */
    fun derivePaletteFromArgbSamples(pixels: IntArray): ExtractedAccentPalette? {
        if (pixels.isEmpty()) return null

        val bucketCount = 24
        val bucketScores = FloatArray(bucketCount)
        val bucketWeightedR = FloatArray(bucketCount)
        val bucketWeightedG = FloatArray(bucketCount)
        val bucketWeightedB = FloatArray(bucketCount)
        val bucketWeights = FloatArray(bucketCount)

        val hsl = FloatArray(3)
        for (argb in pixels) {
            val alpha = (argb ushr 24) and 0xFF
            if (alpha < 128) continue

            argbToHsl(argb, hsl)
            val hue = hsl[0]
            val sat = hsl[1]
            val lum = hsl[2]

            // Skip near-black, near-white, and heavily washed-out gray pixels
            if (lum < 0.08f || lum > 0.93f || sat < 0.14f) continue

            // Favor vivid mid-tone colors typical of focal artwork accents
            val lumSweetSpot = 1f - abs(lum - 0.50f) * 1.45f
            val weight = (sat * 1.6f) * lumSweetSpot.coerceAtLeast(0.18f)

            val bucket = (((hue % 360f) + 360f) % 360f / 360f * bucketCount).toInt()
                .coerceIn(0, bucketCount - 1)

            val r = ((argb ushr 16) and 0xFF).toFloat()
            val g = ((argb ushr 8) and 0xFF).toFloat()
            val b = (argb and 0xFF).toFloat()

            bucketScores[bucket] += weight
            bucketWeights[bucket] += weight
            bucketWeightedR[bucket] += r * weight
            bucketWeightedG[bucket] += g * weight
            bucketWeightedB[bucket] += b * weight
        }

        var bestBucket = -1
        var bestScore = 0f
        for (i in 0 until bucketCount) {
            if (bucketScores[i] > bestScore) {
                bestScore = bucketScores[i]
                bestBucket = i
            }
        }
        if (bestBucket < 0 || bucketWeights[bestBucket] <= 0f) {
            return null
        }

        val primaryArgb = packRgb(
            (bucketWeightedR[bestBucket] / bucketWeights[bestBucket]).roundToInt(),
            (bucketWeightedG[bestBucket] / bucketWeights[bestBucket]).roundToInt(),
            (bucketWeightedB[bestBucket] / bucketWeights[bestBucket]).roundToInt()
        )

        // Pick a well-separated complementary or analogous bucket if sufficiently strong
        var secondBucket = -1
        var secondScore = 0f
        for (i in 0 until bucketCount) {
            val rawDiff = abs(i - bestBucket)
            val circularDiff = min(rawDiff, bucketCount - rawDiff)
            if (circularDiff >= 3 && bucketScores[i] > secondScore) {
                secondScore = bucketScores[i]
                secondBucket = i
            }
        }

        val secondaryArgb = if (secondBucket >= 0 && secondScore >= bestScore * 0.22f && bucketWeights[secondBucket] > 0f) {
            packRgb(
                (bucketWeightedR[secondBucket] / bucketWeights[secondBucket]).roundToInt(),
                (bucketWeightedG[secondBucket] / bucketWeights[secondBucket]).roundToInt(),
                (bucketWeightedB[secondBucket] / bucketWeights[secondBucket]).roundToInt()
            )
        } else {
            shiftHueArgb(primaryArgb, 38f)
        }

        return derivePaletteFromHues(
            primaryArgb = primaryArgb,
            secondaryArgb = secondaryArgb,
            lightOverridePrimaryArgb = null,
            isFromArtwork = true
        )
    }

    private fun derivePaletteFromHues(
        primaryArgb: Int,
        secondaryArgb: Int,
        lightOverridePrimaryArgb: Int?,
        isFromArtwork: Boolean
    ): ExtractedAccentPalette {
        val primaryHsl = FloatArray(3).also { argbToHsl(primaryArgb, it) }
        val secondaryHsl = FloatArray(3).also { argbToHsl(secondaryArgb, it) }

        val pHue = primaryHsl[0]
        val pSat = primaryHsl[1].coerceIn(0.56f, 0.84f)
        val sHue = secondaryHsl[0]
        val sSat = secondaryHsl[1].coerceIn(0.48f, 0.78f)

        val darkPrimary = enforceContrastForSurface(
            hslToArgb(pHue, pSat, 0.68f),
            DARK_SURFACE_ARGB,
            increaseLuminance = true
        )
        val darkOnPrimary = bestOnColor(darkPrimary)
        val darkPrimaryContainer = hslToArgb(pHue, (pSat * 0.65f).coerceIn(0.28f, 0.65f), 0.21f)
        val darkOnPrimaryContainer = hslToArgb(pHue, (pSat * 0.75f).coerceIn(0.4f, 0.85f), 0.91f)

        val darkSecondary = enforceContrastForSurface(
            hslToArgb(sHue, sSat, 0.70f),
            DARK_SURFACE_ARGB,
            increaseLuminance = true
        )
        val darkOnSecondary = bestOnColor(darkSecondary)
        val darkSecondaryContainer = hslToArgb(sHue, (sSat * 0.58f).coerceIn(0.24f, 0.6f), 0.21f)
        val darkOnSecondaryContainer = hslToArgb(sHue, (sSat * 0.72f).coerceIn(0.35f, 0.8f), 0.90f)

        val baseLightPrimary = lightOverridePrimaryArgb ?: hslToArgb(pHue, pSat.coerceIn(0.55f, 0.82f), 0.34f)
        val lightPrimary = enforceContrastForSurface(
            baseLightPrimary,
            LIGHT_SURFACE_ARGB,
            increaseLuminance = false
        )
        val lightOnPrimary = bestOnColor(lightPrimary)
        val lightPrimaryContainer = hslToArgb(pHue, (pSat * 0.75f).coerceIn(0.45f, 0.85f), 0.90f)
        val lightOnPrimaryContainer = hslToArgb(pHue, (pSat * 0.85f).coerceIn(0.50f, 0.90f), 0.14f)

        val lightSecondary = enforceContrastForSurface(
            hslToArgb(sHue, sSat.coerceIn(0.48f, 0.76f), 0.36f),
            LIGHT_SURFACE_ARGB,
            increaseLuminance = false
        )
        val lightOnSecondary = bestOnColor(lightSecondary)
        val lightSecondaryContainer = hslToArgb(sHue, (sSat * 0.72f).coerceIn(0.40f, 0.82f), 0.90f)
        val lightOnSecondaryContainer = hslToArgb(sHue, (sSat * 0.80f).coerceIn(0.45f, 0.85f), 0.14f)

        return ExtractedAccentPalette(
            darkPrimaryArgb = darkPrimary,
            darkOnPrimaryArgb = darkOnPrimary,
            darkPrimaryContainerArgb = darkPrimaryContainer,
            darkOnPrimaryContainerArgb = darkOnPrimaryContainer,
            darkSecondaryArgb = darkSecondary,
            darkOnSecondaryArgb = darkOnSecondary,
            darkSecondaryContainerArgb = darkSecondaryContainer,
            darkOnSecondaryContainerArgb = darkOnSecondaryContainer,
            lightPrimaryArgb = lightPrimary,
            lightOnPrimaryArgb = lightOnPrimary,
            lightPrimaryContainerArgb = lightPrimaryContainer,
            lightOnPrimaryContainerArgb = lightOnPrimaryContainer,
            lightSecondaryArgb = lightSecondary,
            lightOnSecondaryArgb = lightOnSecondary,
            lightSecondaryContainerArgb = lightSecondaryContainer,
            lightOnSecondaryContainerArgb = lightOnSecondaryContainer,
            isFromArtwork = isFromArtwork
        )
    }

    private fun enforceContrastForSurface(
        colorArgb: Int,
        surfaceArgb: Int,
        increaseLuminance: Boolean
    ): Int {
        if (contrastRatio(colorArgb, surfaceArgb) >= MIN_UI_CONTRAST) return colorArgb
        val hsl = FloatArray(3).also { argbToHsl(colorArgb, it) }
        var step = 0
        while (contrastRatio(hslToArgb(hsl[0], hsl[1], hsl[2]), surfaceArgb) < MIN_UI_CONTRAST && step < 24) {
            hsl[2] = if (increaseLuminance) {
                (hsl[2] + 0.03f).coerceAtMost(0.92f)
            } else {
                (hsl[2] - 0.03f).coerceAtLeast(0.14f)
            }
            step++
        }
        return hslToArgb(hsl[0], hsl[1], hsl[2])
    }

    fun bestOnColor(backgroundArgb: Int): Int {
        val white = 0xFFFFFFFF.toInt()
        val deepInk = 0xFF06131A.toInt()
        return if (contrastRatio(deepInk, backgroundArgb) >= contrastRatio(white, backgroundArgb)) {
            deepInk
        } else {
            white
        }
    }

    fun contrastRatio(foregroundArgb: Int, backgroundArgb: Int): Double {
        val l1 = relativeLuminance(foregroundArgb)
        val l2 = relativeLuminance(backgroundArgb)
        val bright = max(l1, l2)
        val dark = min(l1, l2)
        return (bright + 0.05) / (dark + 0.05)
    }

    fun relativeLuminance(argb: Int): Double {
        fun linearize(channel: Int): Double {
            val c = channel / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val r = linearize((argb ushr 16) and 0xFF)
        val g = linearize((argb ushr 8) and 0xFF)
        val b = linearize(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    fun shiftHueArgb(argb: Int, deltaDeg: Float): Int {
        val hsl = FloatArray(3).also { argbToHsl(argb, it) }
        hsl[0] = ((hsl[0] + deltaDeg) % 360f + 360f) % 360f
        return hslToArgb(hsl[0], hsl[1], hsl[2])
    }

    fun argbToHsl(argb: Int, out: FloatArray) {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f

        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC

        val l = (maxC + minC) * 0.5f
        val s: Float
        var h: Float

        if (delta == 0f) {
            h = 0f
            s = 0f
        } else {
            s = if (l > 0.5f) delta / (2f - maxC - minC) else delta / (maxC + minC)
            h = when (maxC) {
                r -> ((g - b) / delta) + (if (g < b) 6f else 0f)
                g -> ((b - r) / delta) + 2f
                else -> ((r - g) / delta) + 4f
            }
            h *= 60f
        }

        out[0] = ((h % 360f) + 360f) % 360f
        out[1] = s.coerceIn(0f, 1f)
        out[2] = l.coerceIn(0f, 1f)
    }

    fun hslToArgb(hueDeg: Float, saturation: Float, lightness: Float): Int {
        val h = (((hueDeg % 360f) + 360f) % 360f) / 360f
        val s = saturation.coerceIn(0f, 1f)
        val l = lightness.coerceIn(0f, 1f)

        val r: Float
        val g: Float
        val b: Float
        if (s == 0f) {
            r = l
            g = l
            b = l
        } else {
            fun hue2rgb(p: Float, q: Float, tIn: Float): Float {
                var t = tIn
                if (t < 0f) t += 1f
                if (t > 1f) t -= 1f
                return when {
                    t < 1f / 6f -> p + (q - p) * 6f * t
                    t < 1f / 2f -> q
                    t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
                    else -> p
                }
            }
            val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
            val p = 2f * l - q
            r = hue2rgb(p, q, h + 1f / 3f)
            g = hue2rgb(p, q, h)
            b = hue2rgb(p, q, h - 1f / 3f)
        }

        return packRgb(
            (r * 255f).roundToInt().coerceIn(0, 255),
            (g * 255f).roundToInt().coerceIn(0, 255),
            (b * 255f).roundToInt().coerceIn(0, 255)
        )
    }

    private fun packRgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
}
