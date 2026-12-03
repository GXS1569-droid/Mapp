package com.auralis.audio.visualization

import com.auralis.audio.data.local.db.AuralisDatabase
import com.auralis.audio.data.local.db.LocalShaderDao
import com.auralis.audio.data.local.db.LocalShaderEntity
import com.auralis.audio.data.local.db.ShaderInputStateEntity
import com.auralis.audio.data.local.db.ShaderUserStateEntity
import com.auralis.audio.data.local.storage.LocalShaderStorage
import com.auralis.audio.data.repository.ShaderLibraryRepository
import com.auralis.audio.domain.model.IsfCompatibilityStatus
import com.auralis.audio.domain.model.ShaderCompatibilityFilter
import com.auralis.audio.domain.model.ShaderFormat
import com.auralis.audio.domain.model.ShaderImportOutcome
import com.auralis.audio.domain.model.ShaderLibraryCollection
import com.auralis.audio.domain.model.ShaderLibraryFilter
import com.auralis.audio.domain.model.ShaderLibraryParser
import com.auralis.audio.domain.model.ShaderLibraryQuery
import com.auralis.audio.domain.model.ShaderLibraryQueryEngine
import com.auralis.audio.domain.model.ShaderLibrarySortOrder
import com.auralis.audio.domain.model.ShaderOrigin
import com.auralis.audio.domain.model.ShaderThumbnailStatus
import com.auralis.audio.visualization.shader.BuiltInIsfShaders
import com.auralis.audio.visualization.shader.BuiltInTestShaders
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ShaderLibraryTest {

    private class FakeLocalShaderDao : LocalShaderDao {
        private val localMap = MutableStateFlow<Map<String, LocalShaderEntity>>(linkedMapOf())
        private val inputMap = MutableStateFlow<Map<String, ShaderInputStateEntity>>(linkedMapOf())
        private val userStateMap = MutableStateFlow<Map<String, ShaderUserStateEntity>>(linkedMapOf())

        override fun observeAllLocalShaders(): Flow<List<LocalShaderEntity>> =
            localMap.map { map ->
                map.values.sortedWith(
                    compareByDescending<LocalShaderEntity> { it.createdAtEpochMs }
                        .thenByDescending { it.updatedAtEpochMs }
                )
            }

        override suspend fun getAllLocalShadersOnce(): List<LocalShaderEntity> =
            localMap.value.values.sortedWith(
                compareByDescending<LocalShaderEntity> { it.createdAtEpochMs }
                    .thenByDescending { it.updatedAtEpochMs }
            )

        override suspend fun getLocalShaderById(id: String): LocalShaderEntity? = localMap.value[id]

        override suspend fun getLocalShaderByHash(contentHash: String): LocalShaderEntity? =
            if (contentHash.isBlank()) null else localMap.value.values.firstOrNull { it.contentHash == contentHash }

        override suspend fun upsertLocalShader(entity: LocalShaderEntity) {
            localMap.value = localMap.value + (entity.id to entity)
        }

        override suspend fun deleteLocalShader(id: String): Int {
            val existed = localMap.value.containsKey(id)
            localMap.value = localMap.value - id
            return if (existed) 1 else 0
        }

        override suspend fun getInputState(shaderId: String): ShaderInputStateEntity? = inputMap.value[shaderId]

        override suspend fun upsertInputState(entity: ShaderInputStateEntity) {
            inputMap.value = inputMap.value + (entity.shaderId to entity)
        }

        override suspend fun deleteInputState(shaderId: String) {
            inputMap.value = inputMap.value - shaderId
        }

        override fun observeAllUserStates(): Flow<List<ShaderUserStateEntity>> =
            userStateMap.map { it.values.toList() }

        override suspend fun getAllUserStatesOnce(): List<ShaderUserStateEntity> =
            userStateMap.value.values.toList()

        override suspend fun getUserState(shaderId: String): ShaderUserStateEntity? = userStateMap.value[shaderId]

        override suspend fun upsertUserState(entity: ShaderUserStateEntity) {
            userStateMap.value = userStateMap.value + (entity.shaderId to entity)
        }

        override suspend fun deleteUserState(shaderId: String) {
            userStateMap.value = userStateMap.value - shaderId
        }

        override suspend fun restoreAllAvailableStates(updatedAtEpochMs: Long) {
            userStateMap.value = userStateMap.value.mapValues { (_, st) ->
                if (!st.isAvailable) st.copy(isAvailable = true, updatedAtEpochMs = updatedAtEpochMs) else st
            }
        }
    }

    private fun withTempRepo(
        dao: LocalShaderDao = FakeLocalShaderDao(),
        block: suspend (repo: ShaderLibraryRepository, storageDir: File, dao: LocalShaderDao) -> Unit
    ) = runBlocking {
        val tempDir = Files.createTempDirectory("auralis_shader_lib_test").toFile()
        try {
            val storage = LocalShaderStorage(tempDir)
            val repo = ShaderLibraryRepository(
                context = null,
                localShaderDao = dao,
                storage = storage
            )
            block(repo, tempDir, dao)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun unifiedModelCombinesBuiltInShadertoyAndIsfAndPreservesFiveBuiltIns() = runBlocking {
        withTempRepo { repo, _, _ ->
            val entries = repo.getAllLibraryEntriesOnce()
            assertEquals(BuiltInTestShaders.allBuiltInShaders().size, entries.size)
            assertEquals(5, entries.size)
            assertTrue(entries.all { it.origin == ShaderOrigin.BUILT_IN && !it.supportsDeletion && it.isAvailable })
            assertTrue(entries.any { it.format == ShaderFormat.SHADERTOY_GLSL && it.id == BuiltInTestShaders.DEFAULT_TEST_SHADER_ID })
            assertTrue(entries.any { it.format == ShaderFormat.SHADERTOY_GLSL && it.id == BuiltInTestShaders.DEFAULT_MULTIPASS_SHADER_ID })
            // Three built-in ISF shaders: Pulse Grid, Feedback Echo Trails, and Chromatic Image Warp
            assertTrue(entries.any { it.format == ShaderFormat.ISF_GLSL && it.id == BuiltInIsfShaders.DEFAULT_ISF_SHADER_ID })
            assertTrue(entries.any { it.format == ShaderFormat.ISF_GLSL && it.id == BuiltInIsfShaders.MULTIPASS_ISF_SHADER_ID })
            assertTrue(entries.any {
                it.format == ShaderFormat.ISF_GLSL &&
                    it.id == BuiltInIsfShaders.IMAGE_ISF_SHADER_ID &&
                    it.name == "Chromatic Image Warp (ISF)"
            })
        }
    }

    @Test
    fun autoDetectsShadertoyAndIsfAndComputesStableContentIds() {
        val shadertoySource = """
            // Name: Neon Bass Rings
            // Author: AudioDev
            // SPDX-License-Identifier: MIT
            // Category: Spectrum
            // Tags: neon, bass, rings
            void mainImage(out vec4 fragColor, in vec2 fragCoord) {
                vec2 uv = fragCoord / iResolution.xy;
                float bass = texture(iChannel0, vec2(0.1, 0.25)).r;
                fragColor = vec4(uv, bass, 1.0);
            }
        """.trimIndent()

        val isfSource = """
            /*{
              "ISFVSN": "2.0",
              "CREDIT": "Vidvox Test Author",
              "DESCRIPTION": "Reactive wave warp",
              "CATEGORIES": ["Audio", "Distortion"],
              "INPUTS": [
                {"NAME": "speed", "TYPE": "float", "DEFAULT": 1.0, "MIN": 0.0, "MAX": 4.0},
                {"NAME": "audioTex", "TYPE": "image"}
              ]
            }*/
            // License: BSD-3-Clause
            void main() {
                gl_FragColor = vec4(IMG_NORM_PIXEL(audioTex, isf_FragNormCoord).rgb * speed, 1.0);
            }
        """.trimIndent()

        val stA = ShaderLibraryParser.analyzeForImport(shadertoySource, displayNameHint = "file_one.glsl")
        val stB = ShaderLibraryParser.analyzeForImport(
            shadertoySource.replace("\n", "\r\n") + "\n\n",
            displayNameHint = "renamed_copy.frag"
        )
        assertTrue(stA.isValidForImport)
        assertEquals(ShaderFormat.SHADERTOY_GLSL, stA.format)
        assertEquals("Neon Bass Rings", stA.name)
        assertEquals("AudioDev", stA.author)
        assertEquals("MIT", stA.license)
        assertEquals("Spectrum", stA.category)
        assertTrue(stA.tags.containsAll(listOf("neon", "bass", "rings")))
        assertEquals(stA.contentHash, stB.contentHash)
        assertEquals(stA.stableId, stB.stableId)
        assertTrue(stA.stableId.startsWith("local_st_"))

        val isfAnalysis = ShaderLibraryParser.analyzeForImport(isfSource, displayNameHint = "wave_warp.fs")
        assertTrue(isfAnalysis.isValidForImport)
        assertEquals(ShaderFormat.ISF_GLSL, isfAnalysis.format)
        assertEquals("Vidvox Test Author", isfAnalysis.author)
        assertEquals("BSD-3-Clause", isfAnalysis.license)
        assertEquals("Reactive wave warp", isfAnalysis.description)
        assertTrue(isfAnalysis.stableId.startsWith("local_isf_"))
        assertNotEquals(stA.stableId, isfAnalysis.stableId)
    }

    @Test
    fun detectsDuplicatesAndPersistsFilesAndMetadataAcrossRepositoryInstances() = runBlocking {
        val sharedDao = FakeLocalShaderDao()
        val tempDir = Files.createTempDirectory("auralis_persist_test").toFile()
        try {
            val repo1 = ShaderLibraryRepository(
                context = null,
                localShaderDao = sharedDao,
                storage = LocalShaderStorage(tempDir)
            )
            val src = """
                // Author: Shadersmith
                // License: Apache-2.0
                void mainImage(out vec4 fragColor, in vec2 fragCoord) {
                    vec2 uv = fragCoord / iResolution.xy;
                    fragColor = vec4(uv.x, uBass, uv.y, 1.0);
                }
            """.trimIndent()

            val firstOutcome = repo1.importShaderSource("Pulse Test.glsl", src).getOrThrow()
            assertTrue(firstOutcome is ShaderImportOutcome.Imported)
            val imported = (firstOutcome as ShaderImportOutcome.Imported).entry
            assertTrue(File(imported.sourceFilePath!!).exists())
            assertTrue(File(imported.packageDirPath!!, "manifest.json").exists())
            assertEquals("Shadersmith", imported.author)
            assertEquals("Apache-2.0", imported.license)

            // Re-import identical source under a different filename -> Duplicate, single DB row & disk folder
            val dupOutcome = repo1.importShaderSource("Pulse Copy.frag", src.replace("\n", "\r\n")).getOrThrow()
            assertTrue(dupOutcome is ShaderImportOutcome.Duplicate)
            assertEquals(imported.id, (dupOutcome as ShaderImportOutcome.Duplicate).existingEntry.id)
            assertEquals(6, repo1.getAllLibraryEntriesOnce().size)

            // Curate favorite, tags, category, and last-used timestamp
            assertTrue(repo1.toggleFavorite(imported.id))
            repo1.addUserTag(imported.id, "Bass")
            repo1.addUserTag(imported.id, "Festival")
            repo1.setUserCategory(imported.id, "Live Sets")
            repo1.recordShaderUsed(imported.id, 1_750_000_000_000L)

            // New repository instance backed by same DAO + directory preserves all state
            val repo2 = ShaderLibraryRepository(
                context = null,
                localShaderDao = sharedDao,
                storage = LocalShaderStorage(tempDir)
            )
            val reloaded = repo2.resolveEntryById(imported.id)
            assertNotNull(reloaded)
            assertTrue(reloaded!!.isFavorite)
            assertEquals("Live Sets", reloaded.category)
            assertTrue(reloaded.tags.contains("bass"))
            assertTrue(reloaded.tags.contains("festival"))
            assertEquals(1_750_000_000_000L, reloaded.lastUsedAtEpochMs)
            assertFalse(reloaded.isSourceMissing)
            assertFalse(reloaded.isCorrupted)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun deleteRemovesDbAndFilesCleanlyAndBuiltInsAreProtectedAndRestorable() = runBlocking {
        withTempRepo { repo, tempDir, _ ->
            val srcA = """
                void mainImage(out vec4 fragColor, in vec2 fragCoord) {
                    fragColor = vec4(1.0, 0.2, 0.4, 1.0);
                }
            """.trimIndent()
            val srcB = """
                /*{"ISFVSN":"2.0","INPUTS":[{"NAME":"gain","TYPE":"float","DEFAULT":1.0}]}*/
                void main() { gl_FragColor = vec4(gain, 0.5, 0.8, 1.0); }
            """.trimIndent()

            val entryA = (repo.importShaderSource("Keep Me.glsl", srcA).getOrThrow() as ShaderImportOutcome.Imported).entry
            val entryB = (repo.importShaderSource("Delete Me.fs", srcB).getOrThrow() as ShaderImportOutcome.Imported).entry

            val deleteRes = repo.deleteImportedShader(entryB.id)
            assertTrue(deleteRes.getOrThrow())
            assertFalse(File(tempDir, entryB.id).exists())
            assertEquals(null, repo.resolveEntryById(entryB.id))

            // Other imported shader and built-ins remain intact
            assertNotNull(repo.resolveEntryById(entryA.id))
            assertTrue(File(entryA.sourceFilePath!!).exists())

            // Built-ins refuse deletion
            val builtInDelete = repo.deleteImportedShader(BuiltInTestShaders.DEFAULT_TEST_SHADER_ID)
            assertTrue(builtInDelete.isFailure)
            assertNotNull(repo.resolveEntryById(BuiltInTestShaders.DEFAULT_TEST_SHADER_ID))

            // Built-ins can be hidden and restored
            repo.setBuiltInAvailable(BuiltInTestShaders.DEFAULT_TEST_SHADER_ID, false)
            val afterHide = ShaderLibraryQueryEngine.applyQuery(
                repo.getAllLibraryEntriesOnce(),
                ShaderLibraryQuery(collection = ShaderLibraryCollection.ALL)
            )
            assertFalse(afterHide.any { it.id == BuiltInTestShaders.DEFAULT_TEST_SHADER_ID })

            val restoredCount = repo.restoreBuiltInShaders()
            assertEquals(1, restoredCount)
            val afterRestore = ShaderLibraryQueryEngine.applyQuery(
                repo.getAllLibraryEntriesOnce(),
                ShaderLibraryQuery(collection = ShaderLibraryCollection.ALL)
            )
            assertTrue(afterRestore.any { it.id == BuiltInTestShaders.DEFAULT_TEST_SHADER_ID })
        }
    }

    @Test
    fun missingAndCorruptedFilesAreFlaggedAndBlockedFromActivation() = runBlocking {
        withTempRepo { repo, _, _ ->
            val src1 = """
                void mainImage(out vec4 fragColor, in vec2 fragCoord) {
                    fragColor = vec4(0.2, 0.6, 0.9, 1.0);
                }
            """.trimIndent()
            val src2 = """
                void mainImage(out vec4 fragColor, in vec2 fragCoord) {
                    fragColor = vec4(0.9, 0.4, 0.1, 1.0);
                }
            """.trimIndent()

            val e1 = (repo.importShaderSource("MissingOne.glsl", src1).getOrThrow() as ShaderImportOutcome.Imported).entry
            val e2 = (repo.importShaderSource("CorruptOne.glsl", src2).getOrThrow() as ShaderImportOutcome.Imported).entry

            // Delete file on disk directly -> missing
            File(e1.sourceFilePath!!).delete()
            // Tamper with stored file -> hash mismatch / corrupted
            File(e2.sourceFilePath!!).writeText("corrupted tampered text")

            val reloaded1 = repo.resolveEntryById(e1.id)!!
            assertTrue(reloaded1.isSourceMissing)
            assertFalse(reloaded1.canActivateInVisualizer)
            assertEquals(null, repo.resolveShaderById(e1.id))
            assertTrue(reloaded1.diagnostics.any { it.stage == "STORAGE" && it.isError })

            val reloaded2 = repo.resolveEntryById(e2.id)!!
            assertTrue(reloaded2.isCorrupted)
            assertFalse(reloaded2.canActivateInVisualizer)
            assertEquals(null, repo.resolveShaderById(e2.id))
            assertTrue(reloaded2.diagnostics.any { it.stage == "STORAGE" && it.isError })
        }
    }

    @Test
    fun rejectsMalformedOrBinaryInputsAndPreservesIncompatibleShaderDiagnostics() = runBlocking {
        withTempRepo { repo, _, _ ->
            assertTrue(repo.importShaderSource("empty.glsl", "   \n ").isFailure)
            assertTrue(repo.importShaderSource("binary.glsl", "abc\u0000def").isFailure)
            assertTrue(repo.importShaderSource("bad_isf.fs", "/*{ invalid json } */\nvoid main() {}").isFailure)

            val unsupportedShader = """
                // Author: DesktopUser
                uniform samplerCube uCube;
                void mainImage(out vec4 fragColor, in vec2 fragCoord) {
                    fragColor = textureCube(uCube, vec3(0.0, 0.0, 1.0));
                }
            """.trimIndent()

            val outcome = repo.importShaderSource("Cubemap.glsl", unsupportedShader).getOrThrow()
            val entry = (outcome as ShaderImportOutcome.Imported).entry
            assertEquals(IsfCompatibilityStatus.UNSUPPORTED, entry.compatibilityStatus)
            assertFalse(entry.isCompatibleForFiltering)
            assertTrue(entry.diagnostics.any { it.isError })
        }
    }

    @Test
    fun searchCollectionFilterAndSortOrdersOperateAcrossBothFormats() = runBlocking {
        withTempRepo { repo, _, _ ->
            val st = (repo.importShaderSource(
                "ZebraShader.glsl",
                """
                // Author: AlphaCreator
                // Category: Cosmic
                // Tags: nebula, stars
                void mainImage(out vec4 fragColor, in vec2 fragCoord) {
                    fragColor = vec4(0.1, 0.2, 0.3, 1.0);
                }
                """.trimIndent()
            ).getOrThrow() as ShaderImportOutcome.Imported).entry

            val isf = (repo.importShaderSource(
                "AmbientWarp.fs",
                """
                /*{"ISFVSN":"2.0","CREDIT":"BetaCreator","CATEGORIES":["Ambient"],"INPUTS":[]}*/
                void main() { gl_FragColor = vec4(0.4, 0.5, 0.6, 1.0); }
                """.trimIndent()
            ).getOrThrow() as ShaderImportOutcome.Imported).entry

            repo.setFavorite(st.id, true)
            repo.recordShaderUsed(isf.id, 9_999_999L)
            repo.recordShaderUsed(BuiltInTestShaders.DEFAULT_TEST_SHADER_ID, 5_000_000L)

            val allEntries = repo.libraryEntries.first()

            // Search by author, tag, category
            assertEquals(
                listOf(st.id),
                ShaderLibraryQueryEngine.applyQuery(allEntries, ShaderLibraryQuery(searchQuery = "nebula")).map { it.id }
            )
            assertEquals(
                listOf(isf.id),
                ShaderLibraryQueryEngine.applyQuery(allEntries, ShaderLibraryQuery(searchQuery = "BetaCreator")).map { it.id }
            )

            // Collections
            val isfOnly = ShaderLibraryQueryEngine.applyQuery(
                allEntries,
                ShaderLibraryQuery(collection = ShaderLibraryCollection.ISF)
            )
            assertTrue(isfOnly.all { it.format == ShaderFormat.ISF_GLSL })
            assertEquals(4, isfOnly.size)

            val favOnly = ShaderLibraryQueryEngine.applyQuery(
                allEntries,
                ShaderLibraryQuery(collection = ShaderLibraryCollection.FAVORITES)
            )
            assertEquals(listOf(st.id), favOnly.map { it.id })

            val recent = ShaderLibraryQueryEngine.applyQuery(
                allEntries,
                ShaderLibraryQuery(
                    collection = ShaderLibraryCollection.RECENTLY_USED,
                    sortOrder = ShaderLibrarySortOrder.RECENTLY_USED
                )
            )
            assertEquals(listOf(isf.id, BuiltInTestShaders.DEFAULT_TEST_SHADER_ID), recent.map { it.id })

            // Compatibility filter
            val unsupportedOnly = ShaderLibraryQueryEngine.applyQuery(
                allEntries,
                ShaderLibraryQuery(
                    filter = ShaderLibraryFilter(compatibility = ShaderCompatibilityFilter.INCOMPATIBLE)
                )
            )
            assertTrue(unsupportedOnly.isEmpty())

            // Alphabetical sort
            val alpha = ShaderLibraryQueryEngine.applyQuery(
                allEntries,
                ShaderLibraryQuery(sortOrder = ShaderLibrarySortOrder.ALPHABETICAL)
            )
            val names = alpha.map { it.name.lowercase() }
            assertEquals(names.sorted(), names)
        }
    }

    @Test
    fun roomMigration7To8ContractIsNonDestructiveAndMatchesEntitySchema() {
        assertEquals(7, AuralisDatabase.MIGRATION_7_8.startVersion)
        assertEquals(8, AuralisDatabase.MIGRATION_7_8.endVersion)

        val statements = AuralisDatabase.MIGRATION_7_8_SQL_STATEMENTS
        assertTrue(statements.none { it.contains("DROP TABLE", ignoreCase = true) })

        val expectedColumns = listOf(
            "origin",
            "contentHash",
            "sourceFilePath",
            "packageDirPath",
            "thumbnailPath",
            "dependenciesSerialized",
            "diagnosticsSerialized",
            "defaultTagsSerialized",
            "isFavorite",
            "userTagsSerialized",
            "userCategory",
            "lastUsedAtEpochMs",
            "passCount",
            "inputCount",
            "isAudioReactive",
            "usesFeedback"
        )
        for (col in expectedColumns) {
            assertTrue(
                "Missing ALTER TABLE column '$col' in MIGRATION_7_8",
                statements.any { it.contains("ALTER TABLE `local_shaders` ADD COLUMN `$col`") }
            )
        }
        assertTrue(
            statements.any {
                it.contains("CREATE TABLE IF NOT EXISTS `shader_user_states`") &&
                    it.contains("`shaderId` TEXT NOT NULL") &&
                    it.contains("`thumbnailStatus` TEXT NOT NULL") &&
                    it.contains("`isAvailable` INTEGER NOT NULL")
            }
        )
    }

    @Test
    fun thumbnailStatusEnumAndDependenciesParseCorrectly() {
        val isfWithMissingImport = """
            /*{
              "ISFVSN": "2.0",
              "IMPORTED": {
                "lookupTex": {"PATH": "lut_warm.png"}
              }
            }*/
            void main() {
                gl_FragColor = vec4(IMG_NORM_PIXEL(lookupTex, isf_FragNormCoord).rgb, 1.0);
            }
        """.trimIndent()

        val missingAnalysis = ShaderLibraryParser.analyzeForImport(isfWithMissingImport, displayNameHint = "LutShader.fs")
        assertTrue(missingAnalysis.dependencyRefs.contains("lut_warm.png"))
        assertTrue(missingAnalysis.missingDependencies.contains("lut_warm.png"))
        assertEquals(ShaderThumbnailStatus.READY, ShaderThumbnailStatus.valueOf("READY"))

        val presentAnalysis = ShaderLibraryParser.analyzeForImport(
            rawSource = isfWithMissingImport,
            displayNameHint = "LutShader.fs",
            availableAssets = setOf("lut_warm.png")
        )
        assertTrue(presentAnalysis.dependencyRefs.contains("lut_warm.png"))
        assertTrue(presentAnalysis.missingDependencies.isEmpty())
    }

    @Test
    fun normalizeTagsDeduplicatesCaseInsensitivelyAndFallbackUsesFilenameWithoutNameTag() {
        assertEquals(
            listOf("bass", "ambient", "live"),
            ShaderLibraryQueryEngine.normalizeTags(listOf(" Bass ", "BASS", "Ambient", "", "live", "LIVE"))
        )

        val noNameShader = """
            // Author: MinimalAuthor
            void mainImage(out vec4 fragColor, in vec2 fragCoord) {
                fragColor = vec4(1.0);
            }
        """.trimIndent()
        val parsed = ShaderLibraryParser.analyzeForImport(noNameShader, displayNameHint = "Fallback_Shader.glsl")
        assertEquals("Fallback_Shader", parsed.name)
    }
}
