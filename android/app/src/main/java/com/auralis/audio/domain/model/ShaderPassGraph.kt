package com.auralis.audio.domain.model

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure Kotlin multipass dependency graph, topological pass scheduler, compatibility analyzer,
 * and framebuffer memory budget calculator. Zero Android or OpenGL ES dependencies.
 */

data class ShaderPassPlan(
    val isValid: Boolean,
    val executionOrder: List<ShaderPassSource>,
    val feedbackPasses: Set<ShaderPassKind>,
    val referencedBuffers: Set<ShaderPassKind>,
    val diagnostics: List<ShaderDiagnostic>,
    val feedbackSlotKeys: Set<String> = emptySet(),
    val referencedSlotKeys: Set<String> = emptySet(),
    val finalTargetSlotKey: String? = null
) {
    val hasMultipassBuffers: Boolean
        get() = executionOrder.any { it.isOffscreenSlot }
}

data class ShaderPassDimensions(
    val width: Int,
    val height: Int,
    val estimatedMemoryBytes: Long,
    val wasBudgetScaled: Boolean
)

object ShaderPassGraphBuilder {

    private val DETERMINISTIC_PASS_ORDER = listOf(
        ShaderPassKind.BUFFER_A,
        ShaderPassKind.BUFFER_B,
        ShaderPassKind.BUFFER_C,
        ShaderPassKind.BUFFER_D,
        ShaderPassKind.ISF_PASS,
        ShaderPassKind.IMAGE
    )

    fun build(definition: ShaderDefinition): ShaderPassPlan {
        if (definition.metadata.format == ShaderFormat.ISF_GLSL) {
            return buildIsfPlan(definition)
        }

        val passes = definition.effectivePasses()
        val diagnostics = mutableListOf<ShaderDiagnostic>()

        if (passes.isEmpty()) {
            diagnostics += ShaderDiagnostic(
                stage = "GRAPH",
                message = "Shader definition contains no passes."
            )
            return ShaderPassPlan(
                isValid = false,
                executionOrder = emptyList(),
                feedbackPasses = emptySet(),
                referencedBuffers = emptySet(),
                diagnostics = diagnostics
            )
        }

        // 1. Validate unique pass kinds and track declared passes
        val passMap = LinkedHashMap<ShaderPassKind, ShaderPassSource>()
        for (pass in passes) {
            if (passMap.containsKey(pass.kind)) {
                diagnostics += ShaderDiagnostic(
                    stage = "GRAPH",
                    message = "Duplicate pass declaration for ${pass.kind.displayName}.",
                    passKind = pass.kind
                )
            } else {
                passMap[pass.kind] = pass
            }
        }

        if (definition.metadata.format == ShaderFormat.SHADERTOY_GLSL &&
            !passMap.containsKey(ShaderPassKind.IMAGE)
        ) {
            diagnostics += ShaderDiagnostic(
                stage = "GRAPH",
                message = "Shadertoy multipass shader must declare an Image pass.",
                passKind = ShaderPassKind.IMAGE
            )
        }

        // 2. Validate channels, dependencies, and self-feedback edges
        val feedbackPasses = LinkedHashSet<ShaderPassKind>()
        val referencedBuffers = LinkedHashSet<ShaderPassKind>()
        val dependents = LinkedHashMap<ShaderPassKind, MutableList<ShaderPassKind>>()
        val inDegree = LinkedHashMap<ShaderPassKind, Int>()

        for (kind in passMap.keys) {
            dependents[kind] = mutableListOf()
            inDegree[kind] = 0
        }

        for ((passKind, pass) in passMap) {
            val seenIndices = HashSet<Int>()
            for (binding in pass.channels) {
                if (binding.index !in 0..3) {
                    diagnostics += ShaderDiagnostic(
                        stage = "GRAPH",
                        message = "${passKind.displayName} specifies invalid iChannel index ${binding.index} (expected 0..3).",
                        passKind = passKind
                    )
                    continue
                }
                if (!seenIndices.add(binding.index)) {
                    diagnostics += ShaderDiagnostic(
                        stage = "GRAPH",
                        message = "${passKind.displayName} binds iChannel${binding.index} more than once.",
                        passKind = passKind
                    )
                }

                val targetBuffer = binding.kind.targetBufferKind() ?: continue
                if (!passMap.containsKey(targetBuffer)) {
                    diagnostics += ShaderDiagnostic(
                        stage = "GRAPH",
                        message = "${passKind.displayName} iChannel${binding.index} references ${targetBuffer.displayName}, which is not defined.",
                        passKind = passKind
                    )
                    continue
                }

                referencedBuffers += targetBuffer
                if (targetBuffer == passKind) {
                    // Self-feedback: pass reads its own previous frame via ping-pong FBO
                    if (passKind.isOffscreenBuffer) {
                        feedbackPasses += passKind
                    } else {
                        diagnostics += ShaderDiagnostic(
                            stage = "GRAPH",
                            message = "${passKind.displayName} cannot self-feedback.",
                            passKind = passKind
                        )
                    }
                } else {
                    // Cross-pass dependency: targetBuffer must execute before passKind
                    val list = dependents.getValue(targetBuffer)
                    if (!list.contains(passKind)) {
                        list += passKind
                        inDegree[passKind] = (inDegree[passKind] ?: 0) + 1
                    }
                }
            }
        }

        // 3. Validate each pass source before execution ordering
        for ((passKind, pass) in passMap) {
            val validation = ShaderSourceValidator.validate(
                source = pass.fragmentSource,
                format = definition.metadata.format,
                passKind = passKind
            )
            diagnostics += validation.diagnostics
        }

        // 4. Topological sort (Kahn's algorithm) with deterministic Shadertoy tie-breaking
        val ready = ArrayList<ShaderPassKind>()
        for (kind in DETERMINISTIC_PASS_ORDER) {
            if (passMap.containsKey(kind) && (inDegree[kind] ?: 0) == 0) {
                ready += kind
            }
        }

        val sortedPasses = ArrayList<ShaderPassSource>(passMap.size)
        while (ready.isNotEmpty()) {
            // Pick highest-priority deterministic pass among currently satisfied nodes
            ready.sortBy { DETERMINISTIC_PASS_ORDER.indexOf(it) }
            val nextKind = ready.removeAt(0)
            sortedPasses += passMap.getValue(nextKind)

            for (dep in dependents[nextKind].orEmpty()) {
                val updated = (inDegree[dep] ?: 0) - 1
                inDegree[dep] = updated
                if (updated == 0) {
                    ready += dep
                }
            }
        }

        if (sortedPasses.size != passMap.size) {
            val remaining = passMap.keys.filter { k -> sortedPasses.none { it.kind == k } }
            val cyclePath = findCyclePath(remaining, dependents)
            diagnostics += ShaderDiagnostic(
                stage = "GRAPH",
                message = if (cyclePath != null) {
                    "Circular pass dependency detected: $cyclePath"
                } else {
                    "Circular pass dependency detected among: ${remaining.joinToString(", ") { it.displayName }}"
                },
                passKind = remaining.firstOrNull()
            )
        }

        val hasErrors = diagnostics.any { it.isError }
        return ShaderPassPlan(
            isValid = !hasErrors,
            executionOrder = if (sortedPasses.size == passMap.size) sortedPasses else emptyList(),
            feedbackPasses = feedbackPasses,
            referencedBuffers = referencedBuffers,
            diagnostics = diagnostics,
            feedbackSlotKeys = feedbackPasses.mapTo(LinkedHashSet()) { it.name },
            referencedSlotKeys = referencedBuffers.mapTo(LinkedHashSet()) { it.name },
            finalTargetSlotKey = null
        )
    }

    private fun buildIsfPlan(definition: ShaderDefinition): ShaderPassPlan {
        val doc = definition.resolvedIsfDocument()
            ?: return ShaderPassPlan(
                isValid = false,
                executionOrder = emptyList(),
                feedbackPasses = emptySet(),
                referencedBuffers = emptySet(),
                diagnostics = listOf(ShaderDiagnostic("ISF_META", message = "Missing ISF document."))
            )

        val diagnostics = doc.diagnostics.toMutableList()
        val passes = definition.effectivePasses()
        if (passes.isEmpty()) {
            diagnostics += ShaderDiagnostic(
                stage = "ISF_PASS",
                message = "ISF shader contains no executable passes.",
                passKind = ShaderPassKind.ISF_PASS
            )
            return ShaderPassPlan(
                isValid = false,
                executionOrder = emptyList(),
                feedbackPasses = emptySet(),
                referencedBuffers = emptySet(),
                diagnostics = diagnostics
            )
        }

        val feedbackPasses = LinkedHashSet<ShaderPassKind>()
        val referencedBuffers = LinkedHashSet<ShaderPassKind>()
        val feedbackSlotKeys = LinkedHashSet<String>()
        val referencedSlotKeys = LinkedHashSet<String>()
        val seenTargets = HashSet<String>()
        val targetIndexByName = HashMap<String, Int>()
        val persistentTargets = HashSet<String>()

        for (pass in passes) {
            val target = pass.targetName
            if (!target.isNullOrBlank()) {
                if (!seenTargets.add(target)) {
                    diagnostics += ShaderDiagnostic(
                        stage = "ISF_PASS",
                        message = "Duplicate ISF target '$target' across passes.",
                        isError = true,
                        passKind = ShaderPassKind.ISF_PASS
                    )
                }
                targetIndexByName[target] = pass.passIndex
                val slotKey = pass.targetSlotKey()
                referencedBuffers += ShaderPassKind.ISF_PASS
                referencedSlotKeys += slotKey
                if (pass.persistent) {
                    persistentTargets += target
                    feedbackPasses += ShaderPassKind.ISF_PASS
                    feedbackSlotKeys += slotKey
                }
            }
        }

        // Validate explicit PASSINDEX == k branches for forward/self reads of non-persistent targets
        val strippedBody = ShaderSourceValidator.stripCommentsAndStrings(doc.glslBody)
        for ((passIdx, pass) in passes.withIndex()) {
            val branchBody = extractPassIndexBranchBody(strippedBody, pass.passIndex)
            if (branchBody != null) {
                for ((targetName, producerOrder) in targetIndexByName) {
                    val producerIdx = passes.indexOfFirst { it.targetName == targetName }.takeIf { it >= 0 } ?: producerOrder
                    val readsTarget = Regex("""\b${Regex.escape(targetName)}\b""").containsMatchIn(branchBody)
                    if (readsTarget && producerIdx >= passIdx && targetName !in persistentTargets) {
                        val relation = if (producerIdx == passIdx) "itself" else "a later pass ($producerIdx)"
                        diagnostics += ShaderDiagnostic(
                            stage = "ISF_PASS",
                            message = "Pass ${pass.passIndex} reads target '$targetName' from $relation without PERSISTENT=true.",
                            isError = false,
                            passKind = ShaderPassKind.ISF_PASS
                        )
                    }
                }
            }
        }

        val finalTargetSlotKey = passes.lastOrNull()
            ?.takeIf { it.isOffscreenSlot }
            ?.targetSlotKey()

        val hasErrors = diagnostics.any { it.isError }
        return ShaderPassPlan(
            isValid = !hasErrors,
            executionOrder = if (hasErrors) emptyList() else passes,
            feedbackPasses = feedbackPasses,
            referencedBuffers = referencedBuffers,
            diagnostics = diagnostics,
            feedbackSlotKeys = feedbackSlotKeys,
            referencedSlotKeys = referencedSlotKeys,
            finalTargetSlotKey = finalTargetSlotKey
        )
    }

    private fun extractPassIndexBranchBody(strippedBody: String, passIndex: Int): String? {
        val pattern = Regex("""\bif\s*\(\s*(?:PASSINDEX\s*==\s*$passIndex|$passIndex\s*==\s*PASSINDEX)\s*\)\s*\{""")
        val match = pattern.find(strippedBody) ?: return null
        val openBraceIdx = match.range.last
        var depth = 1
        var i = openBraceIdx + 1
        while (i < strippedBody.length && depth > 0) {
            when (strippedBody[i]) {
                '{' -> depth++
                '}' -> depth--
            }
            i++
        }
        return if (depth == 0) {
            strippedBody.substring(openBraceIdx + 1, i - 1)
        } else {
            null
        }
    }

    private fun findCyclePath(
        nodes: List<ShaderPassKind>,
        dependents: Map<ShaderPassKind, List<ShaderPassKind>>
    ): String? {
        val nodeSet = nodes.toHashSet()
        val state = HashMap<ShaderPassKind, Int>() // 0=unvisited, 1=visiting, 2=done
        val stack = ArrayList<ShaderPassKind>()

        fun dfs(curr: ShaderPassKind): List<ShaderPassKind>? {
            state[curr] = 1
            stack += curr
            for (next in dependents[curr].orEmpty()) {
                if (next !in nodeSet) continue
                when (state[next] ?: 0) {
                    1 -> {
                        val idx = stack.indexOf(next)
                        return stack.subList(idx, stack.size) + next
                    }
                    0 -> {
                        val res = dfs(next)
                        if (res != null) return res
                    }
                }
            }
            stack.removeAt(stack.lastIndex)
            state[curr] = 2
            return null
        }

        for (n in nodes) {
            if ((state[n] ?: 0) == 0) {
                val cycle = dfs(n)
                if (cycle != null) {
                    return cycle.joinToString(" -> ") { it.name }
                }
            }
        }
        return null
    }
}

/**
 * Pure Kotlin compatibility inspector detecting unsafe/unsupported GLSL features,
 * invalid texture operations, and conflicting uniform declarations before GL compilation.
 */
object ShaderCompatibilityAnalyzer {

    val STANDARD_UNIFORM_TYPES: Map<String, String> = mapOf(
        "iResolution" to "vec3",
        "iTime" to "float",
        "iTimeDelta" to "float",
        "iFrameRate" to "float",
        "iFrame" to "int",
        "iMouse" to "vec4",
        "iDate" to "vec4",
        "iSampleRate" to "float",
        "iChannelTime" to "float",
        "iChannelResolution" to "vec3",
        "iChannel0" to "sampler2D",
        "iChannel1" to "sampler2D",
        "iChannel2" to "sampler2D",
        "iChannel3" to "sampler2D",
        "uBass" to "float",
        "uMid" to "float",
        "uTreble" to "float",
        "uBassAtt" to "float",
        "uMidAtt" to "float",
        "uTrebleAtt" to "float",
        "uRms" to "float",
        "uPeakLeft" to "float",
        "uPeakRight" to "float",
        "uStereoCorrelation" to "float",
        "uAudioActive" to "float",
        "uAudioSensitivity" to "float",
        "uBeatSensitivity" to "float",
        "uBrightness" to "float"
    )

    private val UNSUPPORTED_FEATURES: List<Pair<Regex, String>> = listOf(
        Regex("""\bsamplerCube\b|\btextureCube(?:Lod)?\s*\(""") to
            "Cubemap textures (samplerCube / textureCube) are not supported in 2D multipass channels.",
        Regex("""\bsampler3D\b|\btexture3D(?:Lod)?\s*\(""") to
            "3D volume textures (sampler3D / texture3D) are not supported.",
        Regex("""\bsampler2DArray\b|\btexture2DArray\s*\(""") to
            "2D texture arrays (sampler2DArray) are not supported.",
        Regex("""\bimage2D\b|\bimageStore\s*\(|\bimageLoad\s*\(|\blocal_size_x\b""") to
            "Compute shaders and imageLoad/imageStore are unsupported in the fragment pipeline.",
        Regex("""\bgl_FragData\b""") to
            "Multiple render targets (gl_FragData) are unsupported; each pass writes a single RGBA output.",
        Regex("""\bmainSound\s*\(""") to
            "Shadertoy audio synthesis shaders (mainSound) are unsupported as visual passes.",
        Regex("""\bsubpassInput\b|\bnoperspective\b""") to
            "Vulkan/desktop GLSL qualifiers (subpassInput / noperspective) are unsupported in GLES 3.00.",
        Regex("""\btexture2DProj\s*\(""") to
            "Legacy projective texture2DProj() is unsupported without explicit ES 3.00 textureProj()."
    )

    private val UNIFORM_DECL_REGEX = Regex(
        """^\s*uniform\s+([A-Za-z_]\w*)\s+([A-Za-z_]\w*)(?:\s*\[\s*\d*\s*\])?\s*;"""
    )

    fun analyze(
        rawSource: String,
        strippedSource: String = ShaderSourceValidator.stripCommentsAndStrings(rawSource),
        passKind: ShaderPassKind? = null
    ): List<ShaderDiagnostic> {
        val diagnostics = mutableListOf<ShaderDiagnostic>()
        val lines = strippedSource.lines()

        for (idx in lines.indices) {
            val line = lines[idx]
            val lineNum = idx + 1

            for ((pattern, reason) in UNSUPPORTED_FEATURES) {
                if (pattern.containsMatchIn(line)) {
                    diagnostics += ShaderDiagnostic(
                        stage = "COMPAT",
                        lineNumber = lineNum,
                        message = reason,
                        isError = true,
                        passKind = passKind
                    )
                }
            }

            val uniformMatch = UNIFORM_DECL_REGEX.find(line)
            if (uniformMatch != null) {
                val declaredType = uniformMatch.groupValues[1]
                val uniformName = uniformMatch.groupValues[2]
                val expectedType = STANDARD_UNIFORM_TYPES[uniformName]
                if (expectedType != null && declaredType != expectedType) {
                    diagnostics += ShaderDiagnostic(
                        stage = "UNIFORM",
                        lineNumber = lineNum,
                        message = "Uniform '$uniformName' declared as '$declaredType', expected '$expectedType'.",
                        isError = true,
                        passKind = passKind
                    )
                }
            }
        }
        return diagnostics
    }
}

/**
 * Computes mobile-safe offscreen framebuffer dimensions within GPU `GL_MAX_TEXTURE_SIZE`
 * and an explicit VRAM memory budget (default 64 MiB for mid-range devices such as Realme 12 5G).
 */
object ShaderFramebufferBudget {
    const val DEFAULT_MAX_BUDGET_BYTES: Long = 64L * 1024L * 1024L
    const val MIN_DIMENSION_PX = 64

    fun computeDimensions(
        surfaceWidth: Int,
        surfaceHeight: Int,
        qualityScale: Float,
        passScale: Float,
        maxTextureSize: Int,
        activeBufferCount: Int,
        pingPongBufferCount: Int,
        bytesPerPixel: Int,
        maxBudgetBytes: Long = DEFAULT_MAX_BUDGET_BYTES
    ): ShaderPassDimensions {
        val safeW = max(1, surfaceWidth)
        val safeH = max(1, surfaceHeight)
        val clampedMaxTex = max(MIN_DIMENSION_PX, maxTextureSize)
        val combinedScale = (qualityScale.coerceIn(0.25f, 1.5f) * passScale.coerceIn(0.25f, 1.5f))

        var w = (safeW * combinedScale).roundToInt().coerceIn(MIN_DIMENSION_PX, clampedMaxTex)
        var h = (safeH * combinedScale).roundToInt().coerceIn(MIN_DIMENSION_PX, clampedMaxTex)

        val nonFeedbackCount = max(0, activeBufferCount - pingPongBufferCount)
        val totalTextureSurfaces = max(1, nonFeedbackCount + pingPongBufferCount * 2)
        val bpp = max(4, bytesPerPixel).toLong()

        val rawBytes = w.toLong() * h.toLong() * bpp * totalTextureSurfaces.toLong()
        var budgetScaled = false
        if (rawBytes > maxBudgetBytes && maxBudgetBytes > 0L) {
            val scaleDown = sqrt(maxBudgetBytes.toDouble() / rawBytes.toDouble()).toFloat()
            w = (w * scaleDown).roundToInt().coerceIn(MIN_DIMENSION_PX, clampedMaxTex)
            h = (h * scaleDown).roundToInt().coerceIn(MIN_DIMENSION_PX, clampedMaxTex)
            budgetScaled = true
        }

        val finalBytes = w.toLong() * h.toLong() * bpp * totalTextureSurfaces.toLong()
        return ShaderPassDimensions(
            width = min(w, clampedMaxTex),
            height = min(h, clampedMaxTex),
            estimatedMemoryBytes = finalBytes,
            wasBudgetScaled = budgetScaled
        )
    }
}
