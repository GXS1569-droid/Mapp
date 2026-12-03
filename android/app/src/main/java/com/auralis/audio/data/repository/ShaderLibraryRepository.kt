package com.auralis.audio.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.auralis.audio.data.local.db.LocalShaderDao
import com.auralis.audio.data.local.db.LocalShaderEntity
import com.auralis.audio.data.local.db.ShaderInputStateEntity
import com.auralis.audio.data.local.db.ShaderUserStateEntity
import com.auralis.audio.data.local.storage.LocalShaderStorage
import com.auralis.audio.domain.model.IsfCompatibilityStatus
import com.auralis.audio.domain.model.IsfInputValue
import com.auralis.audio.domain.model.IsfInputValueCodec
import com.auralis.audio.domain.model.IsfMetadataParser
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderDiagnostic
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderImportOutcome
import com.auralis.audio.domain.model.ShaderLibraryEntry
import com.auralis.audio.domain.model.ShaderLibraryParser
import com.auralis.audio.domain.model.ShaderLibraryQueryEngine
import com.auralis.audio.domain.model.ShaderMetadata
import com.auralis.audio.domain.model.ShaderMetadataCodec
import com.auralis.audio.domain.model.ShaderOrigin
import com.auralis.audio.domain.model.ShaderPassGraphBuilder
import com.auralis.audio.domain.model.ShaderPassKind
import com.auralis.audio.domain.model.ShaderPassSource
import com.auralis.audio.domain.model.ShaderThumbnailStatus
import com.auralis.audio.visualization.shader.BuiltInIsfShaders
import com.auralis.audio.visualization.shader.BuiltInTestShaders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Unified local shader library repository coordinating built-in Shadertoy/ISF shaders,
 * file-based app-private local shader packages, Room v8 metadata & user-curation persistence,
 * duplicate detection, integrity validation, and ISF input parameter state.
 */
class ShaderLibraryRepository(
    private val context: Context? = null,
    private val localShaderDao: LocalShaderDao? = null,
    private val storage: LocalShaderStorage? = context?.applicationContext?.let {
        LocalShaderStorage(File(it.filesDir, "shader_library"))
    },
    private val onThumbnailInvalidated: (String) -> Unit = {}
) {
    private val fallbackUserStates = MutableStateFlow<Map<String, ShaderUserStateEntity>>(emptyMap())
    private val fallbackLocalEntities = MutableStateFlow<Map<String, LocalShaderEntity>>(emptyMap())

    val libraryEntries: Flow<List<ShaderLibraryEntry>> = if (localShaderDao != null) {
        combine(
            localShaderDao.observeAllLocalShaders(),
            localShaderDao.observeAllUserStates()
        ) { localEntities, userStates ->
            withContext(Dispatchers.IO) {
                assembleLibraryEntries(
                    localEntities = localEntities,
                    userStateMap = userStates.associateBy { it.shaderId }
                )
            }
        }
    } else {
        combine(fallbackLocalEntities, fallbackUserStates) { localMap, userMap ->
            assembleLibraryEntries(
                localEntities = localMap.values.toList(),
                userStateMap = userMap
            )
        }
    }

    val allShaders: Flow<List<ShaderDefinition>>? = localShaderDao?.observeAllLocalShaders()?.let {
        libraryEntries.map { entries ->
            entries.filter { it.origin != ShaderOrigin.BUILT_IN || it.isAvailable }
                .map { it.definition }
        }
    }

    suspend fun getAllLibraryEntriesOnce(): List<ShaderLibraryEntry> = withContext(Dispatchers.IO) {
        val local = localShaderDao?.getAllLocalShadersOnce() ?: fallbackLocalEntities.value.values.toList()
        val states = localShaderDao?.getAllUserStatesOnce()?.associateBy { it.shaderId }
            ?: fallbackUserStates.value
        assembleLibraryEntries(local, states)
    }

    suspend fun getAllShadersOnce(): List<ShaderDefinition> =
        getAllLibraryEntriesOnce()
            .filter { it.origin != ShaderOrigin.BUILT_IN || it.isAvailable }
            .map { it.definition }

    suspend fun getAllMetadataOnce(): List<ShaderMetadata> =
        getAllLibraryEntriesOnce()
            .filter { it.origin != ShaderOrigin.BUILT_IN || it.isAvailable }
            .map { it.toShaderMetadata() }

    suspend fun resolveEntryById(id: String?): ShaderLibraryEntry? = withContext(Dispatchers.IO) {
        if (id.isNullOrBlank()) return@withContext null
        val userState = getUserStateOnce(id)
        BuiltInTestShaders.findByIdOrNull(id)?.let { builtIn ->
            return@withContext builtInToEntry(builtIn, userState)
        }
        val entity = localShaderDao?.getLocalShaderById(id) ?: fallbackLocalEntities.value[id]
            ?: return@withContext null
        localEntityToEntry(entity, userState)
    }

    suspend fun resolveShaderById(id: String?): ShaderDefinition? =
        resolveEntryById(id)?.takeIf { it.canActivateInVisualizer }?.definition

    suspend fun importShaderFromUri(uri: Uri): Result<ShaderImportOutcome> = withContext(Dispatchers.IO) {
        val appContext = context ?: return@withContext Result.failure(
            IllegalStateException("Context unavailable for SAF import")
        )
        try {
            val resolver = appContext.contentResolver
            val rawBytes = resolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size > MAX_SHADER_FILE_BYTES) {
                    throw IllegalArgumentException("Shader file exceeds 512 KB limit.")
                }
                bytes
            } ?: throw IllegalArgumentException("Unable to read selected shader file.")

            val rawSource = rawBytes.toString(Charsets.UTF_8)
            val displayName = resolveDisplayName(uri) ?: "Imported Shader"
            importShaderSource(
                name = displayName,
                rawSource = rawSource
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    suspend fun importShaderSource(
        name: String,
        rawSource: String,
        license: String? = null,
        extraAssets: Map<String, ByteArray> = emptyMap()
    ): Result<ShaderImportOutcome> = withContext(Dispatchers.IO) {
        val analysis = ShaderLibraryParser.analyzeForImport(
            rawSource = rawSource,
            displayNameHint = name,
            licenseHint = license,
            availableAssets = extraAssets.keys
        )
        if (!analysis.isValidForImport || analysis.definition == null) {
            return@withContext Result.failure(
                IllegalArgumentException(analysis.validationErrorMessage ?: "Invalid shader source.")
            )
        }

        // Duplicate detection by deterministic ID or canonical content hash
        val existingById = localShaderDao?.getLocalShaderById(analysis.stableId)
            ?: fallbackLocalEntities.value[analysis.stableId]
        val existingByHash = existingById ?: localShaderDao?.getLocalShaderByHash(analysis.contentHash)
            ?: fallbackLocalEntities.value.values.firstOrNull { it.contentHash == analysis.contentHash }

        if (existingByHash != null) {
            val existingEntry = localEntityToEntry(existingByHash, getUserStateOnce(existingByHash.id))
            if (!existingEntry.isSourceMissing && !existingEntry.isCorrupted) {
                return@withContext Result.success(
                    ShaderImportOutcome.Duplicate(
                        existingEntry = existingEntry,
                        incomingName = analysis.name
                    )
                )
            }
        }

        val now = System.currentTimeMillis()
        val createdAt = existingByHash?.createdAtEpochMs ?: now
        val writtenPkg = if (storage != null) {
            val writeRes = storage.writeShaderPackage(
                shaderId = analysis.stableId,
                name = analysis.name,
                format = analysis.format,
                author = analysis.author,
                description = analysis.description,
                license = analysis.license,
                version = analysis.version,
                category = analysis.category,
                tags = analysis.tags,
                rawSource = analysis.normalizedSource,
                dependencies = analysis.dependencyRefs,
                createdAtEpochMs = createdAt,
                extraAssets = extraAssets
            )
            if (writeRes.isFailure) {
                return@withContext Result.failure(
                    writeRes.exceptionOrNull() ?: IllegalStateException("Failed writing local shader files.")
                )
            }
            writeRes.getOrThrow()
        } else {
            null
        }

        val def = analysis.definition
        val entity = LocalShaderEntity(
            id = analysis.stableId,
            name = analysis.name,
            author = analysis.author,
            description = analysis.description,
            category = analysis.category,
            format = analysis.format.name,
            license = analysis.license,
            version = analysis.version,
            rawSource = if (storage == null) analysis.normalizedSource else "",
            compatibilityStatus = analysis.compatibilityStatus.name,
            createdAtEpochMs = createdAt,
            updatedAtEpochMs = now,
            origin = ShaderOrigin.LOCAL_IMPORT.name,
            contentHash = analysis.contentHash,
            sourceFilePath = writtenPkg?.sourceFilePath.orEmpty(),
            packageDirPath = writtenPkg?.packageDirPath.orEmpty(),
            thumbnailPath = existingByHash?.thumbnailPath.orEmpty(),
            dependenciesSerialized = ShaderMetadataCodec.encodeStringList(analysis.dependencyRefs),
            diagnosticsSerialized = ShaderMetadataCodec.encodeDiagnostics(analysis.diagnostics),
            defaultTagsSerialized = ShaderMetadataCodec.encodeStringList(analysis.tags),
            isFavorite = existingByHash?.isFavorite ?: false,
            userTagsSerialized = existingByHash?.userTagsSerialized.orEmpty(),
            userCategory = existingByHash?.userCategory.orEmpty(),
            lastUsedAtEpochMs = existingByHash?.lastUsedAtEpochMs ?: 0L,
            passCount = def.effectivePasses().size,
            inputCount = def.metadata.inputCount,
            isAudioReactive = analysis.isAudioReactive,
            usesFeedback = analysis.usesFeedback
        )

        try {
            persistLocalEntity(entity)
        } catch (ce: CancellationException) {
            if (existingByHash == null) {
                storage?.deleteShaderDirectory(analysis.stableId)
            }
            throw ce
        } catch (t: Throwable) {
            if (existingByHash == null) {
                storage?.deleteShaderDirectory(analysis.stableId)
            }
            return@withContext Result.failure(t)
        }

        val entry = localEntityToEntry(entity, getUserStateOnce(entity.id), preloadedSource = analysis.normalizedSource)
        Result.success(ShaderImportOutcome.Imported(entry))
    }

    suspend fun importIsfFromUri(uri: Uri): Result<ShaderDefinition> = withContext(Dispatchers.IO) {
        importShaderFromUri(uri).fold(
            onSuccess = { outcome ->
                val entry = when (outcome) {
                    is ShaderImportOutcome.Imported -> outcome.entry
                    is ShaderImportOutcome.Duplicate -> outcome.existingEntry
                }
                if (entry.format != ShaderFormat.ISF_GLSL) {
                    Result.failure(IllegalArgumentException("Selected file is ${entry.format.displayName}, not an ISF v2 shader."))
                } else {
                    Result.success(entry.definition)
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    suspend fun importIsfSource(
        name: String,
        rawSource: String,
        license: String = "Imported ISF"
    ): Result<ShaderDefinition> = withContext(Dispatchers.IO) {
        val doc = IsfMetadataParser.parse(rawSource)
        if (!doc.isValidMetadata) {
            val errMsg = doc.diagnostics.firstOrNull { it.isError }?.message
                ?: "Invalid ISF metadata header."
            return@withContext Result.failure(IllegalArgumentException(errMsg))
        }
        importShaderSource(
            name = name,
            rawSource = rawSource,
            license = license
        ).map { outcome ->
            when (outcome) {
                is ShaderImportOutcome.Imported -> outcome.entry.definition
                is ShaderImportOutcome.Duplicate -> outcome.existingEntry.definition
            }
        }
    }

    suspend fun deleteImportedShader(shaderId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        if (shaderId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Shader ID is blank."))
        }
        if (BuiltInTestShaders.findByIdOrNull(shaderId) != null) {
            return@withContext Result.failure(IllegalStateException("Built-in shaders cannot be deleted."))
        }
        val existing = localShaderDao?.getLocalShaderById(shaderId) ?: fallbackLocalEntities.value[shaderId]
            ?: return@withContext Result.success(false)
        if (ShaderOrigin.fromPersistedName(existing.origin) == ShaderOrigin.BUILT_IN) {
            return@withContext Result.failure(IllegalStateException("Built-in shaders cannot be deleted."))
        }

        // Delete DB records BEFORE removing local storage files
        if (localShaderDao != null) {
            val deletedCount = localShaderDao.deleteLocalShader(shaderId)
            localShaderDao.deleteInputState(shaderId)
            localShaderDao.deleteUserState(shaderId)
            if (deletedCount <= 0) {
                return@withContext Result.success(false)
            }
        } else {
            fallbackLocalEntities.value = fallbackLocalEntities.value - shaderId
            fallbackUserStates.value = fallbackUserStates.value - shaderId
        }

        storage?.deleteShaderDirectory(shaderId)
        onThumbnailInvalidated(shaderId)
        Result.success(true)
    }

    suspend fun deleteLocalShader(shaderId: String) {
        deleteImportedShader(shaderId)
    }

    suspend fun setBuiltInAvailable(shaderId: String, available: Boolean) = withContext(Dispatchers.IO) {
        if (BuiltInTestShaders.findByIdOrNull(shaderId) == null) return@withContext
        val current = getOrCreateUserState(shaderId)
        persistUserState(
            current.copy(
                isAvailable = available,
                updatedAtEpochMs = System.currentTimeMillis()
            )
        )
    }

    suspend fun restoreBuiltInShaders(): Int = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (localShaderDao != null) {
            val hiddenCount = localShaderDao.getAllUserStatesOnce().count { !it.isAvailable }
            localShaderDao.restoreAllAvailableStates(now)
            hiddenCount
        } else {
            var count = 0
            val updated = fallbackUserStates.value.mapValues { (_, st) ->
                if (!st.isAvailable) {
                    count++
                    st.copy(isAvailable = true, updatedAtEpochMs = now)
                } else st
            }
            fallbackUserStates.value = updated
            count
        }
    }

    suspend fun toggleFavorite(shaderId: String): Boolean = withContext(Dispatchers.IO) {
        val current = getOrCreateUserState(shaderId)
        val nextFav = !current.isFavorite
        setFavorite(shaderId, nextFav)
        nextFav
    }

    suspend fun setFavorite(shaderId: String, favorite: Boolean) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val current = getOrCreateUserState(shaderId)
        persistUserState(current.copy(isFavorite = favorite, updatedAtEpochMs = now))
        localShaderDao?.getLocalShaderById(shaderId)?.let { entity ->
            localShaderDao.upsertLocalShader(entity.copy(isFavorite = favorite))
        } ?: fallbackLocalEntities.value[shaderId]?.let { entity ->
            fallbackLocalEntities.value = fallbackLocalEntities.value + (shaderId to entity.copy(isFavorite = favorite))
        }
    }

    suspend fun recordShaderUsed(shaderId: String, timestampMs: Long = System.currentTimeMillis()) =
        withContext(Dispatchers.IO) {
            if (shaderId.isBlank()) return@withContext
            val current = getOrCreateUserState(shaderId)
            persistUserState(current.copy(lastUsedAtEpochMs = timestampMs, updatedAtEpochMs = timestampMs))
            localShaderDao?.getLocalShaderById(shaderId)?.let { entity ->
                localShaderDao.upsertLocalShader(entity.copy(lastUsedAtEpochMs = timestampMs))
            } ?: fallbackLocalEntities.value[shaderId]?.let { entity ->
                fallbackLocalEntities.value = fallbackLocalEntities.value + (shaderId to entity.copy(lastUsedAtEpochMs = timestampMs))
            }
        }

    suspend fun addUserTag(shaderId: String, tag: String) = withContext(Dispatchers.IO) {
        val clean = tag.trim()
        if (clean.isEmpty()) return@withContext
        val current = getOrCreateUserState(shaderId)
        val existing = ShaderMetadataCodec.decodeStringList(current.userTagsSerialized)
        val next = ShaderLibraryQueryEngine.normalizeTags(existing + clean)
        setUserTags(shaderId, next)
    }

    suspend fun removeUserTag(shaderId: String, tag: String) = withContext(Dispatchers.IO) {
        val clean = tag.trim()
        if (clean.isEmpty()) return@withContext
        val current = getOrCreateUserState(shaderId)
        val existing = ShaderMetadataCodec.decodeStringList(current.userTagsSerialized)
        val next = existing.filterNot { it.equals(clean, ignoreCase = true) }
        setUserTags(shaderId, next)
    }

    suspend fun setUserTags(shaderId: String, tags: List<String>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val normalized = ShaderLibraryQueryEngine.normalizeTags(tags)
        val encoded = ShaderMetadataCodec.encodeStringList(normalized)
        val current = getOrCreateUserState(shaderId)
        persistUserState(current.copy(userTagsSerialized = encoded, updatedAtEpochMs = now))
        localShaderDao?.getLocalShaderById(shaderId)?.let { entity ->
            localShaderDao.upsertLocalShader(entity.copy(userTagsSerialized = encoded))
        } ?: fallbackLocalEntities.value[shaderId]?.let { entity ->
            fallbackLocalEntities.value = fallbackLocalEntities.value + (shaderId to entity.copy(userTagsSerialized = encoded))
        }
    }

    suspend fun setUserCategory(shaderId: String, category: String?) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val clean = category?.trim().orEmpty()
        val current = getOrCreateUserState(shaderId)
        persistUserState(current.copy(userCategory = clean, updatedAtEpochMs = now))
        localShaderDao?.getLocalShaderById(shaderId)?.let { entity ->
            localShaderDao.upsertLocalShader(entity.copy(userCategory = clean))
        } ?: fallbackLocalEntities.value[shaderId]?.let { entity ->
            fallbackLocalEntities.value = fallbackLocalEntities.value + (shaderId to entity.copy(userCategory = clean))
        }
    }

    suspend fun updateThumbnailState(
        shaderId: String,
        thumbnailPath: String?,
        status: ShaderThumbnailStatus
    ) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val cleanPath = thumbnailPath.orEmpty()
        val current = getOrCreateUserState(shaderId)
        if (current.thumbnailPath == cleanPath && current.thumbnailStatus == status.name) return@withContext
        persistUserState(
            current.copy(
                thumbnailPath = cleanPath,
                thumbnailStatus = status.name,
                updatedAtEpochMs = now
            )
        )
        localShaderDao?.getLocalShaderById(shaderId)?.let { entity ->
            localShaderDao.upsertLocalShader(entity.copy(thumbnailPath = cleanPath))
        }
    }

    suspend fun attachAssetDependency(
        shaderId: String,
        assetFileName: String,
        assetBytes: ByteArray
    ): Result<String> = withContext(Dispatchers.IO) {
        val localStorage = storage ?: return@withContext Result.failure(
            IllegalStateException("Local storage unavailable.")
        )
        localStorage.copyAssetBytes(shaderId, assetFileName, assetBytes)
    }

    suspend fun cleanupOrphanStorageDirectories(): Int = withContext(Dispatchers.IO) {
        val localStorage = storage ?: return@withContext 0
        val validIds = buildSet {
            BuiltInTestShaders.allBuiltInShaders().forEach { add(it.metadata.id) }
            val local = localShaderDao?.getAllLocalShadersOnce() ?: fallbackLocalEntities.value.values
            local.forEach { add(it.id) }
        }
        localStorage.cleanupOrphanDirectories(validIds)
    }

    suspend fun loadInputValues(shader: ShaderDefinition): Map<String, IsfInputValue> =
        withContext(Dispatchers.IO) {
            val doc = shader.resolvedIsfDocument() ?: return@withContext emptyMap()
            val inputs = doc.metadata.inputs
            if (inputs.isEmpty()) return@withContext emptyMap()
            val saved = localShaderDao?.getInputState(shader.metadata.id)?.serializedInputs
            IsfInputValueCodec.deserialize(saved, inputs)
        }

    suspend fun saveInputValues(shaderId: String, values: Map<String, IsfInputValue>) =
        withContext(Dispatchers.IO) {
            if (shaderId.isBlank()) return@withContext
            val serialized = IsfInputValueCodec.serialize(values)
            localShaderDao?.upsertInputState(
                ShaderInputStateEntity(
                    shaderId = shaderId,
                    serializedInputs = serialized,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        }

    fun tryTakePersistableReadPermission(uri: Uri) {
        val appContext = context ?: return
        runCatching {
            appContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    fun resolveImageDisplayName(uri: Uri): String? = resolveDisplayName(uri)

    private fun resolveDisplayName(uri: Uri): String? {
        val appContext = context ?: return uri.lastPathSegment
        return runCatching {
            appContext.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull() ?: uri.lastPathSegment
    }

    private suspend fun getUserStateOnce(shaderId: String): ShaderUserStateEntity? {
        return localShaderDao?.getUserState(shaderId) ?: fallbackUserStates.value[shaderId]
    }

    private suspend fun getOrCreateUserState(shaderId: String): ShaderUserStateEntity {
        getUserStateOnce(shaderId)?.let { return it }
        val local = localShaderDao?.getLocalShaderById(shaderId) ?: fallbackLocalEntities.value[shaderId]
        return ShaderUserStateEntity(
            shaderId = shaderId,
            isFavorite = local?.isFavorite ?: false,
            userCategory = local?.userCategory.orEmpty(),
            userTagsSerialized = local?.userTagsSerialized.orEmpty(),
            lastUsedAtEpochMs = local?.lastUsedAtEpochMs ?: 0L,
            thumbnailPath = local?.thumbnailPath.orEmpty(),
            thumbnailStatus = ShaderThumbnailStatus.NOT_GENERATED.name,
            isAvailable = true,
            updatedAtEpochMs = 0L
        )
    }

    private suspend fun persistUserState(state: ShaderUserStateEntity) {
        if (localShaderDao != null) {
            localShaderDao.upsertUserState(state)
        } else {
            fallbackUserStates.value = fallbackUserStates.value + (state.shaderId to state)
        }
    }

    private suspend fun persistLocalEntity(entity: LocalShaderEntity) {
        if (localShaderDao != null) {
            localShaderDao.upsertLocalShader(entity)
        } else {
            fallbackLocalEntities.value = fallbackLocalEntities.value + (entity.id to entity)
        }
    }

    private suspend fun assembleLibraryEntries(
        localEntities: List<LocalShaderEntity>,
        userStateMap: Map<String, ShaderUserStateEntity>
    ): List<ShaderLibraryEntry> {
        val builtInEntries = BuiltInTestShaders.allBuiltInShaders().map { def ->
            builtInToEntry(def, userStateMap[def.metadata.id])
        }
        val localEntries = localEntities.map { entity ->
            localEntityToEntry(entity, userStateMap[entity.id])
        }
        return builtInEntries + localEntries
    }

    private fun builtInToEntry(
        def: ShaderDefinition,
        userState: ShaderUserStateEntity?
    ): ShaderLibraryEntry {
        val plan = ShaderPassGraphBuilder.build(def)
        val userCategory = userState?.userCategory?.takeIf { it.isNotBlank() }
        val userTags = ShaderMetadataCodec.decodeStringList(userState?.userTagsSerialized)
        val thumbPath = userState?.thumbnailPath?.takeIf { it.isNotBlank() }
        val thumbStatus = parseThumbnailStatus(userState?.thumbnailStatus, thumbPath)
        val meta = def.metadata

        val effectiveMeta = meta.copy(
            category = userCategory ?: meta.category,
            tags = ShaderLibraryQueryEngine.normalizeTags(meta.tags + userTags),
            supportsDeletion = false
        )

        return ShaderLibraryEntry(
            id = meta.id,
            name = meta.name,
            format = meta.format,
            description = meta.description,
            author = meta.author,
            license = meta.license,
            version = meta.version,
            origin = ShaderOrigin.BUILT_IN,
            defaultCategory = meta.category,
            userCategory = userCategory,
            defaultTags = meta.tags,
            userTags = userTags,
            isFavorite = userState?.isFavorite ?: false,
            createdAtEpochMs = 0L,
            updatedAtEpochMs = userState?.updatedAtEpochMs ?: 0L,
            lastUsedAtEpochMs = userState?.lastUsedAtEpochMs ?: 0L,
            thumbnailPath = thumbPath,
            thumbnailStatus = thumbStatus,
            sourceFilePath = null,
            packageDirPath = null,
            dependencyRefs = emptyList(),
            missingDependencies = emptyList(),
            contentHash = "",
            isInstalled = true,
            isAvailable = userState?.isAvailable ?: true,
            isSourceMissing = false,
            isCorrupted = false,
            supportsDeletion = false,
            compatibilityStatus = meta.compatibilityStatus,
            diagnostics = meta.diagnostics,
            isAudioReactive = meta.isAudioReactive,
            passCount = plan.executionOrder.size.coerceAtLeast(meta.passCount),
            inputCount = meta.inputCount,
            usesFeedback = plan.feedbackPasses.isNotEmpty(),
            definition = def.copy(metadata = effectiveMeta)
        )
    }

    private suspend fun localEntityToEntry(
        entity: LocalShaderEntity,
        userState: ShaderUserStateEntity?,
        preloadedSource: String? = null
    ): ShaderLibraryEntry {
        val format = runCatching { ShaderFormat.valueOf(entity.format) }.getOrDefault(ShaderFormat.ISF_GLSL)
        val origin = ShaderOrigin.fromPersistedName(entity.origin).let {
            if (it == ShaderOrigin.BUILT_IN) ShaderOrigin.LOCAL_IMPORT else it
        }
        val persistedDeps = ShaderMetadataCodec.decodeStringList(entity.dependenciesSerialized)
        val defaultTags = ShaderMetadataCodec.decodeStringList(entity.defaultTagsSerialized)
        val userCategory = userState?.userCategory?.takeIf { it.isNotBlank() }
            ?: entity.userCategory.takeIf { it.isNotBlank() }
        val userTags = ShaderMetadataCodec.decodeStringList(
            userState?.userTagsSerialized?.takeIf { it.isNotBlank() } ?: entity.userTagsSerialized
        )
        val isFavorite = userState?.isFavorite ?: entity.isFavorite
        val lastUsedAt = maxOf(userState?.lastUsedAtEpochMs ?: 0L, entity.lastUsedAtEpochMs)
        val thumbPath = (userState?.thumbnailPath?.takeIf { it.isNotBlank() }
            ?: entity.thumbnailPath.takeIf { it.isNotBlank() })
        val thumbStatus = parseThumbnailStatus(userState?.thumbnailStatus, thumbPath)

        var resolvedSource: String? = preloadedSource
        var isSourceMissing = false
        var isCorrupted = false
        var availableAssets = emptySet<String>()
        var updatedEntity = entity

        if (resolvedSource == null) {
            if (entity.sourceFilePath.isNotBlank() && storage != null) {
                val readRes = storage.readAndVerifySource(
                    shaderId = entity.id,
                    sourceFilePath = entity.sourceFilePath,
                    expectedHash = entity.contentHash.takeIf { it.isNotBlank() }
                )
                resolvedSource = readRes.sourceText
                isSourceMissing = readRes.isSourceMissing
                isCorrupted = readRes.isCorrupted
                availableAssets = readRes.availableAssets
            } else if (entity.rawSource.isNotBlank()) {
                // Seamless lazy migration of legacy v7 DB-inline local shader into app-private disk storage
                resolvedSource = entity.rawSource
                if (storage != null) {
                    val pkgRes = storage.writeShaderPackage(
                        shaderId = entity.id,
                        name = entity.name,
                        format = format,
                        author = entity.author,
                        description = entity.description,
                        license = entity.license,
                        version = entity.version,
                        category = entity.category,
                        tags = ShaderLibraryQueryEngine.normalizeTags(defaultTags + listOf(format.shortLabel.lowercase())),
                        rawSource = entity.rawSource,
                        dependencies = persistedDeps,
                        createdAtEpochMs = entity.createdAtEpochMs
                    ).getOrNull()
                    if (pkgRes != null) {
                        updatedEntity = entity.copy(
                            contentHash = pkgRes.contentHash,
                            sourceFilePath = pkgRes.sourceFilePath,
                            packageDirPath = pkgRes.packageDirPath
                        )
                        runCatching { localShaderDao?.upsertLocalShader(updatedEntity) }
                        availableAssets = pkgRes.availableAssets
                    }
                }
            } else if (entity.sourceFilePath.isNotBlank() && storage == null) {
                isSourceMissing = true
            } else {
                isSourceMissing = true
            }
        } else if (storage != null) {
            availableAssets = storage.listAssets(entity.id)
        }

        if (isSourceMissing || isCorrupted || resolvedSource.isNullOrBlank()) {
            val statusDiag = if (isCorrupted) {
                ShaderDiagnostic("STORAGE", null, "Local shader file failed integrity verification or is corrupted.", isError = true)
            } else {
                ShaderDiagnostic("STORAGE", null, "Local shader source file is missing from app storage.", isError = true)
            }
            val mergedDiags = (ShaderMetadataCodec.decodeDiagnostics(entity.diagnosticsSerialized) + statusDiag).distinct()
            val brokenMeta = ShaderMetadata(
                id = updatedEntity.id,
                name = updatedEntity.name,
                author = updatedEntity.author,
                description = updatedEntity.description,
                category = userCategory ?: updatedEntity.category,
                format = format,
                license = updatedEntity.license,
                version = updatedEntity.version,
                tags = ShaderLibraryQueryEngine.normalizeTags(defaultTags + userTags),
                isBuiltIn = false,
                isAudioReactive = updatedEntity.isAudioReactive,
                compatibilityStatus = IsfCompatibilityStatus.UNSUPPORTED,
                diagnostics = mergedDiags,
                inputCount = updatedEntity.inputCount,
                passCount = updatedEntity.passCount,
                supportsDeletion = true
            )
            val placeholderDef = ShaderDefinition(
                metadata = brokenMeta,
                primaryFragmentSource = "",
                passes = listOf(ShaderPassSource(kind = ShaderPassKind.IMAGE, fragmentSource = ""))
            )
            return ShaderLibraryEntry(
                id = updatedEntity.id,
                name = updatedEntity.name,
                format = format,
                description = updatedEntity.description,
                author = updatedEntity.author,
                license = updatedEntity.license,
                version = updatedEntity.version,
                origin = origin,
                defaultCategory = updatedEntity.category,
                userCategory = userCategory,
                defaultTags = defaultTags,
                userTags = userTags,
                isFavorite = isFavorite,
                createdAtEpochMs = updatedEntity.createdAtEpochMs,
                updatedAtEpochMs = updatedEntity.updatedAtEpochMs,
                lastUsedAtEpochMs = lastUsedAt,
                thumbnailPath = thumbPath,
                thumbnailStatus = ShaderThumbnailStatus.UNAVAILABLE,
                sourceFilePath = updatedEntity.sourceFilePath.takeIf { it.isNotBlank() },
                packageDirPath = updatedEntity.packageDirPath.takeIf { it.isNotBlank() },
                dependencyRefs = persistedDeps,
                missingDependencies = persistedDeps,
                contentHash = updatedEntity.contentHash,
                isInstalled = !isSourceMissing,
                isAvailable = false,
                isSourceMissing = isSourceMissing,
                isCorrupted = isCorrupted,
                supportsDeletion = true,
                compatibilityStatus = IsfCompatibilityStatus.UNSUPPORTED,
                diagnostics = mergedDiags,
                isAudioReactive = updatedEntity.isAudioReactive,
                passCount = updatedEntity.passCount,
                inputCount = updatedEntity.inputCount,
                usesFeedback = updatedEntity.usesFeedback,
                definition = placeholderDef
            )
        }

        val analyzed = ShaderLibraryParser.analyzeForImport(
            rawSource = resolvedSource,
            displayNameHint = updatedEntity.name,
            licenseHint = updatedEntity.license,
            availableAssets = availableAssets,
            forcedId = updatedEntity.id
        )

        val persistedCompat = runCatching {
            IsfCompatibilityStatus.valueOf(updatedEntity.compatibilityStatus)
        }.getOrNull() ?: analyzed.compatibilityStatus

        val effectiveCompat = when {
            analyzed.compatibilityStatus == IsfCompatibilityStatus.UNSUPPORTED ||
                persistedCompat == IsfCompatibilityStatus.UNSUPPORTED -> IsfCompatibilityStatus.UNSUPPORTED
            analyzed.compatibilityStatus == IsfCompatibilityStatus.COMPATIBLE_WITH_WARNINGS ||
                persistedCompat == IsfCompatibilityStatus.COMPATIBLE_WITH_WARNINGS -> IsfCompatibilityStatus.COMPATIBLE_WITH_WARNINGS
            else -> IsfCompatibilityStatus.COMPATIBLE
        }

        val effectiveDiags = analyzed.diagnostics.ifEmpty {
            ShaderMetadataCodec.decodeDiagnostics(updatedEntity.diagnosticsSerialized)
        }
        val effectiveDefaultTags = defaultTags.ifEmpty { analyzed.tags }
        val effectiveDefBase = analyzed.definition ?: ShaderDefinition(
            metadata = ShaderMetadata(
                id = updatedEntity.id,
                name = updatedEntity.name,
                author = updatedEntity.author,
                description = updatedEntity.description,
                category = updatedEntity.category,
                format = format,
                license = updatedEntity.license,
                version = updatedEntity.version
            ),
            primaryFragmentSource = resolvedSource
        )
        val mergedTags = ShaderLibraryQueryEngine.normalizeTags(effectiveDefaultTags + userTags)
        val effectiveMeta = effectiveDefBase.metadata.copy(
            id = updatedEntity.id,
            name = updatedEntity.name,
            author = updatedEntity.author.ifBlank { analyzed.author },
            description = updatedEntity.description.ifBlank { analyzed.description },
            category = userCategory ?: updatedEntity.category.ifBlank { analyzed.category },
            format = format,
            license = updatedEntity.license.ifBlank { analyzed.license },
            version = updatedEntity.version.ifBlank { analyzed.version },
            tags = mergedTags,
            isBuiltIn = false,
            compatibilityStatus = effectiveCompat,
            diagnostics = effectiveDiags,
            supportsDeletion = true
        )
        val effectiveDef = effectiveDefBase.copy(metadata = effectiveMeta)

        return ShaderLibraryEntry(
            id = updatedEntity.id,
            name = effectiveMeta.name,
            format = format,
            description = effectiveMeta.description,
            author = effectiveMeta.author,
            license = effectiveMeta.license,
            version = effectiveMeta.version,
            origin = origin,
            defaultCategory = updatedEntity.category.ifBlank { analyzed.category },
            userCategory = userCategory,
            defaultTags = effectiveDefaultTags,
            userTags = userTags,
            isFavorite = isFavorite,
            createdAtEpochMs = updatedEntity.createdAtEpochMs,
            updatedAtEpochMs = updatedEntity.updatedAtEpochMs,
            lastUsedAtEpochMs = lastUsedAt,
            thumbnailPath = thumbPath,
            thumbnailStatus = thumbStatus,
            sourceFilePath = updatedEntity.sourceFilePath.takeIf { it.isNotBlank() },
            packageDirPath = updatedEntity.packageDirPath.takeIf { it.isNotBlank() },
            dependencyRefs = persistedDeps.ifEmpty { analyzed.dependencyRefs },
            missingDependencies = analyzed.missingDependencies,
            contentHash = updatedEntity.contentHash.ifBlank { analyzed.contentHash },
            isInstalled = true,
            isAvailable = true,
            isSourceMissing = false,
            isCorrupted = !analyzed.isValidForImport,
            supportsDeletion = true,
            compatibilityStatus = effectiveCompat,
            diagnostics = effectiveDiags,
            isAudioReactive = analyzed.isAudioReactive,
            passCount = effectiveDef.effectivePasses().size,
            inputCount = effectiveMeta.inputCount,
            usesFeedback = analyzed.usesFeedback,
            definition = effectiveDef
        )
    }

    private fun parseThumbnailStatus(raw: String?, path: String?): ShaderThumbnailStatus {
        val parsed = runCatching {
            if (!raw.isNullOrBlank()) ShaderThumbnailStatus.valueOf(raw) else null
        }.getOrNull()
        return when {
            parsed == ShaderThumbnailStatus.READY && !path.isNullOrBlank() -> ShaderThumbnailStatus.READY
            parsed != null -> parsed
            !path.isNullOrBlank() -> ShaderThumbnailStatus.READY
            else -> ShaderThumbnailStatus.NOT_GENERATED
        }
    }

    private companion object {
        const val MAX_SHADER_FILE_BYTES = 512 * 1024
    }
}
