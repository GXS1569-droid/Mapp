package com.auralis.audio.data.repository

import com.auralis.audio.data.local.db.MilkDropPresetDao
import com.auralis.audio.data.local.db.MilkDropPresetEntity
import com.auralis.audio.domain.model.MilkDropCompatibilityStatus
import com.auralis.audio.visualization.BuiltInMilkDropPresets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MilkDropPresetRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeMilkDropPresetDao : MilkDropPresetDao {
        private val rows = LinkedHashMap<String, MilkDropPresetEntity>()
        private val state = MutableStateFlow<List<MilkDropPresetEntity>>(emptyList())

        private fun publish() {
            state.value = rows.values.sortedWith(
                compareByDescending<MilkDropPresetEntity> { it.isFavorite }
                    .thenByDescending { it.isBuiltIn }
                    .thenBy { it.collectionName }
                    .thenBy { it.name }
            )
        }

        override fun observeAll(): Flow<List<MilkDropPresetEntity>> = state.map { it.toList() }

        override suspend fun getById(id: String): MilkDropPresetEntity? = rows[id]

        override suspend fun countBuiltIn(): Int = rows.values.count { it.isBuiltIn }

        override suspend fun upsert(entity: MilkDropPresetEntity) {
            rows[entity.id] = entity
            publish()
        }

        override suspend fun upsertAll(entities: List<MilkDropPresetEntity>) {
            for (entity in entities) {
                rows[entity.id] = entity
            }
            publish()
        }

        override suspend fun setFavorite(id: String, favorite: Boolean) {
            val existing = rows[id] ?: return
            rows[id] = existing.copy(isFavorite = favorite)
            publish()
        }

        override suspend fun deleteCustom(id: String) {
            val existing = rows[id] ?: return
            if (!existing.isBuiltIn) {
                rows.remove(id)
                publish()
            }
        }

        fun rawSize(): Int = rows.size
    }

    private class FakeMilkDropAssetSource(
        files: Map<String, ByteArray> = emptyMap()
    ) : MilkDropAssetSource {
        private val entries = files.toMap()
        val openedPaths = mutableListOf<String>()

        override fun list(path: String): List<String> {
            val prefix = if (path.isEmpty()) "" else "${path.trimEnd('/')}/"
            val children = LinkedHashSet<String>()
            for (key in entries.keys) {
                if (!key.startsWith(prefix)) continue
                val remainder = key.removePrefix(prefix)
                if (remainder.isEmpty()) continue
                children.add(remainder.substringBefore('/'))
            }
            return children.toList()
        }

        override fun openBytes(path: String): ByteArray? {
            openedPaths.add(path)
            return entries[path]
        }
    }

    private class FakeMilkDropUriReader(
        private val files: MutableMap<String, Pair<String, ByteArray>> = mutableMapOf()
    ) : MilkDropUriReader {
        override fun takePersistableReadPermission(uriString: String) = Unit

        override fun queryDisplayName(uriString: String): String? = files[uriString]?.first

        override fun readBytes(uriString: String): ByteArray? = files[uriString]?.second
    }

    private fun sampleMilk(name: String, author: String = "Test Author", zoom: String = "1.02"): String =
        """
        [preset00]
        name=$name
        author=$author
        fDecay=0.97
        zoom=$zoom
        per_frame_1=zoom = zoom + 0.02 * bass;
        """.trimIndent()

    private fun newRepo(
        dao: FakeMilkDropPresetDao = FakeMilkDropPresetDao(),
        assets: Map<String, ByteArray> = emptyMap(),
        uriFiles: MutableMap<String, Pair<String, ByteArray>> = mutableMapOf()
    ): Triple<MilkDropPresetRepository, FakeMilkDropAssetSource, FakeMilkDropPresetDao> {
        val storageDir = File(tempFolder.root, "milkdrop_presets").apply { mkdirs() }
        val assetSource = FakeMilkDropAssetSource(assets)
        val uriReader = FakeMilkDropUriReader(uriFiles)
        val repo = MilkDropPresetRepository(
            dao = dao,
            presetStorageDir = storageDir,
            assetSource = assetSource,
            uriReader = uriReader
        )
        return Triple(repo, assetSource, dao)
    }

    @Test
    fun emptyAssetDirectorySeedsOnlySixBuiltInsWithoutCrashing() = runBlocking {
        val (repo, _, dao) = newRepo(assets = emptyMap())

        repo.ensureSeededDefaults()

        val all = repo.presets.first()
        assertEquals(6, all.size)
        assertEquals(6, dao.countBuiltIn())
        assertTrue(all.all { it.id.startsWith("milk_builtin_") && it.isBuiltIn })
    }

    @Test
    fun ignoresGitkeepAndUnsupportedFilesWhileDiscoveringMilkAndTxtAssetsRecursively() = runBlocking {
        val collectionTxt = """
            ===== BEGIN PRESET: PackAlpha.milk =====
            [preset00]
            name=Pack Alpha
            author=Pack Author
            fDecay=0.96
            per_frame_1=rot = 0.01 * treb;
            ===== END PRESET: PackAlpha.milk =====

            ===== BEGIN PRESET: PackBeta.milk =====
            [preset00]
            name=Pack Beta
            author=Pack Author
            fDecay=0.95
            per_frame_1=zoom = 1.03 + 0.01 * bass;
            ===== END PRESET: PackBeta.milk =====
        """.trimIndent()

        val (repo, _, _) = newRepo(
            assets = mapOf(
                "milk_presets/.gitkeep" to ByteArray(0),
                "milk_presets/readme.md" to "# Not a preset".toByteArray(),
                "milk_presets/texture.png" to byteArrayOf(1, 2, 3),
                "milk_presets/empty.milk" to ByteArray(0),
                "milk_presets/invalid.txt" to "plain text without milkdrop headers".toByteArray(),
                "milk_presets/TopLevel.milk" to sampleMilk("Top Level Pulse").toByteArray(),
                "milk_presets/Cosmic/.gitkeep" to ByteArray(0),
                "milk_presets/Cosmic/Nebula.milk" to sampleMilk("Cosmic Nebula").toByteArray(),
                "milk_presets/Packs/Classics.txt" to collectionTxt.toByteArray()
            )
        )

        repo.ensureSeededDefaults()

        val all = repo.presets.first()
        val assetPresets = all.filter { it.id.startsWith(MilkDropPresetRepository.ASSET_ID_PREFIX) }
        assertEquals(4, assetPresets.size)

        val topLevel = assetPresets.first { it.name == "Top Level Pulse" }
        assertTrue(topLevel.isBuiltIn)
        assertNull(topLevel.localCopyPath)
        assertEquals("asset://milk_presets/TopLevel.milk", topLevel.sourceUri)
        assertEquals("TopLevel.milk", topLevel.relativePath)

        val nebula = assetPresets.first { it.name == "Cosmic Nebula" }
        assertEquals("asset://milk_presets/Cosmic/Nebula.milk", nebula.sourceUri)
        assertEquals("Cosmic", nebula.collectionName)
        assertEquals("Cosmic/Nebula.milk", nebula.relativePath)

        val packAlpha = assetPresets.first { it.name == "Pack Alpha" }
        val packBeta = assetPresets.first { it.name == "Pack Beta" }
        assertEquals("asset://milk_presets/Packs/Classics.txt", packAlpha.sourceUri)
        assertEquals("Classics", packAlpha.collectionName)
        assertEquals("Packs/Classics.txt::PackAlpha.milk", packAlpha.relativePath)
        assertEquals("Packs/Classics.txt::PackBeta.milk", packBeta.relativePath)
        assertNotEquals(packAlpha.id, packBeta.id)
    }

    @Test
    fun assetPresetIdsAreDeterministicAndCollisionResistant() = runBlocking {
        val identicalMilk = sampleMilk("Shared Name").toByteArray()
        val assets = mapOf(
            "milk_presets/FolderA/Pulse.milk" to identicalMilk,
            "milk_presets/FolderB/Pulse.milk" to identicalMilk
        )

        val (repo1, _, _) = newRepo(assets = assets)
        repo1.ensureSeededDefaults()
        val firstRun = repo1.presets.first()
            .filter { it.id.startsWith(MilkDropPresetRepository.ASSET_ID_PREFIX) }
            .sortedBy { it.relativePath }

        val (repo2, _, _) = newRepo(assets = assets)
        repo2.ensureSeededDefaults()
        val secondRun = repo2.presets.first()
            .filter { it.id.startsWith(MilkDropPresetRepository.ASSET_ID_PREFIX) }
            .sortedBy { it.relativePath }

        assertEquals(2, firstRun.size)
        assertNotEquals(firstRun[0].id, firstRun[1].id)
        assertEquals(firstRun.map { it.id }, secondRun.map { it.id })
    }

    @Test
    fun readParsedPresetDistinguishesBuiltInAssetAndImportedPresets() = runBlocking {
        val collectionTxt = """
            ===== BEGIN PRESET: First.milk =====
            [preset00]
            name=Collection First
            author=Asset Creator
            fDecay=0.94
            zoom=1.05
            per_frame_1=zoom = zoom + 0.01 * bass;
            ===== END PRESET: First.milk =====

            ===== BEGIN PRESET: Second.milk =====
            [preset00]
            name=Collection Second
            author=Asset Creator
            fDecay=0.91
            zoom=1.08
            per_frame_1=rot = 0.03 * mid;
            ===== END PRESET: Second.milk =====
        """.trimIndent()

        val importedBytes = sampleMilk("User Imported Wave", zoom = "1.12").toByteArray()
        val uriFiles = mutableMapOf(
            "content://user/imported.milk" to ("imported.milk" to importedBytes)
        )
        val (repo, assetSource, _) = newRepo(
            assets = mapOf(
                "milk_presets/Single.milk" to sampleMilk("Bundled Single", zoom = "1.04").toByteArray(),
                "milk_presets/Packs/Bundle.txt" to collectionTxt.toByteArray()
            ),
            uriFiles = uriFiles
        )

        repo.ensureSeededDefaults()
        val importSummary = repo.importUriStrings(listOf("content://user/imported.milk"))
        assertEquals(1, importSummary.importedCount)

        val all = repo.presets.first()
        val builtIn = all.first { it.id == BuiltInMilkDropPresets.entries.first().id }
        val singleAsset = all.first { it.name == "Bundled Single" }
        val secondFromPack = all.first { it.name == "Collection Second" }
        val imported = all.first { it.id.startsWith(MilkDropPresetRepository.IMPORTED_ID_PREFIX) }

        val parsedBuiltIn = repo.readParsedPreset(builtIn)
        assertNotNull(parsedBuiltIn)
        assertEquals("Auralis Cyan Tunnel", parsedBuiltIn!!.name)

        assetSource.openedPaths.clear()
        val parsedSingleAsset = repo.readParsedPreset(singleAsset)
        assertNotNull(parsedSingleAsset)
        assertEquals("Bundled Single", parsedSingleAsset!!.name)
        assertEquals(1.04f, parsedSingleAsset.zoom, 1e-4f)
        assertTrue(assetSource.openedPaths.contains("milk_presets/Single.milk"))

        val parsedSecondFromPack = repo.readParsedPreset(secondFromPack)
        assertNotNull(parsedSecondFromPack)
        assertEquals("Collection Second", parsedSecondFromPack!!.name)
        assertEquals(0.91f, parsedSecondFromPack.decay, 1e-4f)
        assertEquals(1.08f, parsedSecondFromPack.zoom, 1e-4f)

        val parsedImported = repo.readParsedPreset(imported)
        assertNotNull(parsedImported)
        assertEquals("User Imported Wave", parsedImported!!.name)
        assertEquals(1.12f, parsedImported.zoom, 1e-4f)
        assertEquals(MilkDropCompatibilityStatus.FULL_MILKDROP_CORE, parsedImported.compatibility)

        // Built-in / asset presets cannot be deleted by deleteImportedPreset
        repo.deleteImportedPreset(singleAsset.id)
        assertNotNull(repo.presets.first().find { it.id == singleAsset.id })
    }

    @Test
    fun duplicateImportPreservesFavoriteStatusTimestampAndUnrelatedPresets() = runBlocking {
        val presetABytes = sampleMilk("Preset A", zoom = "1.03").toByteArray()
        val presetBBytes = sampleMilk("Preset B", zoom = "1.06").toByteArray()
        val uriFiles = mutableMapOf(
            "content://doc/preset_a.milk" to ("preset_a.milk" to presetABytes),
            "content://doc/preset_b.milk" to ("preset_b.milk" to presetBBytes),
            "content://other_location/preset_a_copy.milk" to ("preset_a_copy.milk" to presetABytes)
        )
        val (repo, _, dao) = newRepo(uriFiles = uriFiles)
        repo.ensureSeededDefaults()

        repo.importUriStrings(listOf("content://doc/preset_a.milk", "content://doc/preset_b.milk"))
        val initialPresets = repo.presets.first()
        val presetA = initialPresets.first { it.name == "Preset A" }
        val presetB = initialPresets.first { it.name == "Preset B" }
        val countAfterFirstImport = dao.rawSize()

        repo.toggleFavorite(presetA.id)
        val favoritedA = repo.presets.first().first { it.id == presetA.id }
        assertTrue(favoritedA.isFavorite)
        assertTrue(favoritedA.importedAtEpochMs > 0L)

        Thread.sleep(5)
        val reimportSummary = repo.importUriStrings(listOf("content://other_location/preset_a_copy.milk"))
        assertEquals(1, reimportSummary.importedCount)

        val afterReimport = repo.presets.first()
        assertEquals(countAfterFirstImport, dao.rawSize())
        val reloadedA = afterReimport.first { it.id == presetA.id }
        val reloadedB = afterReimport.first { it.id == presetB.id }

        assertTrue("Re-importing duplicate preset must preserve isFavorite", reloadedA.isFavorite)
        assertEquals(favoritedA.importedAtEpochMs, reloadedA.importedAtEpochMs)
        assertFalse(reloadedB.isFavorite)
        assertEquals(presetB.importedAtEpochMs, reloadedB.importedAtEpochMs)
    }

    @Test
    fun existingSixBuiltInPresetsRemainUnchanged() = runBlocking {
        val (repo, _, _) = newRepo(
            assets = mapOf(
                "milk_presets/.gitkeep" to ByteArray(0),
                "milk_presets/Extra.milk" to sampleMilk("Extra Asset").toByteArray()
            )
        )

        repo.ensureSeededDefaults()

        val expectedIds = listOf(
            "milk_builtin_cyan_tunnel",
            "milk_builtin_solaris_warp",
            "milk_builtin_bass_scope",
            "milk_builtin_chromatic_spiral",
            "milk_builtin_harmonic_matrix",
            "milk_builtin_ambient_nebula"
        )
        assertEquals(expectedIds, BuiltInMilkDropPresets.entries.map { it.id })

        val seededBuiltIns = repo.presets.first().filter {
            it.id.startsWith("milk_builtin_")
        }
        assertEquals(expectedIds.toSet(), seededBuiltIns.map { it.id }.toSet())
    }

    @Test
    fun reSeedingAssetsPreservesAssetFavoritesAndUserImportedPresets() = runBlocking {
        val dao = FakeMilkDropPresetDao()
        val userBytes = sampleMilk("Custom User Preset").toByteArray()
        val uriFiles = mutableMapOf("content://user/custom.milk" to ("custom.milk" to userBytes))
        val assets = mapOf(
            "milk_presets/Bundled.milk" to sampleMilk("Bundled Preset").toByteArray()
        )
        val (repo, _, _) = newRepo(dao = dao, assets = assets, uriFiles = uriFiles)

        repo.ensureSeededDefaults()
        repo.importUriStrings(listOf("content://user/custom.milk"))

        val initialAll = repo.presets.first()
        val assetPreset = initialAll.first { it.name == "Bundled Preset" }
        val builtInPreset = initialAll.first { it.id == "milk_builtin_cyan_tunnel" }
        val userPreset = initialAll.first { it.name == "Custom User Preset" }

        repo.toggleFavorite(assetPreset.id)
        repo.toggleFavorite(builtInPreset.id)
        repo.toggleFavorite(userPreset.id)

        // Simulate app restart / second seeding pass
        val (restartedRepo, _, _) = newRepo(dao = dao, assets = assets, uriFiles = uriFiles)
        restartedRepo.ensureSeededDefaults()

        val afterReseed = restartedRepo.presets.first()
        assertTrue(afterReseed.first { it.id == assetPreset.id }.isFavorite)
        assertTrue(afterReseed.first { it.id == builtInPreset.id }.isFavorite)

        val preservedUser = afterReseed.find { it.id == userPreset.id }
        assertNotNull("Re-seeding assets must never delete user presets", preservedUser)
        assertTrue(preservedUser!!.isFavorite)
        assertFalse(preservedUser.isBuiltIn)
        assertEquals(userPreset.importedAtEpochMs, preservedUser.importedAtEpochMs)
    }

    @Test
    fun realAssetsDirectoryFixtureIsDiscoveredParsedAndPreservesBuiltInsAndUserPresets() = runBlocking {
        val assetsRoot = listOf(
            File("src/main/assets"),
            File("app/src/main/assets"),
            File("android/app/src/main/assets")
        ).firstOrNull { it.isDirectory }
            ?: error("Could not locate src/main/assets directory from ${File("").absolutePath}")

        val diskAssetSource = object : MilkDropAssetSource {
            override fun list(path: String): List<String> {
                val target = if (path.isBlank()) assetsRoot else File(assetsRoot, path)
                if (!target.isDirectory) return emptyList()
                // Mirror Android AAPT2 packaging: dotfiles like .gitkeep are omitted in packaged APKs,
                // and empty directories do not appear in APK asset listings.
                return target.listFiles()
                    ?.filter { child ->
                        !child.name.startsWith(".") &&
                            (child.isFile || hasPackagedAssets(child))
                    }
                    ?.map { it.name }
                    ?.sorted()
                    .orEmpty()
            }

            override fun openBytes(path: String): ByteArray? {
                val target = File(assetsRoot, path)
                return if (target.isFile && !target.name.startsWith(".")) target.readBytes() else null
            }

            private fun hasPackagedAssets(dir: File): Boolean {
                return dir.walkTopDown().any { it.isFile && !it.name.startsWith(".") }
            }
        }

        val dao = FakeMilkDropPresetDao()
        val storageDir = File(tempFolder.root, "real_asset_test_storage").apply { mkdirs() }
        val userBytes = sampleMilk("User Custom Fixture", zoom = "1.09").toByteArray()
        val uriFiles = mutableMapOf("content://user/fixture_custom.milk" to ("fixture_custom.milk" to userBytes))
        val repo = MilkDropPresetRepository(
            dao = dao,
            presetStorageDir = storageDir,
            assetSource = diskAssetSource,
            uriReader = FakeMilkDropUriReader(uriFiles)
        )

        repo.ensureSeededDefaults()
        repo.importUriStrings(listOf("content://user/fixture_custom.milk"))

        val expectedId = MilkDropPresetRepository.buildAssetPresetId("auralis_test_prism.milk")
        assertTrue(expectedId.startsWith(MilkDropPresetRepository.ASSET_ID_PREFIX))
        assertEquals(expectedId, MilkDropPresetRepository.buildAssetPresetId("auralis_test_prism.milk"))

        val all = repo.presets.first()
        val prism = all.find { it.id == expectedId }
        assertNotNull("Expected original test fixture auralis_test_prism.milk to be discovered", prism)
        assertEquals("Auralis Prism Test", prism!!.name)
        assertEquals("Auralis Audio Labs", prism.author)
        assertEquals("Auralis Bundled", prism.collectionName)
        assertEquals("auralis_test_prism.milk", prism.relativePath)
        assertEquals("asset://milk_presets/auralis_test_prism.milk", prism.sourceUri)
        assertTrue(prism.isBuiltIn)
        assertNull(prism.localCopyPath)

        val parsed = repo.readParsedPreset(prism)
        assertNotNull("readParsedPreset() must read and parse the asset fixture", parsed)
        assertEquals("Auralis Prism Test", parsed!!.name)
        assertEquals(0.972f, parsed.decay, 1e-4f)
        assertEquals(1.022f, parsed.zoom, 1e-4f)
        assertEquals(4, parsed.perFrameEquations.size)
        assertEquals(MilkDropCompatibilityStatus.FULL_MILKDROP_CORE, parsed.compatibility)

        // All 6 existing built-in presets and user-imported preset remain intact
        val builtInIds = all.filter { it.id.startsWith("milk_builtin_") }.map { it.id }.toSet()
        assertEquals(6, builtInIds.size)
        assertEquals(BuiltInMilkDropPresets.entries.map { it.id }.toSet(), builtInIds)
        assertNotNull(all.find { it.id.startsWith(MilkDropPresetRepository.IMPORTED_ID_PREFIX) })
    }

    @Test
    fun emptySubdirectoriesWithOnlyGitkeepDoNotCrashAndAreIgnored() = runBlocking {
        val (repo, _, _) = newRepo(
            assets = mapOf(
                "milk_presets/.gitkeep" to ByteArray(0),
                "milk_presets/EmptyFolder/.gitkeep" to ByteArray(0),
                "milk_presets/Nested/Empty/.gitkeep" to ByteArray(0),
                "milk/.gitkeep" to ByteArray(0),
                "milk_textures/.gitkeep" to ByteArray(0)
            )
        )

        repo.ensureSeededDefaults()

        val all = repo.presets.first()
        assertEquals(6, all.size)
        assertTrue(all.none { it.id.startsWith(MilkDropPresetRepository.ASSET_ID_PREFIX) })
    }
}

