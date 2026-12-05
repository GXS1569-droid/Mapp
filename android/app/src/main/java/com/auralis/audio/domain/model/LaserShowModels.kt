package com.auralis.audio.domain.model

enum class LaserShowOperatingMode(
    val displayName: String,
    val shortLabel: String,
    val description: String
) {
    AUTO_EVOLUTION(
        displayName = "Auto Evolution",
        shortLabel = "Auto Evolve",
        description = "Smoothly morphs and crossfades across all four laser scenes"
    ),
    SELECTABLE_SCENES(
        displayName = "Selectable Scenes",
        shortLabel = "Scenes",
        description = "Direct manual control of active scene and beam style"
    );

    companion object {
        fun fromName(raw: String?): LaserShowOperatingMode {
            if (raw.isNullOrBlank()) return SELECTABLE_SCENES
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
                ?: SELECTABLE_SCENES
        }
    }
}

enum class LaserShowSceneType(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val description: String
) {
    STARBURST(
        id = "laser_starburst",
        displayName = "Starburst",
        shortLabel = "Starburst",
        description = "Symmetrical radial laser rays, central energy core & dynamic focal bursts"
    ),
    INFINITE_TUNNEL(
        id = "laser_infinite_tunnel",
        displayName = "Infinite Tunnel",
        shortLabel = "Tunnel",
        description = "Converging 3D perspective frames rushing smoothly from a central vanishing point"
    ),
    GEOMETRIC_MATRIX(
        id = "laser_geometric_matrix",
        displayName = "Geometric Matrix",
        shortLabel = "Matrix",
        description = "Multi-layer rotating triangles, diamonds & intersecting laser lattice frames"
    ),
    SPECTRUM(
        id = "laser_spectrum",
        displayName = "Spectrum",
        shortLabel = "Spectrum",
        description = "Evolving multicolor radial & harmonic laser geometry with smooth chroma flow"
    );

    companion object {
        fun fromNameOrId(raw: String?): LaserShowSceneType {
            if (raw.isNullOrBlank()) return STARBURST
            val clean = raw.trim()
            return entries.firstOrNull {
                it.name.equals(clean, ignoreCase = true) || it.id.equals(clean, ignoreCase = true)
            } ?: STARBURST
        }
    }
}

enum class LaserShowBeamStyle(
    val displayName: String,
    val shortLabel: String,
    val description: String
) {
    SHARP(
        displayName = "Sharp Laser",
        shortLabel = "Sharp",
        description = "Thin concentrated beams with razor-sharp geometric edges and minimal bloom"
    ),
    GLOW(
        displayName = "Glow Laser",
        shortLabel = "Glow",
        description = "Luminous diffused laser beams wrapped in rich atmospheric bloom"
    ),
    HYBRID(
        displayName = "Hybrid Laser",
        shortLabel = "Hybrid",
        description = "Crisp, high-intensity inner laser core paired with adjustable outer glow"
    );

    companion object {
        fun fromName(raw: String?): LaserShowBeamStyle {
            if (raw.isNullOrBlank()) return HYBRID
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
                ?: HYBRID
        }
    }
}

enum class LaserShowColorPalette(
    val displayName: String,
    val primaryArgb: Long,
    val secondaryArgb: Long,
    val accentArgb: Long
) {
    NEON_LASER("Neon Laser", 0xFF00F5D4L, 0xFFFF2A85L, 0xFF7B2FFFL),
    CYBER_PRISM("Cyber Prism", 0xFF00E5FFL, 0xFFFF3E9DL, 0xFFFFD166L),
    AURORA_BOREALIS("Aurora Glow", 0xFF2BFF9CL, 0xFF36D1DCL, 0xFFA259FFL),
    ELECTRIC_RGB("Electric RGB", 0xFFFF2E4CL, 0xFF00FF88L, 0xFF2F80EDL),
    SOLAR_FLARE("Solar Flare", 0xFFFF9E00L, 0xFFFF2A55L, 0xFFFFE066L),
    ICE_CRYSTAL("Ice Crystal", 0xFF8BE9FDL, 0xFF56CCF2L, 0xFFE0FBFFL),
    CUSTOM("Custom Palette", 0xFF00F5D4L, 0xFFFF2A85L, 0xFFFFD166L);

    companion object {
        fun fromName(raw: String?): LaserShowColorPalette {
            if (raw.isNullOrBlank()) return NEON_LASER
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
                ?: NEON_LASER
        }
    }
}

data class LaserShowSettings(
    // --- Section 1: Visual Appearance ---
    val beamStyle: LaserShowBeamStyle = LaserShowBeamStyle.HYBRID,
    val colorPalette: LaserShowColorPalette = LaserShowColorPalette.NEON_LASER,
    val customPrimaryArgb: Long = 0xFF00F5D4L,
    val customSecondaryArgb: Long = 0xFFFF2A85L,
    val customAccentArgb: Long = 0xFFFFD166L,
    val brightness: Float = 1.0f,
    val glowIntensity: Float = 1.0f,
    val beamThickness: Float = 1.0f,
    val backgroundDarkness: Float = 0.96f,
    val coreBrightness: Float = 1.15f,
    val glowRadius: Float = 1.0f,

    // --- Section 2: Animation ---
    val operatingMode: LaserShowOperatingMode = LaserShowOperatingMode.SELECTABLE_SCENES,
    val selectedScene: LaserShowSceneType = LaserShowSceneType.STARBURST,
    val animationSpeed: Float = 1.0f,
    val geometryComplexity: Float = 1.0f,
    val transformationIntensity: Float = 1.0f,
    val symmetry: Int = 8,
    val movementIntensity: Float = 1.0f,
    val sceneTransitionSpeed: Float = 1.0f,
    val autoEvolutionBeatSync: Boolean = true,
    val autoEvolutionMinHoldSeconds: Float = 9.0f,

    // --- Section 3: Audio Reactivity ---
    val bassSensitivity: Float = 1.15f,
    val midSensitivity: Float = 1.0f,
    val trebleSensitivity: Float = 1.05f,
    val beatResponse: Float = 1.20f,
    val overallSensitivity: Float = 1.0f,
    val reactionSmoothness: Float = 0.48f
) {
    fun effectivePrimaryArgb(): Long =
        if (colorPalette == LaserShowColorPalette.CUSTOM) ensureOpaqueArgb(customPrimaryArgb) else colorPalette.primaryArgb

    fun effectiveSecondaryArgb(): Long =
        if (colorPalette == LaserShowColorPalette.CUSTOM) ensureOpaqueArgb(customSecondaryArgb) else colorPalette.secondaryArgb

    fun effectiveAccentArgb(): Long =
        if (colorPalette == LaserShowColorPalette.CUSTOM) ensureOpaqueArgb(customAccentArgb) else colorPalette.accentArgb

    fun sanitized(): LaserShowSettings {
        fun clean(value: Float, min: Float, max: Float, fallback: Float): Float =
            if (value.isFinite()) value.coerceIn(min, max) else fallback

        return copy(
            customPrimaryArgb = ensureOpaqueArgb(customPrimaryArgb),
            customSecondaryArgb = ensureOpaqueArgb(customSecondaryArgb),
            customAccentArgb = ensureOpaqueArgb(customAccentArgb),
            brightness = clean(brightness, MIN_BRIGHTNESS, MAX_BRIGHTNESS, 1.0f),
            glowIntensity = clean(glowIntensity, MIN_GLOW_INTENSITY, MAX_GLOW_INTENSITY, 1.0f),
            beamThickness = clean(beamThickness, MIN_BEAM_THICKNESS, MAX_BEAM_THICKNESS, 1.0f),
            backgroundDarkness = clean(backgroundDarkness, MIN_BG_DARKNESS, MAX_BG_DARKNESS, 0.96f),
            coreBrightness = clean(coreBrightness, MIN_CORE_BRIGHTNESS, MAX_CORE_BRIGHTNESS, 1.15f),
            glowRadius = clean(glowRadius, MIN_GLOW_RADIUS, MAX_GLOW_RADIUS, 1.0f),
            animationSpeed = clean(animationSpeed, MIN_ANIMATION_SPEED, MAX_ANIMATION_SPEED, 1.0f),
            geometryComplexity = clean(geometryComplexity, MIN_COMPLEXITY, MAX_COMPLEXITY, 1.0f),
            transformationIntensity = clean(transformationIntensity, MIN_TRANSFORMATION, MAX_TRANSFORMATION, 1.0f),
            symmetry = symmetry.coerceIn(MIN_SYMMETRY, MAX_SYMMETRY),
            movementIntensity = clean(movementIntensity, MIN_MOVEMENT, MAX_MOVEMENT, 1.0f),
            sceneTransitionSpeed = clean(sceneTransitionSpeed, MIN_TRANSITION_SPEED, MAX_TRANSITION_SPEED, 1.0f),
            autoEvolutionMinHoldSeconds = clean(autoEvolutionMinHoldSeconds, 4.0f, 24.0f, 9.0f),
            bassSensitivity = clean(bassSensitivity, 0.0f, MAX_BAND_SENSITIVITY, 1.15f),
            midSensitivity = clean(midSensitivity, 0.0f, MAX_BAND_SENSITIVITY, 1.0f),
            trebleSensitivity = clean(trebleSensitivity, 0.0f, MAX_BAND_SENSITIVITY, 1.05f),
            beatResponse = clean(beatResponse, 0.0f, MAX_BAND_SENSITIVITY, 1.20f),
            overallSensitivity = clean(overallSensitivity, 0.1f, MAX_BAND_SENSITIVITY, 1.0f),
            reactionSmoothness = clean(reactionSmoothness, 0.0f, 1.0f, 0.48f)
        )
    }

    fun serialize(): String {
        val s = sanitized()
        return listOf(
            "style=${s.beamStyle.name}",
            "pal=${s.colorPalette.name}",
            "cp=${s.customPrimaryArgb}",
            "cs=${s.customSecondaryArgb}",
            "ca=${s.customAccentArgb}",
            "br=${s.brightness}",
            "gi=${s.glowIntensity}",
            "bt=${s.beamThickness}",
            "bd=${s.backgroundDarkness}",
            "cb=${s.coreBrightness}",
            "gr=${s.glowRadius}",
            "op=${s.operatingMode.name}",
            "sc=${s.selectedScene.name}",
            "asp=${s.animationSpeed}",
            "cmp=${s.geometryComplexity}",
            "trf=${s.transformationIntensity}",
            "sym=${s.symmetry}",
            "mov=${s.movementIntensity}",
            "trs=${s.sceneTransitionSpeed}",
            "abs=${s.autoEvolutionBeatSync}",
            "amh=${s.autoEvolutionMinHoldSeconds}",
            "bas=${s.bassSensitivity}",
            "mid=${s.midSensitivity}",
            "trb=${s.trebleSensitivity}",
            "bet=${s.beatResponse}",
            "ovr=${s.overallSensitivity}",
            "smt=${s.reactionSmoothness}"
        ).joinToString(";")
    }

    companion object {
        const val MIN_BRIGHTNESS = 0.4f
        const val MAX_BRIGHTNESS = 1.8f
        const val MIN_GLOW_INTENSITY = 0.0f
        const val MAX_GLOW_INTENSITY = 2.0f
        const val MIN_BEAM_THICKNESS = 0.4f
        const val MAX_BEAM_THICKNESS = 2.4f
        const val MIN_BG_DARKNESS = 0.6f
        const val MAX_BG_DARKNESS = 1.0f
        const val MIN_CORE_BRIGHTNESS = 0.3f
        const val MAX_CORE_BRIGHTNESS = 2.0f
        const val MIN_GLOW_RADIUS = 0.4f
        const val MAX_GLOW_RADIUS = 2.2f
        const val MIN_ANIMATION_SPEED = 0.2f
        const val MAX_ANIMATION_SPEED = 2.5f
        const val MIN_COMPLEXITY = 0.35f
        const val MAX_COMPLEXITY = 1.8f
        const val MIN_TRANSFORMATION = 0.1f
        const val MAX_TRANSFORMATION = 2.0f
        const val MIN_SYMMETRY = 2
        const val MAX_SYMMETRY = 16
        const val MIN_MOVEMENT = 0.1f
        const val MAX_MOVEMENT = 2.0f
        const val MIN_TRANSITION_SPEED = 0.25f
        const val MAX_TRANSITION_SPEED = 2.5f
        const val MAX_BAND_SENSITIVITY = 2.5f

        private fun ensureOpaqueArgb(argb: Long): Long = (argb and 0x00FFFFFFL) or 0xFF000000L

        fun deserialize(raw: String?): LaserShowSettings? {
            if (raw.isNullOrBlank()) return null
            val map = HashMap<String, String>(32)
            for (token in raw.split(';')) {
                val eq = token.indexOf('=')
                if (eq > 0 && eq < token.lastIndex) {
                    map[token.substring(0, eq).trim()] = token.substring(eq + 1).trim()
                }
            }
            if (map.isEmpty()) return null
            val def = LaserShowSettings()
            fun f(key: String, fallback: Float): Float = map[key]?.toFloatOrNull() ?: fallback
            fun l(key: String, fallback: Long): Long = map[key]?.toLongOrNull() ?: fallback
            fun i(key: String, fallback: Int): Int = map[key]?.toIntOrNull() ?: fallback
            fun b(key: String, fallback: Boolean): Boolean = map[key]?.toBooleanStrictOrNull() ?: fallback

            return LaserShowSettings(
                beamStyle = LaserShowBeamStyle.fromName(map["style"]),
                colorPalette = LaserShowColorPalette.fromName(map["pal"]),
                customPrimaryArgb = l("cp", def.customPrimaryArgb),
                customSecondaryArgb = l("cs", def.customSecondaryArgb),
                customAccentArgb = l("ca", def.customAccentArgb),
                brightness = f("br", def.brightness),
                glowIntensity = f("gi", def.glowIntensity),
                beamThickness = f("bt", def.beamThickness),
                backgroundDarkness = f("bd", def.backgroundDarkness),
                coreBrightness = f("cb", def.coreBrightness),
                glowRadius = f("gr", def.glowRadius),
                operatingMode = LaserShowOperatingMode.fromName(map["op"]),
                selectedScene = LaserShowSceneType.fromNameOrId(map["sc"]),
                animationSpeed = f("asp", def.animationSpeed),
                geometryComplexity = f("cmp", def.geometryComplexity),
                transformationIntensity = f("trf", def.transformationIntensity),
                symmetry = i("sym", def.symmetry),
                movementIntensity = f("mov", def.movementIntensity),
                sceneTransitionSpeed = f("trs", def.sceneTransitionSpeed),
                autoEvolutionBeatSync = b("abs", def.autoEvolutionBeatSync),
                autoEvolutionMinHoldSeconds = f("amh", def.autoEvolutionMinHoldSeconds),
                bassSensitivity = f("bas", def.bassSensitivity),
                midSensitivity = f("mid", def.midSensitivity),
                trebleSensitivity = f("trb", def.trebleSensitivity),
                beatResponse = f("bet", def.beatResponse),
                overallSensitivity = f("ovr", def.overallSensitivity),
                reactionSmoothness = f("smt", def.reactionSmoothness)
            ).sanitized()
        }
    }
}

data class LaserShowPreset(
    val id: String,
    val name: String,
    val description: String = "",
    val settings: LaserShowSettings,
    val isBuiltIn: Boolean = false
) {
    fun serializeCompact(): String {
        val safeName = name.replace("\n", " ").replace("\t", " ").trim().take(48)
        val safeDesc = description.replace("\n", " ").replace("\t", " ").trim().take(120)
        return "$id\t$safeName\t$safeDesc\t${settings.sanitized().serialize()}"
    }

    companion object {
        fun deserializeCompact(line: String): LaserShowPreset? {
            val parts = line.split('\t')
            if (parts.size < 4) return null
            val id = parts[0].trim().takeIf { it.isNotBlank() } ?: return null
            val name = parts[1].trim().takeIf { it.isNotBlank() } ?: return null
            val desc = parts[2].trim()
            val settings = LaserShowSettings.deserialize(parts[3]) ?: return null
            return LaserShowPreset(
                id = id,
                name = name,
                description = desc,
                settings = settings,
                isBuiltIn = false
            )
        }
    }
}

object LaserShowBuiltInPresets {
    const val ID_CLASSIC_LASER = "builtin_laser_classic"
    const val ID_NEON_PULSE = "builtin_laser_neon_pulse"
    const val ID_DEEP_SPACE = "builtin_laser_deep_space"
    const val ID_ELECTRIC_SPECTRUM = "builtin_laser_electric_spectrum"
    const val ID_SHARP_GEOMETRY = "builtin_laser_sharp_geometry"
    const val ID_AURORA_GLOW = "builtin_laser_aurora_glow"

    val all: List<LaserShowPreset> = listOf(
        LaserShowPreset(
            id = ID_CLASSIC_LASER,
            name = "Classic Laser",
            description = "Balanced hybrid starburst beams on deep stage blackness",
            settings = LaserShowSettings(
                beamStyle = LaserShowBeamStyle.HYBRID,
                colorPalette = LaserShowColorPalette.NEON_LASER,
                brightness = 1.0f,
                glowIntensity = 0.95f,
                beamThickness = 1.0f,
                backgroundDarkness = 0.97f,
                coreBrightness = 1.20f,
                glowRadius = 1.0f,
                operatingMode = LaserShowOperatingMode.SELECTABLE_SCENES,
                selectedScene = LaserShowSceneType.STARBURST,
                animationSpeed = 1.0f,
                geometryComplexity = 1.0f,
                transformationIntensity = 1.0f,
                symmetry = 8,
                movementIntensity = 1.0f,
                bassSensitivity = 1.15f,
                midSensitivity = 1.0f,
                trebleSensitivity = 1.05f,
                beatResponse = 1.20f,
                overallSensitivity = 1.0f,
                reactionSmoothness = 0.46f
            ),
            isBuiltIn = true
        ),
        LaserShowPreset(
            id = ID_NEON_PULSE,
            name = "Neon Pulse",
            description = "High-energy beat-driven automatic evolution in cyber prism bloom",
            settings = LaserShowSettings(
                beamStyle = LaserShowBeamStyle.GLOW,
                colorPalette = LaserShowColorPalette.CYBER_PRISM,
                brightness = 1.22f,
                glowIntensity = 1.45f,
                beamThickness = 1.32f,
                backgroundDarkness = 0.94f,
                coreBrightness = 1.30f,
                glowRadius = 1.35f,
                operatingMode = LaserShowOperatingMode.AUTO_EVOLUTION,
                selectedScene = LaserShowSceneType.STARBURST,
                animationSpeed = 1.25f,
                geometryComplexity = 1.18f,
                transformationIntensity = 1.25f,
                symmetry = 10,
                movementIntensity = 1.30f,
                sceneTransitionSpeed = 1.25f,
                autoEvolutionBeatSync = true,
                autoEvolutionMinHoldSeconds = 7.5f,
                bassSensitivity = 1.40f,
                midSensitivity = 1.15f,
                trebleSensitivity = 1.20f,
                beatResponse = 1.55f,
                overallSensitivity = 1.20f,
                reactionSmoothness = 0.34f
            ),
            isBuiltIn = true
        ),
        LaserShowPreset(
            id = ID_DEEP_SPACE,
            name = "Deep Space",
            description = "Hypnotic infinite tunnel perspective in cool ice-crystal resonance",
            settings = LaserShowSettings(
                beamStyle = LaserShowBeamStyle.HYBRID,
                colorPalette = LaserShowColorPalette.ICE_CRYSTAL,
                brightness = 1.05f,
                glowIntensity = 1.15f,
                beamThickness = 0.96f,
                backgroundDarkness = 0.99f,
                coreBrightness = 1.25f,
                glowRadius = 1.25f,
                operatingMode = LaserShowOperatingMode.SELECTABLE_SCENES,
                selectedScene = LaserShowSceneType.INFINITE_TUNNEL,
                animationSpeed = 0.92f,
                geometryComplexity = 1.22f,
                transformationIntensity = 1.10f,
                symmetry = 6,
                movementIntensity = 1.15f,
                bassSensitivity = 1.25f,
                midSensitivity = 0.95f,
                trebleSensitivity = 1.0f,
                beatResponse = 1.15f,
                overallSensitivity = 1.05f,
                reactionSmoothness = 0.62f
            ),
            isBuiltIn = true
        ),
        LaserShowPreset(
            id = ID_ELECTRIC_SPECTRUM,
            name = "Electric Spectrum",
            description = "Multicolor harmonic spectrum beams with brisk color evolution",
            settings = LaserShowSettings(
                beamStyle = LaserShowBeamStyle.HYBRID,
                colorPalette = LaserShowColorPalette.ELECTRIC_RGB,
                brightness = 1.15f,
                glowIntensity = 1.18f,
                beamThickness = 1.08f,
                backgroundDarkness = 0.96f,
                coreBrightness = 1.35f,
                glowRadius = 1.15f,
                operatingMode = LaserShowOperatingMode.SELECTABLE_SCENES,
                selectedScene = LaserShowSceneType.SPECTRUM,
                animationSpeed = 1.18f,
                geometryComplexity = 1.30f,
                transformationIntensity = 1.20f,
                symmetry = 12,
                movementIntensity = 1.18f,
                bassSensitivity = 1.20f,
                midSensitivity = 1.28f,
                trebleSensitivity = 1.32f,
                beatResponse = 1.30f,
                overallSensitivity = 1.12f,
                reactionSmoothness = 0.42f
            ),
            isBuiltIn = true
        ),
        LaserShowPreset(
            id = ID_SHARP_GEOMETRY,
            name = "Sharp Geometry",
            description = "Precision razor-sharp rotating triangles and diamond matrix lattices",
            settings = LaserShowSettings(
                beamStyle = LaserShowBeamStyle.SHARP,
                colorPalette = LaserShowColorPalette.SOLAR_FLARE,
                brightness = 1.12f,
                glowIntensity = 0.25f,
                beamThickness = 0.72f,
                backgroundDarkness = 0.98f,
                coreBrightness = 1.55f,
                glowRadius = 0.55f,
                operatingMode = LaserShowOperatingMode.SELECTABLE_SCENES,
                selectedScene = LaserShowSceneType.GEOMETRIC_MATRIX,
                animationSpeed = 1.08f,
                geometryComplexity = 1.35f,
                transformationIntensity = 1.30f,
                symmetry = 8,
                movementIntensity = 1.05f,
                bassSensitivity = 1.10f,
                midSensitivity = 1.22f,
                trebleSensitivity = 1.25f,
                beatResponse = 1.25f,
                overallSensitivity = 1.05f,
                reactionSmoothness = 0.30f
            ),
            isBuiltIn = true
        ),
        LaserShowPreset(
            id = ID_AURORA_GLOW,
            name = "Aurora Glow",
            description = "Lush atmospheric glow laser evolution with silky audio smoothing",
            settings = LaserShowSettings(
                beamStyle = LaserShowBeamStyle.GLOW,
                colorPalette = LaserShowColorPalette.AURORA_BOREALIS,
                brightness = 1.10f,
                glowIntensity = 1.65f,
                beamThickness = 1.45f,
                backgroundDarkness = 0.92f,
                coreBrightness = 1.05f,
                glowRadius = 1.65f,
                operatingMode = LaserShowOperatingMode.AUTO_EVOLUTION,
                selectedScene = LaserShowSceneType.SPECTRUM,
                animationSpeed = 0.85f,
                geometryComplexity = 1.10f,
                transformationIntensity = 0.95f,
                symmetry = 8,
                movementIntensity = 0.92f,
                sceneTransitionSpeed = 0.80f,
                autoEvolutionBeatSync = true,
                autoEvolutionMinHoldSeconds = 11.0f,
                bassSensitivity = 1.15f,
                midSensitivity = 1.10f,
                trebleSensitivity = 0.95f,
                beatResponse = 1.05f,
                overallSensitivity = 1.0f,
                reactionSmoothness = 0.72f
            ),
            isBuiltIn = true
        )
    )
}

data class LaserShowTelemetry(
    val activeScene: LaserShowSceneType = LaserShowSceneType.STARBURST,
    val outgoingScene: LaserShowSceneType? = null,
    val transitionProgress: Float = 1.0f,
    val isTransitioning: Boolean = false,
    val beamStyle: LaserShowBeamStyle = LaserShowBeamStyle.HYBRID,
    val operatingMode: LaserShowOperatingMode = LaserShowOperatingMode.SELECTABLE_SCENES,
    val measuredFps: Int = 0,
    val bassLevel: Float = 0f,
    val midLevel: Float = 0f,
    val trebleLevel: Float = 0f,
    val beatPulse: Float = 0f,
    val overallEnergy: Float = 0f,
    val isAudioActive: Boolean = false,
    val activeBeamCount: Int = 0,
    val glVersionLabel: String = "OpenGL ES 3.0",
    val usesOffscreenGlow: Boolean = true
)

data class LaserShowState(
    val settings: LaserShowSettings = LaserShowSettings(),
    val telemetry: LaserShowTelemetry = LaserShowTelemetry(),
    val presets: List<LaserShowPreset> = LaserShowBuiltInPresets.all,
    val activePresetId: String? = LaserShowBuiltInPresets.ID_CLASSIC_LASER,
    val activePresetName: String? = "Classic Laser",
    val presetStatusMessage: String? = null
)
