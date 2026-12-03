package com.auralis.audio.visualization.shader

import com.auralis.audio.domain.model.ShaderChannelBinding
import com.auralis.audio.domain.model.ShaderChannelInputKind
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderMetadata
import com.auralis.audio.domain.model.ShaderPassKind
import com.auralis.audio.domain.model.ShaderPassSource

/**
 * Built-in original music-reactive Shadertoy-style GLSL test shader for Milestone 1 verification.
 * Demonstrates both `iChannel0` audio texture lookups (row 0.25 = FFT spectrum, row 0.75 = waveform)
 * and direct Auralis audio uniforms (`uBass`, `uMid`, `uTreble`, `uRms`, `uBrightness`) on ES 3.0.
 */
object BuiltInTestShaders {

    const val DEFAULT_TEST_SHADER_ID = "auralis_shader_spectral_horizon"

    fun defaultTestShader(): ShaderDefinition = ShaderDefinition(
        metadata = ShaderMetadata(
            id = DEFAULT_TEST_SHADER_ID,
            name = "Spectral Horizon",
            author = "Auralis",
            description = "Original audio-reactive Shadertoy GLSL test shader combining iChannel0 FFT/waveform sampling with bass/mid/treble energy bands.",
            category = "Audio Reactive",
            format = ShaderFormat.SHADERTOY_GLSL,
            license = "Auralis Original",
            version = "1.0",
            tags = listOf("fft", "waveform", "horizon", "reactive"),
            isBuiltIn = true,
            isAudioReactive = true
        ),
        primaryFragmentSource = SPECTRAL_HORIZON_FRAGMENT,
        passes = listOf(
            ShaderPassSource(
                kind = ShaderPassKind.IMAGE,
                fragmentSource = SPECTRAL_HORIZON_FRAGMENT,
                channels = listOf(
                    ShaderChannelBinding(index = 0, kind = ShaderChannelInputKind.AUDIO_FFT_WAVE)
                )
            )
        )
    )

    private const val SPECTRAL_HORIZON_FRAGMENT = """
// Auralis Original Test Shader: Spectral Horizon
// Uses Shadertoy uniforms (iResolution, iTime, iMouse, iChannel0) and Auralis audio bands.

vec3 auralisPalette(float t, float trebleShift) {
    vec3 a = vec3(0.14, 0.18, 0.28);
    vec3 b = vec3(0.45, 0.42, 0.50);
    vec3 c = vec3(1.0, 1.0, 1.0);
    vec3 d = vec3(0.55 + trebleShift * 0.20, 0.22, 0.08);
    return a + b * cos(6.2831853 * (c * t + d));
}

void mainImage(out vec4 fragColor, in vec2 fragCoord) {
    vec2 res = max(iResolution.xy, vec2(1.0));
    vec2 uv = fragCoord / res;
    vec2 p = (fragCoord - 0.5 * res) / min(res.x, res.y);

    // Subtle interactive pointer offset when user touches the canvas
    vec2 mouseOffset = vec2(0.0);
    if (iMouse.z > 0.0) {
        mouseOffset = (iMouse.xy / res - 0.5) * 0.35;
    }
    vec2 q = p - mouseOffset;

    float bassEnergy = clamp(uBass * 0.75, 0.0, 1.5);
    float midEnergy = clamp(uMid * 0.75, 0.0, 1.5);
    float trebEnergy = clamp(uTreble * 0.85, 0.0, 1.5);
    float rmsEnergy = clamp(uRms, 0.0, 1.5);

    // Sample live Shadertoy-style 512x2 audio texture:
    // y = 0.25 -> normalized FFT spectrum magnitude
    // y = 0.75 -> normalized time-domain waveform (0.5 centered)
    float radial = length(q);
    float angle = atan(q.y, q.x);
    float mirroredBandU = clamp(abs(uv.x * 2.0 - 1.0) * 0.85 + 0.02, 0.0, 1.0);
    float radialFft = texture(iChannel0, vec2(clamp(radial * 0.85, 0.0, 1.0), 0.25)).r;
    float barFft = texture(iChannel0, vec2(mirroredBandU, 0.25)).r;
    float waveSample = texture(iChannel0, vec2(uv.x, 0.75)).r * 2.0 - 1.0;

    // Deep cosmic studio backdrop with subtle beat-driven glow
    vec3 bgTop = vec3(0.015, 0.024, 0.048);
    vec3 bgBottom = vec3(0.035 + bassEnergy * 0.05, 0.018, 0.065 + midEnergy * 0.05);
    vec3 col = mix(bgBottom, bgTop, smoothstep(0.0, 1.0, uv.y));

    // Harmonic bass-driven concentric plasma rings
    float ringPhase = radial * (12.0 - bassEnergy * 2.5) - iTime * (1.25 + midEnergy * 0.8) + radialFft * 3.2;
    float ringWave = 0.5 + 0.5 * sin(ringPhase + cos(angle * 4.0 + iTime * 0.6) * (0.4 + trebEnergy * 0.6));
    float corePulse = exp(-radial * (3.2 - bassEnergy * 1.1));
    vec3 ringColor = auralisPalette(radial * 0.75 - iTime * 0.08 + midEnergy * 0.2, trebEnergy);
    col += ringColor * pow(max(ringWave, 0.0001), 3.0) * (0.28 + rmsEnergy * 0.55) * exp(-radial * 1.35);
    col += vec3(0.22, 0.78, 1.0) * corePulse * (0.22 + bassEnergy * 0.65);

    // Symmetrical FFT spectrum columns along bottom horizon
    float spectrumHeight = 0.06 + barFft * (0.34 + 0.14 * uAudioSensitivity);
    float barMask = (1.0 - smoothstep(spectrumHeight - 0.012, spectrumHeight + 0.015, uv.y)) * smoothstep(0.0, 0.02, uv.y);
    float barRibs = 0.75 + 0.25 * sin(uv.x * 240.0);
    vec3 specColor = mix(vec3(0.10, 0.72, 0.96), vec3(0.95, 0.36, 0.82), clamp(uv.y * 2.6 + trebEnergy * 0.3, 0.0, 1.0));
    col += specColor * barMask * barRibs * (0.35 + barFft * 0.95);

    // Live stereo/mono waveform ribbon across center horizon
    float waveY = 0.5 + waveSample * (0.18 + rmsEnergy * 0.12);
    float waveDist = abs(uv.y - waveY);
    float waveCore = 1.0 - smoothstep(0.001, 0.012, waveDist);
    float waveHalo = exp(-waveDist * (34.0 - trebEnergy * 10.0));
    vec3 waveTint = mix(vec3(0.32, 0.96, 0.84), vec3(1.0, 0.85, 0.45), clamp(trebEnergy * 0.6, 0.0, 1.0));
    col += waveTint * (waveCore * 0.95 + waveHalo * (0.24 + rmsEnergy * 0.45));

    // Apply brightness and gentle studio vignette
    float vignette = 1.0 - smoothstep(0.28, 1.45, radial);
    col *= vignette * clamp(uBrightness, 0.4, 1.6);

    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""
}
