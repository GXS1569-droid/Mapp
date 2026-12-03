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
    fun errorCoordinatorIsolatesShaderEngineFromMilkDropAndOscilloscope() {
        val coordinator = VisualizerEngineErrorCoordinator()
        var state = VisualizerState(
            enabled = true,
            engineStatus = VisualizerEngineStatus.READY,
            engineName = AuralisMilkDropEngine.engineNameForMode(VisualizationEngineMode.SHADER_ENGINE),
            visualizationMode = VisualizationEngineMode.SHADER_ENGINE
        )

        coordinator.onShaderEngineError("Shader 'Broken' failed (line 4): undeclared identifier")
        state = coordinator.applyTo(state)
        assertEquals(VisualizerEngineStatus.ERROR, state.engineStatus)
        assertEquals("Shader 'Broken' failed (line 4): undeclared identifier", state.lastErrorMessage)

        // MilkDrop or Oscilloscope reporting healthy must NOT clear Shader Engine error
        coordinator.onMilkDropError(null)
        coordinator.onOscilloscopeError(null)
        state = coordinator.applyTo(state)
        assertEquals(VisualizerEngineStatus.ERROR, state.engineStatus)

        // Switching to MilkDrop or Oscilloscope reflects their own healthy slots
        state = coordinator.applyModeTransition(state, VisualizationEngineMode.MILKDROP)
        assertEquals(VisualizerEngineStatus.READY, state.engineStatus)
        assertNull(state.lastErrorMessage)

        state = coordinator.applyModeTransition(state, VisualizationEngineMode.CLASSIC_OSCILLOSCOPE)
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
    fun visualizationModeEnumAndFoundationEnginePreserveAllFourModes() = runBlocking {
        assertEquals(4, VisualizationEngineMode.entries.size)
        assertTrue(VisualizationEngineMode.entries.contains(VisualizationEngineMode.MILKDROP))
        assertTrue(VisualizationEngineMode.entries.contains(VisualizationEngineMode.SHADER_ENGINE))
        assertTrue(VisualizationEngineMode.entries.contains(VisualizationEngineMode.CLASSIC_OSCILLOSCOPE))
        assertTrue(VisualizationEngineMode.entries.contains(VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE))

        assertEquals(
            "Auralis OpenGL ES 3.0 Shader Engine",
            AuralisMilkDropEngine.engineNameForMode(VisualizationEngineMode.SHADER_ENGINE)
        )

        val engine = FoundationMilkDropEngine()
        engine.setVisualizationMode(VisualizationEngineMode.SHADER_ENGINE)
        assertEquals(VisualizationEngineMode.SHADER_ENGINE, engine.visualizerState.value.visualizationMode)

        engine.setVisualizationMode(VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE)
        assertEquals(VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE, engine.visualizerState.value.visualizationMode)
    }
}
