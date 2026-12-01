package com.auralis.audio.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.auralis.audio.data.local.db.MilkDropPresetDao
import com.auralis.audio.data.local.db.MilkDropPresetEntity
import com.auralis.audio.domain.model.MilkDropCompatibilityStatus
import com.auralis.audio.domain.model.MilkDropImportSummary
import com.auralis.audio.domain.model.MilkDropPresetInfo
import com.auralis.audio.visualization.BuiltInMilkDropPresets
import com.auralis.audio.visualization.MilkDropCollectionSplitter
import com.auralis.audio.visualization.MilkDropPresetParser
import com.auralis.audio.visualization.ParsedMilkDropPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.Charset
import java.security.MessageDigest

/**
 * Manages MilkDrop `.milk` preset and `.txt` preset-collection container storage, SAF file &
 * folder importing, local verbatim file preservation (`filesDir/milkdrop_presets/`), built-in
 * seeding, favorites, and parsing.
 */
class MilkDropPresetRepository(
    context: Context,
    private val dao: MilkDropPresetDao
) {
    private val appContext = context.applicationContext
    private val presetStorageDir = File(appContext.filesDir, "milkdrop_presets").apply {
        if (!exists()) mkdirs()
    }

    val presets: Flow<List<MilkDropPresetInfo>> = dao.observeAll().map { rows ->
        rows.map { it.toDomain() }
    }

    suspend fun ensureSeededDefaults() {
        val builtIns = BuiltInMilkDropPresets.entries.mapNotNull { entry ->
            val parsed = MilkDropPresetParser.parse(entry.rawMilk) ?: return@mapNotNull null
            val existing = dao.getById(entry.id)
            MilkDropPresetEntity(
                id = entry.id,
                name = parsed.name,
                author = parsed.author,
                collectionName = "Auralis Built-in",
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
        if (builtIns.isNotEmpty()) {
            dao.upsertAll(builtIns)
        }
    }

    suspend fun readParsedPreset(preset: MilkDropPresetInfo): ParsedMilkDropPreset? =
        withContext(Dispatchers.IO) {
            val rawText = if (preset.isBuiltIn) {
                BuiltInMilkDropPresets.entries.find { it.id == preset.id }?.rawMilk
            } else {
                val localFile = preset.localCopyPath?.let(::File)?.takeIf { it.exists() && it.canRead() }
                if (localFile != null) {
                    localFile.readText(Charsets.UTF_8)
                } else {
                    preset.sourceUri?.let { uriStr ->
                        runCatching {
                            appContext.contentResolver.openInputStream(Uri.parse(uriStr))?.use { stream ->
                                stream.readBytes().toString(Charsets.UTF_8)
                            }
                        }.getOrNull()
                    }
                }
            } ?: return@withContext null

            MilkDropPresetParser.parse(
                rawContent = rawText,
                fallbackName = preset.name,
                fallbackAuthor = preset.author
            )
        }

    suspend fun importMilkDropFiles(uris: List<Uri>): MilkDropImportSummary =
        withContext(Dispatchers.IO) {
            var imported = 0
            var partial = 0
            var skipped = 0
            val entities = mutableListOf<MilkDropPresetEntity>()

            for (uri in uris) {
                runCatching {
                    appContext.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val fileName = queryDisplayName(uri) ?: "preset.milk"
                val lower = fileName.lowercase()
                if (!lower.endsWith(".milk") && !lower.endsWith(".txt")) {
                    skipped++
                    continue
                }
                val batch = importUriPresets(
                    uri = uri,
                    fileName = fileName,
                    collectionName = "Imported Files",
                    relativePath = fileName
                )
                if (batch.isEmpty()) {
                    skipped++
                } else {
                    for (outcome in batch) {
                        entities.add(outcome)
                        imported++
                        if (outcome.compatibility == MilkDropCompatibilityStatus.PARTIAL_SHADER_FALLBACK.name) {
                            partial++
                        }
                    }
                }
            }

            if (entities.isNotEmpty()) {
                dao.upsertAll(entities)
            }

            buildSummary(imported, partial, skipped)
        }

    suspend fun importMilkDropFolder(treeUri: Uri): MilkDropImportSummary =
        withContext(Dispatchers.IO) {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val root = DocumentFile.fromTreeUri(appContext, treeUri)
                ?: return@withContext MilkDropImportSummary(
                    skippedCount = 1,
                    message = "Unable to open selected folder."
                )

            val rootName = root.name?.ifBlank { null } ?: "Imported Folder"
            var imported = 0
            var partial = 0
            var skipped = 0
            val entities = mutableListOf<MilkDropPresetEntity>()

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
                        val batch = importUriPresets(
                            uri = child.uri,
                            fileName = name,
                            collectionName = collection,
                            relativePath = relPath
                        )
                        if (batch.isEmpty()) {
                            skipped++
                        } else {
                            for (entity in batch) {
                                entities.add(entity)
                                imported++
                                if (entity.compatibility == MilkDropCompatibilityStatus.PARTIAL_SHADER_FALLBACK.name) {
                                    partial++
                                }
                            }
                        }
                    }
                }
            }

            traverse(root, "", rootName)

            if (entities.isNotEmpty()) {
                dao.upsertAll(entities)
            }

            buildSummary(imported, partial, skipped)
        }

    private fun importUriPresets(
        uri: Uri,
        fileName: String,
        collectionName: String,
        relativePath: String
    ): List<MilkDropPresetEntity> {
        val rawBytes = runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return emptyList()

        if (rawBytes.isEmpty() || rawBytes.size > 8 * 1024 * 1024) {
            return emptyList()
        }

        // Preserve original file contents verbatim; decode ISO-8859-1 lossless 1:1 byte-to-char view
        val isoCharset = Charset.forName("ISO-8859-1")
        val rawText = rawBytes.toString(isoCharset)
        val entries = MilkDropCollectionSplitter.split(rawText, fileName)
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
            val id = "milk_imp_$stableHash"
            val destFile = File(presetStorageDir, "$id.milk")
            // Write exact untouched bytes locally so presets persist even if SAF source moves
            destFile.writeBytes(entryBytes)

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
                    sourceUri = uri.toString(),
                    localCopyPath = destFile.absolutePath,
                    isBuiltIn = false,
                    isFavorite = false,
                    compatibility = parsed.compatibility.name,
                    compatibilityNote = parsed.compatibilityNote,
                    importedAtEpochMs = System.currentTimeMillis()
                )
            )
        }

        return result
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

    private fun queryDisplayName(uri: Uri): String? {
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
        return uri.lastPathSegment
    }

    private fun sha256Short(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    private fun buildSummary(imported: Int, partial: Int, skipped: Int): MilkDropImportSummary {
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
            message = msg
        )
    }
}
