package com.auralis.audio.domain.model

import com.auralis.audio.visualization.shader.BuiltInIsfShaders
import java.security.MessageDigest

/**
 * Pure Kotlin unified shader library domain models, format auto-detection, deterministic content
 * hashing, metadata/attribution extraction, diagnostics serialization, and search/filter/sort
 * query engine. Zero Android framework or `org.json` dependencies so all logic runs in JVM tests.
 */

enum class ShaderOrigin(val displayName: String) {
    BUILT_IN("Built-in"),
    LOCAL_IMPORT("Imported"),
    FUTURE_DOWNLOAD("Downloaded");

    companion object {
        fun fromPersistedName(raw: String?): ShaderOrigin =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: LOCAL_IMPORT
    }
}

enum class ShaderLibraryCollection(val label: String) {
    ALL("All"),
    SHADERTOY("Shadertoy"),
    ISF("ISF"),
    BUILT_IN("Built-in"),
    IMPORTED("Imported"),
    FAVORITES("Favorites"),
    RECENTLY_USED("Recently Used")
}

enum class ShaderLibrarySortOrder(val label: String) {
    RECENTLY_ADDED("Recently Added"),
    RECENTLY_USED("Recently Used"),
    ALPHABETICAL("A–Z"),
    FAVORITES_FIRST("Favorites First")
}

enum class ShaderCompatibilityFilter(val label: String) {
    ALL("All"),
    COMPATIBLE("Compatible"),
    INCOMPATIBLE("Incompatible")
}

enum class ShaderThumbnailStatus(val label: String) {
    NOT_GENERATED("Pending"),
    READY("Ready"),
    UNAVAILABLE("Unavailable"),
    FAILED("Failed")
}

data class ShaderLibraryFilter(
    val format: ShaderFormat? = null,
    val origin: ShaderOrigin? = null,
    val favoritesOnly: Boolean = false,
    val compatibility: ShaderCompatibilityFilter = ShaderCompatibilityFilter.ALL,
    val category: String? = null,
    val tag: String? = null,
    val includeHiddenBuiltIns: Boolean = false
)

data class ShaderLibraryQuery(
    val collection: ShaderLibraryCollection = ShaderLibraryCollection.ALL,
    val searchQuery: String = "",
    val filter: ShaderLibraryFilter = ShaderLibraryFilter(),
    val sortOrder: ShaderLibrarySortOrder = ShaderLibrarySortOrder.RECENTLY_ADDED
)

data class ShaderLibraryEntry(
    val id: String,
    val name: String,
    val format: ShaderFormat,
    val description: String,
    val author: String,
    val license: String,
    val version: String,
    val origin: ShaderOrigin,
    val defaultCategory: String,
    val userCategory: String? = null,
    val defaultTags: List<String> = emptyList(),
    val userTags: List<String> = emptyList(),
    val isFavorite: Boolean = false,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val lastUsedAtEpochMs: Long = 0L,
    val thumbnailPath: String? = null,
    val thumbnailStatus: ShaderThumbnailStatus = ShaderThumbnailStatus.NOT_GENERATED,
    val sourceFilePath: String? = null,
    val packageDirPath: String? = null,
    val dependencyRefs: List<String> = emptyList(),
    val missingDependencies: List<String> = emptyList(),
    val contentHash: String = "",
    val isInstalled: Boolean = true,
    val isAvailable: Boolean = true,
    val isSourceMissing: Boolean = false,
    val isCorrupted: Boolean = false,
    val supportsDeletion: Boolean = (origin == ShaderOrigin.LOCAL_IMPORT),
    val compatibilityStatus: IsfCompatibilityStatus = IsfCompatibilityStatus.COMPATIBLE,
    val diagnostics: List<ShaderDiagnostic> = emptyList(),
    val isAudioReactive: Boolean = true,
    val passCount: Int = 1,
    val inputCount: Int = 0,
    val usesFeedback: Boolean = false,
    val definition: ShaderDefinition
) {
    val category: String
        get() = userCategory?.trim()?.takeIf { it.isNotEmpty() } ?: defaultCategory

    val tags: List<String>
        get() = ShaderLibraryQueryEngine.normalizeTags(defaultTags + userTags)

    val canActivateInVisualizer: Boolean
        get() = isInstalled && !isSourceMissing && !isCorrupted

    val isCompatibleForFiltering: Boolean
        get() = !isSourceMissing &&
            !isCorrupted &&
            compatibilityStatus != IsfCompatibilityStatus.UNSUPPORTED

    fun toShaderMetadata(): ShaderMetadata = definition.metadata.copy(
        id = id,
        name = name,
        author = author,
        description = description,
        category = category,
        format = format,
        license = license,
        version = version,
        tags = tags,
        isBuiltIn = origin == ShaderOrigin.BUILT_IN,
        isAudioReactive = isAudioReactive,
        compatibilityStatus = compatibilityStatus,
        diagnostics = diagnostics,
        inputCount = inputCount,
        passCount = passCount,
        supportsDeletion = supportsDeletion
    )
}

sealed interface ShaderImportOutcome {
    data class Imported(val entry: ShaderLibraryEntry) : ShaderImportOutcome
    data class Duplicate(
        val existingEntry: ShaderLibraryEntry,
        val incomingName: String
    ) : ShaderImportOutcome
}

data class ShaderImportAnalysis(
    val format: ShaderFormat,
    val stableId: String,
    val contentHash: String,
    val normalizedSource: String,
    val name: String,
    val author: String,
    val description: String,
    val license: String,
    val version: String,
    val category: String,
    val tags: List<String>,
    val compatibilityStatus: IsfCompatibilityStatus,
    val diagnostics: List<ShaderDiagnostic>,
    val dependencyRefs: List<String>,
    val missingDependencies: List<String>,
    val isAudioReactive: Boolean,
    val usesFeedback: Boolean,
    val isValidForImport: Boolean,
    val validationErrorMessage: String? = null,
    val definition: ShaderDefinition? = null
)

object ShaderLibraryParser {

    private val ISF_LEADING_HEADER_REGEX = Regex("""^(?:\s|//[^\n]*\n)*/\*\s*\{""")
    private val ISF_KEY_HINT_REGEX = Regex("""/\*[\s\S]*?"(?:ISF_VERSION|ISFVSN|INPUTS|PASSES)"\s*:""")
    private val NON_TEXT_BINARY_REGEX = Regex("""[\u0000-\u0008\u000B\u000C\u000E-\u001F]""")
    private val SINGLE_LINE_COMMENT_TAG_REGEX = Regex(
        """^\s*//+\s*(?:@)?(Name|Title|Author|By|Credit|License|SPDX-License-Identifier|Description|Desc|Category|Tags|Version)\s*[:\-]\s*(.+)$""",
        RegexOption.IGNORE_CASE
    )
    private val COPYRIGHT_LINE_REGEX = Regex("""^\s*//+\s*(Copyright\b.+)$""", RegexOption.IGNORE_CASE)

    fun canonicalizeSource(rawSource: String): String {
        return rawSource
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .trimEnd()
    }

    fun computeCanonicalHash(rawSource: String): String {
        val canonical = canonicalizeSource(rawSource)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            for (b in digest) {
                val hi = (b.toInt() ushr 4) and 0xF
                val lo = b.toInt() and 0xF
                append("0123456789abcdef"[hi])
                append("0123456789abcdef"[lo])
            }
        }
    }

    fun stableShaderId(format: ShaderFormat, contentHash: String): String {
        val prefix = if (format == ShaderFormat.ISF_GLSL) "isf" else "st"
        return "local_${prefix}_${contentHash.take(16)}"
    }

    fun cleanDisplayName(rawName: String?, fallback: String): String {
        val base = rawName?.trim().orEmpty()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .removeSuffix(".fs")
            .removeSuffix(".FS")
            .removeSuffix(".glsl")
            .removeSuffix(".GLSL")
            .removeSuffix(".frag")
            .removeSuffix(".FRAG")
            .removeSuffix(".txt")
            .removeSuffix(".TXT")
            .removeSuffix(".json")
            .removeSuffix(".JSON")
            .trim()
        return base.ifBlank { fallback }
    }

    fun detectFormat(rawSource: String, fileName: String? = null): ShaderFormat {
        val normalized = rawSource.removePrefix("\uFEFF").replace("\r\n", "\n")
        if (ISF_LEADING_HEADER_REGEX.containsMatchIn(normalized) ||
            ISF_KEY_HINT_REGEX.containsMatchIn(normalized)
        ) {
            return ShaderFormat.ISF_GLSL
        }
        val trimmed = normalized.trimStart()
        if (trimmed.startsWith("{") && isShadertoyPackageJson(trimmed)) {
            return ShaderFormat.SHADERTOY_GLSL
        }
        val lowerName = fileName?.trim()?.lowercase().orEmpty()
        if (lowerName.endsWith(".glsl") || lowerName.endsWith(".frag")) {
            return ShaderFormat.SHADERTOY_GLSL
        }
        return ShaderFormat.SHADERTOY_GLSL
    }

    fun analyzeForImport(
        rawSource: String,
        displayNameHint: String? = null,
        licenseHint: String? = null,
        availableAssets: Set<String> = emptySet(),
        forcedId: String? = null
    ): ShaderImportAnalysis {
        val normalized = canonicalizeSource(rawSource)
        if (normalized.isBlank()) {
            val hash = computeCanonicalHash("")
            return ShaderImportAnalysis(
                format = ShaderFormat.SHADERTOY_GLSL,
                stableId = forcedId ?: stableShaderId(ShaderFormat.SHADERTOY_GLSL, hash),
                contentHash = hash,
                normalizedSource = "",
                name = cleanDisplayName(displayNameHint, "Invalid Shader"),
                author = "External Author",
                description = "",
                license = licenseHint?.takeIf { it.isNotBlank() } ?: "Unspecified",
                version = "1.0",
                category = "Imported",
                tags = emptyList(),
                compatibilityStatus = IsfCompatibilityStatus.UNSUPPORTED,
                diagnostics = listOf(
                    ShaderDiagnostic("VALIDATE", 1, "Shader source is empty.", isError = true)
                ),
                dependencyRefs = emptyList(),
                missingDependencies = emptyList(),
                isAudioReactive = false,
                usesFeedback = false,
                isValidForImport = false,
                validationErrorMessage = "Shader file is empty."
            )
        }

        if (NON_TEXT_BINARY_REGEX.containsMatchIn(normalized)) {
            val hash = computeCanonicalHash(normalized)
            return ShaderImportAnalysis(
                format = ShaderFormat.SHADERTOY_GLSL,
                stableId = forcedId ?: stableShaderId(ShaderFormat.SHADERTOY_GLSL, hash),
                contentHash = hash,
                normalizedSource = normalized,
                name = cleanDisplayName(displayNameHint, "Unsupported File"),
                author = "Unknown",
                description = "",
                license = "Unspecified",
                version = "1.0",
                category = "Imported",
                tags = emptyList(),
                compatibilityStatus = IsfCompatibilityStatus.UNSUPPORTED,
                diagnostics = listOf(
                    ShaderDiagnostic("VALIDATE", 1, "File appears to be binary rather than UTF-8 GLSL source.", isError = true)
                ),
                dependencyRefs = emptyList(),
                missingDependencies = emptyList(),
                isAudioReactive = false,
                usesFeedback = false,
                isValidForImport = false,
                validationErrorMessage = "Selected file is not valid UTF-8 shader source."
            )
        }

        val format = detectFormat(normalized, displayNameHint)
        val contentHash = computeCanonicalHash(normalized)
        val stableId = forcedId ?: stableShaderId(format, contentHash)

        return if (format == ShaderFormat.ISF_GLSL) {
            analyzeIsfImport(
                normalized = normalized,
                stableId = stableId,
                contentHash = contentHash,
                displayNameHint = displayNameHint,
                licenseHint = licenseHint,
                availableAssets = availableAssets
            )
        } else {
            val trimmed = normalized.trimStart()
            if (trimmed.startsWith("{") && isShadertoyPackageJson(trimmed)) {
                analyzeShadertoyPackageJson(
                    normalized = normalized,
                    stableId = stableId,
                    contentHash = contentHash,
                    displayNameHint = displayNameHint,
                    licenseHint = licenseHint
                )
            } else {
                analyzeShadertoyGlslImport(
                    normalized = normalized,
                    stableId = stableId,
                    contentHash = contentHash,
                    displayNameHint = displayNameHint,
                    licenseHint = licenseHint
                )
            }
        }
    }

    private fun analyzeIsfImport(
        normalized: String,
        stableId: String,
        contentHash: String,
        displayNameHint: String?,
        licenseHint: String?,
        availableAssets: Set<String>
    ): ShaderImportAnalysis {
        val doc = IsfMetadataParser.parse(normalized)
        val commentMeta = extractCommentMetadata(normalized)
        val cleanName = cleanDisplayName(
            commentMeta.name?.takeIf { it.isNotBlank() } ?: displayNameHint,
            "Imported ISF Shader"
        )
        val author = doc.metadata.credit.ifBlank {
            commentMeta.author ?: "External ISF Author"
        }
        val license = commentMeta.license
            ?: licenseHint?.takeIf { it.isNotBlank() }
            ?: "Imported ISF (${doc.metadata.credit.ifBlank { cleanName }})"

        val dependencyRefs = doc.metadata.importedAssets.values
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        val missingDeps = dependencyRefs.filter { dep ->
            val fileName = dep.substringAfterLast('/').substringAfterLast('\\')
            dep !in availableAssets && fileName !in availableAssets
        }

        val extraDiags = mutableListOf<ShaderDiagnostic>()
        if (missingDeps.isNotEmpty()) {
            for (dep in missingDeps) {
                extraDiags += ShaderDiagnostic(
                    stage = "ASSET",
                    message = "ISF IMPORTED asset '$dep' is missing locally; fallback texture will be used until resolved.",
                    isError = false,
                    passKind = ShaderPassKind.ISF_PASS
                )
            }
        }

        val effectiveDiagnostics = (doc.diagnostics + extraDiags).distinct()
        val effectiveCompat = when {
            doc.compatibilityStatus == IsfCompatibilityStatus.UNSUPPORTED ||
                effectiveDiagnostics.any { it.isError } -> IsfCompatibilityStatus.UNSUPPORTED
            doc.compatibilityStatus == IsfCompatibilityStatus.COMPATIBLE_WITH_WARNINGS ||
                effectiveDiagnostics.any { !it.isError } -> IsfCompatibilityStatus.COMPATIBLE_WITH_WARNINGS
            else -> IsfCompatibilityStatus.COMPATIBLE
        }

        if (!doc.isValidMetadata) {
            val errMsg = effectiveDiagnostics.firstOrNull { it.isError }?.message
                ?: "Invalid ISF metadata header."
            return ShaderImportAnalysis(
                format = ShaderFormat.ISF_GLSL,
                stableId = stableId,
                contentHash = contentHash,
                normalizedSource = normalized,
                name = cleanName,
                author = author,
                description = doc.metadata.description.ifBlank { commentMeta.description.orEmpty() },
                license = license,
                version = doc.metadata.isfVersion,
                category = doc.metadata.categories.firstOrNull()?.takeIf { it.isNotBlank() } ?: "ISF",
                tags = ShaderLibraryQueryEngine.normalizeTags(doc.metadata.categories + commentMeta.tags),
                compatibilityStatus = IsfCompatibilityStatus.UNSUPPORTED,
                diagnostics = effectiveDiagnostics,
                dependencyRefs = dependencyRefs,
                missingDependencies = missingDeps,
                isAudioReactive = false,
                usesFeedback = false,
                isValidForImport = false,
                validationErrorMessage = errMsg
            )
        }

        val rawDef = BuiltInIsfShaders.fromParsedIsfDocument(
            id = stableId,
            name = cleanName,
            doc = doc.copy(
                diagnostics = effectiveDiagnostics,
                compatibilityStatus = effectiveCompat
            ),
            license = license,
            isBuiltIn = false,
            supportsDeletion = true
        )
        val mergedTags = ShaderLibraryQueryEngine.normalizeTags(
            rawDef.metadata.tags + commentMeta.tags + listOf("isf")
        )
        val def = rawDef.copy(
            metadata = rawDef.metadata.copy(
                author = author,
                description = doc.metadata.description.ifBlank {
                    commentMeta.description ?: "ISF v${doc.metadata.isfVersion} fragment shader"
                },
                tags = mergedTags,
                compatibilityStatus = effectiveCompat,
                diagnostics = effectiveDiagnostics
            )
        )
        val plan = ShaderPassGraphBuilder.build(def)
        return ShaderImportAnalysis(
            format = ShaderFormat.ISF_GLSL,
            stableId = stableId,
            contentHash = contentHash,
            normalizedSource = normalized,
            name = def.metadata.name,
            author = def.metadata.author,
            description = def.metadata.description,
            license = def.metadata.license,
            version = def.metadata.version,
            category = def.metadata.category,
            tags = mergedTags,
            compatibilityStatus = effectiveCompat,
            diagnostics = effectiveDiagnostics,
            dependencyRefs = dependencyRefs,
            missingDependencies = missingDeps,
            isAudioReactive = def.metadata.isAudioReactive,
            usesFeedback = plan.feedbackPasses.isNotEmpty(),
            isValidForImport = true,
            definition = def
        )
    }

    private fun analyzeShadertoyGlslImport(
        normalized: String,
        stableId: String,
        contentHash: String,
        displayNameHint: String?,
        licenseHint: String?
    ): ShaderImportAnalysis {
        val commentMeta = extractCommentMetadata(normalized)
        val cleanName = cleanDisplayName(
            commentMeta.name?.takeIf { it.isNotBlank() } ?: displayNameHint,
            "Imported Shadertoy Shader"
        )
        val author = commentMeta.author?.takeIf { it.isNotBlank() } ?: "External Shader Author"
        val license = commentMeta.license?.takeIf { it.isNotBlank() }
            ?: licenseHint?.takeIf { it.isNotBlank() }
            ?: "Imported Shadertoy GLSL"
        val description = commentMeta.description?.takeIf { it.isNotBlank() }
            ?: "Imported Shadertoy-compatible GLSL ES fragment shader."
        val category = commentMeta.category?.takeIf { it.isNotBlank() } ?: "Shadertoy"

        val validation = ShaderSourceValidator.validate(
            source = normalized,
            format = ShaderFormat.SHADERTOY_GLSL,
            passKind = ShaderPassKind.IMAGE
        )
        val adapted = if (validation.detectedEntryPoint != null) {
            ShadertoyGlslAdapter.adaptFragmentShader(normalized, ShaderPassKind.IMAGE)
        } else {
            null
        }
        val diagnostics = (validation.diagnostics + adapted?.notices.orEmpty()).distinct()

        // Structural failures (no entry point / unbalanced braces) prevent usable GLSL execution
        val structuralErrors = diagnostics.filter { it.isError && it.stage == "VALIDATE" }
        if (validation.detectedEntryPoint == null || structuralErrors.isNotEmpty()) {
            val errMsg = structuralErrors.firstOrNull()?.message
                ?: diagnostics.firstOrNull { it.isError }?.message
                ?: "Missing Shadertoy entry point 'void mainImage(...)' or 'void main()'."
            return ShaderImportAnalysis(
                format = ShaderFormat.SHADERTOY_GLSL,
                stableId = stableId,
                contentHash = contentHash,
                normalizedSource = normalized,
                name = cleanName,
                author = author,
                description = description,
                license = license,
                version = "1.0",
                category = category,
                tags = ShaderLibraryQueryEngine.normalizeTags(commentMeta.tags + listOf("shadertoy")),
                compatibilityStatus = IsfCompatibilityStatus.UNSUPPORTED,
                diagnostics = diagnostics,
                dependencyRefs = emptyList(),
                missingDependencies = emptyList(),
                isAudioReactive = detectShadertoyAudioReactive(normalized),
                usesFeedback = false,
                isValidForImport = false,
                validationErrorMessage = errMsg
            )
        }

        val compatStatus = computeCompatibilityStatus(diagnostics)
        val isAudioReactive = detectShadertoyAudioReactive(normalized)
        val tags = ShaderLibraryQueryEngine.normalizeTags(
            commentMeta.tags + buildList {
                add("shadertoy")
                if (isAudioReactive) add("audio")
            }
        )
        val channels = buildList {
            if (normalized.contains("iChannel0")) {
                add(ShaderChannelBinding(index = 0, kind = ShaderChannelInputKind.AUDIO_FFT_WAVE))
            }
            if (normalized.contains("iChannel1")) {
                add(ShaderChannelBinding(index = 1, kind = ShaderChannelInputKind.TEXTURE_2D))
            }
        }.ifEmpty {
            listOf(ShaderChannelBinding(index = 0, kind = ShaderChannelInputKind.AUDIO_FFT_WAVE))
        }

        val pass = ShaderPassSource(
            kind = ShaderPassKind.IMAGE,
            fragmentSource = normalized,
            channels = channels
        )
        val def = ShaderDefinition(
            metadata = ShaderMetadata(
                id = stableId,
                name = cleanName,
                author = author,
                description = description,
                category = category,
                format = ShaderFormat.SHADERTOY_GLSL,
                license = license,
                version = "1.0",
                tags = tags,
                isBuiltIn = false,
                isAudioReactive = isAudioReactive,
                compatibilityStatus = compatStatus,
                diagnostics = diagnostics,
                inputCount = 0,
                passCount = 1,
                supportsDeletion = true
            ),
            primaryFragmentSource = normalized,
            passes = listOf(pass)
        )
        val plan = ShaderPassGraphBuilder.build(def)
        val mergedDiags = (diagnostics + plan.diagnostics).distinct()
        val finalCompat = computeCompatibilityStatus(mergedDiags)
        val finalDef = def.copy(
            metadata = def.metadata.copy(
                compatibilityStatus = finalCompat,
                diagnostics = mergedDiags
            )
        )

        return ShaderImportAnalysis(
            format = ShaderFormat.SHADERTOY_GLSL,
            stableId = stableId,
            contentHash = contentHash,
            normalizedSource = normalized,
            name = cleanName,
            author = author,
            description = description,
            license = license,
            version = "1.0",
            category = category,
            tags = tags,
            compatibilityStatus = finalCompat,
            diagnostics = mergedDiags,
            dependencyRefs = emptyList(),
            missingDependencies = emptyList(),
            isAudioReactive = isAudioReactive,
            usesFeedback = plan.feedbackPasses.isNotEmpty(),
            isValidForImport = true,
            definition = finalDef
        )
    }

    private fun isShadertoyPackageJson(trimmedJson: String): Boolean {
        return runCatching {
            val obj = IsfJsonParser.parse(trimmedJson).asObjectOrNull() ?: return@runCatching false
            obj.entries.containsKey("passes")
        }.getOrDefault(false)
    }

    private fun analyzeShadertoyPackageJson(
        normalized: String,
        stableId: String,
        contentHash: String,
        displayNameHint: String?,
        licenseHint: String?
    ): ShaderImportAnalysis {
        val root = runCatching { IsfJsonParser.parse(normalized).asObjectOrNull() }.getOrNull()
        val rawPasses = root?.entries?.get("passes")?.asArrayOrNull()?.items.orEmpty()
        if (root == null || rawPasses.isEmpty()) {
            return ShaderImportAnalysis(
                format = ShaderFormat.SHADERTOY_GLSL,
                stableId = stableId,
                contentHash = contentHash,
                normalizedSource = normalized,
                name = cleanDisplayName(displayNameHint, "Invalid Multipass Shader"),
                author = "External Shader Author",
                description = "",
                license = licenseHint ?: "Imported Shadertoy",
                version = "1.0",
                category = "Multipass",
                tags = listOf("shadertoy"),
                compatibilityStatus = IsfCompatibilityStatus.UNSUPPORTED,
                diagnostics = listOf(
                    ShaderDiagnostic("VALIDATE", 1, "Multipass Shadertoy JSON package must contain a non-empty 'passes' array.", isError = true)
                ),
                dependencyRefs = emptyList(),
                missingDependencies = emptyList(),
                isAudioReactive = false,
                usesFeedback = false,
                isValidForImport = false,
                validationErrorMessage = "Invalid multipass Shadertoy JSON package."
            )
        }

        val name = cleanDisplayName(
            root.entries["name"]?.asStringOrNull() ?: displayNameHint,
            "Imported Multipass Shader"
        )
        val author = root.entries["author"]?.asStringOrNull()?.takeIf { it.isNotBlank() }
            ?: "External Shader Author"
        val description = root.entries["description"]?.asStringOrNull().orEmpty()
            .ifBlank { "Multipass Shadertoy GLSL shader package." }
        val license = root.entries["license"]?.asStringOrNull()?.takeIf { it.isNotBlank() }
            ?: licenseHint?.takeIf { it.isNotBlank() }
            ?: "Imported Shadertoy GLSL"
        val category = root.entries["category"]?.asStringOrNull()?.takeIf { it.isNotBlank() }
            ?: "Multipass"
        val rawTags = root.entries["tags"]?.asArrayOrNull()?.items
            ?.mapNotNull { it.asStringOrNull() }
            .orEmpty()

        val parsedPasses = mutableListOf<ShaderPassSource>()
        for (item in rawPasses) {
            val obj = item.asObjectOrNull() ?: continue
            val kindStr = obj.entries["kind"]?.asStringOrNull() ?: "IMAGE"
            val kind = ShaderPassKind.entries.firstOrNull {
                it.name.equals(kindStr, ignoreCase = true) ||
                    it.displayName.equals(kindStr, ignoreCase = true)
            } ?: ShaderPassKind.IMAGE
            val frag = obj.entries["fragmentSource"]?.asStringOrNull()
                ?: obj.entries["source"]?.asStringOrNull()
                ?: ""
            val scale = obj.entries["scaleFactor"]?.asFloatOrNull()?.coerceIn(0.25f, 1.5f) ?: 1.0f
            val channelItems = obj.entries["channels"]?.asArrayOrNull()?.items.orEmpty()
            val channels = channelItems.mapIndexedNotNull { chIdx, chVal ->
                val chObj = chVal.asObjectOrNull() ?: return@mapIndexedNotNull null
                val index = chObj.entries["index"]?.asIntOrNull() ?: chIdx
                val chKindStr = chObj.entries["kind"]?.asStringOrNull() ?: "NONE"
                val chKind = ShaderChannelInputKind.entries.firstOrNull {
                    it.name.equals(chKindStr, ignoreCase = true)
                } ?: ShaderChannelInputKind.NONE
                val filterStr = chObj.entries["filter"]?.asStringOrNull() ?: "LINEAR"
                val filter = ShaderTextureFilter.entries.firstOrNull {
                    it.name.equals(filterStr, ignoreCase = true)
                } ?: ShaderTextureFilter.LINEAR
                val wrapStr = chObj.entries["wrap"]?.asStringOrNull() ?: "CLAMP"
                val wrap = ShaderTextureWrap.entries.firstOrNull {
                    it.name.equals(wrapStr, ignoreCase = true)
                } ?: ShaderTextureWrap.CLAMP
                ShaderChannelBinding(
                    index = index,
                    kind = chKind,
                    assetOrUri = chObj.entries["assetOrUri"]?.asStringOrNull(),
                    filter = filter,
                    wrap = wrap
                )
            }
            parsedPasses += ShaderPassSource(
                kind = kind,
                fragmentSource = frag,
                channels = channels,
                scaleFactor = scale
            )
        }

        val imagePass = parsedPasses.firstOrNull { it.kind == ShaderPassKind.IMAGE }
            ?: parsedPasses.lastOrNull()
        if (parsedPasses.isEmpty() || imagePass == null || imagePass.fragmentSource.isBlank()) {
            return ShaderImportAnalysis(
                format = ShaderFormat.SHADERTOY_GLSL,
                stableId = stableId,
                contentHash = contentHash,
                normalizedSource = normalized,
                name = name,
                author = author,
                description = description,
                license = license,
                version = "1.0",
                category = category,
                tags = ShaderLibraryQueryEngine.normalizeTags(rawTags + listOf("shadertoy", "multipass")),
                compatibilityStatus = IsfCompatibilityStatus.UNSUPPORTED,
                diagnostics = listOf(
                    ShaderDiagnostic("VALIDATE", 1, "Multipass Shadertoy package has no valid Image pass.", isError = true)
                ),
                dependencyRefs = emptyList(),
                missingDependencies = emptyList(),
                isAudioReactive = false,
                usesFeedback = false,
                isValidForImport = false,
                validationErrorMessage = "Multipass Shadertoy package has no valid Image pass."
            )
        }

        val tempDef = ShaderDefinition(
            metadata = ShaderMetadata(
                id = stableId,
                name = name,
                author = author,
                description = description,
                category = category,
                format = ShaderFormat.SHADERTOY_GLSL,
                license = license,
                version = "1.0",
                tags = ShaderLibraryQueryEngine.normalizeTags(rawTags + listOf("shadertoy", "multipass")),
                isBuiltIn = false,
                isAudioReactive = parsedPasses.any { detectShadertoyAudioReactive(it.fragmentSource) },
                passCount = parsedPasses.size,
                supportsDeletion = true
            ),
            primaryFragmentSource = imagePass.fragmentSource,
            passes = parsedPasses
        )
        val plan = ShaderPassGraphBuilder.build(tempDef)
        val adaptedNotices = parsedPasses.flatMap { pass ->
            if (ShaderSourceValidator.validate(pass.fragmentSource, ShaderFormat.SHADERTOY_GLSL, pass.kind).detectedEntryPoint != null) {
                ShadertoyGlslAdapter.adaptFragmentShader(pass.fragmentSource, pass.kind).notices
            } else emptyList()
        }
        val diagnostics = (plan.diagnostics + adaptedNotices).distinct()
        val hasGraphStructureFailure = !plan.isValid && diagnostics.any {
            it.isError && (it.stage == "VALIDATE" || it.stage == "GRAPH")
        }
        val compat = computeCompatibilityStatus(diagnostics)
        val finalDef = tempDef.copy(
            metadata = tempDef.metadata.copy(
                compatibilityStatus = compat,
                diagnostics = diagnostics
            )
        )
        return ShaderImportAnalysis(
            format = ShaderFormat.SHADERTOY_GLSL,
            stableId = stableId,
            contentHash = contentHash,
            normalizedSource = normalized,
            name = name,
            author = author,
            description = description,
            license = license,
            version = "1.0",
            category = category,
            tags = finalDef.metadata.tags,
            compatibilityStatus = compat,
            diagnostics = diagnostics,
            dependencyRefs = emptyList(),
            missingDependencies = emptyList(),
            isAudioReactive = finalDef.metadata.isAudioReactive,
            usesFeedback = plan.feedbackPasses.isNotEmpty(),
            isValidForImport = !hasGraphStructureFailure,
            validationErrorMessage = if (hasGraphStructureFailure) {
                diagnostics.firstOrNull { it.isError }?.message ?: "Invalid multipass Shadertoy graph."
            } else null,
            definition = if (hasGraphStructureFailure) null else finalDef
        )
    }

    private fun computeCompatibilityStatus(diagnostics: List<ShaderDiagnostic>): IsfCompatibilityStatus {
        return when {
            diagnostics.any { it.isError } -> IsfCompatibilityStatus.UNSUPPORTED
            diagnostics.any { !it.isError } -> IsfCompatibilityStatus.COMPATIBLE_WITH_WARNINGS
            else -> IsfCompatibilityStatus.COMPATIBLE
        }
    }

    private fun detectShadertoyAudioReactive(source: String): Boolean {
        return source.contains("iChannel0") ||
            source.contains("uBass") ||
            source.contains("uMid") ||
            source.contains("uTreble") ||
            source.contains("uRms") ||
            source.contains("uAudioActive")
    }

    private data class CommentMetadata(
        val name: String? = null,
        val author: String? = null,
        val license: String? = null,
        val description: String? = null,
        val category: String? = null,
        val tags: List<String> = emptyList()
    )

    private fun extractCommentMetadata(source: String): CommentMetadata {
        var name: String? = null
        var author: String? = null
        var license: String? = null
        var description: String? = null
        var category: String? = null
        val tags = mutableListOf<String>()

        for (line in source.lineSequence().take(48)) {
            val tagMatch = SINGLE_LINE_COMMENT_TAG_REGEX.find(line)
            if (tagMatch != null) {
                val key = tagMatch.groupValues[1].lowercase()
                val value = tagMatch.groupValues[2].trim()
                if (value.isNotEmpty()) {
                    when (key) {
                        "name", "title" -> if (name == null) name = value
                        "author", "by", "credit" -> if (author == null) author = value
                        "license", "spdx-license-identifier" -> if (license == null) license = value
                        "description", "desc" -> if (description == null) description = value
                        "category" -> if (category == null) category = value
                        "tags" -> value.split(',').mapTo(tags) { it.trim() }
                    }
                }
                continue
            }
            val copyMatch = COPYRIGHT_LINE_REGEX.find(line)
            if (copyMatch != null && license == null) {
                license = copyMatch.groupValues[1].trim()
            }
        }
        return CommentMetadata(
            name = name,
            author = author,
            license = license,
            description = description,
            category = category,
            tags = tags.filter { it.isNotBlank() }
        )
    }
}

object ShaderLibraryQueryEngine {

    fun normalizeTags(rawTags: List<String>): List<String> {
        if (rawTags.isEmpty()) return emptyList()
        val seen = HashSet<String>()
        val result = ArrayList<String>(rawTags.size)
        for (raw in rawTags) {
            val clean = raw.trim().lowercase()
            if (clean.isEmpty()) continue
            if (seen.add(clean)) {
                result += clean
            }
        }
        return result
    }

    fun applyQuery(
        entries: List<ShaderLibraryEntry>,
        query: ShaderLibraryQuery
    ): List<ShaderLibraryEntry> {
        val tokens = query.searchQuery.trim()
            .lowercase()
            .split(Regex("""\s+"""))
            .filter { it.isNotEmpty() }

        val filter = query.filter
        val filtered = entries.filter { entry ->
            if (!filter.includeHiddenBuiltIns &&
                entry.origin == ShaderOrigin.BUILT_IN &&
                !entry.isAvailable
            ) {
                return@filter false
            }

            val matchesCollection = when (query.collection) {
                ShaderLibraryCollection.ALL -> true
                ShaderLibraryCollection.SHADERTOY -> entry.format == ShaderFormat.SHADERTOY_GLSL
                ShaderLibraryCollection.ISF -> entry.format == ShaderFormat.ISF_GLSL
                ShaderLibraryCollection.BUILT_IN -> entry.origin == ShaderOrigin.BUILT_IN
                ShaderLibraryCollection.IMPORTED -> entry.origin == ShaderOrigin.LOCAL_IMPORT
                ShaderLibraryCollection.FAVORITES -> entry.isFavorite
                ShaderLibraryCollection.RECENTLY_USED -> entry.lastUsedAtEpochMs > 0L
            }
            if (!matchesCollection) return@filter false

            if (filter.format != null && entry.format != filter.format) return@filter false
            if (filter.origin != null && entry.origin != filter.origin) return@filter false
            if (filter.favoritesOnly && !entry.isFavorite) return@filter false

            when (filter.compatibility) {
                ShaderCompatibilityFilter.ALL -> Unit
                ShaderCompatibilityFilter.COMPATIBLE ->
                    if (!entry.isCompatibleForFiltering) return@filter false
                ShaderCompatibilityFilter.INCOMPATIBLE ->
                    if (entry.isCompatibleForFiltering) return@filter false
            }

            if (!filter.category.isNullOrBlank() &&
                !entry.category.equals(filter.category.trim(), ignoreCase = true)
            ) {
                return@filter false
            }

            if (!filter.tag.isNullOrBlank() &&
                entry.tags.none { it.equals(filter.tag.trim(), ignoreCase = true) }
            ) {
                return@filter false
            }

            if (tokens.isNotEmpty()) {
                val searchable = buildString {
                    append(entry.name.lowercase()).append(' ')
                    append(entry.author.lowercase()).append(' ')
                    append(entry.description.lowercase()).append(' ')
                    append(entry.category.lowercase()).append(' ')
                    append(entry.format.displayName.lowercase()).append(' ')
                    for (t in entry.tags) {
                        append(t.lowercase()).append(' ')
                    }
                }
                if (tokens.any { token -> !searchable.contains(token) }) {
                    return@filter false
                }
            }
            true
        }

        return when (query.sortOrder) {
            ShaderLibrarySortOrder.RECENTLY_ADDED ->
                filtered.sortedWith(
                    compareByDescending<ShaderLibraryEntry> { it.createdAtEpochMs }
                        .thenBy { it.origin.ordinal }
                        .thenBy { it.name.lowercase() }
                )
            ShaderLibrarySortOrder.RECENTLY_USED ->
                filtered.sortedWith(
                    compareByDescending<ShaderLibraryEntry> { it.lastUsedAtEpochMs }
                        .thenByDescending { it.updatedAtEpochMs }
                        .thenBy { it.name.lowercase() }
                )
            ShaderLibrarySortOrder.ALPHABETICAL ->
                filtered.sortedWith(
                    compareBy<ShaderLibraryEntry> { it.name.lowercase() }
                        .thenBy { it.id }
                )
            ShaderLibrarySortOrder.FAVORITES_FIRST ->
                filtered.sortedWith(
                    compareByDescending<ShaderLibraryEntry> { it.isFavorite }
                        .thenByDescending { it.lastUsedAtEpochMs }
                        .thenBy { it.name.lowercase() }
                )
        }
    }

    fun availableCategories(entries: List<ShaderLibraryEntry>): List<String> =
        entries.map { it.category.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }

    fun availableTags(entries: List<ShaderLibraryEntry>): List<String> =
        entries.flatMap { it.tags }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
}

/**
 * Pure Kotlin serialization helpers for tags, dependency lists, diagnostics, and shader manifests
 * without Android `org.json` runtime dependencies.
 */
object ShaderMetadataCodec {

    fun encodeStringList(items: List<String>): String {
        if (items.isEmpty()) return ""
        return items.joinToString("\n") { it.replace("\n", " ").trim() }
    }

    fun decodeStringList(serialized: String?): List<String> {
        if (serialized.isNullOrBlank()) return emptyList()
        return serialized.lines().map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun encodeDiagnostics(diagnostics: List<ShaderDiagnostic>): String {
        if (diagnostics.isEmpty()) return ""
        return diagnostics.joinToString("\n") { d ->
            val safeStage = d.stage.replace("|", "/").replace("\n", " ")
            val lineStr = d.lineNumber?.toString().orEmpty()
            val errStr = if (d.isError) "1" else "0"
            val passStr = d.passKind?.name.orEmpty()
            val safeMsg = d.message.replace("|", "/").replace("\n", " ")
            "$safeStage|$lineStr|$errStr|$passStr|$safeMsg"
        }
    }

    fun decodeDiagnostics(serialized: String?): List<ShaderDiagnostic> {
        if (serialized.isNullOrBlank()) return emptyList()
        return serialized.lines().mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull null
            val parts = line.split('|', limit = 5)
            if (parts.size < 5) return@mapNotNull null
            ShaderDiagnostic(
                stage = parts[0],
                lineNumber = parts[1].toIntOrNull(),
                isError = parts[2] == "1",
                passKind = parts[3].takeIf { it.isNotEmpty() }?.let { rawKind ->
                    ShaderPassKind.entries.firstOrNull { it.name == rawKind }
                },
                message = parts[4]
            )
        }
    }

    fun jsonEscape(value: String): String = buildString(value.length + 8) {
        append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> {
                    if (ch.code < 0x20) {
                        append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        append(ch)
                    }
                }
            }
        }
        append('"')
    }
}
