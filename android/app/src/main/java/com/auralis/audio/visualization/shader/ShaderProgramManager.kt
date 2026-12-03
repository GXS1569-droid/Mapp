package com.auralis.audio.visualization.shader

import android.opengl.GLES30
import com.auralis.audio.domain.model.ShaderCompilationState
import com.auralis.audio.domain.model.ShaderCompilationStatus
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderDiagnostic
import com.auralis.audio.domain.model.ShaderDiagnosticsParser
import com.auralis.audio.domain.model.ShaderSourceValidator
import com.auralis.audio.domain.model.ShadertoyGlslAdapter

data class ShaderUniformLocations(
    val posAttrLoc: Int,
    val uvAttrLoc: Int,
    val iResolution: Int,
    val iTime: Int,
    val iTimeDelta: Int,
    val iFrameRate: Int,
    val iFrame: Int,
    val iMouse: Int,
    val iDate: Int,
    val iSampleRate: Int,
    val iChannelTime: Int,
    val iChannelResolution: Int,
    val iChannels: IntArray,
    val uBass: Int,
    val uMid: Int,
    val uTreble: Int,
    val uBassAtt: Int,
    val uMidAtt: Int,
    val uTrebleAtt: Int,
    val uRms: Int,
    val uPeakLeft: Int,
    val uPeakRight: Int,
    val uStereoCorrelation: Int,
    val uAudioActive: Int,
    val uAudioSensitivity: Int,
    val uBeatSensitivity: Int,
    val uBrightness: Int
)

class CachedShaderProgram(
    val programKey: String,
    val programId: Int,
    val uniforms: ShaderUniformLocations,
    val compilationStatus: ShaderCompilationStatus
)

data class ProgramCompileResult(
    val program: CachedShaderProgram?,
    val status: ShaderCompilationStatus
)

/**
 * Manages GLES 3.0 vertex/fragment compilation, linking, uniform location caching,
 * bounded LRU program caching, and context-loss cleanup. Must be called only on the GL thread.
 */
class ShaderProgramManager(
    private val maxCachedPrograms: Int = 16
) {
    private val cache = object : LinkedHashMap<String, CachedShaderProgram>(maxCachedPrograms, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedShaderProgram>?): Boolean {
            if (size <= maxCachedPrograms) return false
            val expired = eldest?.value ?: return false
            if (expired.programId != 0) {
                GLES30.glDeleteProgram(expired.programId)
            }
            return true
        }
    }

    fun getOrCompile(definition: ShaderDefinition): ProgramCompileResult {
        val key = definition.programCacheKey()
        cache[key]?.let { cached ->
            if (cached.programId != 0 && GLES30.glIsProgram(cached.programId)) {
                return ProgramCompileResult(cached, cached.compilationStatus)
            } else {
                cache.remove(key)
            }
        }

        val primaryPass = definition.effectivePasses().first()
        val validation = ShaderSourceValidator.validate(
            source = primaryPass.fragmentSource,
            format = definition.metadata.format
        )
        if (!validation.isValid) {
            val status = ShaderCompilationStatus(
                state = ShaderCompilationState.ERROR,
                shaderId = definition.metadata.id,
                programKey = key,
                summary = validation.diagnostics.firstOrNull()?.message ?: "Shader validation failed",
                diagnostics = validation.diagnostics,
                compiledAtMs = System.currentTimeMillis()
            )
            return ProgramCompileResult(null, status)
        }

        val vertexSource = primaryPass.vertexSource?.takeIf { it.isNotBlank() }
            ?: ShadertoyGlslAdapter.DEFAULT_VERTEX_SHADER
        val adaptedFragment = ShadertoyGlslAdapter.adaptFragmentShader(primaryPass.fragmentSource)

        val vsRes = compileShader(GLES30.GL_VERTEX_SHADER, vertexSource, "VERTEX", 1)
        if (vsRes.shaderId == 0) {
            val status = ShaderCompilationStatus(
                state = ShaderCompilationState.ERROR,
                shaderId = definition.metadata.id,
                programKey = key,
                summary = vsRes.diagnostics.firstOrNull()?.message ?: "Vertex shader compile failed",
                diagnostics = vsRes.diagnostics,
                infoLog = vsRes.infoLog,
                compiledAtMs = System.currentTimeMillis()
            )
            return ProgramCompileResult(null, status)
        }

        val fsRes = compileShader(
            type = GLES30.GL_FRAGMENT_SHADER,
            source = adaptedFragment.source,
            stageName = "FRAGMENT",
            userCodeStartLine = adaptedFragment.userCodeStartLine
        )
        if (fsRes.shaderId == 0) {
            GLES30.glDeleteShader(vsRes.shaderId)
            val status = ShaderCompilationStatus(
                state = ShaderCompilationState.ERROR,
                shaderId = definition.metadata.id,
                programKey = key,
                summary = fsRes.diagnostics.firstOrNull()?.message ?: "Fragment shader compile failed",
                diagnostics = fsRes.diagnostics,
                infoLog = fsRes.infoLog,
                compiledAtMs = System.currentTimeMillis()
            )
            return ProgramCompileResult(null, status)
        }

        val programId = GLES30.glCreateProgram()
        if (programId == 0) {
            GLES30.glDeleteShader(vsRes.shaderId)
            GLES30.glDeleteShader(fsRes.shaderId)
            val status = ShaderCompilationStatus(
                state = ShaderCompilationState.ERROR,
                shaderId = definition.metadata.id,
                programKey = key,
                summary = "glCreateProgram returned 0 (no active GL context)",
                diagnostics = listOf(ShaderDiagnostic("LINK", null, "Unable to allocate GLES program")),
                compiledAtMs = System.currentTimeMillis()
            )
            return ProgramCompileResult(null, status)
        }

        GLES30.glAttachShader(programId, vsRes.shaderId)
        GLES30.glAttachShader(programId, fsRes.shaderId)
        GLES30.glLinkProgram(programId)

        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(programId, GLES30.GL_LINK_STATUS, linkStatus, 0)
        val linkLog = GLES30.glGetProgramInfoLog(programId).orEmpty()

        GLES30.glDeleteShader(vsRes.shaderId)
        GLES30.glDeleteShader(fsRes.shaderId)

        if (linkStatus[0] == 0) {
            GLES30.glDeleteProgram(programId)
            val diagnostics = ShaderDiagnosticsParser.parseInfoLog("LINK", linkLog, 1).ifEmpty {
                listOf(ShaderDiagnostic("LINK", null, linkLog.ifBlank { "Program link failed" }))
            }
            val status = ShaderCompilationStatus(
                state = ShaderCompilationState.ERROR,
                shaderId = definition.metadata.id,
                programKey = key,
                summary = diagnostics.firstOrNull()?.message ?: "Shader program link failed",
                diagnostics = diagnostics,
                infoLog = linkLog,
                compiledAtMs = System.currentTimeMillis()
            )
            return ProgramCompileResult(null, status)
        }

        val uniforms = resolveUniformLocations(programId)
        if (uniforms.posAttrLoc < 0) {
            GLES30.glDeleteProgram(programId)
            val status = ShaderCompilationStatus(
                state = ShaderCompilationState.ERROR,
                shaderId = definition.metadata.id,
                programKey = key,
                summary = "Vertex attribute 'aPos' missing in shader program",
                diagnostics = listOf(ShaderDiagnostic("LINK", null, "Missing required vertex attribute 'aPos'")),
                compiledAtMs = System.currentTimeMillis()
            )
            return ProgramCompileResult(null, status)
        }

        val warnings = vsRes.diagnostics + fsRes.diagnostics
        val compiledStatus = ShaderCompilationStatus(
            state = ShaderCompilationState.COMPILED,
            shaderId = definition.metadata.id,
            programKey = key,
            summary = if (warnings.isEmpty()) "Compiled cleanly (ES 3.00)" else "Compiled with ${warnings.size} notice(s)",
            diagnostics = warnings,
            infoLog = linkLog,
            compiledAtMs = System.currentTimeMillis()
        )
        val cached = CachedShaderProgram(
            programKey = key,
            programId = programId,
            uniforms = uniforms,
            compilationStatus = compiledStatus
        )
        cache[key] = cached
        return ProgramCompileResult(cached, compiledStatus)
    }

    fun releaseAll() {
        for (entry in cache.values) {
            if (entry.programId != 0) {
                GLES30.glDeleteProgram(entry.programId)
            }
        }
        cache.clear()
    }

    fun onContextLost() {
        cache.clear()
    }

    private data class CompileStageResult(
        val shaderId: Int,
        val infoLog: String,
        val diagnostics: List<ShaderDiagnostic>
    )

    private fun compileShader(
        type: Int,
        source: String,
        stageName: String,
        userCodeStartLine: Int
    ): CompileStageResult {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) {
            return CompileStageResult(
                shaderId = 0,
                infoLog = "glCreateShader returned 0",
                diagnostics = listOf(ShaderDiagnostic(stageName, 1, "Failed to allocate GL shader object"))
            )
        }
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        val infoLog = GLES30.glGetShaderInfoLog(shader).orEmpty()
        val parsed = ShaderDiagnosticsParser.parseInfoLog(stageName, infoLog, userCodeStartLine)
        if (compiled[0] == 0) {
            GLES30.glDeleteShader(shader)
            val fallbackDiag = parsed.ifEmpty {
                listOf(ShaderDiagnostic(stageName, 1, infoLog.ifBlank { "$stageName compilation failed" }))
            }
            return CompileStageResult(0, infoLog, fallbackDiag)
        }
        return CompileStageResult(shader, infoLog, parsed)
    }

    private fun resolveUniformLocations(programId: Int): ShaderUniformLocations {
        return ShaderUniformLocations(
            posAttrLoc = GLES30.glGetAttribLocation(programId, "aPos"),
            uvAttrLoc = GLES30.glGetAttribLocation(programId, "aUv"),
            iResolution = GLES30.glGetUniformLocation(programId, "iResolution"),
            iTime = GLES30.glGetUniformLocation(programId, "iTime"),
            iTimeDelta = GLES30.glGetUniformLocation(programId, "iTimeDelta"),
            iFrameRate = GLES30.glGetUniformLocation(programId, "iFrameRate"),
            iFrame = GLES30.glGetUniformLocation(programId, "iFrame"),
            iMouse = GLES30.glGetUniformLocation(programId, "iMouse"),
            iDate = GLES30.glGetUniformLocation(programId, "iDate"),
            iSampleRate = GLES30.glGetUniformLocation(programId, "iSampleRate"),
            iChannelTime = GLES30.glGetUniformLocation(programId, "iChannelTime"),
            iChannelResolution = GLES30.glGetUniformLocation(programId, "iChannelResolution"),
            iChannels = intArrayOf(
                GLES30.glGetUniformLocation(programId, "iChannel0"),
                GLES30.glGetUniformLocation(programId, "iChannel1"),
                GLES30.glGetUniformLocation(programId, "iChannel2"),
                GLES30.glGetUniformLocation(programId, "iChannel3")
            ),
            uBass = GLES30.glGetUniformLocation(programId, "uBass"),
            uMid = GLES30.glGetUniformLocation(programId, "uMid"),
            uTreble = GLES30.glGetUniformLocation(programId, "uTreble"),
            uBassAtt = GLES30.glGetUniformLocation(programId, "uBassAtt"),
            uMidAtt = GLES30.glGetUniformLocation(programId, "uMidAtt"),
            uTrebleAtt = GLES30.glGetUniformLocation(programId, "uTrebleAtt"),
            uRms = GLES30.glGetUniformLocation(programId, "uRms"),
            uPeakLeft = GLES30.glGetUniformLocation(programId, "uPeakLeft"),
            uPeakRight = GLES30.glGetUniformLocation(programId, "uPeakRight"),
            uStereoCorrelation = GLES30.glGetUniformLocation(programId, "uStereoCorrelation"),
            uAudioActive = GLES30.glGetUniformLocation(programId, "uAudioActive"),
            uAudioSensitivity = GLES30.glGetUniformLocation(programId, "uAudioSensitivity"),
            uBeatSensitivity = GLES30.glGetUniformLocation(programId, "uBeatSensitivity"),
            uBrightness = GLES30.glGetUniformLocation(programId, "uBrightness")
        )
    }
}
