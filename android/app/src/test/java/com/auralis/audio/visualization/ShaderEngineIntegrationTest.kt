package com.auralis.audio.visualization

import com.auralis.audio.domain.model.ShaderPassGraphBuilder
import com.auralis.audio.domain.model.ShaderPassKind
import com.auralis.audio.domain.model.ShadertoyGlslAdapter
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizerEngineStatus
import com.auralis.audio.domain.model.VisualizerState
import com.auralis.audio.visualization.shader.BuiltInTestShaders
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShaderEngineIntegrationTest {

    @Test
    fun builtInSinglePassAndMultipassShadersProduceValidPlansAndAdaptCleanly() {
        val single = BuiltInTestShaders.defaultTestShader()
        val singlePlan = ShaderPassGraphBuilder.build(single)
        assertTrue(singlePlan.isValid)
        assertEquals(listOf(ShaderPassKind.IMAGE), singlePlan.executionOrder.map { it.kind })
        assertFalse(singlePlan.hasMultipassBuffers)
        assertTrue(singlePlan.feedbackPasses.isEmpty())

        val multipass = BuiltInTestShaders.multipassAuroraEchoShader()
        val mpPlan = ShaderPassGraphBuilder.build(multipass)
        assertTrue(mpPlan.isValid)
        assertEquals(
            listOf(ShaderPassKind.BUFFER_A, ShaderPassKind.BUFFER_B, ShaderPassKind.IMAGE),
            mpPlan.executionOrder.map { it.kind }
        )
        assertTrue(mpPlan.hasMultipassBuffers)
        assertEquals(setOf(ShaderPassKind.BUFFER_A), mpPlan.feedbackPasses)
        assertEquals(setOf(ShaderPassKind.BUFFER_A, ShaderPassKind.BUFFER_B), mpPlan.referencedBuffers)

        for (pass in mpPlan.executionOrder) {
            val adapted = ShadertoyGlslAdapter.adaptFragmentShader(pass.fragmentSource, pass.kind)
            assertTrue(adapted.source.startsWith("#version 300 es"))
            assertTrue(adapted.usesMainImageWrapper)
            if (pass.kind.isOffscreenBuffer) {
                assertTrue(adapted.source.contains("auralisFragColor = color;"))
            } else {
                assertTrue(adapted.source.contains("auralisFragColor = vec4(clamp(color.rgb, 0.0, 1.0), 1.0);"))
            }
        }

        assertEquals(
            BuiltInTestShaders.DEFAULT_MULTIPASS_SHADER_ID,
            BuiltInTestShaders.findById(BuiltInTestShaders.DEFAULT_MULTIPASS_SHADER_ID).metadata.id
        )
        assertEquals(
            BuiltInTestShaders.DEFAULT_TEST_SHADER_ID,
            BuiltInTestShaders.findById("non_existent_shader").metadata.id
        )
    }

    @Test
    fun errorCoordinatorIsolatesShaderEngineFromOscilloscope() {
        val coordinator = VisualizerEngineErrorCoordinator()
        var state = VisualizerState(
            enabled = true,
            engineStatus = VisualizerEngineStatus.READY,
            engineName = AuralisVisualizerEngine.engineNameForMode(VisualizationEngineMode.SHADER_ENGINE),
            visualizationMode = VisualizationEngineMode.SHADER_ENGINE
        )

        coordinator.onShaderEngineError("Shader 'Aurora Echo' failed [Buffer A] (line 14): undeclared identifier")
        state = coordinator.applyTo(state)
        assertEquals(VisualizerEngineStatus.ERROR, state.engineStatus)
        assertEquals(
            "Shader 'Aurora Echo' failed [Buffer A] (line 14): undeclared identifier",
            state.lastErrorMessage
        )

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
        assertEquals(
            "Shader 'Aurora Echo' failed [Buffer A] (line 14): undeclared identifier",
            state.lastErrorMessage
        )

        coordinator.onShaderEngineError(null)
        state = coordinator.applyTo(state)
        assertEquals(VisualizerEngineStatus.READY, state.engineStatus)
        assertNull(state.lastErrorMessage)
    }

    @Test
    fun visualizationModeEnumAndFoundationEnginePreserveFourModesAndMultipassSelection() = runBlocking {
        assertEquals(4, VisualizationEngineMode.entries.size)
        assertTrue(VisualizationEngineMode.entries.contains(VisualizationEngineMode.SHADER_ENGINE))
        assertTrue(VisualizationEngineMode.entries.contains(VisualizationEngineMode.ISF_ENGINE))
        assertTrue(VisualizationEngineMode.entries.contains(VisualizationEngineMode.CLASSIC_OSCILLOSCOPE))
        assertTrue(VisualizationEngineMode.entries.contains(VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE))

        assertEquals(
            "Auralis OpenGL ES 3.0 Shadertoy Engine",
            AuralisVisualizerEngine.engineNameForMode(VisualizationEngineMode.SHADER_ENGINE)
        )
        assertEquals(
            "Auralis OpenGL ES 3.0 ISF Engine",
            AuralisVisualizerEngine.engineNameForMode(VisualizationEngineMode.ISF_ENGINE)
        )

        val engine = FoundationVisualizerEngine()
        assertEquals(5, engine.visualizerState.value.availableShaders.size)

        engine.setActiveShader(BuiltInTestShaders.multipassAuroraEchoShader())
        assertEquals(BuiltInTestShaders.DEFAULT_MULTIPASS_SHADER_ID, engine.visualizerState.value.activeShaderId)
        assertEquals(3, engine.visualizerState.value.activeShaderPassCount)
        assertTrue(engine.visualizerState.value.activeShaderUsesFeedback)

        engine.setActiveShader(BuiltInTestShaders.defaultTestShader())
        assertEquals(BuiltInTestShaders.DEFAULT_TEST_SHADER_ID, engine.visualizerState.value.activeShaderId)
        assertEquals(1, engine.visualizerState.value.activeShaderPassCount)
        assertFalse(engine.visualizerState.value.activeShaderUsesFeedback)

        engine.setVisualizationMode(VisualizationEngineMode.SHADER_ENGINE)
        assertEquals(VisualizationEngineMode.SHADER_ENGINE, engine.visualizerState.value.visualizationMode)

        engine.setVisualizationMode(VisualizationEngineMode.ISF_ENGINE)
        assertEquals(VisualizationEngineMode.ISF_ENGINE, engine.visualizerState.value.visualizationMode)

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
        assertEquals(
            VisualizationEngineMode.ISF_ENGINE,
            VisualizationEngineMode.fromPersistedName("ISF_ENGINE")
        )
    }
}
