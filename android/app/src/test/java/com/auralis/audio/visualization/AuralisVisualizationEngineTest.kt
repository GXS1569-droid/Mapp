package com.auralis.audio.visualization

import com.auralis.audio.domain.model.AuralisColorPalette
import com.auralis.audio.domain.model.VisualPreset
import com.auralis.audio.domain.model.VisualPresetJsonCodec
import com.auralis.audio.domain.model.VisualPresetValidationResult
import com.auralis.audio.domain.model.VisualizationCategory
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizationParameterId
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
}
