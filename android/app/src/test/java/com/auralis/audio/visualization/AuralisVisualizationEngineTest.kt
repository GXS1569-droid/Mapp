package com.auralis.audio.visualization

import com.auralis.audio.domain.model.AuralisColorPalette
import com.auralis.audio.domain.model.VisualPreset
import com.auralis.audio.domain.model.VisualPresetJsonCodec
import com.auralis.audio.domain.model.VisualPresetValidationResult
import com.auralis.audio.domain.model.VisualizationAudioRequirement
import com.auralis.audio.domain.model.VisualizationCategory
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDescriptor
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizationMainCategory
import com.auralis.audio.domain.model.VisualizationParameterId
import com.auralis.audio.domain.model.VisualizationRenderTech
import com.auralis.audio.domain.model.VisualizationSpecificParamDef
import com.auralis.audio.domain.model.VisualizerQuality
import com.auralis.audio.visualization.engine.AuralisVisualizationManager
import com.auralis.audio.visualization.engine.VisualizationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuralisVisualizationEngineTest {

    @Test
    fun registryContainsAll58OriginalVisualizationsWithExactCategoryCounts() {
        val all = VisualizationRegistry.allDescriptors()
        assertEquals(58, all.size)

        // Zero duplicate IDs
        assertEquals(all.size, all.map { it.id }.distinct().size)

        // Category counts match specification A(2), B(10), C(8), D(7), E(9), F(8), G(8), H(6)
        assertEquals(2, VisualizationRegistry.byCategory(VisualizationCategory.A_OSCILLOSCOPE).size)
        assertEquals(10, VisualizationRegistry.byCategory(VisualizationCategory.B_SPECTRUM).size)
        assertEquals(8, VisualizationRegistry.byCategory(VisualizationCategory.C_WAVEFORM).size)
        assertEquals(7, VisualizationRegistry.byCategory(VisualizationCategory.D_PARTICLE).size)
        assertEquals(9, VisualizationRegistry.byCategory(VisualizationCategory.E_GEOMETRIC).size)
        assertEquals(8, VisualizationRegistry.byCategory(VisualizationCategory.F_ABSTRACT).size)
        assertEquals(8, VisualizationRegistry.byCategory(VisualizationCategory.G_RETRO_DIGITAL).size)
        assertEquals(6, VisualizationRegistry.byCategory(VisualizationCategory.H_STEREO_SPATIAL).size)

        // All 56 non-oscilloscope visualizations instantiate cleanly with valid descriptors & parameters
        val nonOsc = VisualizationRegistry.nonOscilloscopeDescriptors()
        assertEquals(56, nonOsc.size)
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
        val unknownVis = json.replace("geom_layered_tunnels", "milkdrop_unknown_999")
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
        assertEquals(58, engine.visualizerState.value.availableVisualizations.size)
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
    fun taxonomyDefinesAll24CategoriesAndEnrichesAll58Descriptors() {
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
        }
        for (legacy in VisualizationCategory.entries) {
            assertNotNull(VisualizationMainCategory.fromLegacyCategory(legacy))
        }

        val all = VisualizationRegistry.allDescriptors()
        assertEquals(58, all.size)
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
}
