package com.auralis.audio.visualization

import android.content.Context
import android.content.res.AssetManager
import java.io.ByteArrayOutputStream

/**
 * Abstraction over Android [AssetManager] for loading optional GLSL shader files
 * from `milk/shaders/` without requiring an Android framework dependency in JVM unit tests.
 */
interface ShaderAssetSource {
    fun list(path: String): List<String>
    fun openText(path: String): String?
}

internal class AndroidShaderAssetSource(
    private val assetManager: AssetManager,
    private val maxBytes: Int = DEFAULT_MAX_SHADER_BYTES
) : ShaderAssetSource {

    override fun list(path: String): List<String> {
        return runCatching { assetManager.list(path)?.toList().orEmpty() }
            .getOrDefault(emptyList())
    }

    override fun openText(path: String): String? {
        return runCatching {
            assetManager.open(path).use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) return null
                    out.write(buffer, 0, read)
                }
                val decoded = out.toByteArray().toString(Charsets.UTF_8)
                decoded.removePrefix("\uFEFF")
            }
        }.getOrNull()
    }

    companion object {
        const val DEFAULT_MAX_SHADER_BYTES = 256 * 1024
    }
}

enum class MilkDropShaderRole {
    WARP_VERTEX,
    WARP_FRAGMENT,
    COMPOSITE_VERTEX,
    COMPOSITE_FRAGMENT,
    LINE_VERTEX,
    LINE_FRAGMENT,
    BLUR_VERTEX,
    BLUR_FRAGMENT,
    BLUR_AA_FRAGMENT
}

enum class ShaderGlslVersion {
    GLES_100,
    GLES_300
}

enum class ShaderAssetDisposition {
    SELECTED_COMPATIBLE,
    FALLBACK_INCOMPATIBLE,
    SKIPPED_NON_GLSL_OR_HELPER,
    MISSING,
    EMPTY_OR_UNREADABLE
}

data class ResolvedShaderAsset(
    val role: MilkDropShaderRole,
    val assetPath: String?,
    val glslVersion: ShaderGlslVersion?,
    val source: String?,
    val disposition: ShaderAssetDisposition,
    val reason: String
) {
    val isUsable: Boolean
        get() = disposition == ShaderAssetDisposition.SELECTED_COMPATIBLE && !source.isNullOrBlank()
}

data class MilkDropShaderBundle(
    val warpVertex: ResolvedShaderAsset,
    val warpFragment: ResolvedShaderAsset,
    val compositeVertex: ResolvedShaderAsset,
    val compositeFragment: ResolvedShaderAsset,
    val lineVertex: ResolvedShaderAsset,
    val lineFragment: ResolvedShaderAsset,
    val blurVertex: ResolvedShaderAsset,
    val blurFragment: ResolvedShaderAsset,
    val blurAaFragment: ResolvedShaderAsset,
    val skippedAssets: Map<String, String> = emptyMap()
) {
    companion object {
        private fun missing(role: MilkDropShaderRole): ResolvedShaderAsset = ResolvedShaderAsset(
            role = role,
            assetPath = null,
            glslVersion = null,
            source = null,
            disposition = ShaderAssetDisposition.MISSING,
            reason = "No shader asset source configured; using inline fallback."
        )

        val EMPTY_INLINE_ONLY = MilkDropShaderBundle(
            warpVertex = missing(MilkDropShaderRole.WARP_VERTEX),
            warpFragment = missing(MilkDropShaderRole.WARP_FRAGMENT),
            compositeVertex = missing(MilkDropShaderRole.COMPOSITE_VERTEX),
            compositeFragment = missing(MilkDropShaderRole.COMPOSITE_FRAGMENT),
            lineVertex = missing(MilkDropShaderRole.LINE_VERTEX),
            lineFragment = missing(MilkDropShaderRole.LINE_FRAGMENT),
            blurVertex = missing(MilkDropShaderRole.BLUR_VERTEX),
            blurFragment = missing(MilkDropShaderRole.BLUR_FRAGMENT),
            blurAaFragment = missing(MilkDropShaderRole.BLUR_AA_FRAGMENT),
            skippedAssets = emptyMap()
        )
    }
}

/**
 * Loads and validates optional GLSL shader assets from `assets/milk/shaders/`.
 *
 * All reading and classification is pure text I/O with zero OpenGL calls, so callers
 * can resolve the bundle and then compile/link strictly on the OpenGL render thread.
 */
class MilkDropShaderLoader(
    private val assetSource: ShaderAssetSource? = null
) {
    constructor(context: Context?) : this(
        context?.applicationContext?.assets?.let { AndroidShaderAssetSource(it) }
    )

    fun resolveAssetPath(fileName: String): String? {
        val trimmed = fileName.trim()
        if (trimmed.isEmpty() || trimmed.contains("..")) return null
        val normalized = trimmed
            .removePrefix("/")
            .removePrefix("$SHADER_ASSET_DIR/")
            .trimStart('/')
        if (normalized.isEmpty() || normalized.contains('/') || normalized.contains('\\')) {
            return null
        }
        return "$SHADER_ASSET_DIR/$normalized"
    }

    fun loadBundle(targetGlEsMajorVersion: Int = 3): MilkDropShaderBundle {
        val source = assetSource ?: return MilkDropShaderBundle.EMPTY_INLINE_ONLY
        val listedEntries = runCatching { source.list(SHADER_ASSET_DIR).toSet() }
            .getOrDefault(emptySet())

        val skipped = LinkedHashMap<String, String>()
        for (entry in listedEntries.sorted()) {
            val path = resolveAssetPath(entry) ?: continue
            when {
                entry.endsWith(".fx", ignoreCase = true) -> {
                    skipped[path] = "HLSL include file (.fx) is not a GLSL shader."
                }
                entry.equals(HLSL_TO_GLSL_HELPER_FILE, ignoreCase = true) -> {
                    skipped[path] = "HLSL-to-GLSL conversion preamble is a helper snippet, not a standalone shader."
                }
            }
        }

        val warpVertex = resolveVersionedRole(
            source = source,
            listedEntries = listedEntries,
            role = MilkDropShaderRole.WARP_VERTEX,
            es300File = "warp_vs_300.glsl",
            es100File = "warp_vs.glsl",
            targetGlEsMajorVersion = targetGlEsMajorVersion,
            requiresEs300 = targetGlEsMajorVersion >= 3
        )
        val warpFragment = resolveVersionedRole(
            source = source,
            listedEntries = listedEntries,
            role = MilkDropShaderRole.WARP_FRAGMENT,
            es300File = "warp_fs_300.glsl",
            es100File = "warp_fs.glsl",
            targetGlEsMajorVersion = targetGlEsMajorVersion,
            requiresEs300 = targetGlEsMajorVersion >= 3
        )
        val compositeVertex = resolveVersionedRole(
            source = source,
            listedEntries = listedEntries,
            role = MilkDropShaderRole.COMPOSITE_VERTEX,
            es300File = "comp_vs_300.glsl",
            es100File = "comp_vs.glsl",
            targetGlEsMajorVersion = targetGlEsMajorVersion,
            requiresEs300 = targetGlEsMajorVersion >= 3
        )
        val compositeFragment = resolveVersionedRole(
            source = source,
            listedEntries = listedEntries,
            role = MilkDropShaderRole.COMPOSITE_FRAGMENT,
            es300File = "comp_fs_300.glsl",
            es100File = "comp_fs.glsl",
            targetGlEsMajorVersion = targetGlEsMajorVersion,
            requiresEs300 = targetGlEsMajorVersion >= 3
        )
        val lineVertex = resolveVersionedRole(
            source = source,
            listedEntries = listedEntries,
            role = MilkDropShaderRole.LINE_VERTEX,
            es300File = "line_vs_300.glsl",
            es100File = "line_vs.glsl",
            targetGlEsMajorVersion = targetGlEsMajorVersion,
            requiresEs300 = targetGlEsMajorVersion >= 3
        )
        val lineFragment = resolveVersionedRole(
            source = source,
            listedEntries = listedEntries,
            role = MilkDropShaderRole.LINE_FRAGMENT,
            es300File = "line_fs_300.glsl",
            es100File = "line_fs.glsl",
            targetGlEsMajorVersion = targetGlEsMajorVersion,
            requiresEs300 = targetGlEsMajorVersion >= 3
        )
        val blurVertex = resolveSingleFileRole(
            source = source,
            listedEntries = listedEntries,
            role = MilkDropShaderRole.BLUR_VERTEX,
            fileName = "blur_vs.glsl",
            requiresEs300 = false
        )
        val blurFragment = resolveSingleFileRole(
            source = source,
            listedEntries = listedEntries,
            role = MilkDropShaderRole.BLUR_FRAGMENT,
            fileName = "blur_fs.glsl",
            requiresEs300 = false
        )
        val blurAaFragment = resolveSingleFileRole(
            source = source,
            listedEntries = listedEntries,
            role = MilkDropShaderRole.BLUR_AA_FRAGMENT,
            fileName = "blur_aa_fs.glsl",
            requiresEs300 = false
        )

        return MilkDropShaderBundle(
            warpVertex = warpVertex,
            warpFragment = warpFragment,
            compositeVertex = compositeVertex,
            compositeFragment = compositeFragment,
            lineVertex = lineVertex,
            lineFragment = lineFragment,
            blurVertex = blurVertex,
            blurFragment = blurFragment,
            blurAaFragment = blurAaFragment,
            skippedAssets = skipped
        )
    }

    private fun resolveVersionedRole(
        source: ShaderAssetSource,
        listedEntries: Set<String>,
        role: MilkDropShaderRole,
        es300File: String,
        es100File: String,
        targetGlEsMajorVersion: Int,
        requiresEs300: Boolean
    ): ResolvedShaderAsset {
        if (targetGlEsMajorVersion >= 3) {
            val es300Result = resolveSingleFileRole(
                source = source,
                listedEntries = listedEntries,
                role = role,
                fileName = es300File,
                requiresEs300 = requiresEs300
            )
            if (es300Result.disposition != ShaderAssetDisposition.MISSING) {
                return es300Result
            }
        }
        return resolveSingleFileRole(
            source = source,
            listedEntries = listedEntries,
            role = role,
            fileName = es100File,
            requiresEs300 = requiresEs300
        )
    }

    private fun resolveSingleFileRole(
        source: ShaderAssetSource,
        listedEntries: Set<String>,
        role: MilkDropShaderRole,
        fileName: String,
        requiresEs300: Boolean
    ): ResolvedShaderAsset {
        val path = resolveAssetPath(fileName)
            ?: return ResolvedShaderAsset(
                role = role,
                assetPath = null,
                glslVersion = null,
                source = null,
                disposition = ShaderAssetDisposition.MISSING,
                reason = "Invalid shader asset filename: $fileName"
            )

        if (fileName.endsWith(".fx", ignoreCase = true) ||
            fileName.equals(HLSL_TO_GLSL_HELPER_FILE, ignoreCase = true)
        ) {
            return ResolvedShaderAsset(
                role = role,
                assetPath = path,
                glslVersion = null,
                source = null,
                disposition = ShaderAssetDisposition.SKIPPED_NON_GLSL_OR_HELPER,
                reason = "File is a non-standalone HLSL include or conversion helper."
            )
        }

        val rawText = runCatching { source.openText(path) }.getOrNull()
        if (rawText == null) {
            val wasListed = fileName in listedEntries
            return ResolvedShaderAsset(
                role = role,
                assetPath = path,
                glslVersion = null,
                source = null,
                disposition = if (wasListed) {
                    ShaderAssetDisposition.EMPTY_OR_UNREADABLE
                } else {
                    ShaderAssetDisposition.MISSING
                },
                reason = if (wasListed) {
                    "Shader asset could not be read; using inline fallback."
                } else {
                    "Shader asset not present; using inline fallback."
                }
            )
        }

        if (rawText.isBlank()) {
            return ResolvedShaderAsset(
                role = role,
                assetPath = path,
                glslVersion = null,
                source = null,
                disposition = ShaderAssetDisposition.EMPTY_OR_UNREADABLE,
                reason = "Shader asset is empty; using inline fallback."
            )
        }

        val stripped = stripComments(rawText)
        if (!MAIN_ENTRY_REGEX.containsMatchIn(stripped)) {
            return ResolvedShaderAsset(
                role = role,
                assetPath = path,
                glslVersion = null,
                source = null,
                disposition = ShaderAssetDisposition.SKIPPED_NON_GLSL_OR_HELPER,
                reason = "Shader asset has no GLSL main() entry point (helper/include snippet)."
            )
        }

        val detectedVersion = detectGlslVersion(stripped)
        if (detectedVersion == null) {
            return ResolvedShaderAsset(
                role = role,
                assetPath = path,
                glslVersion = null,
                source = null,
                disposition = ShaderAssetDisposition.FALLBACK_INCOMPATIBLE,
                reason = "Unsupported GLSL #version directive; using inline fallback."
            )
        }

        if (requiresEs300 && detectedVersion != ShaderGlslVersion.GLES_300) {
            return ResolvedShaderAsset(
                role = role,
                assetPath = path,
                glslVersion = detectedVersion,
                source = null,
                disposition = ShaderAssetDisposition.FALLBACK_INCOMPATIBLE,
                reason = "GLSL ES 1.00 shader cannot link with GLSL ES 3.00 pipeline shaders; using inline fallback."
            )
        }

        if (!requiresEs300 && detectedVersion == ShaderGlslVersion.GLES_300) {
            return ResolvedShaderAsset(
                role = role,
                assetPath = path,
                glslVersion = detectedVersion,
                source = null,
                disposition = ShaderAssetDisposition.FALLBACK_INCOMPATIBLE,
                reason = "GLSL ES 3.00 shader is incompatible with GLSL ES 1.00 pass; using fallback."
            )
        }

        val compatibilityIssue = validateRendererInterface(role, stripped)
        if (compatibilityIssue != null) {
            return ResolvedShaderAsset(
                role = role,
                assetPath = path,
                glslVersion = detectedVersion,
                source = null,
                disposition = ShaderAssetDisposition.FALLBACK_INCOMPATIBLE,
                reason = compatibilityIssue
            )
        }

        return ResolvedShaderAsset(
            role = role,
            assetPath = path,
            glslVersion = detectedVersion,
            source = rawText,
            disposition = ShaderAssetDisposition.SELECTED_COMPATIBLE,
            reason = "Loaded compatible shader asset."
        )
    }

    private fun detectGlslVersion(strippedSource: String): ShaderGlslVersion? {
        val match = VERSION_DIRECTIVE_REGEX.find(strippedSource) ?: return ShaderGlslVersion.GLES_100
        val versionNum = match.groupValues[1].toIntOrNull() ?: return null
        val hasEsQualifier = match.groupValues[2].equals("es", ignoreCase = true)
        return when {
            versionNum == 300 && hasEsQualifier -> ShaderGlslVersion.GLES_300
            versionNum == 100 -> ShaderGlslVersion.GLES_100
            else -> null
        }
    }

    private fun validateRendererInterface(role: MilkDropShaderRole, stripped: String): String? {
        return when (role) {
            MilkDropShaderRole.WARP_VERTEX,
            MilkDropShaderRole.COMPOSITE_VERTEX -> {
                val hasAuralisAttrs = hasIdentifier(stripped, "aPos") && hasIdentifier(stripped, "aUv")
                val hasAuralisVaryings = hasIdentifier(stripped, "vUv") && hasIdentifier(stripped, "vScreenUv")
                if (!hasAuralisAttrs || !hasAuralisVaryings) {
                    "Vertex shader uses custom-shader interface (e.g. a_position/a_texCoord/mvp_matrix/v_texCoord) incompatible with active inline fragment shaders (aPos/aUv -> vUv/vScreenUv); using inline fallback."
                } else {
                    null
                }
            }
            MilkDropShaderRole.WARP_FRAGMENT -> {
                if (!hasIdentifier(stripped, "uPrevTex") ||
                    !hasIdentifier(stripped, "vUv") ||
                    !hasIdentifier(stripped, "vScreenUv")
                ) {
                    "Warp fragment shader missing required Auralis uniforms/inputs (uPrevTex/vUv/vScreenUv); using inline fallback."
                } else {
                    null
                }
            }
            MilkDropShaderRole.COMPOSITE_FRAGMENT -> {
                if (!hasIdentifier(stripped, "uMainTex") ||
                    !hasIdentifier(stripped, "vUv") ||
                    !hasIdentifier(stripped, "vScreenUv")
                ) {
                    "Composite fragment shader missing required Auralis uniforms/inputs (uMainTex/vUv/vScreenUv); using inline fallback."
                } else {
                    null
                }
            }
            MilkDropShaderRole.LINE_VERTEX -> {
                if (!hasIdentifier(stripped, "aPos") ||
                    !hasIdentifier(stripped, "aColor") ||
                    !hasIdentifier(stripped, "vColor")
                ) {
                    "Line vertex shader missing required Auralis interface (aPos/aColor/vColor); using inline fallback."
                } else {
                    null
                }
            }
            MilkDropShaderRole.LINE_FRAGMENT -> {
                if (!hasIdentifier(stripped, "vColor")) {
                    "Line fragment shader missing required input vColor; using inline fallback."
                } else {
                    null
                }
            }
            MilkDropShaderRole.BLUR_VERTEX -> {
                if (!hasIdentifier(stripped, "a_position") ||
                    !hasIdentifier(stripped, "a_texCoord") ||
                    !hasIdentifier(stripped, "blurCoordinates")
                ) {
                    "Blur vertex shader missing required attributes/varyings (a_position/a_texCoord/blurCoordinates)."
                } else {
                    null
                }
            }
            MilkDropShaderRole.BLUR_FRAGMENT -> {
                if (!hasIdentifier(stripped, "sampler_blur") ||
                    !hasIdentifier(stripped, "u_mult") ||
                    !hasIdentifier(stripped, "blurCoordinates")
                ) {
                    "Blur fragment shader missing required uniforms/varyings (sampler_blur/u_mult/blurCoordinates)."
                } else {
                    null
                }
            }
            MilkDropShaderRole.BLUR_AA_FRAGMENT -> {
                if (!hasIdentifier(stripped, "sampler_blur") ||
                    !hasIdentifier(stripped, "u_mult") ||
                    !hasIdentifier(stripped, "u_saturation") ||
                    !hasIdentifier(stripped, "blurCoordinates")
                ) {
                    "Blur AA fragment shader missing required uniforms/varyings (sampler_blur/u_mult/u_saturation/blurCoordinates)."
                } else {
                    null
                }
            }
        }
    }

    private fun hasIdentifier(source: String, identifier: String): Boolean {
        return Regex("""\b${Regex.escape(identifier)}\b""").containsMatchIn(source)
    }

    private fun stripComments(source: String): String {
        val withoutBlockComments = BLOCK_COMMENT_REGEX.replace(source, " ")
        return LINE_COMMENT_REGEX.replace(withoutBlockComments, "")
    }

    companion object {
        const val SHADER_ASSET_DIR = "milk/shaders"
        const val HLSL_TO_GLSL_HELPER_FILE = "hlsl_to_glsl.glsl"

        private val MAIN_ENTRY_REGEX = Regex("""\bvoid\s+main\s*\(""")
        private val VERSION_DIRECTIVE_REGEX = Regex("""^\s*#version\s+(\d+)(?:\s+(es))?\b""", RegexOption.MULTILINE)
        private val BLOCK_COMMENT_REGEX = Regex("""/\*[\s\S]*?\*/""")
        private val LINE_COMMENT_REGEX = Regex("""//[^\r\n]*""")
    }
}
