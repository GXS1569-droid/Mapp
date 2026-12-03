package com.auralis.audio.visualization.shader

import com.auralis.audio.domain.model.ShaderChannelBinding
import com.auralis.audio.domain.model.ShaderChannelInputKind
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderMetadata
import com.auralis.audio.domain.model.ShaderPassKind
import com.auralis.audio.domain.model.ShaderPassSource
import com.auralis.audio.domain.model.ShaderTextureFilter
import com.auralis.audio.domain.model.ShaderTextureWrap

/**
 * Built-in original music-reactive Shadertoy-style GLSL shaders for Auralis:
 * 1. `Spectral Horizon` (single-pass audio-reactive baseline shader).
 * 2. `Aurora Echo` (multipass showcase: Buffer A self-feedback + noise + audio,
 *    Buffer B half-res directional bloom, Image composite).
 */
object BuiltInTestShaders {

    const val DEFAULT_TEST_SHADER_ID = "auralis_shader_spectral_horizon"
    const val DEFAULT_MULTIPASS_SHADER_ID = "auralis_shader_aurora_echo"

    fun allShadertoyShaders(): List<ShaderDefinition> = listOf(
        defaultTestShader(),
        multipassAuroraEchoShader()
    )

    fun allIsfShaders(): List<ShaderDefinition> = BuiltInIsfShaders.allBuiltInShaders()

    fun allBuiltInShaders(): List<ShaderDefinition> =
        allShadertoyShaders() + allIsfShaders()

    fun allBuiltInMetadata(): List<ShaderMetadata> = allBuiltInShaders().map { it.metadata }

    fun findByIdOrNull(id: String?): ShaderDefinition? {
        if (id.isNullOrBlank()) return null
        return allBuiltInShaders().firstOrNull { it.metadata.id == id }
    }

    fun findById(id: String?): ShaderDefinition {
        return findByIdOrNull(id) ?: defaultTestShader()
    }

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

    fun multipassAuroraEchoShader(): ShaderDefinition = ShaderDefinition(
        metadata = ShaderMetadata(
            id = DEFAULT_MULTIPASS_SHADER_ID,
            name = "Aurora Echo (Multipass)",
            author = "Auralis",
            description = "Multipass Shadertoy GLSL visualization combining Buffer A ping-pong audio feedback trails, Buffer B directional bloom, and Image spectral compositing.",
            category = "Multipass Feedback",
            format = ShaderFormat.SHADERTOY_GLSL,
            license = "Auralis Original",
            version = "1.0",
            tags = listOf("multipass", "feedback", "bloom", "fft", "reactive"),
            isBuiltIn = true,
            isAudioReactive = true
        ),
        primaryFragmentSource = AURORA_ECHO_IMAGE,
        passes = listOf(
            ShaderPassSource(
                kind = ShaderPassKind.BUFFER_A,
                fragmentSource = AURORA_ECHO_BUFFER_A,
                scaleFactor = 0.75f,
                channels = listOf(
                    ShaderChannelBinding(
                        index = 0,
                        kind = ShaderChannelInputKind.AUDIO_FFT_WAVE,
                        filter = ShaderTextureFilter.LINEAR,
                        wrap = ShaderTextureWrap.CLAMP
                    ),
                    ShaderChannelBinding(
                        index = 1,
                        kind = ShaderChannelInputKind.BUFFER_A,
                        filter = ShaderTextureFilter.LINEAR,
                        wrap = ShaderTextureWrap.CLAMP
                    ),
                    ShaderChannelBinding(
                        index = 2,
                        kind = ShaderChannelInputKind.TEXTURE_2D,
                        filter = ShaderTextureFilter.LINEAR,
                        wrap = ShaderTextureWrap.REPEAT
                    )
                )
            ),
            ShaderPassSource(
                kind = ShaderPassKind.BUFFER_B,
                fragmentSource = AURORA_ECHO_BUFFER_B,
                scaleFactor = 0.50f,
                channels = listOf(
                    ShaderChannelBinding(
                        index = 0,
                        kind = ShaderChannelInputKind.BUFFER_A,
                        filter = ShaderTextureFilter.LINEAR,
                        wrap = ShaderTextureWrap.CLAMP
                    )
                )
            ),
            ShaderPassSource(
                kind = ShaderPassKind.IMAGE,
                fragmentSource = AURORA_ECHO_IMAGE,
                scaleFactor = 1.0f,
                channels = listOf(
                    ShaderChannelBinding(
                        index = 0,
                        kind = ShaderChannelInputKind.AUDIO_FFT_WAVE,
                        filter = ShaderTextureFilter.LINEAR,
                        wrap = ShaderTextureWrap.CLAMP
                    ),
                    ShaderChannelBinding(
                        index = 1,
                        kind = ShaderChannelInputKind.BUFFER_A,
                        filter = ShaderTextureFilter.LINEAR,
                        wrap = ShaderTextureWrap.CLAMP
                    ),
                    ShaderChannelBinding(
                        index = 2,
                        kind = ShaderChannelInputKind.BUFFER_B,
                        filter = ShaderTextureFilter.LINEAR,
                        wrap = ShaderTextureWrap.CLAMP
                    )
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

    private const val AURORA_ECHO_BUFFER_A = """
// Aurora Echo - Buffer A: Self-feedback advection trails with procedural noise and live audio injection.
// iChannel0 = Audio (512x2), iChannel1 = Buffer A (previous frame), iChannel2 = 128x128 procedural noise.

vec3 auroraColor(float t, float trebleShift) {
    vec3 c0 = vec3(0.08, 0.78, 0.95);
    vec3 c1 = vec3(0.55, 0.26, 0.98);
    vec3 c2 = vec3(0.98, 0.42, 0.64);
    float s = fract(t);
    vec3 base = mix(c0, c1, smoothstep(0.0, 0.5, s));
    base = mix(base, c2, smoothstep(0.5, 1.0, s));
    return mix(base, vec3(0.35, 1.0, 0.82), clamp(trebleShift * 0.45, 0.0, 0.6));
}

void mainImage(out vec4 fragColor, in vec2 fragCoord) {
    vec2 res = max(iResolution.xy, vec2(1.0));
    vec2 uv = fragCoord / res;
    vec2 aspect = vec2(res.x / min(res.x, res.y), res.y / min(res.x, res.y));
    vec2 p = (uv - 0.5) * aspect;

    float bass = clamp(uBass * uAudioSensitivity * 0.65, 0.0, 1.6);
    float mid = clamp(uMid * uAudioSensitivity * 0.65, 0.0, 1.6);
    float treb = clamp(uTreble * uAudioSensitivity * 0.75, 0.0, 1.6);
    float rms = clamp(uRms * uAudioSensitivity, 0.0, 1.6);

    vec4 prev = vec4(0.0);
    if (iFrame > 0) {
        vec2 noiseSample = texture(iChannel2, uv * 1.7 + vec2(iTime * 0.04, -iTime * 0.03)).rg - 0.5;
        vec2 centered = uv - 0.5;
        float zoom = 1.0 - (0.012 + bass * 0.010);
        float twist = 0.008 * sin(iTime * 0.7) * (0.5 + mid);
        mat2 rot = mat2(cos(twist), -sin(twist), sin(twist), cos(twist));
        vec2 advUv = 0.5 + (rot * centered) * zoom + noiseSample * (0.004 + treb * 0.005);
        prev = texture(iChannel1, clamp(advUv, vec2(0.002), vec2(0.998)));
        float decay = mix(0.88, 0.945, clamp(rms * 0.6, 0.0, 1.0));
        prev *= decay;
    }

    // Live audio injections: radial FFT ring + central dual-channel stereo waveform ribbon
    float r = length(p);
    float fftRadial = texture(iChannel0, vec2(clamp(r * 0.75, 0.0, 1.0), 0.25)).r;
    float ringTarget = 0.24 + bass * 0.14 + fftRadial * 0.18;
    float ringBand = exp(-abs(r - ringTarget) * 42.0) * (0.35 + rms * 0.95);

    vec3 waveRow = texture(iChannel0, vec2(uv.x, 0.75)).rgb * 2.0 - 1.0;
    float waveLeftDist = abs(uv.y - (0.5 + waveRow.g * (0.16 + rms * 0.10)));
    float waveRightDist = abs(uv.y - (0.5 + waveRow.b * (0.16 + rms * 0.10)));
    float waveLeftGlow = exp(-waveLeftDist * 65.0) * (0.45 + bass * 0.55);
    float waveRightGlow = exp(-waveRightDist * 65.0) * (0.45 + treb * 0.55);

    vec3 fresh = auroraColor(r * 0.65 - iTime * 0.12 + mid * 0.25, treb) * ringBand;
    fresh += vec3(0.18, 0.88, 1.00) * waveLeftGlow;
    fresh += vec3(0.98, 0.36, 0.78) * waveRightGlow;

    if (iMouse.z > 0.0) {
        vec2 mUv = iMouse.xy / res;
        float mDist = length((uv - mUv) * aspect);
        fresh += vec3(0.95, 0.90, 0.55) * exp(-mDist * 28.0) * 0.75;
    }

    vec3 outRgb = clamp(prev.rgb + fresh * 0.58, vec3(0.0), vec3(2.0));
    float energy = clamp(max(prev.a * 0.92, max(ringBand, max(waveLeftGlow, waveRightGlow))), 0.0, 1.0);
    fragColor = vec4(outRgb, energy);
}
"""

    private const val AURORA_ECHO_BUFFER_B = """
// Aurora Echo - Buffer B: Half-resolution multi-tap soft bloom filter over Buffer A.
// iChannel0 = Buffer A.

void mainImage(out vec4 fragColor, in vec2 fragCoord) {
    vec2 res = max(iResolution.xy, vec2(1.0));
    vec2 uv = fragCoord / res;
    vec2 texel = (1.5 + clamp(uTreble, 0.0, 1.2) * 1.4) / res;

    vec4 sum = texture(iChannel0, uv) * 0.28;
    sum += texture(iChannel0, clamp(uv + vec2(texel.x, 0.0), 0.0, 1.0)) * 0.14;
    sum += texture(iChannel0, clamp(uv - vec2(texel.x, 0.0), 0.0, 1.0)) * 0.14;
    sum += texture(iChannel0, clamp(uv + vec2(0.0, texel.y), 0.0, 1.0)) * 0.14;
    sum += texture(iChannel0, clamp(uv - vec2(0.0, texel.y), 0.0, 1.0)) * 0.14;
    sum += texture(iChannel0, clamp(uv + texel * 1.6, 0.0, 1.0)) * 0.04;
    sum += texture(iChannel0, clamp(uv - texel * 1.6, 0.0, 1.0)) * 0.04;
    sum += texture(iChannel0, clamp(uv + vec2(texel.x, -texel.y) * 1.6, 0.0, 1.0)) * 0.04;
    sum += texture(iChannel0, clamp(uv + vec2(-texel.x, texel.y) * 1.6, 0.0, 1.0)) * 0.04;

    fragColor = sum;
}
"""

    private const val AURORA_ECHO_IMAGE = """
// Aurora Echo - Image Pass: Composite Buffer A trails, Buffer B bloom, and live FFT spectrum horizon.
// iChannel0 = Audio (512x2), iChannel1 = Buffer A, iChannel2 = Buffer B.

void mainImage(out vec4 fragColor, in vec2 fragCoord) {
    vec2 res = max(iResolution.xy, vec2(1.0));
    vec2 uv = fragCoord / res;
    vec2 p = (fragCoord - 0.5 * res) / min(res.x, res.y);

    vec3 bufA = texture(iChannel1, uv).rgb;
    vec3 bufB = texture(iChannel2, uv).rgb;

    float mirroredBandU = clamp(abs(uv.x * 2.0 - 1.0) * 0.85 + 0.02, 0.0, 1.0);
    float fftBar = texture(iChannel0, vec2(mirroredBandU, 0.25)).r;
    float barH = 0.04 + fftBar * (0.24 + 0.10 * uAudioSensitivity);
    float barMask = (1.0 - smoothstep(barH - 0.01, barH + 0.012, uv.y)) * smoothstep(0.0, 0.015, uv.y);

    vec3 bg = mix(
        vec3(0.012, 0.016, 0.036),
        vec3(0.028 + uBass * 0.03, 0.014, 0.055 + uMid * 0.03),
        1.0 - uv.y
    );

    vec3 col = bg + bufA * 0.82 + bufB * (0.65 + clamp(uRms, 0.0, 1.0) * 0.35);
    vec3 barCol = mix(vec3(0.14, 0.84, 0.98), vec3(0.95, 0.42, 0.84), clamp(uv.y * 3.0, 0.0, 1.0));
    col += barCol * barMask * (0.30 + fftBar * 0.70);

    float vignette = 1.0 - smoothstep(0.35, 1.48, length(p));
    col *= vignette * clamp(uBrightness, 0.4, 1.6);

    // Gentle filmic shoulder to preserve bright feedback highlights
    col = col / (1.0 + col * 0.35);
    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""
}
