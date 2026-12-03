package com.auralis.audio.visualization

import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizerEngineStatus
import com.auralis.audio.domain.model.VisualizerState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShaderEngineIntegrationTest {

    @Test
    fun errorCoordinatorIsolatesShaderEngineFromOscilloscope() {
        val coordinator = VisualizerEngineErrorCoordinator()
        var state = VisualizerState(
            enabled = true,
            engineStatus = VisualizerEngineStatus.READY,
            engineName = AuralisVisualizerEngine.engineNameForMode(VisualizationEngineMode.SHADER_ENGINE),
            visualizationMode = VisualizationEngineMode.SHADER_ENGINE
        )

        coordinator.onShaderEngineError("Shader 'Broken' failed (line 4): undeclared identifier")
        state = coordinator.applyTo(state)
        assertEquals(VisualizerEngineStatus.ERROR, state.engineStatus)
        assertEquals("Shader 'Broken' failed (line 4): undeclared identifier", state.lastErrorMessage)

        // Oscilloscope reporting healthy must NOT clear Shader Engine error
        coordinator.onOscilloscopeError(null)
        state = coordinator.applyTo(state)
        assertEquals(VisualizerEngineStatus.ERROR, state.engineStatus)

        // Switching to Oscilloscope modes reflects their own healthy slot
        state = coordinator.applyModeTransition(state, VisualizationEngineMode.CLASSIC_OSCILLOSCOPE)
        assertEquals(VisualizerEngineStatus.READY, state.engineStatus)
        assertNull(state.lastErrorMessage)

        state = coordinator.applyModeTransition(state, VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE)
        assertEquals(VisualizerEngineStatus.READY, state.engineStatus)
        assertNull(state.lastErrorMessage)

        // Switching back to Shader Engine preserves its stored error until Shader Engine clears it
        state = coordinator.applyModeTransition(state, VisualizationEngineMode.SHADER_ENGINE)
        assertEquals(VisualizerEngineStatus.ERROR, state.engineStatus)
        assertEquals("Shader 'Broken' failed (line 4): undeclared identifier", state.lastErrorMessage)

        coordinator.onShaderEngineError(null)
        state = coordinator.applyTo(state)
        assertEquals(VisualizerEngineStatus.READY, state.engineStatus)
        assertNull(state.lastErrorMessage)
    }

    @Test
    fun visualizationModeEnumAndFoundationEnginePreserveThreeModes() = runBlocking {
        assertEquals(3, VisualizationEngineMode.entries.size)
        assertTrue(VisualizationEngineMode.entries.contains(VisualizationEngineMode.SHADER_ENGINE))
        assertTrue(VisualizationEngineMode.entries.contains(VisualizationEngineMode.CLASSIC_OSCILLOSCOPE))
        assertTrue(VisualizationEngineMode.entries.contains(VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE))

        assertEquals(
            "Auralis OpenGL ES 3.0 Shader Engine",
            AuralisVisualizerEngine.engineNameForMode(VisualizationEngineMode.SHADER_ENGINE)
        )

        val engine = FoundationVisualizerEngine()
        engine.setVisualizationMode(VisualizationEngineMode.SHADER_ENGINE)
        assertEquals(VisualizationEngineMode.SHADER_ENGINE, engine.visualizerState.value.visualizationMode)

        engine.setVisualizationMode(VisualizationEngineMode.CLASSIC_OSCILLOSCOPE)
        assertEquals(VisualizationEngineMode.CLASSIC_OSCILLOSCOPE, engine.visualizerState.value.visualizationMode)

        engine.setVisualizationMode(VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE)
        assertEquals(VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE, engine.visualizerState.value.visualizationMode)
    }

    @Test
    fun persistedVisualizationModeSafelyMigratesLegacyAndUnknownValues() {
        assertEquals(
            VisualizationEngineMode.SHADER_ENGINE,
            VisualizationEngineMode.fromPersistedName("MILKDROP")
        )
        assertEquals(
            VisualizationEngineMode.SHADER_ENGINE,
            VisualizationEngineMode.fromPersistedName("milkdrop")
        )
        assertEquals(
            VisualizationEngineMode.SHADER_ENGINE,
            VisualizationEngineMode.fromPersistedName(null)
        )
        assertEquals(
            VisualizationEngineMode.SHADER_ENGINE,
            VisualizationEngineMode.fromPersistedName("   ")
        )
        assertEquals(
            VisualizationEngineMode.SHADER_ENGINE,
            VisualizationEngineMode.fromPersistedName("UNKNOWN_ENGINE")
        )
        assertEquals(
            VisualizationEngineMode.CLASSIC_OSCILLOSCOPE,
            VisualizationEngineMode.fromPersistedName("CLASSIC_OSCILLOSCOPE")
        )
        assertEquals(
            VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE,
            VisualizationEngineMode.fromPersistedName("STEREO_XY_OSCILLOSCOPE")
        )
        assertEquals(
            VisualizationEngineMode.SHADER_ENGINE,
            VisualizationEngineMode.fromPersistedName("SHADER_ENGINE")
        )
    }
}
