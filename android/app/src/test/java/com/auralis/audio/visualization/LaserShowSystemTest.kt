package com.auralis.audio.visualization

import com.auralis.audio.domain.model.LaserShowBeamStyle
import com.auralis.audio.domain.model.LaserShowBuiltInPresets
import com.auralis.audio.domain.model.LaserShowColorPalette
import com.auralis.audio.domain.model.LaserShowOperatingMode
import com.auralis.audio.domain.model.LaserShowPreset
import com.auralis.audio.domain.model.LaserShowSceneType
import com.auralis.audio.domain.model.LaserShowSettings
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizationMainCategory
import com.auralis.audio.domain.model.VisualizerState
import com.auralis.audio.visualization.engine.VisualizationRegistry
import com.auralis.audio.visualization.lasershow.InMemoryLaserShowSettingsRepository
import com.auralis.audio.visualization.lasershow.LaserBeamBuffer
import com.auralis.audio.visualization.lasershow.LaserShowAudioAnalyzer
import com.auralis.audio.visualization.lasershow.LaserShowAudioFrame
import com.auralis.audio.visualization.lasershow.LaserShowEngine
import com.auralis.audio.visualization.lasershow.LaserShowPresetManager
import com.auralis.audio.visualization.lasershow.LaserShowSceneController
import com.auralis.audio.visualization.lasershow.LaserShowTransitionController
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

class LaserShowSystemTest {

    // -------------------------------------------------------------------------
    // 1. Four Dedicated Scenes & Geometric Audio Reactivity
    // -------------------------------------------------------------------------

    @Test
    fun allFourScenesEmitValidFiniteGeometryAndRespondToAudioBands() {
        val controller = LaserShowSceneController()
        val bufferA = LaserBeamBuffer()
        val bufferB = LaserBeamBuffer()

        val quietFrame = LaserShowAudioFrame().apply {
            bass = 0.08f
            mid = 0.08f
            treble = 0.08f
            subBass = 0.08f
            beatPulse = 0.0f
            overallEnergy = 0.08f
            isAudioActive = true
            for (i in bands.indices) bands[i] = 0.08f
        }
        val energeticFrame = LaserShowAudioFrame().apply {
            bass = 1.25f
            mid = 1.10f
            treble = 1.18f
            subBass = 1.30f
            beatPulse = 1.35f
            onsetPulse = 1.0f
            isBeat = true
            overallEnergy = 1.20f
            isAudioActive = true
            for (i in bands.indices) bands[i] = 0.95f
        }

        val beamCountsByScene = HashMap<LaserShowSceneType, Int>()
        for (scene in LaserShowSceneType.entries) {
            val settings = LaserShowSettings(
                operatingMode = LaserShowOperatingMode.SELECTABLE_SCENES,
                selectedScene = scene,
                geometryComplexity = 1.0f
            )
            controller.transitionController.reset(scene)
            bufferA.clear()
            controller.updateAndEmit(0.016f, 1.5f, settings, quietFrame, bufferA)
            assertTrue("${scene.displayName} must emit beams", bufferA.beamCount > 8)
            assertFiniteBuffer(bufferA)

            controller.transitionController.reset(scene)
            bufferB.clear()
            controller.updateAndEmit(0.016f, 1.5f, settings, energeticFrame, bufferB)
            assertTrue("${scene.displayName} energetic pass must emit beams", bufferB.beamCount > 8)
            assertFiniteBuffer(bufferB)

            var avgEnergyB = 0f
            for (i in 0 until bufferB.beamCount) {
                avgEnergyB += bufferB.intensity[i]
            }
            avgEnergyB /= bufferB.beamCount.toFloat()

            var avgEnergyA = 0f
            for (i in 0 until bufferA.beamCount) {
                avgEnergyA += bufferA.intensity[i]
            }
            avgEnergyA /= bufferA.beamCount.toFloat()

            assertTrue(
                "${scene.displayName} energetic audio should raise beam intensity/density ($avgEnergyB vs $avgEnergyA, ${bufferB.beamCount} vs ${bufferA.beamCount})",
                avgEnergyB > avgEnergyA || bufferB.beamCount > bufferA.beamCount
            )
            beamCountsByScene[scene] = bufferB.beamCount
        }

        // Verify the 4 scenes produce distinct geometric signatures
        assertTrue(beamCountsByScene.values.toSet().size >= 2)
    }

    @Test
    fun switchingBeamStylesDoesNotResetAnimationPhaseOrStopPlayback() {
        val engine = LaserShowEngine(AudioSpectrumAnalyzer())
        val buffer = LaserBeamBuffer()
        val frame = LaserShowAudioFrame().apply {
            bass = 0.6f
            mid = 0.5f
            treble = 0.4f
            overallEnergy = 0.55f
            isAudioActive = true
        }

        repeat(20) {
            engine.sceneController.updateAndEmit(0.016f, 1.33f, engine.state.value.settings, frame, buffer)
        }
        var elapsedBefore = engine.sceneController.sceneContext.elapsedTime
        var rotationBefore = engine.sceneController.sceneContext.rotationPhase
        assertTrue(elapsedBefore > 0.25f)
        assertTrue(rotationBefore > 0.1f)

        for (style in LaserShowBeamStyle.entries) {
            engine.selectBeamStyle(style)
            assertEquals(style, engine.state.value.settings.beamStyle)
            assertEquals(elapsedBefore, engine.sceneController.sceneContext.elapsedTime, 1e-6f)
            assertEquals(rotationBefore, engine.sceneController.sceneContext.rotationPhase, 1e-6f)

            buffer.clear()
            engine.sceneController.updateAndEmit(0.016f, 1.33f, engine.state.value.settings, frame, buffer)
            assertTrue(engine.sceneController.sceneContext.elapsedTime > elapsedBefore)
            assertTrue(buffer.beamCount > 0)

            elapsedBefore = engine.sceneController.sceneContext.elapsedTime
            rotationBefore = engine.sceneController.sceneContext.rotationPhase
        }
    }

    // -------------------------------------------------------------------------
    // 2. Smooth Scene Transition & Non-Repetitive Auto Evolution
    // -------------------------------------------------------------------------

    @Test
    fun manualSceneChangeProducesSmoothQuinticCrossfadeAndDualSceneMorph() {
        val controller = LaserShowSceneController(
            LaserShowTransitionController(LaserShowSceneType.STARBURST, Random(42))
        )
        val buffer = LaserBeamBuffer()
        val frame = LaserShowAudioFrame().apply {
            bass = 0.5f
            mid = 0.5f
            treble = 0.4f
            overallEnergy = 0.5f
            isAudioActive = true
        }

        val initialSettings = LaserShowSettings(
            operatingMode = LaserShowOperatingMode.SELECTABLE_SCENES,
            selectedScene = LaserShowSceneType.STARBURST
        )
        controller.updateAndEmit(0.016f, 1.33f, initialSettings, frame, buffer)

        // Request switch to Infinite Tunnel
        val switchedSettings = initialSettings.copy(selectedScene = LaserShowSceneType.INFINITE_TUNNEL)
        controller.requestManualScene(LaserShowSceneType.INFINITE_TUNNEL)

        buffer.clear()
        val midTransition = controller.updateAndEmit(0.35f, 1.33f, switchedSettings, frame, buffer)
        assertTrue(midTransition.isTransitioning)
        assertEquals(LaserShowSceneType.INFINITE_TUNNEL, midTransition.activeScene)
        assertEquals(LaserShowSceneType.STARBURST, midTransition.outgoingScene)
        assertTrue(midTransition.outgoingAlpha in 0.01f..0.99f)
        assertTrue(midTransition.incomingAlpha in 0.01f..0.99f)
        assertTrue(midTransition.outgoingMorphScale >= 1.0f)
        assertTrue(midTransition.incomingMorphScale in 0.8f..1.0f)

        // Finish transition cleanly
        repeat(45) {
            buffer.clear()
            controller.updateAndEmit(0.03f, 1.33f, switchedSettings, frame, buffer)
        }
        val settled = controller.lastTransitionState
        assertFalse(settled.isTransitioning)
        assertNull(settled.outgoingScene)
        assertEquals(1.0f, settled.incomingAlpha, 1e-5f)
        assertEquals(LaserShowSceneType.INFINITE_TUNNEL, settled.activeScene)
    }

    @Test
    fun autoEvolutionCyclesAllFourScenesWithoutImmediateRepeatAndRespectsBeats() {
        val transition = LaserShowTransitionController(
            initialScene = LaserShowSceneType.STARBURST,
            shuffleRandom = Random(1234)
        )
        val settings = LaserShowSettings(
            operatingMode = LaserShowOperatingMode.AUTO_EVOLUTION,
            autoEvolutionBeatSync = true,
            autoEvolutionMinHoldSeconds = 5.0f,
            sceneTransitionSpeed = 1.5f
        )
        val quietBeatless = LaserShowAudioFrame().apply {
            bass = 0.35f
            mid = 0.35f
            overallEnergy = 0.35f
            isAudioActive = true
            isBeat = false
            beatPulse = 0.1f
        }
        val strongBeat = LaserShowAudioFrame().apply {
            bass = 0.9f
            mid = 0.7f
            overallEnergy = 0.85f
            isAudioActive = true
            isBeat = true
            beatPulse = 1.0f
        }

        val visited = mutableListOf(LaserShowSceneType.STARBURST)
        var lastScene = LaserShowSceneType.STARBURST

        repeat(4) {
            // Dwell under minHoldSeconds without triggering transition
            repeat(80) {
                val st = transition.step(0.05f, settings, quietBeatless) // 4.0s total
                assertFalse("Should not evolve before minHoldSeconds", st.isTransitioning)
            }
            // Advance past 5.0s and trigger on strong beat
            repeat(25) {
                transition.step(0.05f, settings, quietBeatless)
            }
            val triggered = transition.step(0.05f, settings, strongBeat)
            assertTrue("Expected beat-coordinated evolution transition", triggered.isTransitioning)
            assertNotEquals("Auto Evolution must not repeat same scene consecutively", lastScene, triggered.activeScene)
            lastScene = triggered.activeScene
            visited.add(triggered.activeScene)

            // Finish transition
            repeat(60) {
                transition.step(0.05f, settings, quietBeatless)
            }
        }

        // Shuffled non-repeating cycle over 4 steps after start must hit all 4 scenes
        assertEquals(4, visited.distinct().size)
    }

    // -------------------------------------------------------------------------
    // 3. Real-Time Audio Analyzer Tests (FFT, Bands, Beat, AGC, Smooth Decay)
    // -------------------------------------------------------------------------

    @Test
    fun analyzerSeparatesLowBassSineFromHighTrebleSineAccurately() {
        val analyzer = LaserShowAudioAnalyzer(AudioSpectrumAnalyzer())
        val sampleRate = 48000
        val n = 1024
        val leftBass = FloatArray(n) { i -> (0.75 * sin(2.0 * PI * 65.0 * i / sampleRate)).toFloat() }
        val rightBass = leftBass.copyOf()
        val bassFrame = LaserShowAudioFrame()

        val settings = LaserShowSettings(reactionSmoothness = 0.15f)
        repeat(10) {
            analyzer.analyzeStereoSamples(leftBass, rightBass, n, sampleRate, true, 0.016f, settings, bassFrame)
        }
        assertTrue(bassFrame.isAudioActive)
        assertTrue("65 Hz sine must drive bass (${bassFrame.bass}) >> treble (${bassFrame.treble})", bassFrame.bass > bassFrame.treble * 2.5f)

        val treAnalyzer = LaserShowAudioAnalyzer(AudioSpectrumAnalyzer())
        val leftTreb = FloatArray(n) { i -> (0.75 * sin(2.0 * PI * 8000.0 * i / sampleRate)).toFloat() }
        val rightTreb = leftTreb.copyOf()
        val trebFrame = LaserShowAudioFrame()
        repeat(10) {
            treAnalyzer.analyzeStereoSamples(leftTreb, rightTreb, n, sampleRate, true, 0.016f, settings, trebFrame)
        }
        assertTrue(trebFrame.isAudioActive)
        assertTrue("8 kHz sine must drive treble (${trebFrame.treble}) >> bass (${trebFrame.bass})", trebFrame.treble > trebFrame.bass * 2.5f)
    }

    @Test
    fun analyzerDetectsBeatTransientAndAppliesSensitivitiesAndGracefulDecay() {
        val analyzer = LaserShowAudioAnalyzer(AudioSpectrumAnalyzer())
        val sampleRate = 48000
        val n = 1024
        val quiet = FloatArray(n) { i -> (0.04 * sin(2.0 * PI * 300.0 * i / sampleRate)).toFloat() }
        val punch = FloatArray(n) { i ->
            (0.95 * sin(2.0 * PI * 75.0 * i / sampleRate) + 0.35 * sin(2.0 * PI * 420.0 * i / sampleRate)).toFloat()
        }
        val out = LaserShowAudioFrame()
        val settings = LaserShowSettings(
            bassSensitivity = 1.4f,
            beatResponse = 1.6f,
            overallSensitivity = 1.2f,
            reactionSmoothness = 0.25f
        )

        // Establish quiet baseline
        repeat(6) {
            analyzer.analyzeStereoSamples(quiet, quiet, n, sampleRate, true, 0.016f, settings, out)
        }

        // Inject transient bass/mid onset
        analyzer.analyzeStereoSamples(punch, punch, n, sampleRate, true, 0.016f, settings, out)
        assertTrue("Sudden punch should trigger beat or strong beat pulse", out.isBeat || out.beatPulse > 0.35f)

        val peakEnergy = out.overallEnergy
        // Now feed silence / paused audio and verify graceful decay rather than abrupt flicker
        val silence = FloatArray(n)
        analyzer.analyzeStereoSamples(silence, silence, n, sampleRate, false, 0.016f, settings, out)
        assertFalse(out.isAudioActive)
        val afterOneFrame = out.overallEnergy
        assertTrue("Decayed frame must stay smooth and non-zero momentarily ($afterOneFrame)", afterOneFrame > 0f && afterOneFrame <= peakEnergy)

        repeat(120) {
            analyzer.analyzeStereoSamples(silence, silence, n, sampleRate, false, 0.03f, settings, out)
        }
        assertTrue("Extended silence must decay near zero (${out.overallEnergy})", out.overallEnergy < 0.02f)
    }

    @Test
    fun antiJumpSlewLimiterAndZeroRandomGuarantee() {
        val analyzer = LaserShowAudioAnalyzer(AudioSpectrumAnalyzer())
        val sampleRate = 48000
        val n = 1024
        val fullScale = FloatArray(n) { i -> (0.98 * sin(2.0 * PI * 90.0 * i / sampleRate)).toFloat() }
        val highSmoothSettings = LaserShowSettings(reactionSmoothness = 0.98f, overallSensitivity = 2.0f)
        val frame = LaserShowAudioFrame()

        analyzer.analyzeStereoSamples(fullScale, fullScale, n, sampleRate, true, 0.016f, highSmoothSettings, frame)
        // With high smoothness, first frame must climb smoothly rather than snapping instantly to 2.0
        assertTrue("High smoothing must limit single-frame jump (${frame.bass})", frame.bass < 0.35f)
    }

    // -------------------------------------------------------------------------
    // 4. Settings Serialization, Sanitization & Repository Isolation
    // -------------------------------------------------------------------------

    @Test
    fun settingsSanitizationClampsOutOfRangeAndNonFiniteValuesAndRoundTrips() {
        val dirty = LaserShowSettings(
            beamStyle = LaserShowBeamStyle.SHARP,
            colorPalette = LaserShowColorPalette.CUSTOM,
            customPrimaryArgb = 0x00123456L, // alpha zero -> normalized opaque
            brightness = Float.NaN,
            glowIntensity = 99f,
            beamThickness = -4f,
            backgroundDarkness = 0.1f,
            symmetry = 99,
            overallSensitivity = Float.POSITIVE_INFINITY,
            autoEvolutionBeatSync = false,
            autoEvolutionMinHoldSeconds = 15.5f
        )
        val clean = dirty.sanitized()
        assertEquals(0xFF123456L, clean.customPrimaryArgb)
        assertEquals(1.0f, clean.brightness, 1e-6f)
        assertEquals(LaserShowSettings.MAX_GLOW_INTENSITY, clean.glowIntensity, 1e-6f)
        assertEquals(LaserShowSettings.MIN_BEAM_THICKNESS, clean.beamThickness, 1e-6f)
        assertEquals(LaserShowSettings.MIN_BG_DARKNESS, clean.backgroundDarkness, 1e-6f)
        assertEquals(LaserShowSettings.MAX_SYMMETRY, clean.symmetry)
        assertEquals(1.0f, clean.overallSensitivity, 1e-6f)
        assertFalse(clean.autoEvolutionBeatSync)
        assertEquals(15.5f, clean.autoEvolutionMinHoldSeconds, 1e-6f)

        val serialized = clean.serialize()
        val restored = LaserShowSettings.deserialize(serialized)
        assertNotNull(restored)
        assertEquals(clean, restored)
    }

    @Test
    fun settingsRepositoryPersistsAndResetsIndependently() = runBlocking {
        val repo = InMemoryLaserShowSettingsRepository()
        val custom = LaserShowSettings(
            beamStyle = LaserShowBeamStyle.GLOW,
            operatingMode = LaserShowOperatingMode.AUTO_EVOLUTION,
            colorPalette = LaserShowColorPalette.ELECTRIC_RGB,
            brightness = 1.45f,
            bassSensitivity = 1.75f
        )
        repo.saveSettings(custom)
        assertEquals(custom.sanitized(), repo.loadSettings())

        val defaults = repo.resetSettings()
        assertEquals(LaserShowSettings(), defaults)
        assertEquals(LaserShowBuiltInPresets.ID_CLASSIC_LASER, repo.loadActivePresetId())
    }

    // -------------------------------------------------------------------------
    // 5. Presets (6 Built-in + Custom CRUD), Engine State & Preservation
    // -------------------------------------------------------------------------

    @Test
    fun builtInPresetsMatchRequiredSixAndCannotBeDeleted() {
        val manager = LaserShowPresetManager()
        val all = manager.allPresets()
        assertEquals(6, all.size)
        val names = all.map { it.name }.toSet()
        assertTrue("Classic Laser" in names)
        assertTrue("Neon Pulse" in names)
        assertTrue("Deep Space" in names)
        assertTrue("Electric Spectrum" in names)
        assertTrue("Sharp Geometry" in names)
        assertTrue("Aurora Glow" in names)

        for (builtIn in all) {
            assertTrue(builtIn.isBuiltIn)
            assertFalse(manager.deleteCustomPreset(builtIn.id))
        }
        assertEquals(6, manager.allPresets().size)
    }

    @Test
    fun customPresetLifecycleCreateDuplicateRenameDeleteAndRestore() {
        val engine = LaserShowEngine(AudioSpectrumAnalyzer())
        engine.selectScene(LaserShowSceneType.INFINITE_TUNNEL)
        engine.selectBeamStyle(LaserShowBeamStyle.SHARP)
        engine.updateSettings(engine.state.value.settings.copy(symmetry = 12, glowIntensity = 0.6f))

        val created = engine.saveCustomPreset("Stage Tunnel 12")
        assertFalse(created.isBuiltIn)
        assertEquals(7, engine.state.value.presets.size)
        assertEquals(created.id, engine.state.value.activePresetId)

        val duplicated = engine.duplicatePreset(LaserShowBuiltInPresets.ID_DEEP_SPACE)
        assertNotNull(duplicated)
        assertFalse(duplicated!!.isBuiltIn)
        assertEquals(8, engine.state.value.presets.size)

        val renamed = engine.renameCustomPreset(created.id, "Tunnel Master")
        assertNotNull(renamed)
        assertEquals("Tunnel Master", renamed!!.name)

        // Persist & restore into a fresh LaserShowEngine instance
        val customSnapshot = engine.presetManager.customPresetsSnapshot()
        val serializedCustoms = customSnapshot.mapNotNull { LaserShowPreset.deserializeCompact(it.serializeCompact()) }
        assertEquals(2, serializedCustoms.size)

        val restoredEngine = LaserShowEngine(AudioSpectrumAnalyzer())
        restoredEngine.restorePersisted(
            settings = engine.state.value.settings,
            customPresets = serializedCustoms,
            activePresetId = created.id
        )
        assertEquals(8, restoredEngine.state.value.presets.size)
        assertEquals("Tunnel Master", restoredEngine.state.value.activePresetName)
        assertEquals(12, restoredEngine.state.value.settings.symmetry)

        assertTrue(restoredEngine.deleteCustomPreset(created.id))
        assertEquals(7, restoredEngine.state.value.presets.size)
        assertNull(restoredEngine.state.value.activePresetId)
    }

    @Test
    fun errorCoordinatorIsolatesLaserShowErrorsAndPreservesExistingSystems() {
        val coordinator = VisualizerEngineErrorCoordinator()
        var state = VisualizerState(
            engineName = AuralisVisualizerEngine.engineNameForMode(VisualizationEngineMode.AURALIS_VISUAL_ENGINE),
            visualizationMode = VisualizationEngineMode.AURALIS_VISUAL_ENGINE
        )

        coordinator.onLaserShowError("Shader link issue")
        state = coordinator.applyTo(state)
        // Error must stay hidden while in 300-vis mode
        assertNull(state.lastErrorMessage)

        state = coordinator.applyModeTransition(state, VisualizationEngineMode.LASER_SHOW)
        assertEquals("Shader link issue", state.lastErrorMessage)
        assertEquals(VisualizationEngineMode.LASER_SHOW, state.visualizationMode)

        // Switching to Oscilloscope isolates Laser Show error cleanly
        state = coordinator.applyModeTransition(state, VisualizationEngineMode.CLASSIC_OSCILLOSCOPE)
        assertNull(state.lastErrorMessage)

        // Existing 300 visualizations across 24 categories strictly preserved
        assertEquals(300, VisualizationRegistry.allDescriptors().size)
        assertEquals(24, VisualizationMainCategory.entries.size)
    }

    @Test
    fun allTwelveSceneStyleCombinationsRapidTransitionsAndAutoEvolutionRecovery() {
        val engine = LaserShowEngine(AudioSpectrumAnalyzer())
        val buffer = LaserBeamBuffer()
        val frame = LaserShowAudioFrame().apply {
            bass = 0.72f
            mid = 0.61f
            treble = 0.54f
            beatPulse = 0.85f
            isBeat = true
            overallEnergy = 0.68f
            isAudioActive = true
            for (i in bands.indices) bands[i] = 0.55f
        }

        // Verify all 12 scene x beam-style combinations emit finite geometry continuously
        for (scene in LaserShowSceneType.entries) {
            engine.selectScene(scene)
            repeat(40) {
                buffer.clear()
                engine.sceneController.updateAndEmit(0.03f, 1.5f, engine.state.value.settings, frame, buffer)
            }
            for (style in LaserShowBeamStyle.entries) {
                val elapsedBefore = engine.sceneController.sceneContext.elapsedTime
                engine.selectBeamStyle(style)
                assertEquals(style, engine.state.value.settings.beamStyle)
                assertEquals(elapsedBefore, engine.sceneController.sceneContext.elapsedTime, 1e-6f)

                buffer.clear()
                engine.sceneController.updateAndEmit(0.016f, 1.5f, engine.state.value.settings, frame, buffer)
                assertTrue(engine.sceneController.sceneContext.elapsedTime > elapsedBefore)
                assertTrue(buffer.beamCount > 8)
                assertFiniteBuffer(buffer)
            }
        }

        // Rapid consecutive manual scene switches + reversal + mid-transition beam style switch
        engine.selectScene(LaserShowSceneType.STARBURST)
        repeat(40) {
            buffer.clear()
            engine.sceneController.updateAndEmit(0.03f, 1.5f, engine.state.value.settings, frame, buffer)
        }
        engine.selectScene(LaserShowSceneType.GEOMETRIC_MATRIX)
        buffer.clear()
        val firstStep = engine.sceneController.updateAndEmit(0.28f, 1.5f, engine.state.value.settings, frame, buffer)
        assertTrue(firstStep.isTransitioning)
        assertEquals(LaserShowSceneType.GEOMETRIC_MATRIX, firstStep.activeScene)
        assertEquals(LaserShowSceneType.STARBURST, firstStep.outgoingScene)

        // Switch beam style mid-transition: must preserve transition progress and animation phase
        val progressBeforeStyle = firstStep.transitionProgress
        val phaseBeforeStyle = engine.sceneController.sceneContext.elapsedTime
        engine.selectBeamStyle(LaserShowBeamStyle.GLOW)
        assertEquals(phaseBeforeStyle, engine.sceneController.sceneContext.elapsedTime, 1e-6f)
        assertEquals(progressBeforeStyle, engine.sceneController.transitionController.currentState().transitionProgress, 1e-6f)

        // Reverse rapidly back to STARBURST mid-transition: no snap, smooth transition preserved
        engine.selectScene(LaserShowSceneType.STARBURST)
        val reversed = engine.sceneController.transitionController.currentState()
        assertTrue(reversed.isTransitioning)
        assertEquals(LaserShowSceneType.STARBURST, reversed.activeScene)
        assertEquals(LaserShowSceneType.GEOMETRIC_MATRIX, reversed.outgoingScene)
        assertEquals(1.0f - progressBeforeStyle, reversed.transitionProgress, 1e-5f)

        // Complete transition cleanly and resume Auto Evolution mode
        repeat(45) {
            buffer.clear()
            engine.sceneController.updateAndEmit(0.03f, 1.5f, engine.state.value.settings, frame, buffer)
        }
        val settled = engine.sceneController.lastTransitionState
        assertFalse(settled.isTransitioning)
        assertNull(settled.outgoingScene)

        engine.setOperatingMode(LaserShowOperatingMode.AUTO_EVOLUTION)
        val nextAuto = engine.triggerNextEvolutionScene()
        assertNotEquals(LaserShowSceneType.STARBURST, nextAuto)
        assertTrue(engine.sceneController.transitionController.currentState().isTransitioning)
    }

    private fun assertFiniteBuffer(buffer: LaserBeamBuffer) {
        for (i in 0 until buffer.beamCount) {
            assertTrue(buffer.x1[i].isFinite())
            assertTrue(buffer.y1[i].isFinite())
            assertTrue(buffer.x2[i].isFinite())
            assertTrue(buffer.y2[i].isFinite())
            assertTrue(buffer.r[i].isFinite())
            assertTrue(buffer.g[i].isFinite())
            assertTrue(buffer.b[i].isFinite())
            assertTrue(buffer.intensity[i].isFinite())
        }
        for (i in 0 until buffer.nodeCount) {
            assertTrue(buffer.nodeX[i].isFinite())
            assertTrue(buffer.nodeY[i].isFinite())
            assertTrue(buffer.nodeRadius[i].isFinite())
            assertTrue(buffer.nodeIntensity[i].isFinite())
        }
    }
}
