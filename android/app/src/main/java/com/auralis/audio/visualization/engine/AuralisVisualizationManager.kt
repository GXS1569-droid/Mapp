package com.auralis.audio.visualization.engine

import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDescriptor
import com.auralis.audio.visualization.analysis.AuralisAudioAnalysisSnapshot
import com.auralis.audio.visualization.gl.GlRenderToolkit
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe coordinator managing the active OpenGL ES visualization instance, per-visualization
 * configuration map, smooth switching, trail FBO clearing, and automatic fault-isolation fallback.
 */
class AuralisVisualizationManager(
    initialId: String = VisualizationRegistry.DEFAULT_VISUALIZATION_ID
) {
    private val configLock = Any()
    private val configsById = ConcurrentHashMap<String, VisualizationConfig>()

    @Volatile
    private var desiredVisualizationId: String = resolveValidRenderableId(initialId)

    @Volatile
    private var activeConfigSnapshot: VisualizationConfig = defaultConfigFor(desiredVisualizationId)

    // Render-thread owned active instance
    private var activeInstance: AuralisVisualization? = null
    private var activeInstanceId: String? = null
    private var activeInitialized: Boolean = false
    private val faultedIds = HashSet<String>()

    init {
        configsById[desiredVisualizationId] = activeConfigSnapshot
    }

    fun activeVisualizationId(): String = desiredVisualizationId

    fun activeDescriptor(): VisualizationDescriptor =
        VisualizationRegistry.findDescriptor(desiredVisualizationId)
            ?: VisualizationRegistry.findDescriptor(VisualizationRegistry.DEFAULT_VISUALIZATION_ID)!!

    fun currentConfigSnapshot(): VisualizationConfig = activeConfigSnapshot

    fun configFor(visualizationId: String): VisualizationConfig {
        return synchronized(configLock) {
            configsById[visualizationId] ?: defaultConfigFor(visualizationId)
        }
    }

    fun selectVisualization(id: String): VisualizationDescriptor {
        val resolvedId = resolveValidRenderableId(id)
        val desc = VisualizationRegistry.findDescriptor(resolvedId)
        synchronized(configLock) {
            desiredVisualizationId = resolvedId
            activeConfigSnapshot = configsById.getOrPut(resolvedId) { defaultConfigFor(resolvedId) }.sanitizedFor(desc)
        }
        return activeDescriptor()
    }

    fun updateActiveConfig(config: VisualizationConfig): VisualizationConfig {
        val desc = VisualizationRegistry.findDescriptor(desiredVisualizationId)
        val sanitized = config.sanitizedFor(desc)
        synchronized(configLock) {
            configsById[desiredVisualizationId] = sanitized
            activeConfigSnapshot = sanitized
        }
        return sanitized
    }

    fun updateConfigFor(visualizationId: String, config: VisualizationConfig): VisualizationConfig {
        val desc = VisualizationRegistry.findDescriptor(visualizationId)
        val sanitized = config.sanitizedFor(desc)
        synchronized(configLock) {
            configsById[visualizationId] = sanitized
            if (visualizationId == desiredVisualizationId) {
                activeConfigSnapshot = sanitized
            }
        }
        return sanitized
    }

    fun restoreConfigs(savedConfigs: Map<String, VisualizationConfig>, activeId: String) {
        synchronized(configLock) {
            for ((k, v) in savedConfigs) {
                val desc = VisualizationRegistry.findDescriptor(k)
                if (desc != null) {
                    configsById[k] = v.sanitizedFor(desc)
                }
            }
            val resolved = resolveValidRenderableId(activeId)
            val activeDesc = VisualizationRegistry.findDescriptor(resolved)
            desiredVisualizationId = resolved
            activeConfigSnapshot = configsById.getOrPut(resolved) { defaultConfigFor(resolved) }.sanitizedFor(activeDesc)
        }
    }

    fun resizeActive(width: Int, height: Int) {
        runCatching { activeInstance?.resize(width, height) }
    }

    fun onGlContextLost() {
        runCatching { activeInstance?.onContextLost() }
        activeInitialized = false
    }

    fun releaseAll() {
        runCatching { activeInstance?.release() }
        activeInstance = null
        activeInstanceId = null
        activeInitialized = false
    }

    /**
     * Render-thread entrypoint: ensures desired visualization is instantiated & initialized,
     * feeds audio, updates animation state, and executes GL drawing with full exception isolation.
     * Returns a non-null fallback notice if a visualization failed and had to fall back safely.
     */
    fun renderActive(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        dtSec: Float,
        totalTimeSec: Float,
        globalBrightness: Float,
        touch: TouchState
    ): String? {
        val targetId = desiredVisualizationId
        if (activeInstance == null || activeInstanceId != targetId) {
            switchRenderThreadInstance(targetId, toolkit)
        }

        val instance = activeInstance ?: return "Fallback active: no renderable visualization"
        val cfg = activeConfigSnapshot

        return try {
            if (!activeInitialized) {
                instance.initialize(toolkit)
                instance.resize(toolkit.surfaceWidth, toolkit.surfaceHeight)
                activeInitialized = true
            }
            instance.onAudioData(audio)
            instance.update(dtSec, totalTimeSec, cfg, touch)
            instance.render(toolkit, audio, cfg, globalBrightness)
            null
        } catch (t: Throwable) {
            val failedName = instance.descriptor.name
            faultedIds.add(targetId)
            runCatching { instance.release() }
            activeInstance = null
            activeInstanceId = null
            activeInitialized = false

            if (targetId != VisualizationRegistry.DEFAULT_VISUALIZATION_ID) {
                val fallbackId = VisualizationRegistry.DEFAULT_VISUALIZATION_ID
                selectVisualization(fallbackId)
                switchRenderThreadInstance(fallbackId, toolkit)
                runCatching {
                    val fb = activeInstance
                    if (fb != null) {
                        fb.initialize(toolkit)
                        activeInitialized = true
                        fb.onAudioData(audio)
                        fb.update(dtSec, totalTimeSec, activeConfigSnapshot, touch)
                        fb.render(toolkit, audio, activeConfigSnapshot, globalBrightness)
                    }
                }
                "Visualization '$failedName' encountered a render error and fell back to Classic Vertical Bars."
            } else {
                toolkit.clearBackground(cfg)
                "Visualization fallback recovery error: ${t.message ?: "GL error"}"
            }
        }
    }

    private fun switchRenderThreadInstance(targetId: String, toolkit: GlRenderToolkit) {
        runCatching {
            activeInstance?.pause()
            activeInstance?.release()
        }
        activeInstance = null
        activeInstanceId = null
        activeInitialized = false
        toolkit.framebufferPool.clearAll()

        val effectiveId = if (faultedIds.contains(targetId)) {
            VisualizationRegistry.DEFAULT_VISUALIZATION_ID
        } else {
            targetId
        }
        val created = VisualizationRegistry.createVisualizationInstance(effectiveId)
            ?: VisualizationRegistry.createVisualizationInstance(VisualizationRegistry.DEFAULT_VISUALIZATION_ID)
        activeInstance = created
        activeInstanceId = created?.descriptor?.id
        activeInstance?.resume()
    }

    private fun resolveValidRenderableId(id: String): String {
        val desc = VisualizationRegistry.findDescriptor(id)
        return if (desc != null && !desc.isBuiltInOscilloscope) {
            desc.id
        } else {
            VisualizationRegistry.DEFAULT_VISUALIZATION_ID
        }
    }

    private fun defaultConfigFor(id: String): VisualizationConfig {
        val desc = VisualizationRegistry.findDescriptor(id)
        return desc?.defaultConfig?.sanitizedFor(desc) ?: VisualizationConfig()
    }
}
