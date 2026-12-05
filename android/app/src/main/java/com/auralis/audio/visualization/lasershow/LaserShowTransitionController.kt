package com.auralis.audio.visualization.lasershow

import com.auralis.audio.domain.model.LaserShowOperatingMode
import com.auralis.audio.domain.model.LaserShowSceneType
import com.auralis.audio.domain.model.LaserShowSettings
import kotlin.math.max
import kotlin.random.Random

/**
 * Pure-Kotlin state snapshot describing any ongoing or steady Laser Show scene transition.
 */
data class LaserShowTransitionState(
    val activeScene: LaserShowSceneType = LaserShowSceneType.STARBURST,
    val outgoingScene: LaserShowSceneType? = null,
    val transitionProgress: Float = 1.0f,
    val isTransitioning: Boolean = false,
    val outgoingAlpha: Float = 0.0f,
    val incomingAlpha: Float = 1.0f,
    val outgoingMorphScale: Float = 1.0f,
    val incomingMorphScale: Float = 1.0f
)

/**
 * Manages smooth, zero-hard-cut crossfade and geometric morph transitions between Laser Show scenes,
 * plus beat/energy-coordinated non-repetitive scene scheduling in [LaserShowOperatingMode.AUTO_EVOLUTION].
 */
class LaserShowTransitionController(
    initialScene: LaserShowSceneType = LaserShowSceneType.STARBURST,
    private val shuffleRandom: Random = Random.Default
) {
    private var currentScene: LaserShowSceneType = initialScene
    private var previousScene: LaserShowSceneType? = null
    private var transitionProgress: Float = 1.0f
    private var isTransitioning: Boolean = false
    private var dwellSeconds: Float = 0f

    private val bag = mutableListOf<LaserShowSceneType>()

    fun currentState(): LaserShowTransitionState = buildState()

    fun reset(scene: LaserShowSceneType) {
        currentScene = scene
        previousScene = null
        transitionProgress = 1.0f
        isTransitioning = false
        dwellSeconds = 0f
        bag.clear()
    }

    /**
     * Switches to [targetScene] smoothly using a crossfade + geometric morph curve
     * (never a hard cut) unless it is already the active target.
     */
    fun requestSceneTransition(targetScene: LaserShowSceneType) {
        if (targetScene == currentScene && !isTransitioning) return
        if (targetScene == currentScene && isTransitioning) return
        beginTransitionTo(targetScene)
    }

    /**
     * Triggers an immediate smooth evolution step to the next non-repeating scene.
     */
    fun triggerNextAutoEvolutionScene(): LaserShowSceneType {
        val next = pickNextNonRepeatingScene()
        beginTransitionTo(next)
        return next
    }

    fun step(
        dtSec: Float,
        settings: LaserShowSettings,
        audio: LaserShowAudioFrame
    ): LaserShowTransitionState {
        val dt = if (dtSec.isFinite()) dtSec.coerceIn(0.001f, 10.0f) else 0.016f
        val safe = settings.sanitized()

        if (safe.operatingMode == LaserShowOperatingMode.SELECTABLE_SCENES) {
            if (!isTransitioning && currentScene != safe.selectedScene) {
                beginTransitionTo(safe.selectedScene)
            } else if (isTransitioning && currentScene != safe.selectedScene) {
                beginTransitionTo(safe.selectedScene)
            }
        }

        if (isTransitioning) {
            val baseDurationSec = if (safe.operatingMode == LaserShowOperatingMode.AUTO_EVOLUTION) 2.25f else 0.95f
            val effectiveDuration = (baseDurationSec / safe.sceneTransitionSpeed.coerceIn(0.25f, 2.5f))
                .coerceIn(0.35f, 5.5f)
            transitionProgress = (transitionProgress + dt / effectiveDuration).coerceIn(0f, 1f)
            if (transitionProgress >= 1.0f) {
                transitionProgress = 1.0f
                isTransitioning = false
                previousScene = null
                dwellSeconds = 0f
            }
        } else if (safe.operatingMode == LaserShowOperatingMode.AUTO_EVOLUTION) {
            dwellSeconds += dt
            val minHold = safe.autoEvolutionMinHoldSeconds.coerceIn(4.0f, 24.0f)
            val maxHold = minHold + 5.5f
            val readyByTime = dwellSeconds >= minHold
            val energyReady = audio.isAudioActive &&
                (audio.isBeat || audio.beatPulse > 0.42f || audio.overallEnergy > 0.72f)
            val shouldEvolve = when {
                dwellSeconds >= maxHold -> true
                readyByTime && (!safe.autoEvolutionBeatSync || !audio.isAudioActive || energyReady) -> true
                else -> false
            }
            if (shouldEvolve) {
                beginTransitionTo(pickNextNonRepeatingScene())
            }
        } else {
            dwellSeconds += dt
        }

        return buildState()
    }

    private fun beginTransitionTo(target: LaserShowSceneType) {
        if (target == currentScene) return
        if (isTransitioning && target == previousScene && previousScene != null) {
            // Seamlessly reverse active crossfade back toward the outgoing scene without snapping
            val oldCurrent = currentScene
            currentScene = target
            previousScene = oldCurrent
            transitionProgress = (1.0f - transitionProgress).coerceIn(0.0f, 1.0f)
            dwellSeconds = 0f
            return
        }
        if (isTransitioning && transitionProgress <= 0.01f && previousScene != null) {
            // Retarget before outgoing scene has faded out so no abrupt cut occurs
            currentScene = target
            transitionProgress = 0.0f
            dwellSeconds = 0f
            return
        }
        previousScene = currentScene
        currentScene = target
        transitionProgress = 0.0f
        isTransitioning = true
        dwellSeconds = 0f
    }

    private fun pickNextNonRepeatingScene(): LaserShowSceneType {
        if (bag.isEmpty()) {
            val candidates = LaserShowSceneType.entries.toMutableList()
            candidates.shuffle(shuffleRandom)
            // Ensure first candidate in fresh shuffled bag never equals currentScene
            if (candidates.size > 1 && candidates.first() == currentScene) {
                val swapIdx = candidates.indexOfFirst { it != currentScene }.coerceAtLeast(1)
                val tmp = candidates[0]
                candidates[0] = candidates[swapIdx]
                candidates[swapIdx] = tmp
            }
            bag.addAll(candidates)
        }
        val picked = bag.removeAt(0)
        if (picked != currentScene) return picked
        if (bag.isNotEmpty()) return bag.removeAt(0)
        return LaserShowSceneType.entries.first { it != currentScene }
    }

    private fun buildState(): LaserShowTransitionState {
        if (!isTransitioning || previousScene == null) {
            return LaserShowTransitionState(
                activeScene = currentScene,
                outgoingScene = null,
                transitionProgress = 1.0f,
                isTransitioning = false,
                outgoingAlpha = 0.0f,
                incomingAlpha = 1.0f,
                outgoingMorphScale = 1.0f,
                incomingMorphScale = 1.0f
            )
        }
        val t = transitionProgress.coerceIn(0f, 1f)
        // Quintic S-curve guarantees zero velocity discontinuities at start/end of transition
        val smoothT = t * t * t * (t * (t * 6f - 15f) + 10f)
        // Equal-power-like overlap curve so mid-transition brightness stays lush without dipping dark
        val outAlpha = (1f - smoothT).coerceIn(0f, 1f)
        val inAlpha = smoothT.coerceIn(0f, 1f)
        // Gentle opposing geometric zoom morph during crossfade
        val outScale = 1.0f + smoothT * 0.22f
        val inScale = 0.80f + smoothT * 0.20f

        return LaserShowTransitionState(
            activeScene = currentScene,
            outgoingScene = previousScene,
            transitionProgress = t,
            isTransitioning = true,
            outgoingAlpha = outAlpha,
            incomingAlpha = inAlpha,
            outgoingMorphScale = max(0.2f, outScale),
            incomingMorphScale = max(0.2f, inScale)
        )
    }
}
