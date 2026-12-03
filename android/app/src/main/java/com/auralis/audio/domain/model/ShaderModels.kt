package com.auralis.audio.domain.model

/**
 * Pure Kotlin shader engine domain models, source validation, Shadertoy GLSL ES 3.00 adaptation,
 * and driver diagnostic parsing. Intentionally free of Android framework or OpenGL ES imports so
 * all logic can be unit-tested on a standard JVM.
 */

enum class ShaderFormat(val displayName: String, val shortLabel: String) {
    SHADERTOY_GLSL("Shadertoy GLSL", "Shadertoy"),
    ISF_GLSL("ISF GLSL", "ISF v2")
}

enum class ShaderCompilationState(val displayName: String) {
    UNCOMPILED("Uncompiled"),
    COMPILING("Compiling"),
    COMPILED("Compiled"),
    ERROR("Compile Error")
}

enum class ShaderPassKind(val displayName: String) {
    IMAGE("Image"),
    BUFFER_A("Buffer A"),
    BUFFER_B("Buffer B"),
    BUFFER_C("Buffer C"),
    BUFFER_D("Buffer D"),
    ISF_PASS("ISF Pass");

    val isOffscreenBuffer: Boolean
        get() = this == BUFFER_A || this == BUFFER_B || this == BUFFER_C || this == BUFFER_D
}

enum class ShaderChannelInputKind {
    NONE,
    AUDIO_FFT_WAVE,
    BUFFER_A,
    BUFFER_B,
    BUFFER_C,
    BUFFER_D,
    TEXTURE_2D,
    USER_IMAGE;

    fun targetBufferKind(): ShaderPassKind? = when (this) {
        BUFFER_A -> ShaderPassKind.BUFFER_A
        BUFFER_B -> ShaderPassKind.BUFFER_B
        BUFFER_C -> ShaderPassKind.BUFFER_C
        BUFFER_D -> ShaderPassKind.BUFFER_D
        else -> null
    }
}

enum class ShaderTextureFilter {
    LINEAR,
    NEAREST
}

enum class ShaderTextureWrap {
    CLAMP,
    REPEAT
}

enum class ShaderBufferFormat(val displayName: String, val bytesPerPixel: Int) {
    RGBA8("RGBA8", 4),
    RGBA16F("RGBA16F", 8)
}

data class ShaderChannelBinding(
    val index: Int,
    val kind: ShaderChannelInputKind = ShaderChannelInputKind.NONE,
    val assetOrUri: String? = null,
    val filter: ShaderTextureFilter = ShaderTextureFilter.LINEAR,
    val wrap: ShaderTextureWrap = ShaderTextureWrap.CLAMP
)

data class ShaderPassSource(
    val kind: ShaderPassKind = ShaderPassKind.IMAGE,
    val fragmentSource: String,
    val vertexSource: String? = null,
    val channels: List<ShaderChannelBinding> = listOf(
        ShaderChannelBinding(index = 0, kind = ShaderChannelInputKind.AUDIO_FFT_WAVE)
    ),
    val scaleFactor: Float = 1.0f,
    val passIndex: Int = 0,
    val targetName: String? = null,
    val persistent: Boolean = false,
    val widthExpr: String? = null,
    val heightExpr: String? = null,
    val preferFloatBuffer: Boolean = false,
    val isfFilter: ShaderTextureFilter = ShaderTextureFilter.LINEAR,
    val isfWrap: ShaderTextureWrap = ShaderTextureWrap.CLAMP,
    val isFinalScreenPass: Boolean = (kind == ShaderPassKind.IMAGE)
) {
    val isOffscreenSlot: Boolean
        get() = kind.isOffscreenBuffer || (kind == ShaderPassKind.ISF_PASS && !targetName.isNullOrBlank())

    fun targetSlotKey(): String =
        if (kind == ShaderPassKind.ISF_PASS && !targetName.isNullOrBlank()) {
            "ISF:$targetName"
        } else {
            kind.name
        }
}

data class ShaderMetadata(
    val id: String,
    val name: String,
    val author: String = "Auralis",
    val description: String = "",
    val category: String = "Music Reactive",
    val format: ShaderFormat = ShaderFormat.SHADERTOY_GLSL,
    val license: String = "Auralis Original",
    val version: String = "1.0",
    val tags: List<String> = emptyList(),
    val isBuiltIn: Boolean = true,
    val isAudioReactive: Boolean = true,
    val compatibilityStatus: IsfCompatibilityStatus = IsfCompatibilityStatus.COMPATIBLE,
    val diagnostics: List<ShaderDiagnostic> = emptyList(),
    val inputCount: Int = 0,
    val passCount: Int = 1,
    val supportsDeletion: Boolean = false
)

data class ShaderDiagnostic(
    val stage: String,
    val lineNumber: Int? = null,
    val message: String,
    val isError: Boolean = true,
    val passKind: ShaderPassKind? = null
)

data class ShaderCompilationStatus(
    val state: ShaderCompilationState = ShaderCompilationState.UNCOMPILED,
    val shaderId: String? = null,
    val programKey: String? = null,
    val summary: String = "Not compiled",
    val diagnostics: List<ShaderDiagnostic> = emptyList(),
    val infoLog: String = "",
    val compiledAtMs: Long = 0L
)

data class ShaderRenderTelemetry(
    val measuredFps: Int = 0,
    val elapsedTimeSec: Float = 0f,
    val frameCount: Int = 0,
    val bass: Float = 0f,
    val mid: Float = 0f,
    val treble: Float = 0f,
    val rms: Float = 0f,
    val isAudioActive: Boolean = false,
    val passCount: Int = 1,
    val usesFeedback: Boolean = false,
    val bufferFormat: String = ShaderBufferFormat.RGBA8.displayName
)

/**
 * Pure Kotlin snapshot of all Shadertoy-compatible and Auralis audio uniforms for a single frame.
 */
data class ShaderUniformSnapshot(
    val resolutionWidth: Float = 1f,
    val resolutionHeight: Float = 1f,
    val resolutionZ: Float = 1f,
    val timeSec: Float = 0f,
    val timeDeltaSec: Float = 1f / 60f,
    val frameRate: Float = 60f,
    val frameCount: Int = 0,
    val mouseX: Float = 0f,
    val mouseY: Float = 0f,
    val mouseClickX: Float = 0f,
    val mouseClickY: Float = 0f,
    val dateYear: Float = 2026f,
    val dateMonth: Float = 0f,
    val dateDay: Float = 1f,
    val dateSeconds: Float = 0f,
    val sampleRateHz: Float = 48000f,
    val channelTime: FloatArray = floatArrayOf(0f, 0f, 0f, 0f),
    val channelResolution: FloatArray = floatArrayOf(
        512f, 2f, 1f,
        1f, 1f, 1f,
        1f, 1f, 1f,
        1f, 1f, 1f
    ),
    val bass: Float = 0f,
    val mid: Float = 0f,
    val treble: Float = 0f,
    val bassAtt: Float = 0f,
    val midAtt: Float = 0f,
    val trebleAtt: Float = 0f,
    val rms: Float = 0f,
    val peakLeft: Float = 0f,
    val peakRight: Float = 0f,
    val stereoCorrelation: Float = 0f,
    val isAudioActive: Boolean = false,
    val audioSensitivity: Float = 1f,
    val beatSensitivity: Float = 1f,
    val brightness: Float = 1f
) {
    companion object {
        /**
         * Converts normalized top-left UI coordinates `[0..1]` into Shadertoy's bottom-left pixel
         * coordinate space for `iMouse` (`zw` positive while pressed, negative when released).
         */
        fun computeShadertoyMouse(
            normalizedX: Float,
            normalizedY: Float,
            isPressed: Boolean,
            wasPressed: Boolean,
            lastClickX: Float,
            lastClickY: Float,
            viewportWidth: Float,
            viewportHeight: Float
        ): FloatArray {
            val w = viewportWidth.coerceAtLeast(1f)
            val h = viewportHeight.coerceAtLeast(1f)
            val px = (normalizedX.coerceIn(0f, 1f)) * w
            val py = (1f - normalizedY.coerceIn(0f, 1f)) * h
            return if (isPressed) {
                val cx = if (!wasPressed) px else lastClickX
                val cy = if (!wasPressed) py else lastClickY
                floatArrayOf(px, py, cx, cy)
            } else {
                val negX = if (lastClickX > 0f) -lastClickX else lastClickX
                val negY = if (lastClickY > 0f) -lastClickY else lastClickY
                floatArrayOf(px, py, negX, negY)
            }
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ShaderUniformSnapshot) return false
        return resolutionWidth == other.resolutionWidth &&
            resolutionHeight == other.resolutionHeight &&
            resolutionZ == other.resolutionZ &&
            timeSec == other.timeSec &&
            timeDeltaSec == other.timeDeltaSec &&
            frameRate == other.frameRate &&
            frameCount == other.frameCount &&
            mouseX == other.mouseX &&
            mouseY == other.mouseY &&
            mouseClickX == other.mouseClickX &&
            mouseClickY == other.mouseClickY &&
            dateYear == other.dateYear &&
            dateMonth == other.dateMonth &&
            dateDay == other.dateDay &&
            dateSeconds == other.dateSeconds &&
            sampleRateHz == other.sampleRateHz &&
            channelTime.contentEquals(other.channelTime) &&
            channelResolution.contentEquals(other.channelResolution) &&
            bass == other.bass &&
            mid == other.mid &&
            treble == other.treble &&
            bassAtt == other.bassAtt &&
            midAtt == other.midAtt &&
            trebleAtt == other.trebleAtt &&
            rms == other.rms &&
            peakLeft == other.peakLeft &&
            peakRight == other.peakRight &&
            stereoCorrelation == other.stereoCorrelation &&
            isAudioActive == other.isAudioActive &&
            audioSensitivity == other.audioSensitivity &&
            beatSensitivity == other.beatSensitivity &&
            brightness == other.brightness
    }

    override fun hashCode(): Int {
        var result = resolutionWidth.hashCode()
        result = 31 * result + resolutionHeight.hashCode()
        result = 31 * result + frameCount
        result = 31 * result + timeSec.hashCode()
        result = 31 * result + channelTime.contentHashCode()
        result = 31 * result + channelResolution.contentHashCode()
        return result
    }
}

data class ShaderDefinition(
    val metadata: ShaderMetadata,
    val primaryFragmentSource: String,
    val primaryVertexSource: String? = null,
    val passes: List<ShaderPassSource> = emptyList(),
    val isfDocument: IsfParsedDocument? = null
) {
    fun resolvedIsfDocument(): IsfParsedDocument? {
        if (metadata.format != ShaderFormat.ISF_GLSL) return null
        return isfDocument ?: IsfMetadataParser.parse(primaryFragmentSource)
    }

    fun effectivePasses(): List<ShaderPassSource> {
        if (passes.isNotEmpty()) return passes
        if (metadata.format == ShaderFormat.ISF_GLSL) {
            val doc = resolvedIsfDocument()!!
            val isfPasses = doc.metadata.effectivePasses()
            return isfPasses.mapIndexed { idx, p ->
                ShaderPassSource(
                    kind = ShaderPassKind.ISF_PASS,
                    fragmentSource = doc.glslBody,
                    vertexSource = primaryVertexSource,
                    channels = emptyList(),
                    passIndex = p.index,
                    targetName = p.target,
                    persistent = p.persistent,
                    widthExpr = p.widthExpr,
                    heightExpr = p.heightExpr,
                    preferFloatBuffer = p.floatTarget,
                    isfFilter = p.filter,
                    isfWrap = p.wrap,
                    isFinalScreenPass = idx == isfPasses.lastIndex && p.target.isNullOrBlank()
                )
            }
        }
        return listOf(
            ShaderPassSource(
                kind = ShaderPassKind.IMAGE,
                fragmentSource = primaryFragmentSource,
                vertexSource = primaryVertexSource,
                channels = listOf(
                    ShaderChannelBinding(index = 0, kind = ShaderChannelInputKind.AUDIO_FFT_WAVE)
                )
            )
        )
    }

    fun programCacheKey(): String {
        val raw = buildString {
            append(metadata.id).append('|').append(metadata.format.name)
            val doc = resolvedIsfDocument()
            if (doc != null) {
                for (input in doc.metadata.inputs) {
                    append("|in:").append(input.name).append(':').append(input.type.name)
                }
            }
            for (pass in effectivePasses()) {
                append('|').append(pass.kind.name)
                append('|').append(pass.passIndex)
                append('|').append(pass.targetName.orEmpty())
                append('|').append(pass.persistent)
                append('|').append(pass.widthExpr.orEmpty())
                append('|').append(pass.heightExpr.orEmpty())
                append('|').append(pass.preferFloatBuffer)
                append('|').append(pass.isfFilter.name)
                append('|').append(pass.isfWrap.name)
                append('|').append(pass.scaleFactor)
                append('|').append(pass.vertexSource.orEmpty())
                append('|').append(pass.fragmentSource)
                for (ch in pass.channels) {
                    append("|ch").append(ch.index)
                        .append(':').append(ch.kind.name)
                        .append(':').append(ch.filter.name)
                        .append(':').append(ch.wrap.name)
                        .append(':').append(ch.assetOrUri.orEmpty())
                }
            }
        }
        return "${metadata.id}_${fnv1a64(raw).toString(16)}"
    }

    fun passCacheKey(pass: ShaderPassSource): String {
        val raw = buildString {
            append(metadata.id).append('|').append(metadata.format.name)
            append('|').append(pass.kind.name)
            append('|').append(pass.passIndex)
            append('|').append(pass.targetName.orEmpty())
            append('|').append(pass.vertexSource.orEmpty())
            append('|').append(pass.fragmentSource)
            val doc = resolvedIsfDocument()
            if (doc != null) {
                for (input in doc.metadata.inputs) {
                    append("|in:").append(input.name).append(':').append(input.type.name)
                }
                for (t in doc.metadata.passes.mapNotNull { it.target }) {
                    append("|t:").append(t)
                }
            }
        }
        return "${metadata.id}_${pass.kind.name}_p${pass.passIndex}_${fnv1a64(raw).toString(16)}"
    }

    private fun fnv1a64(raw: String): ULong {
        var h = 0xcbf29ce484222325UL
        for (ch in raw) {
            h = h xor ch.code.toULong()
            h *= 0x100000001b3UL
        }
        return h
    }
}

data class ShaderValidationResult(
    val isValid: Boolean,
    val diagnostics: List<ShaderDiagnostic>,
    val detectedEntryPoint: String?
)

object ShaderSourceValidator {
    private val MAIN_IMAGE_REGEX = Regex("""void\s+mainImage\s*\(""")
    private val MAIN_REGEX = Regex("""void\s+main\s*\(""")
    private val ISF_LEADING_HEADER_REGEX = Regex("""^(?:\s|//[^\n]*\n)*/\*\s*\{""")

    fun validate(
        source: String,
        format: ShaderFormat = ShaderFormat.SHADERTOY_GLSL,
        passKind: ShaderPassKind? = null
    ): ShaderValidationResult {
        val diagnostics = mutableListOf<ShaderDiagnostic>()
        if (source.isBlank()) {
            diagnostics += ShaderDiagnostic(
                stage = "VALIDATE",
                lineNumber = 1,
                message = "Shader source is empty.",
                passKind = passKind
            )
            return ShaderValidationResult(false, diagnostics, null)
        }

        val normalized = source.replace("\r\n", "\n")

        if (format == ShaderFormat.ISF_GLSL && ISF_LEADING_HEADER_REGEX.containsMatchIn(normalized)) {
            val doc = IsfMetadataParser.parse(normalized)
            val hasMain = MAIN_REGEX.containsMatchIn(stripCommentsAndStrings(doc.glslBody))
            return ShaderValidationResult(
                isValid = !doc.hasErrors(),
                diagnostics = doc.diagnostics,
                detectedEntryPoint = if (hasMain) "main" else null
            )
        }

        val stripped = stripCommentsAndStrings(normalized)
        val hasMainImage = MAIN_IMAGE_REGEX.containsMatchIn(stripped)
        val hasMain = MAIN_REGEX.containsMatchIn(stripped)

        val entryPoint = when {
            format == ShaderFormat.SHADERTOY_GLSL && hasMainImage -> "mainImage"
            hasMain -> "main"
            hasMainImage -> "mainImage"
            else -> null
        }

        if (entryPoint == null) {
            diagnostics += ShaderDiagnostic(
                stage = "VALIDATE",
                lineNumber = 1,
                message = if (format == ShaderFormat.SHADERTOY_GLSL) {
                    "Missing Shadertoy entry point 'void mainImage(out vec4 fragColor, in vec2 fragCoord)' or 'void main()'."
                } else {
                    "Missing entry point 'void main()'."
                },
                passKind = passKind
            )
        }

        var braceBalance = 0
        var parenBalance = 0
        var firstUnmatchedLine: Int? = null
        val lines = stripped.lines()
        for (idx in lines.indices) {
            val line = lines[idx]
            for (ch in line) {
                when (ch) {
                    '{' -> braceBalance++
                    '}' -> {
                        braceBalance--
                        if (braceBalance < 0 && firstUnmatchedLine == null) {
                            firstUnmatchedLine = idx + 1
                        }
                    }
                    '(' -> parenBalance++
                    ')' -> {
                        parenBalance--
                        if (parenBalance < 0 && firstUnmatchedLine == null) {
                            firstUnmatchedLine = idx + 1
                        }
                    }
                }
            }
        }

        if (braceBalance != 0) {
            diagnostics += ShaderDiagnostic(
                stage = "VALIDATE",
                lineNumber = firstUnmatchedLine ?: lines.size,
                message = if (braceBalance > 0) "Unclosed '{' brace detected ($braceBalance remaining)." else "Unexpected closing '}' brace.",
                passKind = passKind
            )
        }
        if (parenBalance != 0) {
            diagnostics += ShaderDiagnostic(
                stage = "VALIDATE",
                lineNumber = firstUnmatchedLine ?: lines.size,
                message = if (parenBalance > 0) "Unclosed '(' parenthesis detected." else "Unexpected closing ')' parenthesis.",
                passKind = passKind
            )
        }

        diagnostics += ShaderCompatibilityAnalyzer.analyze(
            rawSource = normalized,
            strippedSource = stripped,
            passKind = passKind
        )

        val hasErrors = diagnostics.any { it.isError }
        return ShaderValidationResult(
            isValid = !hasErrors,
            diagnostics = diagnostics,
            detectedEntryPoint = entryPoint
        )
    }

    internal fun stripCommentsAndStrings(source: String): String {
        val out = StringBuilder(source.length)
        var i = 0
        val n = source.length
        while (i < n) {
            val c = source[i]
            val next = if (i + 1 < n) source[i + 1] else '\u0000'
            when {
                c == '/' && next == '/' -> {
                    i += 2
                    while (i < n && source[i] != '\n') i++
                }
                c == '/' && next == '*' -> {
                    i += 2
                    while (i + 1 < n && !(source[i] == '*' && source[i + 1] == '/')) {
                        if (source[i] == '\n') out.append('\n')
                        i++
                    }
                    i = (i + 2).coerceAtMost(n)
                }
                c == '"' -> {
                    i++
                    while (i < n && source[i] != '"') {
                        if (source[i] == '\\' && i + 1 < n) i += 2 else i++
                    }
                    i = (i + 1).coerceAtMost(n)
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }
}

data class AdaptedFragmentShader(
    val source: String,
    val userCodeStartLine: Int,
    val usesMainImageWrapper: Boolean,
    val notices: List<ShaderDiagnostic> = emptyList()
)

/**
 * Translates Shadertoy GLSL sources into valid `#version 300 es` fragment shaders compatible with
 * Android OpenGL ES 3.0 GPUs, preserving clean line offsets for compiler diagnostics.
 */
object ShadertoyGlslAdapter {
    const val DEFAULT_VERTEX_SHADER = """#version 300 es
layout(location = 0) in vec2 aPos;
layout(location = 1) in vec2 aUv;
out vec2 vUv;
void main() {
    vUv = aUv;
    gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

    private val VERSION_DIRECTIVE_REGEX = Regex("""^\s*#version\s+.*$""", RegexOption.MULTILINE)
    private val PRECISION_DIRECTIVE_REGEX = Regex("""^\s*precision\s+(lowp|mediump|highp)\s+(float|int)\s*;""", RegexOption.MULTILINE)
    private val MAIN_IMAGE_REGEX = Regex("""void\s+mainImage\s*\(""")
    private val MAIN_REGEX = Regex("""void\s+main\s*\(""")
    private val TEXTURE_2D_CALL_REGEX = Regex("""\btexture2D\s*\(""")
    private val TEXTURE_2D_LOD_REGEX = Regex("""\btexture2DLod(?:EXT)?\s*\(""")
    private val GL_FRAG_COLOR_REGEX = Regex("""\bgl_FragColor\b""")
    private val AURALIS_FRAG_COLOR_REGEX = Regex("""\bauralisFragColor\b""")
    private val STANDARD_UNIFORM_LINE_REGEX = Regex(
        """^\s*uniform\s+(vec3|vec4|float|int|sampler2D)\s+(iResolution|iTime|iTimeDelta|iFrameRate|iFrame|iMouse|iDate|iSampleRate|iChannelTime|iChannelResolution|iChannel0|iChannel1|iChannel2|iChannel3|uBass|uMid|uTreble|uBassAtt|uMidAtt|uTrebleAtt|uRms|uPeakLeft|uPeakRight|uStereoCorrelation|uAudioActive|uAudioSensitivity|uBeatSensitivity|uBrightness)(?:\s*\[\s*\d+\s*\])?\s*;.*$""",
        RegexOption.MULTILINE
    )

    private val STANDARD_HEADER = """#version 300 es
precision highp float;
precision highp int;

uniform vec3 iResolution;
uniform float iTime;
uniform float iTimeDelta;
uniform float iFrameRate;
uniform int iFrame;
uniform vec4 iMouse;
uniform vec4 iDate;
uniform float iSampleRate;
uniform float iChannelTime[4];
uniform vec3 iChannelResolution[4];
uniform sampler2D iChannel0;
uniform sampler2D iChannel1;
uniform sampler2D iChannel2;
uniform sampler2D iChannel3;

uniform float uBass;
uniform float uMid;
uniform float uTreble;
uniform float uBassAtt;
uniform float uMidAtt;
uniform float uTrebleAtt;
uniform float uRms;
uniform float uPeakLeft;
uniform float uPeakRight;
uniform float uStereoCorrelation;
uniform float uAudioActive;
uniform float uAudioSensitivity;
uniform float uBeatSensitivity;
uniform float uBrightness;

in vec2 vUv;
out vec4 auralisFragColor;
""".trimEnd()

    private val HEADER_LINE_COUNT: Int = STANDARD_HEADER.lines().size

    fun adaptFragmentShader(
        rawFragmentSource: String,
        passKind: ShaderPassKind = ShaderPassKind.IMAGE
    ): AdaptedFragmentShader {
        val notices = mutableListOf<ShaderDiagnostic>()
        // Strip existing #version / precision / matching standard uniform declarations while preserving line count 1:1
        var cleaned = rawFragmentSource
            .replace("\r\n", "\n")
            .replace(VERSION_DIRECTIVE_REGEX, "")
            .replace(PRECISION_DIRECTIVE_REGEX, "")

        if (STANDARD_UNIFORM_LINE_REGEX.containsMatchIn(cleaned)) {
            cleaned = cleaned.replace(STANDARD_UNIFORM_LINE_REGEX) { match ->
                val name = match.groupValues[2]
                val expectedType = ShaderCompatibilityAnalyzer.STANDARD_UNIFORM_TYPES[name]
                if (expectedType != null && expectedType == match.groupValues[1]) {
                    ""
                } else {
                    match.value
                }
            }
        }

        if (TEXTURE_2D_CALL_REGEX.containsMatchIn(cleaned)) {
            cleaned = cleaned.replace(TEXTURE_2D_CALL_REGEX, "texture(")
            notices += ShaderDiagnostic(
                stage = "ADAPT",
                lineNumber = null,
                message = "Adapted legacy texture2D() calls to GLSL ES 3.00 texture().",
                isError = false,
                passKind = passKind
            )
        }
        if (TEXTURE_2D_LOD_REGEX.containsMatchIn(cleaned)) {
            cleaned = cleaned.replace(TEXTURE_2D_LOD_REGEX, "textureLod(")
            notices += ShaderDiagnostic(
                stage = "ADAPT",
                lineNumber = null,
                message = "Adapted legacy texture2DLod() calls to GLSL ES 3.00 textureLod().",
                isError = false,
                passKind = passKind
            )
        }

        val stripped = ShaderSourceValidator.stripCommentsAndStrings(cleaned)
        val hasMainImage = MAIN_IMAGE_REGEX.containsMatchIn(stripped)
        val hasMain = MAIN_REGEX.containsMatchIn(stripped)

        val usesGlFragColorAlias = hasMain && !hasMainImage &&
            GL_FRAG_COLOR_REGEX.containsMatchIn(stripped) &&
            !AURALIS_FRAG_COLOR_REGEX.containsMatchIn(stripped)

        val aliasDefine = if (usesGlFragColorAlias) {
            notices += ShaderDiagnostic(
                stage = "ADAPT",
                lineNumber = null,
                message = "Mapped legacy gl_FragColor output to GLSL ES 3.00 fragment output.",
                isError = false,
                passKind = passKind
            )
            "#define gl_FragColor auralisFragColor\n"
        } else {
            ""
        }

        val usesWrapper = hasMainImage && !hasMain
        val footer = if (usesWrapper) {
            val outputAssignment = if (passKind.isOffscreenBuffer) {
                "    auralisFragColor = color;"
            } else {
                "    auralisFragColor = vec4(clamp(color.rgb, 0.0, 1.0), 1.0);"
            }
            """
void main() {
    vec4 color = vec4(0.0, 0.0, 0.0, 1.0);
    mainImage(color, gl_FragCoord.xy);
$outputAssignment
}
""".trimStart()
        } else {
            ""
        }

        val extraHeaderLines = if (aliasDefine.isNotEmpty()) 1 else 0
        val finalSource = buildString {
            append(STANDARD_HEADER)
            append('\n')
            if (aliasDefine.isNotEmpty()) {
                append(aliasDefine)
            }
            append(cleaned.trimEnd())
            append('\n')
            if (footer.isNotEmpty()) {
                append(footer)
            }
        }
        return AdaptedFragmentShader(
            source = finalSource,
            userCodeStartLine = HEADER_LINE_COUNT + extraHeaderLines + 1,
            usesMainImageWrapper = usesWrapper,
            notices = notices
        )
    }
}

object ShaderDiagnosticsParser {
    // Matches Mali/Adreno/Mesa/ANGLE error formats such as:
    // "ERROR: 0:42: 'foo' : undeclared identifier"
    // "0:42: error: ..."
    // "0(42) : error C0000: ..."
    private val LINE_NUMBER_PATTERNS = listOf(
        Regex("""(?:ERROR|WARNING)\s*:\s*\d+:(\d+)\s*:\s*(.+)""", RegexOption.IGNORE_CASE),
        Regex("""^\s*\d+:(\d+)\s*:\s*(.+)"""),
        Regex("""^\s*\d+\((\d+)\)\s*:\s*(.+)""")
    )

    fun parseInfoLog(
        stage: String,
        infoLog: String,
        userCodeStartLine: Int = 1,
        passKind: ShaderPassKind? = null
    ): List<ShaderDiagnostic> {
        if (infoLog.isBlank()) return emptyList()
        val diagnostics = mutableListOf<ShaderDiagnostic>()
        for (rawLine in infoLog.lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            var parsedLine: Int? = null
            var parsedMsg = trimmed
            for (pattern in LINE_NUMBER_PATTERNS) {
                val match = pattern.find(trimmed)
                if (match != null) {
                    val driverLine = match.groupValues[1].toIntOrNull()
                    if (driverLine != null) {
                        parsedLine = (driverLine - (userCodeStartLine - 1)).coerceAtLeast(1)
                    }
                    parsedMsg = match.groupValues[2].trim().ifEmpty { trimmed }
                    break
                }
            }
            val isError = !trimmed.startsWith("WARNING", ignoreCase = true)
            diagnostics += ShaderDiagnostic(
                stage = stage,
                lineNumber = parsedLine,
                message = parsedMsg,
                isError = isError,
                passKind = passKind
            )
        }
        return diagnostics
    }
}
