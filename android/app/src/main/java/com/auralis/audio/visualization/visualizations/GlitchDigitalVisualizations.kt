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

/**
 * 8 new Glitch & Digital visualizations (+2 existing = 10 GLITCH_DIGITAL total).
 */
object GlitchDigitalVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = listOf(
        chromaticScanTear(),
        bitcrushBlockNoise(),
        cyberTelemetryStream(),
        pixelSortCascade(),
        vhsTrackingDrift(),
        hexMemoryDump(),
        glitchWaveCorruptor(),
        digitalPacketPulse()
    )

    private fun glitchDesc(
        id: String,
        name: String,
        description: String,
        secondary: Set<VisualizationMainCategory> = setOf(VisualizationMainCategory.CYBERPUNK),
        tags: List<String> = emptyList(),
        palette: AuralisColorPalette = AuralisColorPalette.NEON
    ) = VisualizationDescriptor(
        id = id,
        name = name,
        category = VisualizationCategory.G_RETRO_DIGITAL,
        description = description,
        renderTech = VisualizationRenderTech.OPENGL_ES_SHADER_FIELD,
        supportedParameters = VisParamSets.SHADER_STANDARD,
        defaultConfig = VisualizationConfig(palette = palette, trailDecay = 0.52f),
        primaryCategory = VisualizationMainCategory.GLITCH_DIGITAL,
        secondaryCategories = secondary,
        searchTags = listOf("glitch", "digital", "scan", "noise", "datastream") + tags,
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.GLITCH_SIGNAL, densityHint = 5)
    )

    private fun chromaticScanTear() = shaderEntry(
        descriptor = glitchDesc(
            id = "glitch_chromatic_scan_tear",
            name = "Chromatic Scan Tear",
            description = "RGB-split horizontal scanline tears displacing spectrum bars cleanly on drum transients.",
            tags = listOf("rgb", "chromatic", "tear", "scanline"),
            palette = AuralisColorPalette.CYBERPUNK
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float slice = floor(uv.y * (18.0 + uParams0.z * 14.0));
                float rnd = hash21(vec2(slice, floor(uTime * 10.0)));
                float tear = (rnd - 0.5) * 0.16 * (uPulse.y + uPulse.x * 0.6) * step(0.68, rnd);
                float spR = sampleSpectrum(fract(uv.x + tear * 1.4)) * sens;
                float spG = sampleSpectrum(uv.x) * sens;
                float spB = sampleSpectrum(fract(uv.x - tear * 1.4)) * sens;
                float d = abs(uv.y - 0.5);
                vec3 mask = vec3(
                    smoothstep(spR * 0.46 + 0.04, spR * 0.42, d),
                    smoothstep(spG * 0.46 + 0.04, spG * 0.42, d),
                    smoothstep(spB * 0.46 + 0.04, spB * 0.42, d)
                );
                vec3 col = mix(uColBg, mask * samplePalette(uv.x), max(mask.r, max(mask.g, mask.b)));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun bitcrushBlockNoise() = shaderEntry(
        descriptor = glitchDesc(
            id = "glitch_bitcrush_block_noise",
            name = "Bitcrush Block Matrix",
            description = "Quantized low-resolution luminance blocks erupting across frequency-mapped sectors.",
            tags = listOf("bitcrush", "blocks", "quantized"),
            palette = AuralisColorPalette.EMERALD
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float grid = 12.0 + floor(uParams0.z * 12.0);
                vec2 cell = floor(uv * vec2(grid * 1.4, grid));
                float rnd = hash21(cell + floor(uTime * 6.0));
                float sp = sampleSpectrum(cell.x / (grid * 1.4)) * sens;
                float on = step(0.35, sp + rnd * 0.35 + uPulse.x * 0.3) * step(abs(cell.y / grid - 0.5), 0.15 + sp * 0.35);
                vec3 col = mix(uColBg, samplePalette(rnd * 0.5 + cell.x * 0.04), on);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun cyberTelemetryStream() = shaderEntry(
        descriptor = glitchDesc(
            id = "glitch_cyber_telemetry_stream",
            name = "Datastream Packet Cascade",
            description = "High-speed horizontal data packets racing across telemetry lanes synced to treble flux.",
            secondary = setOf(VisualizationMainCategory.MOTION_TYPOGRAPHY, VisualizationMainCategory.CYBERPUNK),
            tags = listOf("packet", "datastream", "telemetry"),
            palette = AuralisColorPalette.AURORA
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float row = floor(uv.y * 24.0);
                float rnd = hash21(vec2(row, 4.7));
                float speed = (0.4 + rnd * 1.6) * (0.6 + uAudio.z * 0.9 * sens);
                float packet = step(0.65, fract(uv.x * 3.0 + uTime * speed + rnd * 5.0));
                float laneMask = exp(-abs(fract(uv.y * 24.0) - 0.5) * 8.0);
                float sp = sampleSpectrum(row / 24.0) * sens;
                vec3 col = mix(uColBg, samplePalette(row / 24.0), packet * laneMask * (0.4 + sp * 0.8));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun pixelSortCascade() = shaderEntry(
        descriptor = glitchDesc(
            id = "glitch_pixel_sort_cascade",
            name = "Vertical Pixel Sort",
            description = "Luminance-sorted vertical streak columns elongating dramatically on bass drops.",
            tags = listOf("pixel sort", "streaks", "columns"),
            palette = AuralisColorPalette.VIOLET
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float colIdx = floor(uv.x * (48.0 + uParams0.z * 32.0));
                float rnd = hash21(vec2(colIdx, 8.2));
                float sp = sampleSpectrum(colIdx / (48.0 + uParams0.z * 32.0)) * sens;
                float len = 0.18 + sp * 0.58 + uPulse.x * 0.22;
                float yStart = fract(rnd * 3.0 - uTime * (0.4 + rnd * 0.6));
                float inStreak = step(abs(fract(uv.y - yStart) - 0.5), len * 0.5);
                vec3 col = mix(uColBg, samplePalette(uv.x + sp * 0.35), inStreak * (0.4 + rnd * 0.6));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun vhsTrackingDrift() = shaderEntry(
        descriptor = glitchDesc(
            id = "glitch_vhs_tracking_drift",
            name = "Analog VHS Tracking Warps",
            description = "Retro tape-head sync wobble and noisy chroma tracking bar reacting to beats.",
            secondary = setOf(VisualizationMainCategory.RETRO_VINTAGE, VisualizationMainCategory.WAVEFORMS),
            tags = listOf("vhs", "tape", "tracking", "analog"),
            palette = AuralisColorPalette.NEON
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float barY = fract(0.2 - uTime * 0.18);
                float trackBand = exp(-abs(uv.y - barY) * 18.0);
                float jitter = (noise2(vec2(uv.y * 40.0, uTime * 22.0)) - 0.5) * (0.04 + trackBand * 0.14 + uPulse.x * 0.05);
                float w = sampleWaveMono(fract(uv.x + jitter)) * 0.22 * sens;
                float line = exp(-abs(uv.y - (0.5 + w)) * 34.0);
                float staticNoise = hash21(uv * 240.0 + uTime) * trackBand * 0.45;
                vec3 col = mix(uColBg, samplePalette(uv.x + trackBand * 0.3), line + staticNoise);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun hexMemoryDump() = shaderEntry(
        descriptor = glitchDesc(
            id = "glitch_hex_memory_dump",
            name = "Hexadecimal Sector Grid",
            description = "Tiled micro-register blocks flickering with harmonic binary activity across the canvas.",
            tags = listOf("hex", "memory", "registers"),
            palette = AuralisColorPalette.EMERALD
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                vec2 g = uv * vec2(28.0, 18.0);
                vec2 id = floor(g);
                vec2 f = fract(g);
                float sub = step(0.18, f.x) * step(f.x, 0.82) * step(0.22, f.y) * step(f.y, 0.78);
                float bitVal = step(0.45, hash21(id + floor(uTime * 7.0)));
                float sp = sampleSpectrum(id.x / 28.0) * sens;
                vec3 col = mix(uColBg, samplePalette(id.x / 28.0), sub * bitVal * (0.35 + sp * 0.85));
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun glitchWaveCorruptor() = shaderEntry(
        descriptor = glitchDesc(
            id = "glitch_wave_corruptor",
            name = "Quantized Wave Corruptor",
            description = "Stepped sample-and-hold audio trace breaking into erratic digital spikes on onsets.",
            secondary = setOf(VisualizationMainCategory.WAVEFORMS),
            tags = listOf("sample-hold", "staircase", "corruptor"),
            palette = AuralisColorPalette.CYBERPUNK
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float steps = 32.0 + floor(uParams0.z * 24.0);
                float qx = floor(uv.x * steps) / steps;
                float w = sampleWaveMono(qx) * 0.28 * sens;
                float spike = (hash21(vec2(qx * 50.0, floor(uTime * 16.0))) - 0.5) * uPulse.y * 0.35;
                float trace = exp(-abs(uv.y - (0.5 + w + spike)) * 42.0);
                vec3 col = mix(uColBg, samplePalette(qx + uPulse.x * 0.2), trace);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )

    private fun digitalPacketPulse() = shaderEntry(
        descriptor = glitchDesc(
            id = "glitch_digital_packet_pulse",
            name = "Signal Interference Bars",
            description = "Alternating orthogonal digital interference bars pulsing dynamically with bass.",
            tags = listOf("interference", "signal", "bars"),
            palette = AuralisColorPalette.ICE_BLUE
        ),
        fragmentBody = """
            void main() {
                vec2 uv = vUv;
                float sens = uParams0.y;
                float bandX = step(0.5, fract(uv.x * (12.0 + uParams0.z * 8.0) + uTime * 0.8));
                float bandY = step(0.5, fract(uv.y * 10.0 - uTime * 0.5));
                float xorPat = abs(bandX - bandY);
                float sp = sampleSpectrum(uv.x) * sens;
                float mask = smoothstep(0.1, 0.75, sp + uAudio.x * 0.25 * sens);
                vec3 col = mix(uColBg, samplePalette(uv.x * 0.7 + xorPat * 0.25), xorPat * mask * 0.8);
                fragColor = vec4(clamp(col * uParams0.w, 0.0, 1.0), uBlendAlpha);
            }
        """
    )
}
