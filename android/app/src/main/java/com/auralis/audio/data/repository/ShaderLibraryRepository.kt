package com.auralis.audio.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import com.auralis.audio.data.local.db.LocalShaderDao
import com.auralis.audio.data.local.db.LocalShaderEntity
import com.auralis.audio.data.local.db.ShaderInputStateEntity
import com.auralis.audio.domain.model.IsfCompatibilityStatus
import com.auralis.audio.domain.model.IsfInputValue
import com.auralis.audio.domain.model.IsfInputValueCodec
import com.auralis.audio.domain.model.IsfMetadataParser
import com.auralis.audio.domain.model.ShaderDefinition
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderMetadata
import com.auralis.audio.visualization.shader.BuiltInIsfShaders
import com.auralis.audio.visualization.shader.BuiltInTestShaders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Manages built-in Shadertoy + ISF shader definitions alongside Room-persisted local `.fs`
 * shaders and per-shader ISF input parameter states.
 */
class ShaderLibraryRepository(
    private val context: Context? = null,
    private val localShaderDao: LocalShaderDao? = null
) {

    val allShaders: Flow<List<ShaderDefinition>>? = localShaderDao?.observeAllLocalShaders()?.map { entities ->
        BuiltInTestShaders.allBuiltInShaders() + entities.map { entityToDefinition(it) }
    }

    suspend fun getAllShadersOnce(): List<ShaderDefinition> = withContext(Dispatchers.IO) {
        val local = localShaderDao?.getAllLocalShadersOnce().orEmpty().map { entityToDefinition(it) }
        BuiltInTestShaders.allBuiltInShaders() + local
    }

    suspend fun getAllMetadataOnce(): List<ShaderMetadata> =
        getAllShadersOnce().map { it.metadata }

    suspend fun resolveShaderById(id: String?): ShaderDefinition? = withContext(Dispatchers.IO) {
        if (id.isNullOrBlank()) return@withContext null
        BuiltInTestShaders.findByIdOrNull(id)?.let { return@withContext it }
        localShaderDao?.getLocalShaderById(id)?.let { entityToDefinition(it) }
    }

    suspend fun importIsfFromUri(uri: Uri): Result<ShaderDefinition> = withContext(Dispatchers.IO) {
        val appContext = context ?: return@withContext Result.failure(
            IllegalStateException("Context unavailable for SAF import")
        )
        runCatching {
            val resolver = appContext.contentResolver
            val rawBytes = resolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size > MAX_SHADER_FILE_BYTES) {
                    throw IllegalArgumentException("ISF file exceeds 512 KB limit.")
                }
                bytes
            } ?: throw IllegalArgumentException("Unable to read selected ISF file.")

            val rawSource = rawBytes.toString(Charsets.UTF_8)
            val displayName = resolveDisplayName(uri) ?: "Imported ISF Shader"
            importIsfSource(
                name = displayName,
                rawSource = rawSource,
                license = "Imported ISF (${displayName})"
            ).getOrThrow()
        }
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

        val cleanName = name.trim()
            .removeSuffix(".fs")
            .removeSuffix(".FS")
            .removeSuffix(".txt")
            .ifBlank { "Imported ISF Shader" }

        val id = "local_isf_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val now = System.currentTimeMillis()
        val def = BuiltInIsfShaders.fromParsedIsfDocument(
            id = id,
            name = cleanName,
            doc = doc,
            license = license,
            isBuiltIn = false,
            supportsDeletion = true
        )

        localShaderDao?.upsertLocalShader(
            LocalShaderEntity(
                id = def.metadata.id,
                name = def.metadata.name,
                author = def.metadata.author,
                description = def.metadata.description,
                category = def.metadata.category,
                format = ShaderFormat.ISF_GLSL.name,
                license = def.metadata.license,
                version = def.metadata.version,
                rawSource = rawSource,
                compatibilityStatus = doc.compatibilityStatus.name,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
        )
        Result.success(def)
    }

    suspend fun deleteLocalShader(shaderId: String) = withContext(Dispatchers.IO) {
        localShaderDao?.deleteLocalShader(shaderId)
        localShaderDao?.deleteInputState(shaderId)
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

    private fun entityToDefinition(entity: LocalShaderEntity): ShaderDefinition {
        val doc = IsfMetadataParser.parse(entity.rawSource)
        val def = BuiltInIsfShaders.fromParsedIsfDocument(
            id = entity.id,
            name = entity.name,
            doc = doc,
            license = entity.license,
            isBuiltIn = false,
            supportsDeletion = true
        )
        val persistedCompat = runCatching {
            IsfCompatibilityStatus.valueOf(entity.compatibilityStatus)
        }.getOrNull() ?: doc.compatibilityStatus
        return def.copy(
            metadata = def.metadata.copy(compatibilityStatus = persistedCompat)
        )
    }

    private companion object {
        const val MAX_SHADER_FILE_BYTES = 512 * 1024
    }
}
