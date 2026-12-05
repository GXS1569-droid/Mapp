package com.auralis.audio.visualization.engine

import com.auralis.audio.domain.model.AuralisColorPalette
import com.auralis.audio.domain.model.VisualPreset
import com.auralis.audio.domain.model.VisualizationAudioRequirement
import com.auralis.audio.domain.model.VisualizationCategory
import com.auralis.audio.domain.model.VisualizationConfig
import com.auralis.audio.domain.model.VisualizationDescriptor
import com.auralis.audio.domain.model.VisualizationEngineMode
import com.auralis.audio.domain.model.VisualizationMainCategory
import com.auralis.audio.domain.model.VisualizationPerfTier
import com.auralis.audio.domain.model.VisualizationPlaylist
import com.auralis.audio.domain.model.VisualizationRenderTech
import com.auralis.audio.domain.model.VisualizationThumbnailMotif
import com.auralis.audio.domain.model.VisualizationThumbnailSpec
import com.auralis.audio.visualization.visualizations.AbstractArtExpansionVisualizations
import com.auralis.audio.visualization.visualizations.AbstractVisualizations
import com.auralis.audio.visualization.visualizations.ArchitectureVisualizations
import com.auralis.audio.visualization.visualizations.AudioInstrumentVisualizations
import com.auralis.audio.visualization.visualizations.CosmicSpaceVisualizations
import com.auralis.audio.visualization.visualizations.CyberpunkAndRetroExpansionVisualizations
import com.auralis.audio.visualization.visualizations.DreamscapeVisualizations
import com.auralis.audio.visualization.visualizations.FluidLiquidVisualizations
import com.auralis.audio.visualization.visualizations.FractalVisualizations
import com.auralis.audio.visualization.visualizations.GeoAndParticleExpansionVisualizations
import com.auralis.audio.visualization.visualizations.GeometricVisualizations
import com.auralis.audio.visualization.visualizations.GlitchDigitalVisualizations
import com.auralis.audio.visualization.visualizations.KaleidoscopeVisualizations
import com.auralis.audio.visualization.visualizations.LightEnergyVisualizations
import com.auralis.audio.visualization.visualizations.MathematicalVisualizations
import com.auralis.audio.visualization.visualizations.MinimalCleanVisualizations
import com.auralis.audio.visualization.visualizations.MotionTypographyVisualizations
import com.auralis.audio.visualization.visualizations.NatureElementVisualizations
import com.auralis.audio.visualization.visualizations.OrganicCellularVisualizations
import com.auralis.audio.visualization.visualizations.ParticleVisualizations
import com.auralis.audio.visualization.visualizations.RetroDigitalVisualizations
import com.auralis.audio.visualization.visualizations.SpectrumVisualizations
import com.auralis.audio.visualization.visualizations.SpectrumWaveOscExpansionVisualizations
import com.auralis.audio.visualization.visualizations.StereoSpatialVisualizations
import com.auralis.audio.visualization.visualizations.UnderwaterVisualizations
import com.auralis.audio.visualization.visualizations.WaveformVisualizations
import com.auralis.audio.visualization.visualizations.Worlds3DTunnelVisualizations
import java.util.EnumMap
import kotlin.random.Random

/**
 * Central registration directory for all 300 native Auralis visualizations across both
 * legacy Categories A-H (58 original IDs preserved) and the complete 24-category taxonomy.
 */
object VisualizationRegistry {

    const val DEFAULT_VISUALIZATION_ID = "spec_classic_bars"
    const val OSC_CLASSIC_ID = "osc_classic_xt"
    const val OSC_STEREO_XY_ID = "osc_stereo_xy"

    val CLASSIC_OSCILLOSCOPE_DESC = VisualizationDescriptor(
        id = OSC_CLASSIC_ID,
        name = "Classic Oscilloscope (X-T)",
        category = VisualizationCategory.A_OSCILLOSCOPE,
        description = "Precision triggered dual-beam time-domain waveform oscilloscope with calibrated graticule and phosphor trails.",
        renderTech = VisualizationRenderTech.OPENGL_ES_OSCILLOSCOPE,
        supportedParameters = emptySet(),
        isBuiltInOscilloscope = true,
        primaryCategory = VisualizationMainCategory.OSCILLOSCOPES,
        secondaryCategories = setOf(VisualizationMainCategory.AUDIO_INSTRUMENTS),
        searchTags = listOf("oscilloscope", "xt", "time-domain", "trigger", "phosphor", "dual-beam", "graticule"),
        audioRequirements = setOf(
            VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM,
            VisualizationAudioRequirement.STEREO_CHANNELS
        ),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(
            motif = VisualizationThumbnailMotif.OSCILLOSCOPE_XT,
            densityHint = 2
        )
    )

    val STEREO_XY_OSCILLOSCOPE_DESC = VisualizationDescriptor(
        id = OSC_STEREO_XY_ID,
        name = "Stereo XY (Lissajous)",
        category = VisualizationCategory.A_OSCILLOSCOPE,
        description = "Phase-accurate Left/Right Lissajous stereo vectorscope with correlation meter and persistence glow.",
        renderTech = VisualizationRenderTech.OPENGL_ES_OSCILLOSCOPE,
        supportedParameters = emptySet(),
        isBuiltInOscilloscope = true,
        primaryCategory = VisualizationMainCategory.OSCILLOSCOPES,
        secondaryCategories = setOf(
            VisualizationMainCategory.AUDIO_INSTRUMENTS,
            VisualizationMainCategory.MATHEMATICAL
        ),
        searchTags = listOf("oscilloscope", "xy", "lissajous", "vectorscope", "stereo", "phase", "correlation"),
        audioRequirements = setOf(
            VisualizationAudioRequirement.TIME_DOMAIN_WAVEFORM,
            VisualizationAudioRequirement.STEREO_CHANNELS,
            VisualizationAudioRequirement.MID_SIDE
        ),
        perfTier = VisualizationPerfTier.LIGHT,
        thumbnailSpec = VisualizationThumbnailSpec(
            motif = VisualizationThumbnailMotif.OSCILLOSCOPE_XY,
            densityHint = 3,
            circular = true
        )
    )

    private val factoryMap: LinkedHashMap<String, () -> AuralisVisualization> = LinkedHashMap(320)
    private val descriptorList: List<VisualizationDescriptor>
    private val descriptorById: Map<String, VisualizationDescriptor>
    private val byLegacyCategoryMap: Map<VisualizationCategory, List<VisualizationDescriptor>>
    private val byPrimaryMainCategoryMap: Map<VisualizationMainCategory, List<VisualizationDescriptor>>
    private val byAnyMainCategoryMap: Map<VisualizationMainCategory, List<VisualizationDescriptor>>

    init {
        val allDescriptors = ArrayList<VisualizationDescriptor>(320)
        allDescriptors.add(CLASSIC_OSCILLOSCOPE_DESC)
        allDescriptors.add(STEREO_XY_OSCILLOSCOPE_DESC)

        val categoryEntries: List<Pair<VisualizationDescriptor, () -> AuralisVisualization>> = buildList {
            // Core legacy 56 non-oscilloscope visualizations (58 total with the 2 permanent oscilloscopes)
            addAll(SpectrumVisualizations.allEntries())
            addAll(WaveformVisualizations.allEntries())
            addAll(ParticleVisualizations.allEntries())
            addAll(GeometricVisualizations.allEntries())
            addAll(AbstractVisualizations.allEntries())
            addAll(RetroDigitalVisualizations.allEntries())
            addAll(StereoSpatialVisualizations.allEntries())

            // 242 Expansion visualizations across all 24 categories (= 300 total)
            addAll(SpectrumWaveOscExpansionVisualizations.allEntries())
            addAll(GeoAndParticleExpansionVisualizations.allEntries())
            addAll(FractalVisualizations.allEntries())
            addAll(Worlds3DTunnelVisualizations.allEntries())
            addAll(FluidLiquidVisualizations.allEntries())
            addAll(CosmicSpaceVisualizations.allEntries())
            addAll(CyberpunkAndRetroExpansionVisualizations.allEntries())
            addAll(NatureElementVisualizations.allEntries())
            addAll(KaleidoscopeVisualizations.allEntries())
            addAll(MinimalCleanVisualizations.allEntries())
            addAll(AbstractArtExpansionVisualizations.allEntries())
            addAll(AudioInstrumentVisualizations.allEntries())
            addAll(ArchitectureVisualizations.allEntries())
            addAll(OrganicCellularVisualizations.allEntries())
            addAll(MathematicalVisualizations.allEntries())
            addAll(GlitchDigitalVisualizations.allEntries())
            addAll(UnderwaterVisualizations.allEntries())
            addAll(DreamscapeVisualizations.allEntries())
            addAll(LightEnergyVisualizations.allEntries())
            addAll(MotionTypographyVisualizations.allEntries())
        }

        val seenIds = HashSet<String>(categoryEntries.size + 4)
        seenIds.add(OSC_CLASSIC_ID)
        seenIds.add(OSC_STEREO_XY_ID)

        for ((desc, factory) in categoryEntries) {
            require(seenIds.add(desc.id)) { "Duplicate visualization ID registered: '${desc.id}'" }
            allDescriptors.add(desc)
            factoryMap[desc.id] = factory
        }

        descriptorList = allDescriptors.toList()
        descriptorById = descriptorList.associateBy { it.id }
        require(descriptorById.size == descriptorList.size) {
            "Descriptor index size mismatch (${descriptorById.size} vs ${descriptorList.size})"
        }

        val legacyBuckets = EnumMap<VisualizationCategory, MutableList<VisualizationDescriptor>>(VisualizationCategory::class.java)
        for (cat in VisualizationCategory.entries) legacyBuckets[cat] = ArrayList()
        for (desc in descriptorList) legacyBuckets[desc.category]!!.add(desc)
        byLegacyCategoryMap = legacyBuckets.mapValues { it.value.toList() }

        val primaryBuckets = EnumMap<VisualizationMainCategory, MutableList<VisualizationDescriptor>>(VisualizationMainCategory::class.java)
        val anyBuckets = EnumMap<VisualizationMainCategory, MutableList<VisualizationDescriptor>>(VisualizationMainCategory::class.java)
        for (cat in VisualizationMainCategory.entries) {
            primaryBuckets[cat] = ArrayList()
            anyBuckets[cat] = ArrayList()
        }
        for (desc in descriptorList) {
            primaryBuckets[desc.primaryCategory]!!.add(desc)
            for (mainCat in desc.allMainCategories()) {
                anyBuckets[mainCat]!!.add(desc)
            }
        }
        byPrimaryMainCategoryMap = primaryBuckets.mapValues { it.value.toList() }
        byAnyMainCategoryMap = anyBuckets.mapValues { it.value.toList() }
    }

    fun allDescriptors(): List<VisualizationDescriptor> = descriptorList

    fun nonOscilloscopeDescriptors(): List<VisualizationDescriptor> =
        descriptorList.filter { !it.isBuiltInOscilloscope }

    fun byCategory(category: VisualizationCategory): List<VisualizationDescriptor> =
        byLegacyCategoryMap[category].orEmpty()

    fun byMainCategory(
        mainCategory: VisualizationMainCategory,
        includeSecondary: Boolean = true
    ): List<VisualizationDescriptor> =
        (if (includeSecondary) byAnyMainCategoryMap[mainCategory] else byPrimaryMainCategoryMap[mainCategory])
            .orEmpty()

    fun mainCategoryCounts(includeSecondary: Boolean = true): Map<VisualizationMainCategory, Int> {
        val source = if (includeSecondary) byAnyMainCategoryMap else byPrimaryMainCategoryMap
        return VisualizationMainCategory.entries.associateWith { source[it]?.size ?: 0 }
    }

    fun search(
        query: String,
        mainCategory: VisualizationMainCategory? = null,
        includeSecondary: Boolean = true
    ): List<VisualizationDescriptor> {
        val base = if (mainCategory != null) {
            byMainCategory(mainCategory, includeSecondary = includeSecondary)
        } else {
            descriptorList
        }
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return base
        return base.filter { desc -> matchesSearchQuery(desc, trimmed) }
    }

    fun matchesSearchQuery(desc: VisualizationDescriptor, trimmedQuery: String): Boolean {
        if (trimmedQuery.isEmpty()) return true
        return desc.name.contains(trimmedQuery, ignoreCase = true) ||
            desc.description.contains(trimmedQuery, ignoreCase = true) ||
            desc.category.displayName.contains(trimmedQuery, ignoreCase = true) ||
            desc.primaryCategory.displayName.contains(trimmedQuery, ignoreCase = true) ||
            desc.primaryCategory.shortName.contains(trimmedQuery, ignoreCase = true) ||
            desc.primaryCategory.searchAliases.any { it.contains(trimmedQuery, ignoreCase = true) } ||
            desc.searchTags.any { it.contains(trimmedQuery, ignoreCase = true) } ||
            desc.secondaryCategories.any { sec ->
                sec.displayName.contains(trimmedQuery, ignoreCase = true) ||
                    sec.shortName.contains(trimmedQuery, ignoreCase = true) ||
                    sec.searchAliases.any { it.contains(trimmedQuery, ignoreCase = true) }
            }
    }

    fun findDescriptor(id: String?): VisualizationDescriptor? =
        if (id.isNullOrBlank()) null else descriptorById[id.trim()]

    fun isKnownId(id: String?): Boolean = findDescriptor(id) != null

    fun resolveEngineModeForVisualization(id: String): VisualizationEngineMode = when (id) {
        OSC_CLASSIC_ID -> VisualizationEngineMode.CLASSIC_OSCILLOSCOPE
        OSC_STEREO_XY_ID -> VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE
        else -> VisualizationEngineMode.AURALIS_VISUAL_ENGINE
    }

    fun visualizationIdForEngineMode(
        mode: VisualizationEngineMode,
        lastVisualId: String
    ): String = when (mode) {
        VisualizationEngineMode.CLASSIC_OSCILLOSCOPE -> OSC_CLASSIC_ID
        VisualizationEngineMode.STEREO_XY_OSCILLOSCOPE -> OSC_STEREO_XY_ID
        VisualizationEngineMode.AURALIS_VISUAL_ENGINE,
        VisualizationEngineMode.LASER_SHOW ->
            findDescriptor(lastVisualId)?.takeIf { !it.isBuiltInOscilloscope }?.id ?: DEFAULT_VISUALIZATION_ID
    }

    fun createVisualizationInstance(id: String): AuralisVisualization? {
        return factoryMap[id]?.invoke()
    }

    fun nextId(currentId: String, categoryFilter: VisualizationCategory? = null): String {
        val pool = if (categoryFilter != null) byCategory(categoryFilter) else descriptorList
        if (pool.isEmpty()) return DEFAULT_VISUALIZATION_ID
        val idx = pool.indexOfFirst { it.id == currentId }
        val nextIdx = if (idx < 0) 0 else (idx + 1) % pool.size
        return pool[nextIdx].id
    }

    fun previousId(currentId: String, categoryFilter: VisualizationCategory? = null): String {
        val pool = if (categoryFilter != null) byCategory(categoryFilter) else descriptorList
        if (pool.isEmpty()) return DEFAULT_VISUALIZATION_ID
        val idx = pool.indexOfFirst { it.id == currentId }
        val prevIdx = if (idx <= 0) pool.lastIndex else idx - 1
        return pool[prevIdx].id
    }

    fun nextIdForMainCategory(
        currentId: String,
        mainCategory: VisualizationMainCategory,
        includeSecondary: Boolean = true
    ): String {
        val pool = byMainCategory(mainCategory, includeSecondary = includeSecondary)
        if (pool.isEmpty()) return DEFAULT_VISUALIZATION_ID
        val idx = pool.indexOfFirst { it.id == currentId }
        val nextIdx = if (idx < 0) 0 else (idx + 1) % pool.size
        return pool[nextIdx].id
    }

    fun previousIdForMainCategory(
        currentId: String,
        mainCategory: VisualizationMainCategory,
        includeSecondary: Boolean = true
    ): String {
        val pool = byMainCategory(mainCategory, includeSecondary = includeSecondary)
        if (pool.isEmpty()) return DEFAULT_VISUALIZATION_ID
        val idx = pool.indexOfFirst { it.id == currentId }
        val prevIdx = if (idx <= 0) pool.lastIndex else idx - 1
        return pool[prevIdx].id
    }

    /**
     * Resolves the next visualization ID respecting:
     * 1) Explicit Visual Queue (pops front valid ID),
     * 2) Active Visualization Playlist or MainCategory filter,
     * 3) Shuffle & avoid-recent-repeats logic.
     */
    fun resolveNextSmartVisualization(
        currentId: String,
        queueIds: List<String>,
        activePlaylist: VisualizationPlaylist?,
        categoryFilter: VisualizationMainCategory?,
        shuffle: Boolean,
        recentIds: List<String>,
        avoidRecent: Boolean,
        random: Random = Random.Default
    ): Pair<String, List<String>> {
        if (queueIds.isNotEmpty()) {
            for (i in queueIds.indices) {
                val candidate = queueIds[i]
                if (isKnownId(candidate)) {
                    val remaining = if (i + 1 < queueIds.size) queueIds.subList(i + 1, queueIds.size) else emptyList()
                    return candidate to remaining
                }
            }
        }

        val rawPool: List<VisualizationDescriptor> = when {
            activePlaylist != null && activePlaylist.visualizationIds.isNotEmpty() ->
                activePlaylist.visualizationIds.mapNotNull { findDescriptor(it) }
            categoryFilter != null ->
                byMainCategory(categoryFilter, includeSecondary = true)
            else ->
                nonOscilloscopeDescriptors()
        }
        val pool = rawPool.ifEmpty { nonOscilloscopeDescriptors() }
        if (pool.size <= 1) return (pool.firstOrNull()?.id ?: DEFAULT_VISUALIZATION_ID) to emptyList()

        if (!shuffle) {
            val idx = pool.indexOfFirst { it.id == currentId }
            val nextIdx = if (idx < 0) 0 else (idx + 1) % pool.size
            return pool[nextIdx].id to emptyList()
        }

        val nonCurrent = pool.filter { it.id != currentId }.ifEmpty { pool }
        val candidates = if (!avoidRecent || recentIds.isEmpty()) {
            nonCurrent
        } else {
            val poolIds = nonCurrent.mapTo(HashSet(nonCurrent.size)) { it.id }
            var remaining = nonCurrent
            var avoidedCount = 0
            for (recentId in recentIds) {
                if (recentId == currentId || recentId !in poolIds) continue
                if (avoidedCount >= 24) break
                val filtered = remaining.filter { it.id != recentId }
                if (filtered.isEmpty()) break
                remaining = filtered
                avoidedCount++
                if (remaining.distinctBy { it.id }.size <= 1) break
            }
            remaining
        }
        val picked = candidates[random.nextInt(candidates.size)].id
        return picked to emptyList()
    }

    val builtInPlaylists: List<VisualizationPlaylist> = listOf(
        VisualizationPlaylist(
            id = "vpl_synthwave_night",
            name = "Synthwave & Cyberdrive",
            description = "Neon horizons, cyberpunk skylines, wireframe tunnels and outrun grids.",
            visualizationIds = listOf(
                "geom_layered_tunnels",
                "cyber_outrun_sunset_skyline",
                "cyber_neon_rain_street",
                "cyber_holo_city_wireframe",
                "world3d_infinite_grid_corridor",
                "cyber_chrome_sun_horizon",
                "cyber_synth_highway",
                "retro_neon_grid"
            ),
            isBuiltIn = true
        ),
        VisualizationPlaylist(
            id = "vpl_cosmic_odyssey",
            name = "Deep Space & Fractals",
            description = "Supernovae, wormholes, complex Julia sets and glowing orbital swarms.",
            visualizationIds = listOf(
                "cosmic_black_hole_accretion",
                "cosmic_nebula_dust_clouds",
                "frac_julia_orbit_bloom",
                "frac_mandelbrot_beat_zoom",
                "cosmic_pulsar_lighthouse",
                "world3d_wormhole_singularity",
                "part_gravity_well_slingshot",
                "cosmic_solar_corona_flares"
            ),
            isBuiltIn = true
        ),
        VisualizationPlaylist(
            id = "vpl_calm_ambient",
            name = "Ambient & Lucid Flow",
            description = "Liquid caustics, peaceful horizons, underwater light rays and minimal lines.",
            visualizationIds = listOf(
                "dream_pastel_cloud_drift",
                "fluid_oil_slick_spectrum",
                "uw_sunlit_caustic_mesh",
                "min_studio_hairline_horizon",
                "nature_aurora_borealis_curtains",
                "abs_watercolor_pigment_bloom",
                "dream_lunar_mist_lake",
                "min_ambient_halo_ring"
            ),
            isBuiltIn = true
        ),
        VisualizationPlaylist(
            id = "vpl_studio_precision",
            name = "Mastering & Studio Bench",
            description = "High-precision analyzers, phase correlation, Mid/Side radars and dual-beam scopes.",
            visualizationIds = listOf(
                "spec_classic_bars",
                "osc_classic_xt",
                "osc_stereo_xy",
                "inst_analog_vu_needles",
                "inst_goniometer_diamond",
                "spec_waterfall_spectrogram",
                "inst_crest_factor_barometer",
                "math_fourier_epicycle_wheel"
            ),
            isBuiltIn = true
        ),
        VisualizationPlaylist(
            id = "vpl_kinetic_energy",
            name = "Kinetic Club & Bass",
            description = "Beat explosions, kaleidoscopes, light beams and glitch pulses.",
            visualizationIds = listOf(
                "part_explosion_field",
                "light_laser_concert_beams",
                "kaleido_stained_glass_cathedral",
                "glitch_chromatic_scan_tear",
                "spec_radial_equalizer_sun",
                "geom_tesseract_hypercube",
                "part_lightning_spark_nodes",
                "motion_kinetic_ticker_ribbon"
            ),
            isBuiltIn = true
        )
    )

    val builtInPresets: List<VisualPreset> = listOf(
        VisualPreset(
            id = "builtin_aurora_bars",
            name = "Aurora Studio Spectrum",
            visualizationId = "spec_classic_bars",
            config = VisualizationConfig(
                palette = AuralisColorPalette.AURORA,
                density = 1.15f,
                sensitivity = 1.1f,
                glow = 0.85f,
                trailDecay = 0.48f
            ),
            isBuiltIn = true
        ),
        VisualPreset(
            id = "builtin_cyberpunk_tunnel",
            name = "Cyberpunk Warp Tunnel",
            visualizationId = "geom_layered_tunnels",
            config = VisualizationConfig(
                palette = AuralisColorPalette.CYBERPUNK,
                speed = 1.35f,
                rotation = 0.85f,
                depthPerspective = 1.35f,
                glow = 1.0f
            ),
            isBuiltIn = true
        ),
        VisualPreset(
            id = "builtin_neon_wave",
            name = "Neon Pulse Ribbon",
            visualizationId = "wave_neon",
            config = VisualizationConfig(
                palette = AuralisColorPalette.NEON,
                thickness = 1.45f,
                glow = 1.15f,
                trailDecay = 0.72f
            ),
            isBuiltIn = true
        ),
        VisualPreset(
            id = "builtin_ember_supernova",
            name = "Ember Beat Supernova",
            visualizationId = "part_explosion_field",
            config = VisualizationConfig(
                palette = AuralisColorPalette.EMBER,
                particleCount = 1.45f,
                sensitivity = 1.25f,
                trailDecay = 0.86f
            ),
            isBuiltIn = true
        ),
        VisualPreset(
            id = "builtin_ice_wireframe",
            name = "Arctic Wireframe Mesh",
            visualizationId = "geom_wireframe_structures",
            config = VisualizationConfig(
                palette = AuralisColorPalette.ICE_BLUE,
                depthPerspective = 1.25f,
                rotation = 0.65f,
                trailDecay = 0.70f
            ),
            isBuiltIn = true
        ),
        VisualPreset(
            id = "builtin_violet_fluid",
            name = "Violet Fluid Caustics",
            visualizationId = "abs_fluid_color_fields",
            config = VisualizationConfig(
                palette = AuralisColorPalette.VIOLET,
                speed = 0.9f,
                density = 1.2f,
                glow = 0.95f,
                trailDecay = 0.74f
            ),
            isBuiltIn = true
        ),
        VisualPreset(
            id = "builtin_emerald_matrix",
            name = "Emerald Digital Cascade",
            visualizationId = "retro_matrix_field",
            config = VisualizationConfig(
                palette = AuralisColorPalette.EMERALD,
                density = 1.15f,
                speed = 1.1f,
                trailDecay = 0.75f
            ),
            isBuiltIn = true
        ),
        VisualPreset(
            id = "builtin_aurora_spatial",
            name = "Spatial Phase Orbit",
            visualizationId = "spatial_orbit",
            config = VisualizationConfig(
                palette = AuralisColorPalette.AURORA,
                particleCount = 1.25f,
                trailDecay = 0.88f
            ),
            isBuiltIn = true
        )
    )
}
