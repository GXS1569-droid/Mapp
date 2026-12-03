package com.auralis.audio.domain.model

/**
 * Pure Kotlin shader engine domain models, source validation, Shadertoy GLSL ES 3.00 adaptation,
 * and driver diagnostic parsing. Intentionally free of Android framework or OpenGL ES imports so
 * all logic can be unit-tested on a standard JVM.
 */

enum class ShaderFormat(val displayName: String) {
    SHADERTOY_GLSL("Shadertoy GLSL"),
    ISF_GLSL("ISF GLSL")
}

enum class ShaderCompilationState(val displayName: String) {
    UNCOMPILED("Uncompiled"),
    COMPILING("Compiling"),
    COMPILED("Compiled"),
    ERROR("Compile Error")
}

enum class ShaderPassKind {
    IMAGE,
    BUFFER_A,
    BUFFER_B,
    BUFFER_C,
    BUFFER_D,
    ISF_PASS
}

enum class ShaderChannelInputKind {
    NONE,
    AUDIO_FFT_WAVE,
    BUFFER_A,
    BUFFER_B,
    BUFFER_C,
    BUFFER_D,
    TEXTURE_2D,
    USER_IMAGE
}

data class ShaderChannelBinding(
    val index: Int,
    val kind: ShaderChannelInputKind = ShaderChannelInputKind.NONE,
    val assetOrUri: String? = null
)

data class ShaderPassSource(
    val kind: ShaderPassKind = ShaderPassKind.IMAGE,
    val fragmentSource: String,
    val vertexSource: String? = null,
    val channels: List<ShaderChannelBinding> = listOf(
        ShaderChannelBinding(index = 0, kind = ShaderChannelInputKind.AUDIO_FFT_WAVE)
    )
)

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
    val isAudioReactive: Boolean = true
)

data class ShaderDiagnostic(
    val stage: String,
    val lineNumber: Int? = null,
    val message: String,
    val isError: Boolean = true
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
    val isAudioActive: Boolean = false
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
    val passes: List<ShaderPassSource> = emptyList()
) {
    fun effectivePasses(): List<ShaderPassSource> {
        return passes.ifEmpty {
            listOf(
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
    }

    fun programCacheKey(): String {
        val primary = effectivePasses().first()
        val raw = "${metadata.id}|${metadata.format.name}|${primary.vertexSource.orEmpty()}|${primary.fragmentSource}"
        var h = 0xcbf29ce484222325UL
        for (ch in raw) {
            h = h xor ch.code.toULong()
            h *= 0x100000001b3UL
        }
        return "${metadata.id}_${h.toString(16)}"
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

    fun validate(source: String, format: ShaderFormat = ShaderFormat.SHADERTOY_GLSL): ShaderValidationResult {
        val diagnostics = mutableListOf<ShaderDiagnostic>()
        if (source.isBlank()) {
            diagnostics += ShaderDiagnostic(
                stage = "VALIDATE",
                lineNumber = 1,
                message = "Shader source is empty."
            )
            return ShaderValidationResult(false, diagnostics, null)
        }

        val normalized = source.replace("\r\n", "\n")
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
                }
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
                message = if (braceBalance > 0) "Unclosed '{' brace detected ($braceBalance remaining)." else "Unexpected closing '}' brace."
            )
        }
        if (parenBalance != 0) {
            diagnostics += ShaderDiagnostic(
                stage = "VALIDATE",
                lineNumber = firstUnmatchedLine ?: lines.size,
                message = if (parenBalance > 0) "Unclosed '(' parenthesis detected." else "Unexpected closing ')' parenthesis."
            )
        }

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
    val usesMainImageWrapper: Boolean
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

    fun adaptFragmentShader(rawFragmentSource: String): AdaptedFragmentShader {
        // Strip existing #version / precision lines while preserving line count 1:1
        val cleaned = rawFragmentSource
            .replace("\r\n", "\n")
            .replace(VERSION_DIRECTIVE_REGEX, "")
            .replace(PRECISION_DIRECTIVE_REGEX, "")

        val stripped = ShaderSourceValidator.stripCommentsAndStrings(cleaned)
        val hasMainImage = MAIN_IMAGE_REGEX.containsMatchIn(stripped)
        val hasMain = MAIN_REGEX.containsMatchIn(stripped)

        val usesWrapper = hasMainImage && !hasMain
        val footer = if (usesWrapper) {
            """
void main() {
    vec4 color = vec4(0.0, 0.0, 0.0, 1.0);
    mainImage(color, gl_FragCoord.xy);
    auralisFragColor = vec4(clamp(color.rgb, 0.0, 1.0), 1.0);
}
""".trimStart()
        } else {
            ""
        }

        val finalSource = buildString {
            append(STANDARD_HEADER)
            append('\n')
            append(cleaned.trimEnd())
            append('\n')
            if (footer.isNotEmpty()) {
                append(footer)
            }
        }
        return AdaptedFragmentShader(
            source = finalSource,
            userCodeStartLine = HEADER_LINE_COUNT + 1,
            usesMainImageWrapper = usesWrapper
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
        userCodeStartLine: Int = 1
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
                isError = isError
            )
        }
        return diagnostics
    }
}
