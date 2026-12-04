package com.auralis.audio.visualization.visualizations

import com.auralis.audio.domain.model.AuralisColorPalette
import com.auralis.audio.domain.model.VisualizationAudioRequirement
import com.auralis.audio.domain.model.VisualizationCategory
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDescriptor
import com.auralis.audio.domain.model.VisualizationMainCategory
import com.auralis.audio.domain.model.VisualizationPerfTier
import com.auralis.audio.domain.model.VisualizationRenderTech
import com.auralis.audio.domain.model.VisualizationThumbnailMotif
import com.auralis.audio.domain.model.VisualizationThumbnailSpec
import com.auralis.audio.visualization.engine.AuralisVisualization
import com.auralis.audio.visualization.gl.GlColorMath
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 8 new Audio Instruments visualizations (+4 existing = 12 AUDIO_INSTRUMENTS total).
 */
object AudioInstrumentVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        analogVuNeedles(),
        goniometerDiamond(),
        spectralTiltMeter(),
        transientPeakConsole(),
        thirdOctaveRtaRack(),
        stereoBalanceBridge(),
        subBassPhaseScope(),
        crestFactorBarometer()
    )

    private fun instDesc(
        id: String,
        name: String,
        description: String,
        tech: VisualizationRenderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.RETRO_VINTAGE),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.EMERALD,
        motif: VisualizationThumbnailMotif = VisualizationThumbnailMotif.AUDIO_CONSOLE
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.H_STEREO_SPATIAL,
        description = description,
        renderTech = tech,
        supportedParameters = VisParamSets.INSTRUMENT,
        defaultConfig = VisualizationConfig(palette = palette, trailDecay = 0.42f, smoothing = 0.50f),
        primaryCategory = VisualizationMainCategory.AUDIO_INSTRUMENTS,
        secondaryCategories = secondary,
        searchTags = listOf("meter", "instrument", "console", "studio", "audio") + tags,
        audioRequirements = setOf(
            VisualizationAudioRequirement.STEREO_CHANNELS,
            VisualizationAudioRequirement.MID_SIDE,
            VisualizationAudioRequirement.SPECTRUM_FFT
        ),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(motif, densityHint = 5)
    )

    private fun analogVuNeedles() = hybridEntry(
        descriptor = instDesc(
            id = "inst_analog_vu_needles",
            name = "Dual Analog VU Needles",
            description = "Backlit studio dual Left/Right moving-coil VU gauges with peak arcs and warm glow.",
            tech = VisualizationRenderTech.OPENGL_ES_HYBRID,
            tags = listOf("vu", "needle", "analog", "dual"),
            palette = AuralisColorPalette.EMBER
        ),
        backgroundFragmentBody = """
            void main() {
                vec2 uv = vUv;
                float lBox = smoothstep(0.02, 0.0, sdBox(uv - vec2(0.28, 0.5), vec2(0.20, 0.24)));
                float rBox = smoothstep(0.02, 0.0, sdBox(uv - vec2(0.72, 0.5), vec2(0.20, 0.24)));
                vec3 face = mix(uColBg, uColSecondary * 0.28 + uColPrimary * 0.14, clamp(lBox + rBox, 0.0, 1.0));
                fragColor = vec4(clamp(face * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    ) { _, toolkit, audio, config, _ ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val thick = 0.008f * config.thickness
        val rgb = FloatArray(3)
        val levels = floatArrayOf(audio.rmsLeft, audio.rmsRight)
        val centers = floatArrayOf(-0.44f, 0.44f)
        for (ch in 0..1) {
            val cx = centers[ch]
            val cy = -0.26f
            val lvl = (levels[ch] * config.sensitivity * 1.4f).coerceIn(0f, 1.0f)
            val ang = (PI * 0.72 - lvl * PI * 0.44).toFloat()
            val len = 0.52f * config.scale
            val nx = cx + cos(ang) * len / aspect
            val ny = cy + sin(ang) * len
            GlColorMath.samplePalette3(lvl, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgb)
            geom.addCapsuleSegment(cx, cy, nx, ny, thick, aspect, rgb[0], rgb[1], rgb[2], 0.96f)
            for (t in 0..10) {
                val ta = (PI * 0.72 - (t / 10f) * PI * 0.44).toFloat()
                val sx = cx + cos(ta) * (len * 0.88f) / aspect
                val sy = cy + sin(ta) * (len * 0.88f)
                val ex = cx + cos(ta) * (len * 0.98f) / aspect
                val ey = cy + sin(ta) * (len * 0.98f)
                val isRed = t >= 8
                geom.addThickSegment(sx, sy, ex, ey, thick * 0.45f, aspect, if (isRed) 1f else 0.75f, if (isRed) 0.25f else 0.75f, if (isRed) 0.25f else 0.75f, 0.78f)
            }
        }
    }

    private fun goniometerDiamond() = geomEntry(
        descriptor = instDesc(
            id = "inst_goniometer_diamond",
            name = "Stereo Goniometer Diamond",
            description = "Rotated M/S stereo phase diamond vectorscope with calibrated L/R/+M/-S reference axes.",
            secondary = setOf(VisualizationMainCategory.OSCILLOSCOPES, VisualizationMainCategory.MATHEMATICAL),
            tags = listOf("goniometer", "mid-side", "phase"),
            palette = AuralisColorPalette.AURORA,
            motif = VisualizationThumbnailMotif.SPATIAL_RADAR
        ),
        trailScale = 0.70f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val thick = 0.0045f * config.thickness
        val r = 0.72f * config.scale
        geom.addThickSegment(0f, r, r / aspect, 0f, thick * 0.5f, aspect, 0.3f, 0.5f, 0.55f, 0.4f)
        geom.addThickSegment(r / aspect, 0f, 0f, -r, thick * 0.5f, aspect, 0.3f, 0.5f, 0.55f, 0.4f)
        geom.addThickSegment(0f, -r, -r / aspect, 0f, thick * 0.5f, aspect, 0.3f, 0.5f, 0.55f, 0.4f)
        geom.addThickSegment(-r / aspect, 0f, 0f, r, thick * 0.5f, aspect, 0.3f, 0.5f, 0.55f, 0.4f)

        val n = audio.waveformMid.size
        var px = 0f; var py = 0f
        for (i in 0 until n) {
            val mid = audio.waveformMid[i] * config.sensitivity * r * 0.85f
            val side = audio.waveformSide[i] * config.sensitivity * r * 0.85f
            val x = (side / aspect).coerceIn(-0.92f, 0.92f)
            val y = mid.coerceIn(-0.92f, 0.92f)
            GlColorMath.samplePalette3(i / n.toFloat(), 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            if (i > 0) {
                geom.addThickSegment(px, py, x, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.88f)
            }
            px = x; py = y
        }
    }

    private fun spectralTiltMeter() = geomEntry(
        descriptor = instDesc(
            id = "inst_spectral_tilt_meter",
            name = "Spectral Centroid Balance",
            description = "Real-time tonal brightness and bass-to-treble spectral slope analyzer.",
            tags = listOf("centroid", "tilt", "tonal", "slope"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        trailScale = 0.45f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val bands = 32
        val span = 1.65f
        val barW = (span / bands) * 0.65f
        for (i in 0 until bands) {
            val u = i / (bands - 1f)
            val e = audio.logBands[i * 4] * config.sensitivity * config.scale
            val x = -span * 0.5f + u * span
            val h = e * 0.72f
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addQuadGradientY(x - barW * 0.5f, x + barW * 0.5f, -0.58f, -0.58f + h, rgbTmp[0] * 0.4f, rgbTmp[1] * 0.4f, rgbTmp[2] * 0.4f, 0.8f, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.95f)
        }
        val centroidX = (-0.82f + audio.spectralCentroid.coerceIn(0f, 1f) * 1.64f)
        geom.addThickSegment(centroidX, -0.68f, centroidX, 0.62f, 0.008f * config.thickness, aspect, 1f, 0.95f, 0.55f, 0.92f)
    }

    private fun transientPeakConsole() = geomEntry(
        descriptor = instDesc(
            id = "inst_transient_peak_console",
            name = "7-Band Dynamics Console",
            description = "Calibrated sub-bass through presence peak-hold studio console meters.",
            tags = listOf("console", "7-band", "dynamics", "meters"),
            palette = AuralisColorPalette.AURORA
        ),
        trailScale = 0.35f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val vals = floatArrayOf(audio.subBass, audio.bass, audio.lowMid, audio.mid, audio.highMid, audio.treble, audio.presence)
        val span = 1.56f
        val colW = span / vals.size
        for (i in vals.indices) {
            val u = i / (vals.size - 1f)
            val cx = -span * 0.5f + colW * (i + 0.5f)
            val v = (vals[i] * config.sensitivity * config.scale).coerceIn(0.02f, 1.1f)
            val segs = (v * 14f).roundToInt().coerceIn(1, 16)
            for (s in 0 until segs) {
                val y0 = -0.62f + s * 0.082f
                val y1 = y0 + 0.062f
                GlColorMath.samplePalette3(s / 16f, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
                geom.addQuadGradientY(cx - colW * 0.34f, cx + colW * 0.34f, y0, y1, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.95f)
            }
        }
    }

    private fun thirdOctaveRtaRack() = geomEntry(
        descriptor = instDesc(
            id = "inst_third_octave_rta_rack",
            name = "1/3-Octave Precision RTA",
            description = "31-band ISO third-octave real-time analyzer with continuous peak-hold cap markers.",
            secondary = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY),
            tags = listOf("rta", "31-band", "iso", "analyzer"),
            palette = AuralisColorPalette.EMERALD,
            motif = VisualizationThumbnailMotif.SPECTRUM_BARS
        ),
        trailScale = 0.30f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val bands = 31
        val span = 1.80f
        val step = span / bands
        val barW = step * 0.72f
        for (i in 0 until bands) {
            val u = i / (bands - 1f)
            val idx = (u * 127f).toInt().coerceIn(0, 127)
            val valBand = (audio.logBands[idx] * config.sensitivity * config.scale).coerceIn(0.02f, 1.15f)
            val pkBand = (audio.logBandPeaks[idx] * config.sensitivity * config.scale).coerceIn(valBand, 1.2f)
            val x = -span * 0.5f + i * step + step * 0.5f
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addQuadGradientY(x - barW * 0.5f, x + barW * 0.5f, -0.68f, -0.68f + valBand * 1.18f,
                rgbTmp[0] * 0.45f, rgbTmp[1] * 0.45f, rgbTmp[2] * 0.45f, 0.9f, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.96f)
            val pkY = -0.68f + pkBand * 1.18f
            geom.addQuadGradientY(x - barW * 0.5f, x + barW * 0.5f, pkY, pkY + 0.018f, 1f, 1f, 1f, 0.92f, 1f, 1f, 1f, 0.92f)
        }
    }

    private fun stereoBalanceBridge() = geomEntry(
        descriptor = instDesc(
            id = "inst_stereo_balance_bridge",
            name = "Stereo Panorama Bridge",
            description = "Frequency-stratified left/right panorama bridge showing imaging placement per band.",
            tags = listOf("panorama", "imaging", "stereo"),
            palette = AuralisColorPalette.VIOLET,
            motif = VisualizationThumbnailMotif.SPATIAL_METERS
        ),
        trailScale = 0.55f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val rows = 24
        val aspect = toolkit.aspectRatio()
        val thick = 0.008f * config.thickness
        for (i in 0 until rows) {
            val u = i / (rows - 1f)
            val y = -0.70f + u * 1.40f
            val e = audio.logBands[i * 5] * config.sensitivity
            val pan = (audio.stereoBalance * 0.5f + (audio.waveformLeft[i * 10] - audio.waveformRight[i * 10]) * 0.25f) * config.scale
            val span = (0.12f + e * 0.65f) * config.scale
            val cx = pan.coerceIn(-0.45f, 0.45f)
            GlColorMath.samplePalette3(u, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
            geom.addThickSegment(cx - span * 0.5f, y, cx + span * 0.5f, y, thick, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.90f)
        }
    }

    private fun subBassPhaseScope() = shaderEntry(
        descriptor = instDesc(
            id = "inst_sub_bass_phase_scope",
            name = "Acoustic Correlation Halo",
            description = "Circular phase correlation halo expanding outward when stereo width widens cleanly.",
            tech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
            secondary = setOf(VisualizationMainCategory.MATHEMATICAL),
            tags = listOf("correlation", "phase", "halo"),
            palette = AuralisColorPalette.AURORA,
            motif = VisualizationThumbnailMotif.SPATIAL_RADAR
        ),
        fragmentBody = """
            void main() {
                float aspect = uResolution.x / max(uResolution.y, 1.0);
                vec2 p = (vUv - 0.5) * vec2(aspect, 1.0) / max(uParams1.x, 0.4);
                float r = length(p);
                float ang = atan(p.y, p.x + 1e-5);
                float corr = clamp(uTouch.w * 0.5 + 0.5, 0.0, 1.0);
                float ringR = 0.28 + uPulse.z * 0.26 + 0.06 * sin(ang * 4.0 + uTime * 2.0) * (1.0 - corr);
                float ring = exp(-abs(r - ringR) * 26.0);
                float crossH = exp(-abs(p.x) * 90.0) * 0.22 + exp(-abs(p.y) * 90.0) * 0.22;
                vec3 col = mix(uColBg, mix(uColPrimary, uColAccent, corr), clamp(ring + crossH, 0.0, 1.0));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun crestFactorBarometer() = geomEntry(
        descriptor = instDesc(
            id = "inst_crest_factor_barometer",
            name = "Peak-to-RMS Crest Meter",
            description = "Dual-concentric gauge contrasting real-time RMS loudness against instantaneous transient peaks.",
            tags = listOf("crest", "rms", "peak", "loudness"),
            palette = AuralisColorPalette.NEON,
            motif = VisualizationThumbnailMotif.SPATIAL_METERS
        ),
        trailScale = 0.45f
    ) { _, toolkit, audio, config, _, rgbTmp ->
        val geom = toolkit.geometry
        val aspect = toolkit.aspectRatio()
        val rmsSweep = (audio.rmsMono * config.sensitivity * 1.4f).coerceIn(0.05f, 1.0f) * 2f * PI.toFloat()
        val peakSweep = (audio.peakMono * config.sensitivity * 1.2f).coerceIn(0.05f, 1.0f) * 2f * PI.toFloat()
        val segs = 36
        GlColorMath.samplePalette3(0.15f, 0f, config.effectivePrimaryArgb(), config.effectiveSecondaryArgb(), config.effectiveAccentArgb(), rgbTmp)
        for (s in 0 until segs) {
            val t0 = s.toFloat() / segs; val t1 = (s + 1).toFloat() / segs
            geom.addRingSegment(0f, 0f, 0.28f * config.scale, 0.36f * config.scale, t0 * rmsSweep, t1 * rmsSweep, aspect, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
            geom.addRingSegment(0f, 0f, 0.44f * config.scale, 0.50f * config.scale, t0 * peakSweep, t1 * peakSweep, aspect, rgbTmp[2], rgbTmp[0], rgbTmp[1], 0.90f)
        }
    }
}
