package com.auralis.audio.visualization.lasershow

import com.auralis.audio.domain.model.LaserShowSceneType
import com.auralis.audio.domain.model.LaserShowSettings

/**
 * Coordinates the four Laser Show scene engines, maintains continuous motion phases
 * independent of beam style, and delegates scene transitions to [LaserShowTransitionController].
 */
class LaserShowSceneController(
    val transitionController: LaserShowTransitionController = LaserShowTransitionController()
) {
    private val scenesByType: Map<LaserShowSceneType, LaserShowScene> = mapOf(
        LaserShowSceneType.STARBURST to StarburstLaserScene(),
        LaserShowSceneType.INFINITE_TUNNEL to InfiniteTunnelLaserScene(),
        LaserShowSceneType.GEOMETRIC_MATRIX to GeometricMatrixLaserScene(),
        LaserShowSceneType.SPECTRUM to SpectrumLaserScene()
    )

    val sceneContext = LaserShowSceneContext()
    var lastTransitionState: LaserShowTransitionState = transitionController.currentState()
        private set

    fun sceneFor(type: LaserShowSceneType): LaserShowScene =
        scenesByType[type] ?: scenesByType.getValue(LaserShowSceneType.STARBURST)

    fun requestManualScene(scene: LaserShowSceneType) {
        transitionController.requestSceneTransition(scene)
    }

    fun triggerNextEvolutionScene(): LaserShowSceneType =
        transitionController.triggerNextAutoEvolutionScene()

    /**
     * Advances continuous animation phases and emits geometry for the active scene
     * (or both outgoing and incoming scenes smoothly during crossfade/morph transitions).
     * Never resets animation state when [LaserShowSettings.beamStyle] changes.
     */
    fun updateAndEmit(
        dtSec: Float,
        aspectRatio: Float,
        settings: LaserShowSettings,
        audio: LaserShowAudioFrame,
        emitter: LaserBeamEmitter
    ): LaserShowTransitionState {
        val safeDt = if (dtSec.isFinite()) dtSec.coerceAtLeast(0.001f) else 0.016f
        val motionDt = safeDt.coerceIn(0.001f, 0.08f)
        val safe = settings.sanitized()
        val speed = safe.animationSpeed

        val bass = if (audio.isAudioActive) audio.bass else 0.14f
        val mid = if (audio.isAudioActive) audio.mid else 0.16f

        sceneContext.elapsedTime += motionDt * speed
        sceneContext.rotationPhase += motionDt * speed * (0.48f + mid * 0.65f)
        sceneContext.depthPhase += motionDt * speed * (0.65f + bass * 0.85f)
        sceneContext.morphPhase += motionDt * speed * (0.55f + mid * 0.45f)
        sceneContext.colorPhase += motionDt * (0.16f + speed * 0.12f + audio.overallEnergy * 0.14f)
        if (audio.isBeat) {
            sceneContext.beatShockwavePhase = 0.08f
        } else {
            sceneContext.beatShockwavePhase += motionDt * (0.82f + bass * 0.55f)
        }

        sceneContext.aspectRatio = aspectRatio.coerceIn(0.4f, 3.0f)
        sceneContext.settings = safe
        sceneContext.audio = audio

        val transition = transitionController.step(safeDt, safe, audio)
        lastTransitionState = transition

        val outgoing = transition.outgoingScene
        if (transition.isTransitioning && outgoing != null && transition.outgoingAlpha > 0.005f) {
            sceneFor(outgoing).emitGeometry(
                context = sceneContext,
                emitter = emitter,
                blendAlpha = transition.outgoingAlpha,
                morphScale = transition.outgoingMorphScale
            )
        }

        sceneFor(transition.activeScene).emitGeometry(
            context = sceneContext,
            emitter = emitter,
            blendAlpha = transition.incomingAlpha,
            morphScale = transition.incomingMorphScale
        )

        return transition
    }
}
