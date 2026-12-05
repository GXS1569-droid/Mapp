package com.auralis.audio.visualization

import com.auralis.audio.domain.model.AuralisColorPalette
import com.auralis.audio.domain.model.VisualPreset
import com.auralis.audio.domain.model.VisualPresetJsonCodec
import com.auralis.audio.domain.model.VisualPresetValidationResult
import com.auralis.audio.domain.model.VisualizationAudioRequirement
import com.auralis.audio.domain.model.VisualizationAutoSwitchConfig
import com.auralis.audio.domain.model.VisualizationAutoSwitchInterval
import com.auralis.audio.domain.model.VisualizationCategory
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDescriptor
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizationMainCategory
import com.auralis.audio.domain.model.VisualizationParameterId
import com.auralis.audio.domain.model.VisualizationPerformanceMode
import com.auralis.audio.domain.model.VisualizationPlaylist
import com.auralis.audio.domain.model.VisualizationRenderTech
import com.auralis.audio.domain.model.VisualizationSpecificParamDef
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.visualization.engine.AuralisVisualizationManager
import com.auralis.audio.visualization.engine.VisualizationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AuralisVisualizationEngineTest {

    @Test
    fun registryContainsAll300VisualizationsAndPreserves58OriginalIds() {
        val all = VisualizationRegistry.allDescriptors()
        assertEquals(300, all.size)

        // Zero duplicate IDs
        assertEquals(all.size, all.map { it.id }.distinct().size)

        // Both permanent oscilloscopes & all 56 original visualizations preserved
        val original58Ids = listOf(
            "osc_classic_xt", "osc_stereo_xy",
            "spec_classic_bars", "spec_mirrored", "spec_circular", "spec_radial", "spec_mountain",
            "spec_smooth_curve", "spec_filled_landscape", "spec_frequency_columns",
            "spec_floating_particles", "spec_landscape_3d",
            "wave_neon", "wave_dual_channel", "wave_mirrored", "wave_circular",
            "wave_ribbon", "wave_layered", "wave_particle", "wave_oscillating_trails",
            "part_reactive_field", "part_explosion_field", "part_orbiting", "part_vortex",
            "part_frequency_streams", "part_beat_bursts", "part_flowing_trails",
            "geom_rotating_structures", "geom_reactive_polygons", "geom_circular_rings",
            "geom_concentric_freq", "geom_expanding_beat", "geom_symmetrical_patterns",
            "geom_wireframe_structures", "geom_layered_tunnels", "geom_fractal_inspired",
            "abs_fluid_color_fields", "abs_gradient_landscapes", "abs_reactive_light_fields",
            "abs_flowing_ribbons", "abs_energy_waves", "abs_layered_shapes",
            "abs_ambient_backgrounds", "abs_organic_wave_fields",
            "retro_eq_display", "retro_digital_waveform", "retro_matrix_field", "retro_neon_grid",
            "retro_digital_spectrum", "retro_vector_display", "retro_wireframe_grid",
            "retro_digital_pulse",
            "spatial_stereo_energy", "spatial_mid_side", "spatial_correlation",
            "spatial_stereo_field", "spatial_orbit", "spatial_lr_separation"
        )
        assertEquals(58, original58Ids.size)
        assertEquals(58, original58Ids.distinct().size)
        val registeredIds = all.map { it.id }.toSet()
        val missingLegacy = original58Ids.filterNot { it in registeredIds }
        assertTrue("Missing original visualization IDs: $missingLegacy", missingLegacy.isEmpty())
        val expansionIds = registeredIds - original58Ids.toSet()
        assertEquals("Expected 242 expansion visualizations alongside 58 legacy IDs", 242, expansionIds.size)

        // Permanent oscilloscopes remain strictly 2 alongside 6 expansion A_OSCILLOSCOPE visualizations (8 total)
        val oscilloscopeCategory = VisualizationRegistry.byCategory(VisualizationCategory.A_OSCILLOSCOPE)
        assertEquals(8, oscilloscopeCategory.size)
        val builtInOscilloscopes = oscilloscopeCategory.filter { it.isBuiltInOscilloscope }
        assertEquals(2, builtInOscilloscopes.size)
        assertEquals(
            setOf(VisualizationRegistry.OSC_CLASSIC_ID, VisualizationRegistry.OSC_STEREO_XY_ID),
            builtInOscilloscopes.map { it.id }.toSet()
        )
        val expansionOscilloscopes = oscilloscopeCategory.filterNot { it.isBuiltInOscilloscope }
        assertEquals(6, expansionOscilloscopes.size)
        assertTrue(VisualizationRegistry.byCategory(VisualizationCategory.B_SPECTRUM).size >= 10)
        assertTrue(VisualizationRegistry.byCategory(VisualizationCategory.C_WAVEFORM).size >= 8)
        assertTrue(VisualizationRegistry.byCategory(VisualizationCategory.D_PARTICLE).size >= 7)
        assertTrue(VisualizationRegistry.byCategory(VisualizationCategory.E_GEOMETRIC).size >= 9)
        assertTrue(VisualizationRegistry.byCategory(VisualizationCategory.F_ABSTRACT).size >= 8)
        assertTrue(VisualizationRegistry.byCategory(VisualizationCategory.G_RETRO_DIGITAL).size >= 8)
        assertTrue(VisualizationRegistry.byCategory(VisualizationCategory.H_STEREO_SPATIAL).size >= 6)

        // All 298 non-oscilloscope visualizations instantiate cleanly with valid descriptors & parameters
        val nonOsc = VisualizationRegistry.nonOscilloscopeDescriptors()
        assertEquals(298, nonOsc.size)
        for (desc in nonOsc) {
            assertTrue("Name must not be blank for ${desc.id}", desc.name.isNotBlank())
            assertTrue("Description must not be blank for ${desc.id}", desc.description.isNotBlank())
            assertTrue("Supported parameters missing for ${desc.id}", desc.supportedParameters.isNotEmpty())
            val instance = VisualizationRegistry.createVisualizationInstance(desc.id)
            assertNotNull("Failed instantiating visualization ${desc.id}", instance)
            assertEquals(desc.id, instance!!.descriptor.id)
        }
    }

    @Test
    fun deterministicNextAndPreviousCyclingCoversAllAndCategorySubsets() {
        val all = VisualizationRegistry.allDescriptors()
        var current = all.first().id
        val visited = mutableSetOf(current)
        repeat(all.size - 1) {
            current = VisualizationRegistry.nextId(current)
            visited.add(current)
        }
        assertEquals(all.size, visited.size)
        assertEquals(all.first().id, VisualizationRegistry.nextId(current))
        assertEquals(all.last().id, VisualizationRegistry.previousId(all.first().id))

        // Category-scoped cycling
        val catB = VisualizationRegistry.byCategory(VisualizationCategory.B_SPECTRUM)
        var bId = catB.first().id
        repeat(catB.size) {
            bId = VisualizationRegistry.nextId(bId, VisualizationCategory.B_SPECTRUM)
        }
        assertEquals(catB.first().id, bId)
    }

    @Test
    fun visualizationConfigSanitizesOutOfBoundsAndRoundTripsCompactly() {
        val dirty = VisualizationConfig(
            palette = AuralisColorPalette.CYBERPUNK,
            customPrimaryArgb = 0x00112233L, // alpha stripped -> should be forced opaque
            speed = 999f,
            sensitivity = Float.NaN,
            density = -10f,
            glow = Float.POSITIVE_INFINITY,
            rotation = -99f,
            trailDecay = 5f
        )
        val clean = dirty.sanitized()
        assertEquals(0xFF112233L, clean.customPrimaryArgb)
        assertEquals(VisualizationParameterId.SPEED.max, clean.speed, 1e-5f)
        assertEquals(VisualizationParameterId.SENSITIVITY.defaultValue, clean.sensitivity, 1e-5f)
        assertEquals(VisualizationParameterId.DENSITY.min, clean.density, 1e-5f)
        assertEquals(VisualizationParameterId.GLOW.defaultValue, clean.glow, 1e-5f)
        assertEquals(VisualizationParameterId.ROTATION.min, clean.rotation, 1e-5f)
        assertEquals(VisualizationParameterId.TRAIL_DECAY.max, clean.trailDecay, 1e-5f)

        val restored = VisualizationConfig.deserializeCompact(clean.serializeCompact())
        assertEquals(clean, restored)
    }

    @Test
    fun visualPresetJsonCodecValidatesStrictSchemaAndRejectsMalformedOrUnknownInputs() {
        val original = VisualPreset(
            id = "custom_preset_42",
            name = "Deep Aurora Tunnel",
            visualizationId = "geom_layered_tunnels",
            config = VisualizationConfig(
                palette = AuralisColorPalette.CUSTOM,
                customPrimaryArgb = 0xFF12ABFFL,
                customSecondaryArgb = 0xFFFF3388L,
                customAccentArgb = 0xFFFFFF66L,
                speed = 1.45f,
                rotation = -0.75f,
                glow = 1.15f
            ),
            isBuiltIn = false
        )
        val json = VisualPresetJsonCodec.toJson(original)
        val parsedResult = VisualPresetJsonCodec.fromJson(json) { VisualizationRegistry.isKnownId(it) }
        assertTrue(parsedResult is VisualPresetValidationResult.Valid)
        val valid = (parsedResult as VisualPresetValidationResult.Valid).preset
        assertEquals(original.name, valid.name)
        assertEquals(original.visualizationId, valid.visualizationId)
        assertEquals(AuralisColorPalette.CUSTOM, valid.config.palette)
        assertEquals(0xFF12ABFFL, valid.config.customPrimaryArgb)
        assertEquals(1.45f, valid.config.speed, 1e-3f)
        assertEquals(-0.75f, valid.config.rotation, 1e-3f)

        // Malformed JSON rejected
        assertTrue(
            VisualPresetJsonCodec.fromJson("{not valid json", VisualizationRegistry::isKnownId)
                is VisualPresetValidationResult.Invalid
        )

        // Unsupported schema version rejected
        val badVersion = json.replace("\"schemaVersion\": 1", "\"schemaVersion\": 99")
        assertTrue(
            VisualPresetJsonCodec.fromJson(badVersion, VisualizationRegistry::isKnownId)
                is VisualPresetValidationResult.Invalid
        )

        // Unknown visualization ID rejected
        val unknownVis = json.replace("geom_layered_tunnels", "removed_engine_unknown_999")
        assertTrue(
            VisualPresetJsonCodec.fromJson(unknownVis, VisualizationRegistry::isKnownId)
                is VisualPresetValidationResult.Invalid
        )
    }

    @Test
    fun visualizationManagerAndFoundationEnginePreservePerVisualizationConfigAcrossModeSwitches() = runBlocking {
        val manager = AuralisVisualizationManager()
        manager.selectVisualization("part_vortex")
        val vortexCfg = VisualizationConfig(palette = AuralisColorPalette.EMBER, particleCount = 1.75f)
        manager.updateActiveConfig(vortexCfg)

        manager.selectVisualization("retro_matrix_field")
        assertEquals(
            VisualizationRegistry.findDescriptor("retro_matrix_field")!!.defaultConfig,
            manager.currentConfigSnapshot()
        )

        // Returning to part_vortex preserves its customized configuration
        manager.selectVisualization("part_vortex")
        assertEquals(AuralisColorPalette.EMBER, manager.currentConfigSnapshot().palette)
        assertEquals(1.75f, manager.currentConfigSnapshot().particleCount, 1e-5f)

        // FoundationVisualizerEngine integrates mode switching, presets, and quality updates cleanly
        val engine = FoundationVisualizerEngine()
        assertEquals(300, engine.visualizerState.value.availableVisualizations.size)
        engine.selectVisualization("abs_fluid_color_fields")
        assertEquals(VisualizationEngineMode.AURALIS_VISUAL_ENGINE, engine.visualizerState.value.visualizationMode)
        assertEquals("abs_fluid_color_fields", engine.visualizerState.value.activeVisualizationId)

        engine.setVisualizationMode(VisualizationEngineMode.CLASSIC_OSCILLOSCOPE)
        assertEquals(VisualizationEngineMode.CLASSIC_OSCILLOSCOPE, engine.visualizerState.value.visualizationMode)
        assertEquals(VisualizationRegistry.OSC_CLASSIC_ID, engine.visualizerState.value.activeVisualizationId)

        // Returning to Auralis Visual Engine restores last selected non-oscilloscope visualization
        engine.setVisualizationMode(VisualizationEngineMode.AURALIS_VISUAL_ENGINE)
        assertEquals("abs_fluid_color_fields", engine.visualizerState.value.activeVisualizationId)

        engine.updateQuality(VisualizerQuality.ULTRA)
        assertEquals(2048, engine.visualizerState.value.quality.fftSize)
        assertFalse(engine.visualizerState.value.isFullScreen)
    }

    @Test
    fun taxonomyDefinesAll24CategoriesAndEnrichesAll300Descriptors() {
        val categories = VisualizationMainCategory.entries
        assertEquals(24, categories.size)
        assertEquals((1..24).toList(), categories.map { it.sortOrder }.sorted())

        for (cat in categories) {
            assertTrue(cat.displayName.isNotBlank())
            assertTrue(cat.shortName.isNotBlank())
            assertTrue(cat.description.isNotBlank())
            assertTrue(cat.iconKey.isNotBlank())
            assertEquals(cat, VisualizationMainCategory.fromIdOrName(cat.name))
            assertEquals(cat, VisualizationMainCategory.fromIdOrName(cat.displayName))
            val primaryEntries = VisualizationRegistry.byMainCategory(cat, includeSecondary = false)
            assertTrue("Category $cat should have at least 6 primary visualizations", primaryEntries.size >= 6)
        }
        for (legacy in VisualizationCategory.entries) {
            assertNotNull(VisualizationMainCategory.fromLegacyCategory(legacy))
        }

        val all = VisualizationRegistry.allDescriptors()
        assertEquals(300, all.size)
        assertEquals(300, VisualizationMainCategory.entries.sumOf {
            VisualizationRegistry.byMainCategory(it, includeSecondary = false).size
        })
        for (desc in all) {
            assertTrue("Missing searchTags for ${desc.id}", desc.searchTags.isNotEmpty())
            assertTrue("Missing audioRequirements for ${desc.id}", desc.audioRequirements.isNotEmpty())
            assertTrue("Descriptor must belong to its primaryCategory for ${desc.id}", desc.belongsToMainCategory(desc.primaryCategory))
            assertTrue("Descriptor must appear in registry byMainCategory for ${desc.id}", desc in VisualizationRegistry.byMainCategory(desc.primaryCategory))
        }

        // Tag & alias search reaches secondary and tag-indexed visuals cleanly
        val mountains = VisualizationRegistry.search("mountain")
        assertTrue(mountains.any { it.id == "spec_mountain" })
        val underwater = VisualizationRegistry.byMainCategory(VisualizationMainCategory.UNDERWATER, includeSecondary = true)
        assertTrue(underwater.isNotEmpty())

        // Engine sync reflects activeMainCategory
        runBlocking {
            val engine = FoundationVisualizerEngine()
            engine.selectVisualization("spec_mountain")
            assertEquals(VisualizationMainCategory.NATURE_ELEMENTS, engine.visualizerState.value.activeMainCategory)
        }
    }

    @Test
    fun presetCodecV2AndSanitizedForSupportExtraParametersAndBackwardCompatibility() {
        val customDefs = listOf(
            VisualizationSpecificParamDef(
                key = "branch_angle",
                label = "Branch Angle",
                min = 10f,
                max = 90f,
                defaultValue = 35f,
                unitSuffix = "deg"
            ),
            VisualizationSpecificParamDef(
                key = "recursion_depth",
                label = "Recursion Depth",
                min = 1f,
                max = 8f,
                defaultValue = 5f
            )
        )
        val syntheticDescriptor = VisualizationDescriptor(
            id = "geom_layered_tunnels",
            name = "Layered Geometry Tunnels",
            category = VisualizationCategory.E_GEOMETRIC,
            description = "Test descriptor with custom defs",
            renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
            supportedParameters = setOf(VisualizationParameterId.SPEED, VisualizationParameterId.GLOW),
            defaultConfig = VisualizationConfig(speed = 1.0f, glow = 0.9f, rotation = 0.35f),
            audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
            customParameterDefs = customDefs
        )

        val dirtyCfg = VisualizationConfig(
            speed = 1.6f,
            rotation = -1.2f, // unsupported on syntheticDescriptor -> should revert to default 0.35f
            extraParameters = mapOf(
                "branch_angle" to 140f, // out of max 90f -> clamped to 90f
                "unknown_key" to 42f    // not in descriptor -> dropped
            )
        )
        val sanitized = dirtyCfg.sanitizedFor(syntheticDescriptor)
        assertEquals(1.6f, sanitized.speed, 1e-5f)
        assertEquals(0.35f, sanitized.rotation, 1e-5f)
        assertEquals(90f, sanitized.getExtraParameter(customDefs[0].key, customDefs[0].defaultValue), 1e-5f)
        assertEquals(5f, sanitized.getExtraParameter(customDefs[1].key, customDefs[1].defaultValue), 1e-5f)
        assertFalse(sanitized.extraParameters.containsKey("unknown_key"))

        val presetV2 = VisualPreset(
            id = "vp_v2_test",
            name = "Fractal Test Look",
            visualizationId = syntheticDescriptor.id,
            config = sanitized
        )
        val jsonV2 = VisualPresetJsonCodec.toJson(presetV2)
        assertTrue(jsonV2.contains("\"schemaVersion\": 2"))
        assertTrue(jsonV2.contains("\"extraParameters\""))

        val parsedV2 = VisualPresetJsonCodec.fromJsonWithDescriptorLookup(jsonV2) { id ->
            if (id == syntheticDescriptor.id) syntheticDescriptor else null
        }
        assertTrue(parsedV2 is VisualPresetValidationResult.Valid)
        val restoredCfg = (parsedV2 as VisualPresetValidationResult.Valid).preset.config
        assertEquals(90f, restoredCfg.getExtraParameter(customDefs[0].key, customDefs[0].defaultValue), 1e-3f)
        assertEquals(5f, restoredCfg.getExtraParameter(customDefs[1].key, customDefs[1].defaultValue), 1e-3f)
        assertFalse(restoredCfg.extraParameters.containsKey("unknown_key"))

        // Compact serialization preserves extraParameters cleanly
        val compactRestored = VisualizationConfig.deserializeCompact(sanitized.serializeCompact())
        assertEquals(90f, compactRestored!!.extraParameters["branch_angle"] ?: 0f, 1e-3f)
    }

    @Test
    fun builtInPlaylistsAndSmartNextResolutionRespectQueuePlaylistAndAvoidRecent() {
        val playlists = VisualizationRegistry.builtInPlaylists
        assertTrue(playlists.size >= 5)
        for (playlist in playlists) {
            assertTrue("Playlist ${playlist.id} must have entries", playlist.visualizationIds.isNotEmpty())
            for (visId in playlist.visualizationIds) {
                assertTrue("Playlist ${playlist.id} references unknown ID '$visId'", VisualizationRegistry.isKnownId(visId))
            }
        }

        // 1. Queue takes priority and skips invalid entries
        val (queuedNext, remainingQueue) = VisualizationRegistry.resolveNextSmartVisualization(
            currentId = "spec_classic_bars",
            queueIds = listOf("nonexistent_id", "frac_julia_orbit_bloom", "cosmic_black_hole_accretion"),
            activePlaylist = playlists.first(),
            categoryFilter = null,
            shuffle = false,
            recentIds = emptyList(),
            avoidRecent = true
        )
        assertEquals("frac_julia_orbit_bloom", queuedNext)
        assertEquals(listOf("cosmic_black_hole_accretion"), remainingQueue)

        // 2. Playlist sequential progression wraps cleanly
        val synth = playlists.first()
        val (seqNext, seqQueue) = VisualizationRegistry.resolveNextSmartVisualization(
            currentId = synth.visualizationIds.first(),
            queueIds = emptyList(),
            activePlaylist = synth,
            categoryFilter = null,
            shuffle = false,
            recentIds = emptyList(),
            avoidRecent = true
        )
        assertEquals(synth.visualizationIds[1], seqNext)
        assertTrue(seqQueue.isEmpty())

        // 3. Shuffle with avoidRecentRepeats avoids recently played pool members
        val poolPlaylist = VisualizationPlaylist(
            id = "test_pool",
            name = "Test Pool",
            visualizationIds = listOf(
                "spec_classic_bars",
                "wave_neon",
                "part_explosion_field",
                "geom_layered_tunnels",
                "frac_julia_orbit_bloom"
            )
        )
        val recentBlocked = listOf("wave_neon", "part_explosion_field", "geom_layered_tunnels")
        val (shuffled, _) = VisualizationRegistry.resolveNextSmartVisualization(
            currentId = "spec_classic_bars",
            queueIds = emptyList(),
            activePlaylist = poolPlaylist,
            categoryFilter = null,
            shuffle = true,
            recentIds = recentBlocked,
            avoidRecent = true,
            random = Random(42)
        )
        assertEquals("frac_julia_orbit_bloom", shuffled)
        assertNotEquals("spec_classic_bars", shuffled)
    }

    @Test
    fun smartNextHandlesExhaustionOutOfPoolRecentsEmptyPlaylistsAndInvalidQueues() {
        val smallPlaylist = VisualizationPlaylist(
            id = "small_pool",
            name = "Small Pool",
            visualizationIds = listOf("spec_classic_bars", "wave_neon", "part_explosion_field", "geom_layered_tunnels")
        )

        // 1. Out-of-pool and currentId entries in recentIds must not consume avoid-recent capacity
        val (avoidedWithNoise, _) = VisualizationRegistry.resolveNextSmartVisualization(
            currentId = "spec_classic_bars",
            queueIds = emptyList(),
            activePlaylist = smallPlaylist,
            categoryFilter = null,
            shuffle = true,
            recentIds = listOf(
                "spec_classic_bars",
                "cosmic_black_hole_accretion",
                "frac_mandelbrot_beat_zoom",
                "wave_neon",
                "part_explosion_field"
            ),
            avoidRecent = true,
            random = Random(7)
        )
        assertEquals("geom_layered_tunnels", avoidedWithNoise)

        // 2. When all non-current playlist entries are recent (newest-first), pick the least-recently-played item
        val (leastRecentPick, _) = VisualizationRegistry.resolveNextSmartVisualization(
            currentId = "spec_classic_bars",
            queueIds = emptyList(),
            activePlaylist = smallPlaylist,
            categoryFilter = null,
            shuffle = true,
            recentIds = listOf("spec_classic_bars", "geom_layered_tunnels", "part_explosion_field", "wave_neon"),
            avoidRecent = true,
            random = Random(99)
        )
        assertEquals("wave_neon", leastRecentPick)

        // 3. Invalid-only queue falls through cleanly to playlist and returns empty remaining queue
        val (afterInvalidQueue, remainingAfterInvalid) = VisualizationRegistry.resolveNextSmartVisualization(
            currentId = "spec_classic_bars",
            queueIds = listOf("missing_1", "missing_2"),
            activePlaylist = smallPlaylist,
            categoryFilter = null,
            shuffle = false,
            recentIds = emptyList(),
            avoidRecent = true
        )
        assertEquals("wave_neon", afterInvalidQueue)
        assertTrue(remainingAfterInvalid.isEmpty())

        // 4. Empty playlist falls back cleanly to categoryFilter or full non-oscilloscope library
        val emptyPlaylist = VisualizationPlaylist(id = "empty_pl", name = "Empty", visualizationIds = emptyList())
        val (catFallback, _) = VisualizationRegistry.resolveNextSmartVisualization(
            currentId = "spec_classic_bars",
            queueIds = emptyList(),
            activePlaylist = emptyPlaylist,
            categoryFilter = VisualizationMainCategory.FRACTALS,
            shuffle = true,
            recentIds = emptyList(),
            avoidRecent = true,
            random = Random(11)
        )
        assertTrue(
            VisualizationRegistry.findDescriptor(catFallback)!!.belongsToMainCategory(VisualizationMainCategory.FRACTALS)
        )

        // 5. Sequential wrap-around returns to the start of the playlist when at the end
        val (wrappedNext, _) = VisualizationRegistry.resolveNextSmartVisualization(
            currentId = "geom_layered_tunnels",
            queueIds = emptyList(),
            activePlaylist = smallPlaylist,
            categoryFilter = null,
            shuffle = false,
            recentIds = emptyList(),
            avoidRecent = true
        )
        assertEquals("spec_classic_bars", wrappedNext)
    }

    @Test
    fun foundationEngineManagesQueuePlaylistsPerformanceModeAndBoundedRecentHistory() = runBlocking {
        val engine = FoundationVisualizerEngine()
        assertEquals(VisualizationRegistry.builtInPlaylists.size, engine.visualizerState.value.playlists.size)

        engine.updatePerformanceMode(VisualizationPerformanceMode.PERFORMANCE)
        assertEquals(VisualizationPerformanceMode.PERFORMANCE, engine.visualizerState.value.performanceMode)

        val autoSwitch = VisualizationAutoSwitchConfig(
            interval = VisualizationAutoSwitchInterval.SEC_30,
            shuffle = true,
            avoidRecentRepeats = true,
            pauseWhenAudioPaused = false,
            categoryFilter = VisualizationMainCategory.FRACTALS
        )
        engine.updateAutoSwitchConfig(autoSwitch)
        assertEquals(autoSwitch, engine.visualizerState.value.autoSwitchConfig)

        engine.setVisualizationQueue(listOf("frac_julia_orbit_bloom", "invalid_id_ignored", "cosmic_black_hole_accretion"))
        assertEquals(
            listOf("frac_julia_orbit_bloom", "cosmic_black_hole_accretion"),
            engine.visualizerState.value.visualizationQueue
        )

        val customPlaylist = VisualizationPlaylist(
            id = "custom_1",
            name = "My Fractals",
            visualizationIds = listOf("frac_julia_orbit_bloom", "frac_mandelbrot_beat_zoom")
        )
        engine.setVisualizationPlaylists(VisualizationRegistry.builtInPlaylists + customPlaylist, activePlaylistId = "custom_1")
        assertEquals("custom_1", engine.visualizerState.value.activePlaylistId)

        // Selecting 30 unique visualizations caps recentVisualizationIds at 24 with latest first
        val first30 = VisualizationRegistry.allDescriptors().take(30).map { it.id }
        for (id in first30) {
            engine.selectVisualization(id)
        }
        val recents = engine.visualizerState.value.recentVisualizationIds
        assertEquals(24, recents.size)
        assertEquals(first30.last(), recents.first())
    }
}
