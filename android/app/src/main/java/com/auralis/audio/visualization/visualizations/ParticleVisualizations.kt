package com.auralis.audio.visualization.visualizations

import com.auralis.audio.domain.model.AuralisColorPalette
import com.auralis.audio.domain.model.VisualizationAudioRequirement
import com.auralis.audio.domain.model.VisualizationCategory
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDescriptor
import com.auralis.audio.domain.model.VisualizationMainCategory
import com.auralis.audio.domain.model.VisualizationParameterId
import com.auralis.audio.domain.model.VisualizationPerfTier
import com.auralis.audio.domain.model.VisualizationRenderTech
import com.auralis.audio.domain.model.VisualizationThumbnailMotif
import com.auralis.audio.domain.model.VisualizationThumbnailSpec
import com.auralis.audio.visualization.analysis.AuralisAudioAnalysisSnapshot
import com.auralis.audio.visualization.engine.BaseAuralisVisualization
import com.auralis.audio.visualization.gl.GlRenderToolkit
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

object ParticleVisualizations {

    fun allEntries(): List<Pair<VisualizationDescriptor, () -> BaseAuralisVisualization>> = listOf(
        REACTIVE_FIELD_DESC to { AudioReactiveParticleFieldVisualization(REACTIVE_FIELD_DESC) },
        EXPLOSION_FIELD_DESC to { ParticleExplosionFieldVisualization(EXPLOSION_FIELD_DESC) },
        ORBITING_DESC to { OrbitingParticlesVisualization(ORBITING_DESC) },
        VORTEX_DESC to { ParticleVortexVisualization(VORTEX_DESC) },
        FREQUENCY_STREAMS_DESC to { FrequencyStreamsVisualization(FREQUENCY_STREAMS_DESC) },
        BEAT_BURSTS_DESC to { BeatParticleBurstsVisualization(BEAT_BURSTS_DESC) },
        FLOWING_TRAILS_DESC to { FlowingParticleTrailsVisualization(FLOWING_TRAILS_DESC) }
    )

    val REACTIVE_FIELD_DESC = VisualizationDescriptor(
        id = "part_reactive_field",
        name = "Audio-Reactive Particle Field",
        category = VisualizationCategory.D_PARTICLE,
        primaryCategory = VisualizationMainCategory.PARTICLES,
        secondaryCategories = setOf(VisualizationMainCategory.FLUID_LIQUID, VisualizationMainCategory.COSMIC_SPACE),
        searchTags = listOf("swarm", "curl", "field", "stars", "touch"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.PARTICLE_SWARM, densityHint = 6),
        description = "Dense swarm of luminous star particles flowing across harmonic curl currents.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.PARTICLE_COUNT,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.AURORA, trailDecay = 0.78f)
    )

    val EXPLOSION_FIELD_DESC = VisualizationDescriptor(
        id = "part_explosion_field",
        name = "Particle Explosion Field",
        category = VisualizationCategory.D_PARTICLE,
        primaryCategory = VisualizationMainCategory.PARTICLES,
        secondaryCategories = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.COSMIC_SPACE),
        searchTags = listOf("explosion", "shockwave", "burst", "bass", "sparks"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.PARTICLE_BURST, densityHint = 5),
        description = "High-velocity radial particle shockwaves expanding outward on every bass impact.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.PARTICLE_COUNT,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.FREQUENCY_FOCUS,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.EMBER, trailDecay = 0.84f)
    )

    val ORBITING_DESC = VisualizationDescriptor(
        id = "part_orbiting",
        name = "Orbiting Particles",
        category = VisualizationCategory.D_PARTICLE,
        primaryCategory = VisualizationMainCategory.COSMIC_SPACE,
        secondaryCategories = setOf(VisualizationMainCategory.PARTICLES, VisualizationMainCategory.AUDIO_INSTRUMENTS),
        searchTags = listOf("orbit", "planets", "constellation", "rings", "space"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.PARTICLE_ORBIT, densityHint = 5, circular = true),
        description = "Planetary constellations of harmonic particles orbiting concentric frequency bands.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.ROTATION,
            VisualizationParameterId.PARTICLE_COUNT,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.ICE_BLUE, trailDecay = 0.82f)
    )

    val VORTEX_DESC = VisualizationDescriptor(
        id = "part_vortex",
        name = "Particle Vortex",
        category = VisualizationCategory.D_PARTICLE,
        primaryCategory = VisualizationMainCategory.COSMIC_SPACE,
        secondaryCategories = setOf(VisualizationMainCategory.PARTICLES, VisualizationMainCategory.WORLDS_3D_TUNNELS),
        searchTags = listOf("vortex", "spiral", "galaxy", "swirl", "touch"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT, VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.PARTICLE_ORBIT, densityHint = 6, circular = true),
        description = "Logarithmic spiral vortex drawing glowing particle arms inward and accelerating on beats.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.ROTATION,
            VisualizationParameterId.PARTICLE_COUNT,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.VIOLET, trailDecay = 0.85f)
    )

    val FREQUENCY_STREAMS_DESC = VisualizationDescriptor(
        id = "part_frequency_streams",
        name = "Frequency-Driven Particle Streams",
        category = VisualizationCategory.D_PARTICLE,
        primaryCategory = VisualizationMainCategory.PARTICLES,
        secondaryCategories = setOf(VisualizationMainCategory.SPECTRUM_FREQUENCY, VisualizationMainCategory.LIGHT_ENERGY),
        searchTags = listOf("streams", "jets", "laminar", "pitch", "flow"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.PARTICLE_SWARM, densityHint = 5),
        description = "Laminar particle jets sorted by pitch band accelerating horizontally across the canvas.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.PARTICLE_COUNT,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.NEON, trailDecay = 0.80f)
    )

    val BEAT_BURSTS_DESC = VisualizationDescriptor(
        id = "part_beat_bursts",
        name = "Beat-Reactive Particle Bursts",
        category = VisualizationCategory.D_PARTICLE,
        primaryCategory = VisualizationMainCategory.PARTICLES,
        secondaryCategories = setOf(VisualizationMainCategory.LIGHT_ENERGY, VisualizationMainCategory.CYBERPUNK),
        searchTags = listOf("firework", "beat", "bursts", "onset", "sparks"),
        audioRequirements = setOf(VisualizationAudioRequirement.BEAT_ONSET),
        perfTier = VisualizationPerfTier.STANDARD,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.PARTICLE_BURST, densityHint = 6),
        description = "Multi-origin firework particle bursts ignited by adaptive rhythmic onset detection.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.PARTICLE_COUNT,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.CYBERPUNK, trailDecay = 0.86f)
    )

    val FLOWING_TRAILS_DESC = VisualizationDescriptor(
        id = "part_flowing_trails",
        name = "Flowing Particle Trails",
        category = VisualizationCategory.D_PARTICLE,
        primaryCategory = VisualizationMainCategory.PARTICLES,
        secondaryCategories = setOf(VisualizationMainCategory.FLUID_LIQUID, VisualizationMainCategory.DREAMSCAPES),
        searchTags = listOf("trails", "filaments", "attractor", "harmonic", "silk"),
        audioRequirements = setOf(VisualizationAudioRequirement.SPECTRUM_FFT),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(VisualizationThumbnailMotif.PARTICLE_ORBIT, densityHint = 4),
        description = "Silky persistent particle filaments tracing smooth harmonic attractors.",
        renderTech = VisualizationRenderTech.OPENGL_ES_GEOMETRY,
        supportedParameters = setOf(
            VisualizationParameterId.SPEED,
            VisualizationParameterId.SENSITIVITY,
            VisualizationParameterId.INTENSITY,
            VisualizationParameterId.SCALE,
            VisualizationParameterId.PARTICLE_COUNT,
            VisualizationParameterId.GLOW,
            VisualizationParameterId.TRAIL_DECAY,
            VisualizationParameterId.COLOR_CYCLE_SPEED
        ),
        defaultConfig = VisualizationConfig(palette = AuralisColorPalette.EMERALD, trailDecay = 0.90f)
    )
}

private class AudioReactiveParticleFieldVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    companion object { private const val MAX = 700 }
    private val x = FloatArray(MAX) { ((it * 0.754877f) % 2f) - 1f }
    private val y = FloatArray(MAX) { ((it * 0.569840f) % 2f) - 1f }
    private val phase = FloatArray(MAX) { it * 0.21f }

    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val n = (420 * config.particleCount).roundToInt().coerceIn(80, MAX)
        val geom = toolkit.geometry
        geom.resetBatch()

        val dt = scaledDt(config)
        val flowDist = (0.28f + audio.rmsMono * 1.1f * config.sensitivity + audio.beatPulse * 0.5f) * dt
        val hasTouch = touchPresence > 0.01f
        for (i in 0 until n) {
            var angle = sin(x[i] * 2.5f + animTimeSec * 0.6f) * 2.2f + cos(y[i] * 2.5f - animTimeSec * 0.5f) * 2.2f
            if (hasTouch) {
                val dx = touchNdcX - x[i]
                val dy = touchNdcY - y[i]
                val dist = hypot(dx, dy).coerceAtLeast(0.06f)
                val swirl = atan2(dy, dx) + 0.55f
                val pull = (touchPresence / (1f + dist * 2.2f)).coerceIn(0f, 0.85f)
                angle += sin(swirl - angle) * pull * 1.6f
            }
            x[i] += cos(angle) * flowDist
            y[i] += sin(angle) * flowDist
            if (x[i] < -1.05f) x[i] += 2.1f else if (x[i] > 1.05f) x[i] -= 2.1f
            if (y[i] < -1.05f) y[i] += 2.1f else if (y[i] > 1.05f) y[i] -= 2.1f

            val band = ((i * 127) / n).coerceIn(0, 127)
            val energy = (audio.logBands[band] * config.sensitivity).coerceIn(0f, 1.3f)
            sampleColor(band / 127f, config)
            val sz = 8f + energy * 24f + sin(phase[i] + animTimeSec * 2f) * 3f
            geom.addPoint(x[i], y[i], sz, rgbTmp[0], rgbTmp[1], rgbTmp[2], (0.35f + energy * 0.62f).coerceIn(0.2f, 1f))
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.85f).coerceIn(0f, 0.93f))
        geom.flushPoints(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class ParticleExplosionFieldVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    companion object { private const val MAX = 520 }
    private val px = FloatArray(MAX)
    private val py = FloatArray(MAX)
    private val vx = FloatArray(MAX)
    private val vy = FloatArray(MAX)
    private val life = FloatArray(MAX) { (it % 100) / 100f }

    init {
        for (i in 0 until MAX) respawn(i, 0.5f, 0f, 0f)
    }

    private fun respawn(i: Int, boost: Float, ox: Float, oy: Float) {
        val ang = (i * 2.39996f) + animTimeSec * 1.7f
        val spd = (0.35f + (i % 13) * 0.08f) * (0.6f + boost)
        px[i] = ox
        py[i] = oy
        vx[i] = cos(ang) * spd
        vy[i] = sin(ang) * spd
        life[i] = 1f
    }

    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val n = (320 * config.particleCount).roundToInt().coerceIn(64, MAX)
        val geom = toolkit.geometry
        geom.resetBatch()

        val aspect = toolkit.aspectRatio()
        val focus = focusedEnergy(audio, config)
        val dt = scaledDt(config) * (0.7f + (audio.bass * config.sensitivity * 0.6f + focus * 0.65f))
        val originX = touchNdcX * touchPresence * 0.48f
        val originY = touchNdcY * touchPresence * 0.48f

        for (i in 0 until n) {
            life[i] -= dt * 0.55f
            if (life[i] <= 0f || (audio.isBeat && i % 4 == 0 && life[i] < 0.45f)) {
                respawn(i, (audio.beatPulse * 0.6f + focus * 0.6f) * config.sensitivity, originX, originY)
            }
            px[i] += vx[i] * dt / aspect.coerceAtLeast(0.6f)
            py[i] += vy[i] * dt
            sampleColor(1f - life[i], config)
            val sz = (6f + life[i] * 22f + (audio.beatPulse + focus * 0.4f) * 14f)
            geom.addPoint(px[i], py[i], sz, rgbTmp[0], rgbTmp[1], rgbTmp[2], life[i].coerceIn(0f, 1f))
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.88f).coerceIn(0f, 0.94f), zoom = 0.992f)
        geom.flushPoints(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class OrbitingParticlesVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    companion object { private const val MAX = 450 }
    private val radii = FloatArray(MAX) { 0.14f + ((it % 18) * 0.044f) }
    private val angles = FloatArray(MAX) { it * 0.37f }
    private val angVel = FloatArray(MAX) { (0.35f + (18 - (it % 18)) * 0.09f) * (if (it % 2 == 0) 1f else -0.8f) }

    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val n = (300 * config.particleCount).roundToInt().coerceIn(64, MAX)
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val dt = scaledDt(config) * (0.6f + absSignRot(config.rotation))
        val cx = touchNdcX * touchPresence * 0.32f
        val cy = touchNdcY * touchPresence * 0.32f

        for (i in 0 until n) {
            val band = ((i % 18) * 7).coerceIn(0, 127)
            val e = (audio.logBands[band] * config.sensitivity).coerceIn(0f, 1.3f)
            angles[i] += angVel[i] * dt * (1f + e * 1.4f)
            val r = (radii[i] + e * 0.12f + audio.beatPulse * 0.04f) * config.scale
            val x = cx + cos(angles[i]) * r / aspect
            val y = cy + sin(angles[i]) * r
            sampleColor((i % 18) / 18f, config)
            val sz = 8f + e * 22f
            geom.addPoint(x, y, sz, rgbTmp[0], rgbTmp[1], rgbTmp[2], (0.4f + e * 0.6f).coerceIn(0.25f, 1f))
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.86f).coerceIn(0f, 0.93f))
        geom.flushPoints(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }

    private fun absSignRot(rot: Float): Float = if (kotlin.math.abs(rot) < 0.1f) 0.25f else rot
}

private class ParticleVortexVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    companion object { private const val MAX = 600 }
    private val r = FloatArray(MAX) { 0.06f + ((it * 0.618f) % 1.0f) * 1.05f }
    private val theta = FloatArray(MAX) { it * 0.45f }

    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val n = (380 * config.particleCount).roundToInt().coerceIn(80, MAX)
        val geom = toolkit.geometry
        geom.resetBatch()
        val aspect = toolkit.aspectRatio()
        val dt = scaledDt(config)
        val rotDir = if (config.rotation >= 0f) 1f else -1f
        val spinRate = (1.2f + audio.mid * 2.5f * config.sensitivity + audio.beatPulse * 1.8f) * rotDir
        val cx = touchNdcX * touchPresence * 0.42f
        val cy = touchNdcY * touchPresence * 0.42f

        for (i in 0 until n) {
            r[i] -= dt * (0.28f + audio.bass * 0.4f)
            if (r[i] < 0.04f) {
                r[i] = 1.12f
                theta[i] = (i * 2.39996f) + animTimeSec
            }
            theta[i] += dt * spinRate / r[i].coerceAtLeast(0.14f)
            val dist = r[i] * config.scale
            val x = cx + cos(theta[i]) * dist / aspect
            val y = cy + sin(theta[i]) * dist
            sampleColor(r[i], config)
            val sz = (7f + (1.15f - r[i]).coerceIn(0f, 1f) * 16f + audio.beatPulse * 8f)
            geom.addPoint(x, y, sz, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.88f)
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.88f).coerceIn(0f, 0.94f))
        geom.flushPoints(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class FrequencyStreamsVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    companion object { private const val MAX = 480 }
    private val px = FloatArray(MAX) { ((it * 0.754f) % 2f) - 1f }
    private val bandIdx = IntArray(MAX) { (it * 127) / MAX }

    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val n = (340 * config.particleCount).roundToInt().coerceIn(64, MAX)
        val geom = toolkit.geometry
        geom.resetBatch()
        val dt = scaledDt(config)

        for (i in 0 until n) {
            val b = bandIdx[i]
            val e = (audio.logBands[b] * config.sensitivity).coerceIn(0f, 1.4f)
            val lane = b.toFloat() / 127f
            val baseY = -0.88f + lane * 1.76f
            px[i] += dt * (0.45f + e * 2.2f)
            if (px[i] > 1.05f) px[i] = -1.05f
            val waveY = baseY + sin(px[i] * 5f + animTimeSec * 3f + lane * 6f) * 0.04f * (0.3f + e)
            sampleColor(lane, config)
            val sz = 7f + e * 22f
            geom.addPoint(px[i], waveY, sz, rgbTmp[0], rgbTmp[1], rgbTmp[2], (0.3f + e * 0.7f).coerceIn(0.2f, 1f))
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.84f).coerceIn(0f, 0.92f))
        geom.flushPoints(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

internal class BeatParticleBurstsVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    companion object {
        private const val EMITTERS = 4
        private const val PER_EMITTER = 110
        private const val MAX = EMITTERS * PER_EMITTER
    }

    internal val px = FloatArray(MAX)
    internal val py = FloatArray(MAX)
    internal val vx = FloatArray(MAX)
    internal val vy = FloatArray(MAX)
    internal val life = FloatArray(MAX)
    private var nextEmitter = 0
    private var lastBeatWasActive = false

    private fun triggerEmitter(emitterIdx: Int, cx: Float, cy: Float, strength: Float) {
        val start = emitterIdx * PER_EMITTER
        for (k in 0 until PER_EMITTER) {
            val i = start + k
            val ang = (k.toFloat() / PER_EMITTER) * 2f * PI.toFloat() + (k % 5) * 0.13f
            val spd = (0.25f + (k % 9) * 0.09f) * (0.75f + strength * 0.8f)
            px[i] = cx
            py[i] = cy
            vx[i] = cos(ang) * spd
            vy[i] = sin(ang) * spd
            life[i] = 1.0f
        }
    }

    internal fun stepBursts(
        dtSec: Float,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        aspect: Float
    ): Int {
        val isBeatNow = audio.isBeat || (audio.beatPulse > 0.75f && !lastBeatWasActive)
        lastBeatWasActive = audio.beatPulse > 0.55f

        if (isBeatNow) {
            val ang = nextEmitter * (PI.toFloat() * 0.5f) + animTimeSec * 0.7f
            val rad = 0.42f
            val cx = cos(ang) * rad * (1f - touchPresence * 0.65f) + touchNdcX * touchPresence * 0.65f
            val cy = sin(ang) * rad * (1f - touchPresence * 0.65f) + touchNdcY * touchPresence * 0.65f
            triggerEmitter(
                emitterIdx = nextEmitter,
                cx = cx,
                cy = cy,
                strength = config.sensitivity
            )
            nextEmitter = (nextEmitter + 1) % EMITTERS
        }

        val dt = (dtSec * config.speed).coerceIn(0.0005f, 0.25f)
        val drag = expDecayFactor(0.906f, dt)
        val activeLimit = (MAX * config.particleCount.coerceIn(0.4f, 1.0f)).roundToInt().coerceIn(80, MAX)

        for (i in 0 until activeLimit) {
            if (life[i] <= 0.01f) continue
            life[i] -= dt * 0.85f
            vx[i] *= drag
            vy[i] = vy[i] * drag - 0.18f * dt
            px[i] += vx[i] * dt / aspect.coerceAtLeast(0.6f)
            py[i] += vy[i] * dt
        }
        return activeLimit
    }

    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val aspect = toolkit.aspectRatio()
        val activeLimit = stepBursts(frameDtSec, audio, config, aspect)

        val geom = toolkit.geometry
        geom.resetBatch()
        for (i in 0 until activeLimit) {
            if (life[i] <= 0.01f) continue
            sampleColor((i / PER_EMITTER) / EMITTERS.toFloat() + (1f - life[i]) * 0.25f, config)
            geom.addPoint(px[i], py[i], 8f + life[i] * 22f, rgbTmp[0], rgbTmp[1], rgbTmp[2], life[i].coerceIn(0f, 1f))
        }

        toolkit.beginTrailPass(decay = (config.trailDecay * 0.86f).coerceIn(0f, 0.94f))
        geom.flushPoints(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}

private class FlowingParticleTrailsVisualization(descriptor: VisualizationDescriptor) : BaseAuralisVisualization(descriptor) {
    companion object { private const val MAX = 320 }

    override fun render(
        toolkit: GlRenderToolkit,
        audio: AuralisAudioAnalysisSnapshot,
        config: VisualizationConfig,
        globalBrightness: Float
    ) {
        val n = (220 * config.particleCount).roundToInt().coerceIn(48, MAX)
        val geom = toolkit.geometry
        geom.resetBatch()

        val scale = 0.78f * config.scale.coerceIn(0.5f, 1.3f)
        val freqMod = 1f + audio.bass * 1.4f * config.sensitivity
        val subMod = audio.mid * 0.45f * config.sensitivity
        val t = animTimeSec * 0.85f

        for (i in 0 until n) {
            val u = i.toFloat() / n.toFloat()
            val phase = u * 2f * PI.toFloat()
            val x = sin(t * 1.3f + phase * 2f) * cos(t * 0.7f + phase) * scale
            val y = cos(t * 1.1f + phase * (2f + subMod)) * sin(phase * freqMod + t) * scale
            sampleColor(u, config)
            val sz = 10f + audio.logBands[(u * 127).toInt().coerceIn(0, 127)] * 22f
            geom.addPoint(x, y, sz, rgbTmp[0], rgbTmp[1], rgbTmp[2], 0.92f)
        }

        toolkit.beginTrailPass(decay = (0.72f + config.trailDecay * 0.24f).coerceIn(0.45f, 0.95f))
        geom.flushPoints(additiveBlend = true)
        toolkit.endTrailAndComposite(config, globalBrightness)
    }
}
