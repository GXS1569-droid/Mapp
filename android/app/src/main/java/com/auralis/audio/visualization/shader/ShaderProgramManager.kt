package com.auralis.audio.visualization.shader

import android.opengl.GLES30
import com.auralis.audio.domain.model.IsfGlslAdapter
import com.auralis.audio.domain.model.IsfInputDefinition
import com.auralis.audio.domain.model.IsfParsedDocument
import com.auralis.audio.domain.model.ShaderCompilationState
import com.auralis.audio.domain.model.ShaderCompilationStatus
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderDiagnostic
import com.auralis.audio.domain.model.ShaderDiagnosticsParser
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderPassGraphBuilder
import com.auralis.audio.domain.model.ShaderPassKind
import com.auralis.audio.domain.model.ShaderPassPlan
import com.auralis.audio.domain.model.ShaderPassSource
import com.auralis.audio.domain.model.ShaderSourceValidator
import com.auralis.audio.domain.model.ShaderTextureFilter
import com.auralis.audio.domain.model.ShaderTextureWrap
import com.auralis.audio.domain.model.ShadertoyGlslAdapter

data class IsfBoundInputUniform(
    val definition: IsfInputDefinition,
    val uniformLoc: Int,
    val imgRectLoc: Int = -1,
    val imgSizeLoc: Int = -1,
    val flipLoc: Int = -1
)

data class IsfBoundTargetUniform(
    val targetName: String,
    val slotKey: String,
    val samplerLoc: Int,
    val imgRectLoc: Int = -1,
    val imgSizeLoc: Int = -1,
    val flipLoc: Int = -1,
    val filter: ShaderTextureFilter = ShaderTextureFilter.LINEAR,
    val wrap: ShaderTextureWrap = ShaderTextureWrap.CLAMP
)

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
    val uBrightness: Int,
    // ISF v2 standard + dynamic uniforms
    val passIndexLoc: Int = -1,
    val renderSizeLoc: Int = -1,
    val isfTimeLoc: Int = -1,
    val isfTimeDeltaLoc: Int = -1,
    val isfDateLoc: Int = -1,
    val isfFrameIndexLoc: Int = -1,
    val uAuralisAudioLoc: Int = -1,
    val isfInputUniforms: List<IsfBoundInputUniform> = emptyList(),
    val isfTargetUniforms: List<IsfBoundTargetUniform> = emptyList()
)

class CachedShaderProgram(
    val programKey: String,
    val programId: Int,
    val uniforms: ShaderUniformLocations,
    val compilationStatus: ShaderCompilationStatus
)

class CachedBlitProgram(
    val programId: Int,
    val posAttrLoc: Int,
    val uvAttrLoc: Int,
    val texLoc: Int
)

data class ProgramCompileResult(
    val program: CachedShaderProgram?,
    val status: ShaderCompilationStatus
)

data class CompiledMultipassPlan(
    val programKey: String,
    val plan: ShaderPassPlan,
    val passPrograms: Map<ShaderPassKind, CachedShaderProgram>,
    val status: ShaderCompilationStatus,
    val orderedPassPrograms: List<CachedShaderProgram> = emptyList()
)

data class MultipassCompileResult(
    val compiledPlan: CompiledMultipassPlan?,
    val status: ShaderCompilationStatus
)

/**
 * Manages GLES 3.0 vertex/fragment compilation, linking, uniform location caching,
 * multipass plan compilation (both Shadertoy GLSL and ISF v2), bounded LRU program caching,
 * and context-loss cleanup. Must be called only on the GL thread.
 */
class ShaderProgramManager(
    private val maxCachedPrograms: Int = 32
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

    private var blitProgram: CachedBlitProgram? = null

    fun getOrCompile(definition: ShaderDefinition): ProgramCompileResult {
        val key = definition.programCacheKey()
        val primaryPass = definition.effectivePasses().first()
        return compileOrGetSinglePass(
            definition = definition,
            pass = primaryPass,
            cacheKey = key,
            isfDoc = definition.resolvedIsfDocument()
        )
    }

    fun getOrCompileMultipass(definition: ShaderDefinition): MultipassCompileResult {
        val shaderKey = definition.programCacheKey()
        val plan = ShaderPassGraphBuilder.build(definition)
        if (!plan.isValid) {
            val firstError = plan.diagnostics.firstOrNull { it.isError } ?: plan.diagnostics.firstOrNull()
            val prefix = firstError?.passKind?.let { "[${it.displayName}] " }.orEmpty()
            val status = ShaderCompilationStatus(
                state = ShaderCompilationState.ERROR,
                shaderId = definition.metadata.id,
                programKey = shaderKey,
                summary = "$prefix${firstError?.message ?: "Shader pass graph validation failed"}",
                diagnostics = plan.diagnostics,
                compiledAtMs = System.currentTimeMillis()
            )
            return MultipassCompileResult(null, status)
        }

        val isfDoc = definition.resolvedIsfDocument()
        val passPrograms = LinkedHashMap<ShaderPassKind, CachedShaderProgram>(plan.executionOrder.size)
        val orderedPassPrograms = ArrayList<CachedShaderProgram>(plan.executionOrder.size)
        val collectedDiagnostics = mutableListOf<ShaderDiagnostic>()
        collectedDiagnostics += plan.diagnostics.filter { !it.isError }

        val infoLogBuilder = StringBuilder()
        for (pass in plan.executionOrder) {
            val passKey = definition.passCacheKey(pass)
            val passResult = compileOrGetSinglePass(
                definition = definition,
                pass = pass,
                cacheKey = passKey,
                isfDoc = isfDoc
            )
            if (passResult.program == null) {
                val firstErr = passResult.status.diagnostics.firstOrNull { it.isError }
                    ?: passResult.status.diagnostics.firstOrNull()
                val label = if (pass.kind == ShaderPassKind.ISF_PASS) {
                    pass.targetName?.let { "Pass ${pass.passIndex} ($it)" } ?: "Pass ${pass.passIndex}"
                } else {
                    pass.kind.displayName
                }
                val errStatus = ShaderCompilationStatus(
                    state = ShaderCompilationState.ERROR,
                    shaderId = definition.metadata.id,
                    programKey = shaderKey,
                    summary = "[$label] ${firstErr?.message ?: passResult.status.summary}",
                    diagnostics = collectedDiagnostics + passResult.status.diagnostics,
                    infoLog = passResult.status.infoLog,
                    compiledAtMs = System.currentTimeMillis()
                )
                return MultipassCompileResult(null, errStatus)
            }
            passPrograms[pass.kind] = passResult.program
            orderedPassPrograms += passResult.program
            collectedDiagnostics += passResult.status.diagnostics
            if (passResult.status.infoLog.isNotBlank()) {
                infoLogBuilder.append('[').append(pass.kind.displayName).append("] ")
                    .append(passResult.status.infoLog.trim()).append('\n')
            }
        }

        val passCount = plan.executionOrder.size
        val formatLabel = if (definition.metadata.format == ShaderFormat.ISF_GLSL) "ISF ES 3.00" else "ES 3.00"
        val summary = if (collectedDiagnostics.isEmpty()) {
            if (passCount == 1) "Compiled cleanly ($formatLabel)"
            else "Compiled cleanly ($passCount passes, $formatLabel)"
        } else {
            "Compiled ($passCount pass${if (passCount == 1) "" else "es"}, ${collectedDiagnostics.size} notice(s))"
        }

        val status = ShaderCompilationStatus(
            state = ShaderCompilationState.COMPILED,
            shaderId = definition.metadata.id,
            programKey = shaderKey,
            summary = summary,
            diagnostics = collectedDiagnostics,
            infoLog = infoLogBuilder.toString().trim(),
            compiledAtMs = System.currentTimeMillis()
        )
        return MultipassCompileResult(
            compiledPlan = CompiledMultipassPlan(
                programKey = shaderKey,
                plan = plan,
                passPrograms = passPrograms,
                status = status,
                orderedPassPrograms = orderedPassPrograms
            ),
            status = status
        )
    }

    fun getOrCreateBlitProgram(): CachedBlitProgram? {
        blitProgram?.let { existing ->
            if (existing.programId != 0 && GLES30.glIsProgram(existing.programId)) {
                return existing
            }
            blitProgram = null
        }
        val vsRes = compileShader(
            type = GLES30.GL_VERTEX_SHADER,
            source = ShadertoyGlslAdapter.DEFAULT_VERTEX_SHADER,
            stageName = "BLIT_VS",
            userCodeStartLine = 1,
            passKind = ShaderPassKind.ISF_PASS
        )
        if (vsRes.shaderId == 0) return null

        val fsRes = compileShader(
            type = GLES30.GL_FRAGMENT_SHADER,
            source = PASSTHROUGH_BLIT_FRAGMENT,
            stageName = "BLIT_FS",
            userCodeStartLine = 1,
            passKind = ShaderPassKind.ISF_PASS
        )
        if (fsRes.shaderId == 0) {
            GLES30.glDeleteShader(vsRes.shaderId)
            return null
        }

        val programId = GLES30.glCreateProgram()
        if (programId == 0) {
            GLES30.glDeleteShader(vsRes.shaderId)
            GLES30.glDeleteShader(fsRes.shaderId)
            return null
        }
        GLES30.glAttachShader(programId, vsRes.shaderId)
        GLES30.glAttachShader(programId, fsRes.shaderId)
        GLES30.glLinkProgram(programId)
        val linkStatus = IntArray(1)
        GLES30.glGetProgramiv(programId, GLES30.GL_LINK_STATUS, linkStatus, 0)
        GLES30.glDeleteShader(vsRes.shaderId)
        GLES30.glDeleteShader(fsRes.shaderId)

        if (linkStatus[0] == 0) {
            GLES30.glDeleteProgram(programId)
            return null
        }
        val created = CachedBlitProgram(
            programId = programId,
            posAttrLoc = GLES30.glGetAttribLocation(programId, "aPos"),
            uvAttrLoc = GLES30.glGetAttribLocation(programId, "aUv"),
            texLoc = GLES30.glGetUniformLocation(programId, "uTexture")
        )
        blitProgram = created
        return created
    }

    private fun compileOrGetSinglePass(
        definition: ShaderDefinition,
        pass: ShaderPassSource,
        cacheKey: String,
        isfDoc: IsfParsedDocument?
    ): ProgramCompileResult {
        cache[cacheKey]?.let { cached ->
            if (cached.programId != 0 && GLES30.glIsProgram(cached.programId)) {
                return ProgramCompileResult(cached, cached.compilationStatus)
            } else {
                cache.remove(cacheKey)
            }
        }

        val validation = ShaderSourceValidator.validate(
            source = pass.fragmentSource,
            format = definition.metadata.format,
            passKind = pass.kind
        )
        if (!validation.isValid) {
            val status = ShaderCompilationStatus(
                state = ShaderCompilationState.ERROR,
                shaderId = definition.metadata.id,
                programKey = cacheKey,
                summary = validation.diagnostics.firstOrNull { it.isError }?.message ?: "Shader validation failed",
                diagnostics = validation.diagnostics,
                compiledAtMs = System.currentTimeMillis()
            )
            return ProgramCompileResult(null, status)
        }

        val vertexSource = pass.vertexSource?.takeIf { it.isNotBlank() }
            ?: ShadertoyGlslAdapter.DEFAULT_VERTEX_SHADER

        val adaptedFragment = if (definition.metadata.format == ShaderFormat.ISF_GLSL && isfDoc != null) {
            IsfGlslAdapter.adaptFragmentShader(
                doc = isfDoc,
                passIndex = pass.passIndex
            )
        } else {
            ShadertoyGlslAdapter.adaptFragmentShader(
                rawFragmentSource = pass.fragmentSource,
                passKind = pass.kind
            )
        }

        val vsRes = compileShader(
            type = GLES30.GL_VERTEX_SHADER,
            source = vertexSource,
            stageName = "VERTEX",
            userCodeStartLine = 1,
            passKind = pass.kind
        )
        if (vsRes.shaderId == 0) {
            val status = ShaderCompilationStatus(
                state = ShaderCompilationState.ERROR,
                shaderId = definition.metadata.id,
                programKey = cacheKey,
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
            userCodeStartLine = adaptedFragment.userCodeStartLine,
            passKind = pass.kind
        )
        if (fsRes.shaderId == 0) {
            GLES30.glDeleteShader(vsRes.shaderId)
            val status = ShaderCompilationStatus(
                state = ShaderCompilationState.ERROR,
                shaderId = definition.metadata.id,
                programKey = cacheKey,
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
                programKey = cacheKey,
                summary = "glCreateProgram returned 0 (no active GL context)",
                diagnostics = listOf(ShaderDiagnostic("LINK", null, "Unable to allocate GLES program", passKind = pass.kind)),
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
            val diagnostics = ShaderDiagnosticsParser.parseInfoLog("LINK", linkLog, 1, pass.kind).ifEmpty {
                listOf(ShaderDiagnostic("LINK", null, linkLog.ifBlank { "Program link failed" }, passKind = pass.kind))
            }
            val status = ShaderCompilationStatus(
                state = ShaderCompilationState.ERROR,
                shaderId = definition.metadata.id,
                programKey = cacheKey,
                summary = diagnostics.firstOrNull()?.message ?: "Shader program link failed",
                diagnostics = diagnostics,
                infoLog = linkLog,
                compiledAtMs = System.currentTimeMillis()
            )
            return ProgramCompileResult(null, status)
        }

        val uniforms = resolveUniformLocations(
            programId = programId,
            isfDoc = if (definition.metadata.format == ShaderFormat.ISF_GLSL) isfDoc else null
        )
        if (uniforms.posAttrLoc < 0) {
            GLES30.glDeleteProgram(programId)
            val status = ShaderCompilationStatus(
                state = ShaderCompilationState.ERROR,
                shaderId = definition.metadata.id,
                programKey = cacheKey,
                summary = "Vertex attribute 'aPos' missing in shader program",
                diagnostics = listOf(
                    ShaderDiagnostic("LINK", null, "Missing required vertex attribute 'aPos'", passKind = pass.kind)
                ),
                compiledAtMs = System.currentTimeMillis()
            )
            return ProgramCompileResult(null, status)
        }

        val notices = validation.diagnostics.filter { !it.isError } +
            adaptedFragment.notices +
            vsRes.diagnostics +
            fsRes.diagnostics

        val compiledStatus = ShaderCompilationStatus(
            state = ShaderCompilationState.COMPILED,
            shaderId = definition.metadata.id,
            programKey = cacheKey,
            summary = if (notices.isEmpty()) "Compiled cleanly (ES 3.00)" else "Compiled with ${notices.size} notice(s)",
            diagnostics = notices,
            infoLog = linkLog,
            compiledAtMs = System.currentTimeMillis()
        )
        val cached = CachedShaderProgram(
            programKey = cacheKey,
            programId = programId,
            uniforms = uniforms,
            compilationStatus = compiledStatus
        )
        cache[cacheKey] = cached
        return ProgramCompileResult(cached, compiledStatus)
    }

    fun releaseAll() {
        for (entry in cache.values) {
            if (entry.programId != 0) {
                GLES30.glDeleteProgram(entry.programId)
            }
        }
        cache.clear()
        blitProgram?.let {
            if (it.programId != 0) GLES30.glDeleteProgram(it.programId)
        }
        blitProgram = null
    }

    fun onContextLost() {
        cache.clear()
        blitProgram = null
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
        userCodeStartLine: Int,
        passKind: ShaderPassKind
    ): CompileStageResult {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) {
            return CompileStageResult(
                shaderId = 0,
                infoLog = "glCreateShader returned 0",
                diagnostics = listOf(
                    ShaderDiagnostic(stageName, 1, "Failed to allocate GL shader object", passKind = passKind)
                )
            )
        }
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, compiled, 0)
        val infoLog = GLES30.glGetShaderInfoLog(shader).orEmpty()
        val parsed = ShaderDiagnosticsParser.parseInfoLog(stageName, infoLog, userCodeStartLine, passKind)
        if (compiled[0] == 0) {
            GLES30.glDeleteShader(shader)
            val fallbackDiag = parsed.ifEmpty {
                listOf(ShaderDiagnostic(stageName, 1, infoLog.ifBlank { "$stageName compilation failed" }, passKind = passKind))
            }
            return CompileStageResult(0, infoLog, fallbackDiag)
        }
        return CompileStageResult(shader, infoLog, parsed)
    }

    private fun resolveUniformLocations(
        programId: Int,
        isfDoc: IsfParsedDocument?
    ): ShaderUniformLocations {
        val isfInputUniforms = if (isfDoc != null) {
            isfDoc.metadata.inputs.map { input ->
                IsfBoundInputUniform(
                    definition = input,
                    uniformLoc = GLES30.glGetUniformLocation(programId, input.name),
                    imgRectLoc = GLES30.glGetUniformLocation(programId, "_${input.name}_imgRect"),
                    imgSizeLoc = GLES30.glGetUniformLocation(programId, "_${input.name}_imgSize"),
                    flipLoc = GLES30.glGetUniformLocation(programId, "_${input.name}_flip")
                )
            }
        } else {
            emptyList()
        }

        val isfTargetUniforms = if (isfDoc != null) {
            isfDoc.metadata.passes
                .filter { !it.target.isNullOrBlank() }
                .distinctBy { it.target }
                .map { pass ->
                    val target = pass.target!!
                    IsfBoundTargetUniform(
                        targetName = target,
                        slotKey = "ISF:$target",
                        samplerLoc = GLES30.glGetUniformLocation(programId, target),
                        imgRectLoc = GLES30.glGetUniformLocation(programId, "_${target}_imgRect"),
                        imgSizeLoc = GLES30.glGetUniformLocation(programId, "_${target}_imgSize"),
                        flipLoc = GLES30.glGetUniformLocation(programId, "_${target}_flip"),
                        filter = pass.filter,
                        wrap = pass.wrap
                    )
                }
        } else {
            emptyList()
        }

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
            uBrightness = GLES30.glGetUniformLocation(programId, "uBrightness"),
            passIndexLoc = if (isfDoc != null) GLES30.glGetUniformLocation(programId, "PASSINDEX") else -1,
            renderSizeLoc = if (isfDoc != null) GLES30.glGetUniformLocation(programId, "RENDERSIZE") else -1,
            isfTimeLoc = if (isfDoc != null) GLES30.glGetUniformLocation(programId, "TIME") else -1,
            isfTimeDeltaLoc = if (isfDoc != null) GLES30.glGetUniformLocation(programId, "TIMEDELTA") else -1,
            isfDateLoc = if (isfDoc != null) GLES30.glGetUniformLocation(programId, "DATE") else -1,
            isfFrameIndexLoc = if (isfDoc != null) GLES30.glGetUniformLocation(programId, "FRAMEINDEX") else -1,
            uAuralisAudioLoc = if (isfDoc != null) GLES30.glGetUniformLocation(programId, "uAuralisAudio") else -1,
            isfInputUniforms = isfInputUniforms,
            isfTargetUniforms = isfTargetUniforms
        )
    }

    private companion object {
        private const val PASSTHROUGH_BLIT_FRAGMENT = """#version 300 es
precision highp float;
uniform sampler2D uTexture;
in vec2 vUv;
out vec4 auralisFragColor;
void main() {
    auralisFragColor = vec4(clamp(texture(uTexture, vUv).rgb, 0.0, 1.0), 1.0);
}
"""
    }
}
