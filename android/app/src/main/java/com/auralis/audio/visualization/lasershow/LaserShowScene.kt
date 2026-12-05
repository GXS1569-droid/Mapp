package com.auralis.audio.visualization.lasershow

import com.auralis.audio.domain.model.LaserShowSceneType
import com.auralis.audio.domain.model.LaserShowSettings

/**
 * Shared continuous animation phases & transition scaling passed into each Laser Show scene.
 * Stored independently from [com.auralis.audio.domain.model.LaserShowBeamStyle] so live
 * beam style switches never interrupt or reset scene motion.
 */
class LaserShowSceneContext {
    var elapsedTime: Float = 0f
    var rotationPhase: Float = 0f
    var depthPhase: Float = 0f
    var morphPhase: Float = 0f
    var colorPhase: Float = 0f
    var beatShockwavePhase: Float = 0f
    var aspectRatio: Float = 1.33f
    var settings: LaserShowSettings = LaserShowSettings()
    var audio: LaserShowAudioFrame = LaserShowAudioFrame()

    fun effectiveEnergy(raw: Float, calmFloor: Float): Float {
        return if (audio.isAudioActive) raw else calmFloor
    }
}

interface LaserShowScene {
    val sceneType: LaserShowSceneType

    fun emitGeometry(
        context: LaserShowSceneContext,
        emitter: LaserBeamEmitter,
        blendAlpha: Float,
        morphScale: Float
    )
}
