package com.auralis.audio.data.local.storage

import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderLibraryParser
import com.auralis.audio.domain.model.ShaderMetadataCodec
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

data class StoredShaderPackageInfo(
    val packageDirPath: String,
    val sourceFilePath: String,
    val manifestFilePath: String,
    val contentHash: String,
    val availableAssets: Set<String>
)

data class StoredShaderReadResult(
    val sourceText: String?,
    val isSourceMissing: Boolean,
    val isCorrupted: Boolean,
    val actualHash: String?,
    val availableAssets: Set<String>
)

/**
 * Pure JVM/File app-private local shader storage organized by stable shader ID:
 * `<rootDir>/<shaderId>/`:
 *  - `shader.fs` (ISF v2) or `shader.glsl` / `shader_package.json` (Shadertoy)
 *  - `manifest.json` (metadata, license/attribution, hash, dependencies)
 *  - `assets/` (copied local dependencies)
 *
 * Uses atomic temp-file writes and path-traversal guards.
 */
class LocalShaderStorage(
    private val rootDir: File
) {
    init {
        rootDir.mkdirs()
    }

    fun shaderDirectory(shaderId: String): File {
        val safeId = sanitizeId(shaderId)
        return File(rootDir, safeId)
    }

    fun writeShaderPackage(
        shaderId: String,
        name: String,
        format: ShaderFormat,
        author: String,
        description: String,
        license: String,
        version: String,
        category: String,
        tags: List<String>,
        rawSource: String,
        dependencies: List<String>,
        createdAtEpochMs: Long,
        extraAssets: Map<String, ByteArray> = emptyMap()
    ): Result<StoredShaderPackageInfo> = runCatching {
        rootDir.mkdirs()
        val dir = shaderDirectory(shaderId)
        if (!dir.exists() && !dir.mkdirs()) {
            throw IllegalStateException("Unable to create shader directory for $shaderId")
        }
        val assetsDir = File(dir, ASSETS_DIR_NAME).apply { mkdirs() }

        for ((rawAssetName, bytes) in extraAssets) {
            val safeName = sanitizeAssetFileName(rawAssetName)
            val assetTarget = File(assetsDir, safeName)
            writeBytesAtomically(assetTarget, bytes)
        }

        val canonicalSource = ShaderLibraryParser.canonicalizeSource(rawSource)
        val contentHash = ShaderLibraryParser.computeCanonicalHash(canonicalSource)
        val sourceFileName = when {
            format == ShaderFormat.ISF_GLSL -> ISF_SOURCE_FILE
            canonicalSource.trimStart().startsWith("{") -> SHADERTOY_PACKAGE_FILE
            else -> SHADERTOY_SOURCE_FILE
        }

        val sourceFile = File(dir, sourceFileName)
        writeBytesAtomically(sourceFile, canonicalSource.toByteArray(Charsets.UTF_8))

        val manifestJson = buildManifestJson(
            shaderId = sanitizeId(shaderId),
            name = name,
            format = format,
            author = author,
            description = description,
            license = license,
            version = version,
            category = category,
            tags = tags,
            contentHash = contentHash,
            sourceFileName = sourceFileName,
            dependencies = dependencies,
            createdAtEpochMs = createdAtEpochMs
        )
        val manifestFile = File(dir, MANIFEST_FILE)
        writeBytesAtomically(manifestFile, manifestJson.toByteArray(Charsets.UTF_8))

        val availableAssets = listAssets(shaderId)
        StoredShaderPackageInfo(
            packageDirPath = dir.absolutePath,
            sourceFilePath = sourceFile.absolutePath,
            manifestFilePath = manifestFile.absolutePath,
            contentHash = contentHash,
            availableAssets = availableAssets
        )
    }

    fun readAndVerifySource(
        shaderId: String,
        sourceFilePath: String?,
        expectedHash: String?
    ): StoredShaderReadResult {
        val dir = runCatching { shaderDirectory(shaderId) }.getOrNull()
        val availableAssets = runCatching { listAssets(shaderId) }.getOrDefault(emptySet())
        val candidateFile = resolveReadableSourceFile(dir, sourceFilePath)
            ?: return StoredShaderReadResult(
                sourceText = null,
                isSourceMissing = true,
                isCorrupted = false,
                actualHash = null,
                availableAssets = availableAssets
            )

        if (!candidateFile.exists() || !candidateFile.isFile) {
            return StoredShaderReadResult(
                sourceText = null,
                isSourceMissing = true,
                isCorrupted = false,
                actualHash = null,
                availableAssets = availableAssets
            )
        }

        return runCatching {
            val bytes = candidateFile.readBytes()
            if (bytes.isEmpty() || bytes.size > MAX_STORED_SOURCE_BYTES) {
                return@runCatching StoredShaderReadResult(
                    sourceText = null,
                    isSourceMissing = false,
                    isCorrupted = true,
                    actualHash = null,
                    availableAssets = availableAssets
                )
            }
            val text = bytes.toString(Charsets.UTF_8)
            val canonical = ShaderLibraryParser.canonicalizeSource(text)
            if (canonical.isBlank() || NON_PRINTABLE_CTRL.containsMatchIn(canonical)) {
                return@runCatching StoredShaderReadResult(
                    sourceText = null,
                    isSourceMissing = false,
                    isCorrupted = true,
                    actualHash = null,
                    availableAssets = availableAssets
                )
            }
            val actualHash = ShaderLibraryParser.computeCanonicalHash(canonical)
            val hashMismatch = !expectedHash.isNullOrBlank() &&
                !expectedHash.equals(actualHash, ignoreCase = true)

            StoredShaderReadResult(
                sourceText = canonical,
                isSourceMissing = false,
                isCorrupted = hashMismatch,
                actualHash = actualHash,
                availableAssets = availableAssets
            )
        }.getOrElse {
            StoredShaderReadResult(
                sourceText = null,
                isSourceMissing = false,
                isCorrupted = true,
                actualHash = null,
                availableAssets = availableAssets
            )
        }
    }

    fun copyAssetBytes(
        shaderId: String,
        assetFileName: String,
        bytes: ByteArray
    ): Result<String> = runCatching {
        if (bytes.isEmpty() || bytes.size > MAX_ASSET_BYTES) {
            throw IllegalArgumentException("Asset size out of allowed bounds.")
        }
        val dir = shaderDirectory(shaderId)
        val assetsDir = File(dir, ASSETS_DIR_NAME).apply { mkdirs() }
        val safeName = sanitizeAssetFileName(assetFileName)
        val dest = File(assetsDir, safeName)
        writeBytesAtomically(dest, bytes)
        "$ASSETS_DIR_NAME/$safeName"
    }

    fun listAssets(shaderId: String): Set<String> {
        val assetsDir = File(shaderDirectory(shaderId), ASSETS_DIR_NAME)
        if (!assetsDir.exists() || !assetsDir.isDirectory) return emptySet()
        return assetsDir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".tmp") }
            ?.map { it.name }
            ?.toSet()
            ?: emptySet()
    }

    fun deleteShaderDirectory(shaderId: String): Boolean {
        val dir = runCatching { shaderDirectory(shaderId) }.getOrNull() ?: return false
        if (!dir.exists()) return true
        return dir.deleteRecursively()
    }

    fun cleanupOrphanDirectories(validShaderIds: Set<String>): Int {
        if (!rootDir.exists() || !rootDir.isDirectory) return 0
        val normalizedValid = validShaderIds.mapNotNull { runCatching { sanitizeId(it) }.getOrNull() }.toSet()
        var removedCount = 0
        val children = rootDir.listFiles() ?: return 0
        for (child in children) {
            if (!child.isDirectory) continue
            if (child.name.startsWith(".")) continue
            if (child.name !in normalizedValid) {
                if (child.deleteRecursively()) {
                    removedCount++
                }
            }
        }
        return removedCount
    }

    private fun resolveReadableSourceFile(dir: File?, explicitPath: String?): File? {
        val rootCanonical = runCatching { rootDir.canonicalFile }.getOrNull()
        if (!explicitPath.isNullOrBlank()) {
            val file = File(explicitPath)
            val fileCanonical = runCatching { file.canonicalFile }.getOrNull()
            if (rootCanonical != null &&
                fileCanonical != null &&
                fileCanonical.path.startsWith(rootCanonical.path)
            ) {
                if (file.exists()) return file
                return file
            }
        }
        if (dir != null && dir.exists()) {
            val candidates = listOf(
                File(dir, ISF_SOURCE_FILE),
                File(dir, SHADERTOY_SOURCE_FILE),
                File(dir, SHADERTOY_PACKAGE_FILE)
            )
            return candidates.firstOrNull { it.exists() }
        }
        return null
    }

    private fun writeBytesAtomically(target: File, bytes: ByteArray) {
        val parent = target.parentFile ?: rootDir
        if (!parent.exists()) {
            parent.mkdirs()
        }
        val tmp = File.createTempFile(".write_", ".tmp", parent)
        try {
            FileOutputStream(tmp).use { fos ->
                fos.write(bytes)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            try {
                Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
                )
            } catch (_: Throwable) {
                Files.move(
                    tmp.toPath(),
                    target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
        } finally {
            if (tmp.exists()) {
                tmp.delete()
            }
        }
    }

    private fun buildManifestJson(
        shaderId: String,
        name: String,
        format: ShaderFormat,
        author: String,
        description: String,
        license: String,
        version: String,
        category: String,
        tags: List<String>,
        contentHash: String,
        sourceFileName: String,
        dependencies: List<String>,
        createdAtEpochMs: Long
    ): String = buildString {
        appendLine("{")
        append("  \"id\": ").append(ShaderMetadataCodec.jsonEscape(shaderId)).appendLine(",")
        append("  \"name\": ").append(ShaderMetadataCodec.jsonEscape(name)).appendLine(",")
        append("  \"format\": ").append(ShaderMetadataCodec.jsonEscape(format.name)).appendLine(",")
        append("  \"author\": ").append(ShaderMetadataCodec.jsonEscape(author)).appendLine(",")
        append("  \"description\": ").append(ShaderMetadataCodec.jsonEscape(description)).appendLine(",")
        append("  \"license\": ").append(ShaderMetadataCodec.jsonEscape(license)).appendLine(",")
        append("  \"version\": ").append(ShaderMetadataCodec.jsonEscape(version)).appendLine(",")
        append("  \"category\": ").append(ShaderMetadataCodec.jsonEscape(category)).appendLine(",")
        append("  \"contentHash\": ").append(ShaderMetadataCodec.jsonEscape(contentHash)).appendLine(",")
        append("  \"sourceFileName\": ").append(ShaderMetadataCodec.jsonEscape(sourceFileName)).appendLine(",")
        append("  \"createdAtEpochMs\": ").append(createdAtEpochMs).appendLine(",")
        append("  \"tags\": [")
        append(tags.joinToString(", ") { ShaderMetadataCodec.jsonEscape(it) })
        appendLine("],")
        append("  \"dependencies\": [")
        append(dependencies.joinToString(", ") { ShaderMetadataCodec.jsonEscape(it) })
        appendLine("]")
        append("}")
    }

    private fun sanitizeId(shaderId: String): String {
        val trimmed = shaderId.trim()
        require(SAFE_ID_REGEX.matches(trimmed)) {
            "Invalid local shader id '$shaderId'."
        }
        return trimmed
    }

    private fun sanitizeAssetFileName(rawName: String): String {
        val base = rawName.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = base.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(96)
        require(cleaned.isNotEmpty() && cleaned != "." && cleaned != "..") {
            "Invalid shader asset name '$rawName'."
        }
        return cleaned
    }

    companion object {
        const val ISF_SOURCE_FILE = "shader.fs"
        const val SHADERTOY_SOURCE_FILE = "shader.glsl"
        const val SHADERTOY_PACKAGE_FILE = "shader_package.json"
        const val MANIFEST_FILE = "manifest.json"
        const val ASSETS_DIR_NAME = "assets"
        private const val MAX_STORED_SOURCE_BYTES = 2 * 1024 * 1024
        private const val MAX_ASSET_BYTES = 16 * 1024 * 1024
        private val SAFE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{1,96}$")
        private val NON_PRINTABLE_CTRL = Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]")
    }
}
