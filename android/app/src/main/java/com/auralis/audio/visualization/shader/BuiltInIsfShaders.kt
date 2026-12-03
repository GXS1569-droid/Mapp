package com.auralis.audio.visualization.shader

import com.auralis.audio.domain.model.IsfMetadataParser
import com.auralis.audio.domain.model.IsfParsedDocument
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderMetadata
import com.auralis.audio.domain.model.ShaderPassKind
import com.auralis.audio.domain.model.ShaderPassSource

/**
 * Original Apache-2.0 Interactive Shader Format (ISF v2) built-in shaders authored for Auralis,
 * plus a shared [fromParsedIsfDocument] builder used by both built-in and SAF-imported `.fs` files.
 */
object BuiltInIsfShaders {

    const val DEFAULT_ISF_SHADER_ID = "auralis_isf_pulse_grid"
    const val MULTIPASS_ISF_SHADER_ID = "auralis_isf_feedback_trails"
    const val IMAGE_ISF_SHADER_ID = "auralis_isf_image_warp"

    fun allBuiltInShaders(): List<ShaderDefinition> = listOf(
        pulseGridIsfShader(),
        feedbackTrailsIsfShader(),
        imageWarpIsfShader()
    )

    fun allBuiltInMetadata(): List<ShaderMetadata> = allBuiltInShaders().map { it.metadata }

    fun findById(id: String?): ShaderDefinition {
        return when (id) {
            MULTIPASS_ISF_SHADER_ID -> feedbackTrailsIsfShader()
            IMAGE_ISF_SHADER_ID -> imageWarpIsfShader()
            else -> pulseGridIsfShader()
        }
    }

    fun findByIdOrNull(id: String?): ShaderDefinition? {
        if (id.isNullOrBlank()) return null
        return allBuiltInShaders().firstOrNull { it.metadata.id == id }
    }

    fun fromParsedIsfDocument(
        id: String,
        name: String,
        doc: IsfParsedDocument,
        license: String = "User Imported ISF",
        isBuiltIn: Boolean = false,
        supportsDeletion: Boolean = !isBuiltIn
    ): ShaderDefinition {
        val meta = doc.metadata
        val passes = meta.effectivePasses().mapIndexed { idx, p ->
            ShaderPassSource(
                kind = ShaderPassKind.ISF_PASS,
                fragmentSource = doc.glslBody,
                channels = emptyList(),
                passIndex = p.index,
                targetName = p.target,
                persistent = p.persistent,
                widthExpr = p.widthExpr,
                heightExpr = p.heightExpr,
                preferFloatBuffer = p.floatTarget,
                isfFilter = p.filter,
                isfWrap = p.wrap,
                isFinalScreenPass = idx == meta.effectivePasses().lastIndex && p.target.isNullOrBlank()
            )
        }
        val audioReactive = doc.rawSource.contains("uAuralisAudio") ||
            doc.rawSource.contains("uBass") ||
            doc.rawSource.contains("uRms") ||
            meta.categories.any { it.contains("audio", ignoreCase = true) }

        return ShaderDefinition(
            metadata = ShaderMetadata(
                id = id,
                name = name,
                author = meta.credit.ifBlank { if (isBuiltIn) "Auralis" else "External ISF Author" },
                description = meta.description.ifBlank { "ISF v${meta.isfVersion} fragment shader" },
                category = meta.categories.firstOrNull()?.takeIf { it.isNotBlank() } ?: "ISF",
                format = ShaderFormat.ISF_GLSL,
                license = license,
                version = meta.isfVersion,
                tags = meta.categories.ifEmpty { listOf("isf") },
                isBuiltIn = isBuiltIn,
                isAudioReactive = audioReactive,
                compatibilityStatus = doc.compatibilityStatus,
                diagnostics = doc.diagnostics,
                inputCount = meta.inputs.size,
                passCount = passes.size,
                supportsDeletion = supportsDeletion
            ),
            primaryFragmentSource = doc.rawSource,
            passes = passes,
            isfDocument = doc
        )
    }

    fun pulseGridIsfShader(): ShaderDefinition {
        val doc = IsfMetadataParser.parse(PULSE_GRID_ISF_SOURCE)
        return fromParsedIsfDocument(
            id = DEFAULT_ISF_SHADER_ID,
            name = "Pulse Grid (ISF)",
            doc = doc,
            license = "Auralis Original (Apache-2.0)",
            isBuiltIn = true,
            supportsDeletion = false
        )
    }

    fun feedbackTrailsIsfShader(): ShaderDefinition {
        val doc = IsfMetadataParser.parse(FEEDBACK_TRAILS_ISF_SOURCE)
        return fromParsedIsfDocument(
            id = MULTIPASS_ISF_SHADER_ID,
            name = "Feedback Echo Trails (ISF)",
            doc = doc,
            license = "Auralis Original (Apache-2.0)",
            isBuiltIn = true,
            supportsDeletion = false
        )
    }

    fun imageWarpIsfShader(): ShaderDefinition {
        val doc = IsfMetadataParser.parse(IMAGE_WARP_ISF_SOURCE)
        return fromParsedIsfDocument(
            id = IMAGE_ISF_SHADER_ID,
            name = "Chromatic Image Warp (ISF)",
            doc = doc,
            license = "Auralis Original (Apache-2.0)",
            isBuiltIn = true,
            supportsDeletion = false
        )
    }

    private const val PULSE_GRID_ISF_SOURCE = """/*{
    "ISF_VERSION": "2.0",
    "DESCRIPTION": "Audio-reactive neon harmonic grid with interactive color palette, 2D focus origin, mirrored FFT spectrum, and shockwave event trigger.",
    "CATEGORIES": ["Audio Reactive", "Generator", "Auralis"],
    "CREDIT": "Auralis DSP & Graphics",
    "INPUTS": [
        {
            "NAME": "gridDensity",
            "TYPE": "float",
            "LABEL": "Grid Density",
            "DEFAULT": 14.0,
            "MIN": 4.0,
            "MAX": 40.0
        },
        {
            "NAME": "paletteMode",
            "TYPE": "long",
            "LABEL": "Color Palette",
            "DEFAULT": 0,
            "VALUES": [0, 1, 2],
            "LABELS": ["Cyan Plasma", "Aurora Violet", "Solar Amber"]
        },
        {
            "NAME": "mirrorWave",
            "TYPE": "bool",
            "LABEL": "Mirror Spectrum",
            "DEFAULT": true
        },
        {
            "NAME": "focusPoint",
            "TYPE": "point2D",
            "LABEL": "Focus Center",
            "DEFAULT": [0.5, 0.5],
            "MIN": [0.0, 0.0],
            "MAX": [1.0, 1.0]
        },
        {
            "NAME": "accentColor",
            "TYPE": "color",
            "LABEL": "Accent Tint",
            "DEFAULT": [0.18, 0.85, 1.0, 1.0]
        },
        {
            "NAME": "shockwaveBurst",
            "TYPE": "event",
            "LABEL": "Shockwave Burst"
        }
    ]
}*/

vec3 selectPalette(int mode, float t, vec3 accent) {
    vec3 c0 = vec3(0.08, 0.72, 0.98);
    vec3 c1 = vec3(0.58, 0.24, 0.98);
    if (mode == 1) {
        c0 = vec3(0.52, 0.22, 0.96);
        c1 = vec3(0.18, 0.95, 0.78);
    } else if (mode == 2) {
        c0 = vec3(0.98, 0.54, 0.14);
        c1 = vec3(0.96, 0.24, 0.52);
    }
    vec3 gradient = mix(c0, c1, 0.5 + 0.5 * sin(t * 6.2831853));
    return mix(gradient, accent, 0.42);
}

void main() {
    vec2 uv = isf_FragNormCoord;
    float minDim = max(min(RENDERSIZE.x, RENDERSIZE.y), 1.0);
    vec2 aspect = RENDERSIZE / minDim;
    vec2 p = (uv - focusPoint) * aspect;

    float bass = clamp(uBass * uAudioSensitivity * 0.70, 0.0, 1.6);
    float mid = clamp(uMid * uAudioSensitivity * 0.70, 0.0, 1.6);
    float treb = clamp(uTreble * uAudioSensitivity * 0.80, 0.0, 1.6);
    float rms = clamp(uRms * uAudioSensitivity, 0.0, 1.6);

    float r = length(p);
    float angle = atan(p.y, p.x);

    float specU = mirrorWave ? clamp(abs(uv.x * 2.0 - 1.0) * 0.90, 0.0, 1.0) : uv.x;
    float fftBar = IMG_NORM_PIXEL(uAuralisAudio, vec2(specU, 0.25)).r;
    float radialFft = IMG_NORM_PIXEL(uAuralisAudio, vec2(clamp(r * 0.75, 0.0, 1.0), 0.25)).r;
    float wave = IMG_NORM_PIXEL(uAuralisAudio, vec2(uv.x, 0.75)).r * 2.0 - 1.0;

    // Warped harmonic lattice
    vec2 warped = p * gridDensity + vec2(sin(p.y * 4.0 + TIME * 1.4), cos(p.x * 4.0 - TIME * 1.1)) * (0.35 + bass * 0.65);
    vec2 cell = abs(fract(warped) - 0.5);
    float gridLine = 1.0 - smoothstep(0.02, 0.085, min(cell.x, cell.y));

    float pulseRing = exp(-abs(r - (0.24 + bass * 0.16 + radialFft * 0.14)) * 28.0);
    float burst = shockwaveBurst ? exp(-abs(r - 0.35) * 10.0) * 1.35 : 0.0;

    vec3 pal = selectPalette(paletteMode, r * 0.45 - TIME * 0.12 + mid * 0.2, accentColor.rgb);
    vec3 col = vec3(0.015, 0.020, 0.038);
    col += pal * gridLine * (0.16 + 0.55 * rms) * exp(-r * 0.85);
    col += pal * pulseRing * (0.45 + treb * 0.65);
    col += accentColor.rgb * burst;

    // Spectrum columns
    float barH = 0.05 + fftBar * (0.30 + 0.14 * uAudioSensitivity);
    float barMask = (1.0 - smoothstep(barH - 0.01, barH + 0.015, uv.y)) * smoothstep(0.0, 0.015, uv.y);
    col += pal * barMask * (0.28 + fftBar * 0.75);

    // Center stereo waveform
    float waveDist = abs(uv.y - (0.5 + wave * (0.16 + rms * 0.10)));
    col += mix(vec3(0.35, 0.98, 0.88), accentColor.rgb, 0.45) * exp(-waveDist * 45.0) * (0.35 + rms * 0.65);

    float vignette = 1.0 - smoothstep(0.35, 1.45, r);
    col *= vignette * clamp(uBrightness, 0.4, 1.6);
    gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
"""

    private val FEEDBACK_TRAILS_ISF_SOURCE = """/*{
    "ISF_VERSION": "2.0",
    "DESCRIPTION": "Multipass ISF v2 visualizer using a persistent floating-point feedback buffer with dynamic vortex advection, event burst injection, and screen bloom compositing.",
    "CATEGORIES": ["Multipass", "Feedback", "Audio Reactive", "Auralis"],
    "CREDIT": "Auralis DSP & Graphics",
    "PASSES": [
        {
            "TARGET": "trailBuffer",
            "PERSISTENT": true,
            "WIDTH": "${'$'}WIDTH*0.75",
            "HEIGHT": "${'$'}HEIGHT*0.75",
            "FLOAT": true,
            "FILTER": "LINEAR",
            "WRAP": "CLAMP"
        },
        {}
    ],
    "INPUTS": [
        {
            "NAME": "decayRate",
            "TYPE": "float",
            "LABEL": "Trail Persistence",
            "DEFAULT": 0.91,
            "MIN": 0.70,
            "MAX": 0.985
        },
        {
            "NAME": "vortexTwist",
            "TYPE": "float",
            "LABEL": "Vortex Twist",
            "DEFAULT": 0.45,
            "MIN": -1.5,
            "MAX": 1.5
        },
        {
            "NAME": "emitterPos",
            "TYPE": "point2D",
            "LABEL": "Emitter Origin",
            "DEFAULT": [0.5, 0.5],
            "MIN": [0.0, 0.0],
            "MAX": [1.0, 1.0]
        },
        {
            "NAME": "primaryGlow",
            "TYPE": "color",
            "LABEL": "Primary Glow",
            "DEFAULT": [0.22, 0.86, 1.0, 1.0]
        },
        {
            "NAME": "pulseInject",
            "TYPE": "event",
            "LABEL": "Inject Pulse Ring"
        }
    ]
}*/

void main() {
    vec2 uv = isf_FragNormCoord;
    float minDim = max(min(RENDERSIZE.x, RENDERSIZE.y), 1.0);
    vec2 aspect = RENDERSIZE / minDim;

    if (PASSINDEX == 0) {
        vec2 centered = uv - emitterPos;
        float r = length(centered * aspect);
        float twistAngle = vortexTwist * 0.018 * (0.4 + uMid * 0.75) * exp(-r * 0.9);
        float c = cos(twistAngle);
        float s = sin(twistAngle);
        mat2 rot = mat2(c, -s, s, c);

        float zoom = 1.0 - (0.010 + clamp(uBass, 0.0, 1.5) * 0.012);
        vec2 advUv = emitterPos + (rot * centered) * zoom;

        vec4 prev = vec4(0.0);
        if (FRAMEINDEX > 0) {
            prev = IMG_NORM_PIXEL(trailBuffer, clamp(advUv, vec2(0.002), vec2(0.998)));
            prev *= clamp(decayRate, 0.70, 0.99);
        }

        float fft = IMG_NORM_PIXEL(uAuralisAudio, vec2(clamp(r * 0.85, 0.0, 1.0), 0.25)).r;
        float ringRadius = 0.16 + clamp(uBass, 0.0, 1.5) * 0.12 + fft * 0.14;
        float ringGlow = exp(-abs(r - ringRadius) * 44.0) * (0.35 + clamp(uRms, 0.0, 1.5) * 0.85);

        vec3 wave = IMG_NORM_PIXEL(uAuralisAudio, vec2(uv.x, 0.75)).rgb * 2.0 - 1.0;
        float waveL = exp(-abs(uv.y - (0.5 + wave.g * 0.18)) * 70.0) * (0.40 + clamp(uBass, 0.0, 1.5) * 0.5);
        float waveR = exp(-abs(uv.y - (0.5 + wave.b * 0.18)) * 70.0) * (0.40 + clamp(uTreble, 0.0, 1.5) * 0.5);

        vec3 secondary = vec3(0.98, 0.34, 0.76);
        vec3 fresh = primaryGlow.rgb * (ringGlow + waveL * 0.8) + secondary * waveR * 0.8;
        if (pulseInject) {
            fresh += mix(primaryGlow.rgb, vec3(1.0), 0.45) * exp(-abs(r - 0.28) * 14.0) * 1.4;
        }

        vec3 outRgb = clamp(prev.rgb + fresh * 0.52, vec3(0.0), vec3(2.5));
        gl_FragColor = vec4(outRgb, 1.0);
    } else {
        vec2 texel = (1.25 + clamp(uTreble, 0.0, 1.5)) / max(RENDERSIZE, vec2(1.0));
        vec3 center = IMG_NORM_PIXEL(trailBuffer, uv).rgb;
        vec3 bloom = center * 0.45;
        bloom += IMG_NORM_PIXEL(trailBuffer, clamp(uv + vec2(texel.x, 0.0), 0.0, 1.0)).rgb * 0.1375;
        bloom += IMG_NORM_PIXEL(trailBuffer, clamp(uv - vec2(texel.x, 0.0), 0.0, 1.0)).rgb * 0.1375;
        bloom += IMG_NORM_PIXEL(trailBuffer, clamp(uv + vec2(0.0, texel.y), 0.0, 1.0)).rgb * 0.1375;
        bloom += IMG_NORM_PIXEL(trailBuffer, clamp(uv - vec2(0.0, texel.y), 0.0, 1.0)).rgb * 0.1375;

        vec3 bg = mix(vec3(0.012, 0.015, 0.032), vec3(0.025, 0.014, 0.052), 1.0 - uv.y);
        vec3 col = bg + center * 0.72 + bloom * 0.55;
        col *= clamp(uBrightness, 0.4, 1.6);
        col = col / (1.0 + col * 0.32);
        gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
    }
}
"""

    private const val IMAGE_WARP_ISF_SOURCE = """/*{
    "ISF_VERSION": "2.0",
    "DESCRIPTION": "Interactive ISF image processor supporting Android SAF image textures, audio-reactive radial distortion, chromatic aberration, and procedural fallback when no image is selected.",
    "CATEGORIES": ["Filter", "Audio Reactive", "Image", "Auralis"],
    "CREDIT": "Auralis DSP & Graphics",
    "INPUTS": [
        {
            "NAME": "inputImage",
            "TYPE": "image",
            "LABEL": "Source Image (SAF)"
        },
        {
            "NAME": "warpAmount",
            "TYPE": "float",
            "LABEL": "Audio Warp",
            "DEFAULT": 0.35,
            "MIN": 0.0,
            "MAX": 1.2
        },
        {
            "NAME": "chromaShift",
            "TYPE": "float",
            "LABEL": "Chromatic Shift",
            "DEFAULT": 0.015,
            "MIN": 0.0,
            "MAX": 0.06
        },
        {
            "NAME": "blendMode",
            "TYPE": "long",
            "LABEL": "Composite Mode",
            "DEFAULT": 0,
            "VALUES": [0, 1, 2],
            "LABELS": ["Spectral Overlay", "Kaleido Mirror", "Scanline CRT"]
        },
        {
            "NAME": "centerOrigin",
            "TYPE": "point2D",
            "LABEL": "Warp Center",
            "DEFAULT": [0.5, 0.5],
            "MIN": [0.0, 0.0],
            "MAX": [1.0, 1.0]
        },
        {
            "NAME": "audioOverlay",
            "TYPE": "bool",
            "LABEL": "Show FFT Spectrum",
            "DEFAULT": true
        }
    ]
}*/

vec3 fallbackBackdrop(vec2 uv, vec2 p, float bass, float mid) {
    float pattern = sin(p.x * 9.0 + TIME * 1.2) * cos(p.y * 9.0 - TIME * 0.9);
    float rings = sin(length(p) * 14.0 - TIME * 2.2 + bass * 3.0);
    vec3 a = vec3(0.06, 0.14, 0.28);
    vec3 b = vec3(0.18, 0.74, 0.96);
    vec3 c = vec3(0.86, 0.28, 0.72);
    return mix(a, mix(b, c, 0.5 + 0.5 * pattern), 0.35 + 0.35 * rings + mid * 0.2);
}

void main() {
    vec2 uv = isf_FragNormCoord;
    vec2 p = uv - centerOrigin;
    float bass = clamp(uBass * uAudioSensitivity * 0.75, 0.0, 1.5);
    float mid = clamp(uMid * uAudioSensitivity * 0.75, 0.0, 1.5);
    float treb = clamp(uTreble * uAudioSensitivity * 0.85, 0.0, 1.5);

    vec2 sampleUv = uv;
    if (blendMode == 1) {
        sampleUv = abs(fract(uv * (1.5 + bass * 0.5)) * 2.0 - 1.0);
    }

    float radial = length(p);
    float ripple = sin(radial * 18.0 - TIME * 3.2) * (0.015 + bass * 0.03) * warpAmount;
    vec2 dir = radial > 0.0001 ? p / radial : vec2(0.0);
    vec2 warpedUv = clamp(sampleUv + dir * ripple, vec2(0.001), vec2(0.999));

    vec2 shift = dir * chromaShift * (0.6 + treb * 1.4);
    vec2 imgSize = IMG_SIZE(inputImage);
    vec3 imgCol;
    if (imgSize.x > 2.0 && imgSize.y > 2.0) {
        float rCh = IMG_NORM_PIXEL(inputImage, clamp(warpedUv + shift, vec2(0.001), vec2(0.999))).r;
        float gCh = IMG_NORM_PIXEL(inputImage, warpedUv).g;
        float bCh = IMG_NORM_PIXEL(inputImage, clamp(warpedUv - shift, vec2(0.001), vec2(0.999))).b;
        imgCol = vec3(rCh, gCh, bCh);
    } else {
        imgCol = fallbackBackdrop(warpedUv, p, bass, mid);
    }

    if (blendMode == 2) {
        float scan = 0.78 + 0.22 * sin(uv.y * RENDERSIZE.y * 0.75);
        imgCol *= scan;
    }

    if (audioOverlay) {
        float fft = IMG_NORM_PIXEL(uAuralisAudio, vec2(clamp(abs(uv.x * 2.0 - 1.0) * 0.9, 0.0, 1.0), 0.25)).r;
        float barMask = 1.0 - smoothstep(0.04 + fft * 0.26 - 0.01, 0.04 + fft * 0.26 + 0.012, uv.y);
        vec3 specCol = mix(vec3(0.14, 0.85, 1.0), vec3(0.98, 0.40, 0.76), clamp(uv.y * 3.2, 0.0, 1.0));
        imgCol = mix(imgCol, imgCol + specCol * 0.85, barMask * 0.85);
    }

    imgCol *= clamp(uBrightness, 0.4, 1.6);
    gl_FragColor = vec4(clamp(imgCol, 0.0, 1.0), 1.0);
}
"""
}
