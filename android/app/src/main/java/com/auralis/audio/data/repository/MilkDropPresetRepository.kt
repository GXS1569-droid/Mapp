package com.auralis.audio.data.repository

import android.content.Context
import android.content.Intent
import android.content.res.AssetManager
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.auralis.audio.data.local.db.MilkDropPresetDao
import com.auralis.audio.data.local.db.MilkDropPresetEntity
import com.auralis.audio.domain.model.MilkDropCompatibilityStatus
import com.auralis.audio.domain.model.MilkDropImportSummary
import com.auralis.audio.domain.model.MilkDropPresetInfo
import com.auralis.audio.visualization.BuiltInMilkDropPresets
import com.auralis.audio.visualization.ExtractedMilkDropEntry
import com.auralis.audio.visualization.MilkDropCollectionSplitter
import com.auralis.audio.visualization.MilkDropPresetParser
import com.auralis.audio.visualization.ParsedMilkDropPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.Charset
import java.security.MessageDigest

internal interface MilkDropAssetSource {
    fun list(path: String): List<String>
    fun openBytes(path: String): ByteArray?
}

internal interface MilkDropUriReader {
    fun takePersistableReadPermission(uriString: String)
    fun queryDisplayName(uriString: String): String?
    fun readBytes(uriString: String): ByteArray?
}

private class AndroidMilkDropAssetSource(
    private val assetManager: AssetManager,
    private val maxBytes: Int
) : MilkDropAssetSource {
    override fun list(path: String): List<String> {
        return runCatching { assetManager.list(path)?.toList().orEmpty() }
            .getOrDefault(emptyList())
    }

    override fun openBytes(path: String): ByteArray? {
        return runCatching {
            assetManager.open(path).use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) return null
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        }.getOrNull()
    }
}

private class AndroidMilkDropUriReader(
    context: Context
) : MilkDropUriReader {
    internal val appContext: Context = context.applicationContext

    override fun takePersistableReadPermission(uriString: String) {
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                Uri.parse(uriString),
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    override fun queryDisplayName(uriString: String): String? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        }
        return uri.lastPathSegment
    }

    override fun readBytes(uriString: String): ByteArray? {
        return runCatching {
            val uri = Uri.parse(uriString)
            appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull()
    }
}

/**
 * Manages MilkDrop `.milk` preset and `.txt` preset-collection container storage, bundled
 * `assets/milk_presets/` discovery, SAF file & folder importing, local verbatim file preservation
 * (`filesDir/milkdrop_presets/`), built-in seeding, favorites, and parsing.
 */
class MilkDropPresetRepository internal constructor(
    private val dao: MilkDropPresetDao,
    private val presetStorageDir: File,
    private val assetSource: MilkDropAssetSource,
    private val uriReader: MilkDropUriReader
) {
    constructor(
        context: Context,
        dao: MilkDropPresetDao
    ) : this(
        dao = dao,
        presetStorageDir = File(context.applicationContext.filesDir, "milkdrop_presets").apply {
            if (!exists()) mkdirs()
        },
        assetSource = AndroidMilkDropAssetSource(
            assetManager = context.applicationContext.assets,
            maxBytes = MAX_PRESET_FILE_BYTES
        ),
        uriReader = AndroidMilkDropUriReader(context.applicationContext)
    )

    companion object {
        internal const val ASSET_PRESETS_ROOT = "milk_presets"
        internal const val ASSET_URI_PREFIX = "asset://"
        internal const val ASSET_ID_PREFIX = "milk_asset_"
        internal const val IMPORTED_ID_PREFIX = "milk_imp_"
        internal const val BUILTIN_COLLECTION_NAME = "Auralis Built-in"
        internal const val ASSET_DEFAULT_COLLECTION_NAME = "Auralis Bundled"
        internal const val MAX_PRESET_FILE_BYTES = 8 * 1024 * 1024

        internal fun buildAssetPresetId(entryRelativePath: String): String {
            val canonical = "$ASSET_PRESETS_ROOT/$entryRelativePath"
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(canonical.toByteArray(Charsets.UTF_8))
            return ASSET_ID_PREFIX + digest.take(12).joinToString("") { "%02x".format(it) }
        }
    }

    val presets: Flow<List<MilkDropPresetInfo>> = dao.observeAll().map { rows ->
        rows.map { it.toDomain() }
    }

    suspend fun ensureSeededDefaults(): Unit = withContext(Dispatchers.IO) {
        val builtIns = BuiltInMilkDropPresets.entries.mapNotNull { entry ->
            val parsed = MilkDropPresetParser.parse(entry.rawMilk) ?: return@mapNotNull null
            val existing = dao.getById(entry.id)
            MilkDropPresetEntity(
                id = entry.id,
                name = parsed.name,
                author = parsed.author,
                collectionName = BUILTIN_COLLECTION_NAME,
                relativePath = "${entry.id}.milk",
                sourceUri = null,
                localCopyPath = null,
                isBuiltIn = true,
                isFavorite = existing?.isFavorite ?: false,
                compatibility = parsed.compatibility.name,
                compatibilityNote = parsed.compatibilityNote,
                importedAtEpochMs = existing?.importedAtEpochMs ?: 0L
            )
        }

        val assetPresets = discoverAssetPresets().map { entity ->
            val existing = dao.getById(entity.id)
            if (existing != null) {
                entity.copy(
                    isFavorite = existing.isFavorite,
                    importedAtEpochMs = existing.importedAtEpochMs
                )
            } else {
                entity
            }
        }

        val allSeeded = builtIns + assetPresets
        if (allSeeded.isNotEmpty()) {
            dao.upsertAll(allSeeded)
        }
    }

    suspend fun readParsedPreset(preset: MilkDropPresetInfo): ParsedMilkDropPreset? =
        withContext(Dispatchers.IO) {
            val assetPath = resolveAssetPath(preset)
            val rawText = when {
                assetPath != null -> readAssetPresetText(preset, assetPath)
                preset.isBuiltIn && !preset.id.startsWith(ASSET_ID_PREFIX) ->
                    BuiltInMilkDropPresets.entries.find { it.id == preset.id }?.rawMilk
                else -> valOrNullBytes(preset)?.let(::decodePresetBytes)
            } ?: return@withContext null

            MilkDropPresetParser.parse(
                rawContent = rawText,
                fallbackName = preset.name,
                fallbackAuthor = preset.author
            )
        }

    private fun resolveAssetPath(preset: MilkDropPresetInfo): String? {
        val uri = preset.sourceUri ?: return null
        if (!uri.startsWith(ASSET_URI_PREFIX)) return null
        val path = uri.removePrefix(ASSET_URI_PREFIX).trimStart('/')
        if (path.isBlank() || path.contains("..")) return null
        if (path != ASSET_PRESETS_ROOT && !path.startsWith("$ASSET_PRESETS_ROOT/")) return null
        return path
    }

    private fun readAssetPresetText(preset: MilkDropPresetInfo, assetPath: String): String? {
        val rawBytes = assetSource.openBytes(assetPath) ?: return null
        val rawText = decodePresetBytes(rawBytes)
        val isCollection = assetPath.lowercase().endsWith(".txt") || preset.relativePath.contains("::")
        if (!isCollection) {
            return rawText
        }

        val fileName = assetPath.substringAfterLast('/')
        val relBase = assetPath
            .removePrefix("$ASSET_PRESETS_ROOT/")
            .trimStart('/')
        val entries = MilkDropCollectionSplitter.split(rawText, fileName)
        val seenNames = mutableMapOf<String, Int>()
        for (entry in entries) {
            val entryRelPath = buildContainerEntryRelativePath(relBase, entry, seenNames)
            val candidateId = buildAssetPresetId(entryRelPath)
            if (candidateId == preset.id || entryRelPath == preset.relativePath) {
                return entry.rawMilk
            }
        }
        return null
    }

    private fun discoverAssetPresets(): List<MilkDropPresetEntity> {
        val discovered = mutableListOf<MilkDropPresetEntity>()

        fun traverse(assetDir: String, relativeDir: String, collection: String) {
            val children = assetSource.list(assetDir).sorted()
            for (name in children) {
                if (name.isBlank() || name == ".gitkeep" || name.startsWith(".")) continue
                val childAssetPath = if (assetDir.isEmpty()) name else "$assetDir/$name"
                val childRelPath = if (relativeDir.isEmpty()) name else "$relativeDir/$name"

                val nested = assetSource.list(childAssetPath)
                if (nested.isNotEmpty()) {
                    traverse(
                        assetDir = childAssetPath,
                        relativeDir = childRelPath,
                        collection = name
                    )
                    continue
                }

                val lower = name.lowercase()
                if (!lower.endsWith(".milk") && !lower.endsWith(".txt")) continue

                val rawBytes = assetSource.openBytes(childAssetPath) ?: continue
                if (rawBytes.isEmpty()) continue

                val rawText = decodePresetBytes(rawBytes)
                val entries = if (lower.endsWith(".txt")) {
                    MilkDropCollectionSplitter.split(rawText, name)
                } else {
                    listOf(
                        ExtractedMilkDropEntry(
                            fileName = name,
                            fallbackName = name.substringBeforeLast('.').ifBlank { "Bundled Preset" },
                            rawMilk = rawText,
                            fromContainer = false
                        )
                    )
                }
                if (entries.isEmpty()) continue

                val seenNames = mutableMapOf<String, Int>()
                for (entry in entries) {
                    val parsed = MilkDropPresetParser.parse(
                        rawContent = entry.rawMilk,
                        fallbackName = entry.fallbackName,
                        fallbackAuthor = "Auralis Assets"
                    ) ?: continue

                    val entryRelPath = if (entry.fromContainer) {
                        buildContainerEntryRelativePath(childRelPath, entry, seenNames)
                    } else {
                        childRelPath
                    }
                    val entryCollection = if (entry.fromContainer) {
                        name.substringBeforeLast('.').ifBlank { collection }
                    } else {
                        collection
                    }

                    discovered.add(
                        MilkDropPresetEntity(
                            id = buildAssetPresetId(entryRelPath),
                            name = parsed.name,
                            author = parsed.author,
                            collectionName = entryCollection,
                            relativePath = entryRelPath,
                            sourceUri = "$ASSET_URI_PREFIX$ASSET_PRESETS_ROOT/$childRelPath",
                            localCopyPath = null,
                            isBuiltIn = true,
                            isFavorite = false,
                            compatibility = parsed.compatibility.name,
                            compatibilityNote = parsed.compatibilityNote,
                            importedAtEpochMs = 0L
                        )
                    )
                }
            }
        }

        traverse(
            assetDir = ASSET_PRESETS_ROOT,
            relativeDir = "",
            collection = ASSET_DEFAULT_COLLECTION_NAME
        )
        return discovered
    }

    private fun buildContainerEntryRelativePath(
        containerRelPath: String,
        entry: ExtractedMilkDropEntry,
        seenNames: MutableMap<String, Int>
    ): String {
        val count = seenNames.getOrDefault(entry.fileName, 0)
        seenNames[entry.fileName] = count + 1
        return if (count == 0) {
            "$containerRelPath::${entry.fileName}"
        } else {
            "$containerRelPath::${entry.fileName}#$count"
        }
    }

    private fun valOrNullBytes(preset: MilkDropPresetInfo): ByteArray? {
        val localFile = preset.localCopyPath?.let(::File)?.takeIf { it.exists() && it.canRead() }
        if (localFile != null) {
            return runCatching { localFile.readBytes() }.getOrNull()
        }
        return preset.sourceUri
            ?.takeUnless { it.startsWith(ASSET_URI_PREFIX) }
            ?.let { uriReader.readBytes(it) }
    }

    private fun decodePresetBytes(bytes: ByteArray): String {
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            bytes.toString(Charset.forName("ISO-8859-1"))
        }
    }

    suspend fun inspectCompatibilityNotes(preset: MilkDropPresetInfo): List<String> =
        withContext(Dispatchers.IO) {
            val parsed = readParsedPreset(preset) ?: return@withContext emptyList()
            buildList {
                parsed.partialFeatures.forEach { add("Partial fallback: $it") }
                parsed.unsupportedFeatures.forEach { add("Unsupported: $it") }
                if (parsed.missingTextureRefs.isNotEmpty()) {
                    add("Missing textures: ${parsed.missingTextureRefs.joinToString(", ")}")
                }
            }
        }

    suspend fun importMilkDropFiles(uris: List<Uri>): MilkDropImportSummary =
        importUriStrings(uris.map { it.toString() })

    internal suspend fun importUriStrings(uriStrings: List<String>): MilkDropImportSummary =
        withContext(Dispatchers.IO) {
            var imported = 0
            var partial = 0
            var skipped = 0
            val errors = mutableListOf<String>()
            val entitiesById = LinkedHashMap<String, MilkDropPresetEntity>()

            for (uriStr in uriStrings) {
                uriReader.takePersistableReadPermission(uriStr)
                val fileName = uriReader.queryDisplayName(uriStr) ?: "preset.milk"
                val lower = fileName.lowercase()
                if (!lower.endsWith(".milk") && !lower.endsWith(".txt")) {
                    skipped++
                    if (errors.size < 8) errors.add("$fileName: expected .milk or .txt file")
                    continue
                }
                val outcome = importSourcePresets(
                    sourceUri = uriStr,
                    fileName = fileName,
                    collectionName = "Imported Files",
                    relativePath = fileName
                )
                if (outcome.presets.isEmpty()) {
                    skipped++
                    if (errors.size < 8) {
                        errors.add("$fileName: ${outcome.errorReason ?: "invalid or empty preset"}")
                    }
                } else {
                    for (entity in outcome.presets) {
                        if (!entitiesById.containsKey(entity.id)) {
                            imported++
                            if (entity.compatibility == MilkDropCompatibilityStatus.PARTIAL_SHADER_FALLBACK.name) {
                                partial++
                            }
                        }
                        entitiesById[entity.id] = entity
                    }
                }
            }

            if (entitiesById.isNotEmpty()) {
                dao.upsertAll(entitiesById.values.toList())
            }

            buildSummary(imported, partial, skipped, errors)
        }

    private data class DiscoveredSafPresetFile(
        val uriString: String,
        val fileName: String,
        val collectionName: String,
        val relativePath: String
    )

    suspend fun importMilkDropFolder(treeUri: Uri): MilkDropImportSummary =
        withContext(Dispatchers.IO) {
            val treeUriStr = treeUri.toString()
            uriReader.takePersistableReadPermission(treeUriStr)
            val root = DocumentFile.fromTreeUri(
                requireNotNull((uriReader as? AndroidMilkDropUriReader)?.appContext) {
                    "Folder import requires an Android Context-backed repository."
                },
                treeUri
            ) ?: return@withContext MilkDropImportSummary(
                skippedCount = 1,
                message = "Unable to open selected folder.",
                errorDetails = listOf("Selected SAF tree URI could not be opened or permission was denied.")
            )

            val rootName = root.name?.ifBlank { null } ?: "Imported Folder"
            val discoveredFiles = mutableListOf<DiscoveredSafPresetFile>()

            fun traverse(dir: DocumentFile, currentPath: String, collection: String) {
                for (child in dir.listFiles()) {
                    if (child.isDirectory) {
                        val subName = child.name ?: "Collection"
                        val nextPath = if (currentPath.isEmpty()) subName else "$currentPath/$subName"
                        traverse(child, nextPath, subName)
                    } else if (child.isFile) {
                        val name = child.name ?: continue
                        val lower = name.lowercase()
                        if (!lower.endsWith(".milk") && !lower.endsWith(".txt")) continue
                        val relPath = if (currentPath.isEmpty()) name else "$currentPath/$name"
                        discoveredFiles.add(
                            DiscoveredSafPresetFile(
                                uriString = child.uri.toString(),
                                fileName = name,
                                collectionName = collection,
                                relativePath = relPath
                            )
                        )
                    }
                }
            }

            traverse(root, "", rootName)

            var imported = 0
            var partial = 0
            var skipped = 0
            val errors = mutableListOf<String>()
            val entitiesById = LinkedHashMap<String, MilkDropPresetEntity>()

            for (file in discoveredFiles) {
                val outcome = importSourcePresets(
                    sourceUri = file.uriString,
                    fileName = file.fileName,
                    collectionName = file.collectionName,
                    relativePath = file.relativePath
                )
                if (outcome.presets.isEmpty()) {
                    skipped++
                    if (errors.size < 8) {
                        errors.add("${file.relativePath}: ${outcome.errorReason ?: "invalid or empty preset"}")
                    }
                } else {
                    for (entity in outcome.presets) {
                        if (!entitiesById.containsKey(entity.id)) {
                            imported++
                            if (entity.compatibility == MilkDropCompatibilityStatus.PARTIAL_SHADER_FALLBACK.name) {
                                partial++
                            }
                        }
                        entitiesById[entity.id] = entity
                    }
                }
            }

            if (entitiesById.isNotEmpty()) {
                dao.upsertAll(entitiesById.values.toList())
            }

            buildSummary(imported, partial, skipped, errors)
        }

    private data class ImportUriOutcome(
        val presets: List<MilkDropPresetEntity>,
        val errorReason: String? = null
    )

    private suspend fun importSourcePresets(
        sourceUri: String,
        fileName: String,
        collectionName: String,
        relativePath: String
    ): ImportUriOutcome {
        val rawBytes = uriReader.readBytes(sourceUri)
            ?: return ImportUriOutcome(emptyList(), "could not read file stream")

        if (rawBytes.isEmpty()) {
            return ImportUriOutcome(emptyList(), "file is empty")
        }
        if (rawBytes.size > MAX_PRESET_FILE_BYTES) {
            return ImportUriOutcome(emptyList(), "exceeds 8 MB size limit")
        }

        // Preserve original file contents verbatim; decode ISO-8859-1 lossless 1:1 byte-to-char view
        val isoCharset = Charset.forName("ISO-8859-1")
        val rawText = rawBytes.toString(isoCharset)
        val entries = MilkDropCollectionSplitter.split(rawText, fileName)
        if (entries.isEmpty()) {
            return ImportUriOutcome(emptyList(), "no preset entries found")
        }
        val result = mutableListOf<MilkDropPresetEntity>()

        for (entry in entries) {
            val parsed = MilkDropPresetParser.parse(
                rawContent = entry.rawMilk,
                fallbackName = entry.fallbackName,
                fallbackAuthor = "Imported"
            ) ?: continue

            val entryBytes = if (entry.fromContainer) {
                entry.rawMilk.toByteArray(isoCharset)
            } else {
                rawBytes
            }
            val stableHash = sha256Short(entryBytes)
            val id = "$IMPORTED_ID_PREFIX$stableHash"
            val destFile = File(presetStorageDir, "$id.milk")
            // Write exact untouched bytes locally so presets persist even if SAF source moves
            destFile.writeBytes(entryBytes)

            val existing = dao.getById(id)

            val entryCollection = if (entry.fromContainer) {
                fileName.substringBeforeLast('.').ifBlank { collectionName }
            } else {
                collectionName
            }
            val entryRelativePath = if (entry.fromContainer) {
                "$relativePath::${entry.fileName}"
            } else {
                relativePath
            }

            result.add(
                MilkDropPresetEntity(
                    id = id,
                    name = parsed.name,
                    author = parsed.author,
                    collectionName = entryCollection,
                    relativePath = entryRelativePath,
                    sourceUri = sourceUri,
                    localCopyPath = destFile.absolutePath,
                    isBuiltIn = existing?.isBuiltIn ?: false,
                    isFavorite = existing?.isFavorite ?: false,
                    compatibility = parsed.compatibility.name,
                    compatibilityNote = parsed.compatibilityNote,
                    importedAtEpochMs = existing?.importedAtEpochMs ?: System.currentTimeMillis()
                )
            )
        }

        return if (result.isEmpty()) {
            ImportUriOutcome(emptyList(), "no valid MilkDrop parameters or equations found")
        } else {
            ImportUriOutcome(result)
        }
    }

    suspend fun toggleFavorite(presetId: String) {
        val existing = dao.getById(presetId) ?: return
        dao.setFavorite(presetId, !existing.isFavorite)
    }

    suspend fun deleteImportedPreset(presetId: String) = withContext(Dispatchers.IO) {
        val existing = dao.getById(presetId) ?: return@withContext
        if (existing.isBuiltIn) return@withContext
        existing.localCopyPath?.let { path ->
            runCatching { File(path).delete() }
        }
        dao.deleteCustom(presetId)
    }

    private fun sha256Short(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    private fun buildSummary(
        imported: Int,
        partial: Int,
        skipped: Int,
        errors: List<String> = emptyList()
    ): MilkDropImportSummary {
        val msg = buildString {
            append("Imported $imported .milk preset")
            if (imported != 1) append('s')
            if (partial > 0) append(" ($partial using GLSL fallback for HLSL/textures)")
            if (skipped > 0) append(" · Skipped $skipped invalid/unsupported file(s)")
        }
        return MilkDropImportSummary(
            importedCount = imported,
            partialCount = partial,
            skippedCount = skipped,
            message = msg,
            errorDetails = errors
        )
    }
}
