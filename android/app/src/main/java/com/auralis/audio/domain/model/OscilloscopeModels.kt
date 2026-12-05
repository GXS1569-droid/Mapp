package com.auralis.audio.domain.model

enum class VisualizationEngineMode(
    val displayName: String,
    val shortLabel: String,
    val subtitle: String
) {
    AURALIS_VISUAL_ENGINE(
        displayName = "Auralis Visual Engine",
        shortLabel = "Visuals",
        subtitle = "OpenGL ES 3.0 Native Auralis Visualization Engine"
    ),
    CLASSIC_OSCILLOSCOPE(
        displayName = "Classic Oscilloscope (X-T)",
        shortLabel = "Oscilloscope X-T",
        subtitle = "Triggered real-time time-domain waveform"
    ),
    STEREO_XY_OSCILLOSCOPE(
        displayName = "Stereo XY (Lissajous)",
        shortLabel = "Stereo XY",
        subtitle = "Phase-accurate L/R stereo vectorscope"
    ),
    LASER_SHOW(
        displayName = "Laser Show",
        shortLabel = "Laser Show",
        subtitle = "Real-time OpenGL ES 3.0 Laser Show across 4 dynamic scenes"
    );

    companion object {
        /**
         * Resolves persisted visualization mode strings safely across app upgrades.
         * Legacy or unknown mode names map cleanly to [AURALIS_VISUAL_ENGINE].
         */
        fun fromPersistedName(raw: String?): VisualizationEngineMode {
            if (raw.isNullOrBlank()) return AURALIS_VISUAL_ENGINE
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
                ?: AURALIS_VISUAL_ENGINE
        }
    }
}

enum class OscilloscopeTriggerSlope(val displayName: String) {
    RISING("Rising"),
    FALLING("Falling")
}

enum class OscilloscopeTriggerSource(val displayName: String) {
    LEFT("Left (Ch 1)"),
    RIGHT("Right (Ch 2)"),
    MONO_SUM("Mono (L+R)")
}

enum class OscilloscopeChannelDisplay(val displayName: String) {
    DUAL_CHANNEL("Dual (L + R)"),
    LEFT_ONLY("Left Only"),
    RIGHT_ONLY("Right Only"),
    MONO_SUM("Mono Sum")
}

enum class OscilloscopeColorPreset(
    val displayName: String,
    val primaryArgb: Long,
    val secondaryArgb: Long
) {
    CLASSIC_GREEN("Classic Green", 0xFF2BFF7CL, 0xFF7CFFE0L),
    CYAN("Cyan", 0xFF38E8FFL, 0xFFFFB640L),
    AMBER("Amber", 0xFFFFB640L, 0xFF56CCF2L),
    ICE_BLUE("Ice Blue", 0xFF7CC6FFL, 0xFFA7F3D0L),
    CUSTOM("Custom Color", 0xFF2BFF7CL, 0xFF38E8FFL)
}

enum class OscilloscopeBackgroundTheme(
    val displayName: String,
    val red: Float,
    val green: Float,
    val blue: Float,
    val gridRed: Float,
    val gridGreen: Float,
    val gridBlue: Float
) {
    DEEP_BLACK(
        displayName = "Deep Black",
        red = 0.010f,
        green = 0.014f,
        blue = 0.020f,
        gridRed = 0.14f,
        gridGreen = 0.24f,
        gridBlue = 0.22f
    ),
    PHOSPHOR_SLATE(
        displayName = "Phosphor Slate",
        red = 0.022f,
        green = 0.035f,
        blue = 0.045f,
        gridRed = 0.18f,
        gridGreen = 0.30f,
        gridBlue = 0.32f
    ),
    CRT_CHARCOAL(
        displayName = "CRT Charcoal",
        red = 0.026f,
        green = 0.022f,
        blue = 0.016f,
        gridRed = 0.28f,
        gridGreen = 0.24f,
        gridBlue = 0.16f
    )
}

data class OscilloscopeSettings(
    // Classic X-T parameters
    val timebaseMsPerDiv: Float = 2.0f,
    val amplitudeGain: Float = 1.0f,
    val triggerLevel: Float = 0.0f,
    val triggerSlope: OscilloscopeTriggerSlope = OscilloscopeTriggerSlope.RISING,
    val triggerSource: OscilloscopeTriggerSource = OscilloscopeTriggerSource.LEFT,
    val channelDisplay: OscilloscopeChannelDisplay = OscilloscopeChannelDisplay.DUAL_CHANNEL,
    val showTriggerMarker: Boolean = true,

    // Stereo XY (Lissajous) parameters
    val xyGain: Float = 1.0f,
    val xyRotationDeg: Float = 0.0f,
    val invertLeftChannel: Boolean = false,
    val invertRightChannel: Boolean = false,

    // Phosphor & Color appearance
    val colorPreset: OscilloscopeColorPreset = OscilloscopeColorPreset.CLASSIC_GREEN,
    val customColorArgb: Long = 0xFF2BFF7CL,
    val traceThicknessPx: Float = 2.4f,
    val traceBrightness: Float = 1.0f,
    val glowIntensity: Float = 0.55f,
    val persistenceDurationMs: Float = 240f,
    val decayStrength: Float = 0.65f,

    // Shared display & graticule
    val gridVisible: Boolean = true,
    val gridBrightness: Float = 0.45f,
    val centerAxesVisible: Boolean = true,
    val showReadouts: Boolean = true,
    val backgroundTheme: OscilloscopeBackgroundTheme = OscilloscopeBackgroundTheme.DEEP_BLACK
) {
    fun effectivePrimaryArgb(): Long {
        return if (colorPreset == OscilloscopeColorPreset.CUSTOM) {
            (customColorArgb and 0x00FFFFFFL) or 0xFF000000L
        } else {
            colorPreset.primaryArgb
        }
    }

    fun effectiveSecondaryArgb(): Long {
        return if (colorPreset == OscilloscopeColorPreset.CUSTOM) {
            0xFF7CC6FFL
        } else {
            colorPreset.secondaryArgb
        }
    }

    fun sanitized(): OscilloscopeSettings {
        fun cleanFloat(v: Float, minV: Float, maxV: Float, def: Float): Float {
            return if (v.isFinite()) v.coerceIn(minV, maxV) else def
        }
        return copy(
            timebaseMsPerDiv = cleanFloat(timebaseMsPerDiv, MIN_TIMEBASE_MS_PER_DIV, MAX_TIMEBASE_MS_PER_DIV, 2.0f),
            amplitudeGain = cleanFloat(amplitudeGain, MIN_GAIN, MAX_GAIN, 1.0f),
            triggerLevel = cleanFloat(triggerLevel, -0.95f, 0.95f, 0.0f),
            xyGain = cleanFloat(xyGain, MIN_GAIN, MAX_GAIN, 1.0f),
            xyRotationDeg = cleanFloat(xyRotationDeg, -180f, 180f, 0.0f),
            traceThicknessPx = cleanFloat(traceThicknessPx, 1.0f, 6.0f, 2.4f),
            traceBrightness = cleanFloat(traceBrightness, 0.4f, 1.6f, 1.0f),
            glowIntensity = cleanFloat(glowIntensity, 0.0f, 1.0f, 0.55f),
            persistenceDurationMs = cleanFloat(persistenceDurationMs, 0f, 1200f, 240f),
            decayStrength = cleanFloat(decayStrength, 0.1f, 0.98f, 0.65f),
            gridBrightness = cleanFloat(gridBrightness, 0.05f, 1.0f, 0.45f),
            customColorArgb = (customColorArgb and 0x00FFFFFFL) or 0xFF000000L
        )
    }

    fun serialize(): String {
        val s = sanitized()
        return listOf(
            "tb=${s.timebaseMsPerDiv}",
            "gain=${s.amplitudeGain}",
            "trigLvl=${s.triggerLevel}",
            "trigSlope=${s.triggerSlope.name}",
            "trigSrc=${s.triggerSource.name}",
            "ch=${s.channelDisplay.name}",
            "trigMark=${s.showTriggerMarker}",
            "xyGain=${s.xyGain}",
            "xyRot=${s.xyRotationDeg}",
            "invL=${s.invertLeftChannel}",
            "invR=${s.invertRightChannel}",
            "col=${s.colorPreset.name}",
            "customCol=${s.customColorArgb}",
            "thick=${s.traceThicknessPx}",
            "bright=${s.traceBrightness}",
            "glow=${s.glowIntensity}",
            "pers=${s.persistenceDurationMs}",
            "decay=${s.decayStrength}",
            "grid=${s.gridVisible}",
            "gridBright=${s.gridBrightness}",
            "axes=${s.centerAxesVisible}",
            "readouts=${s.showReadouts}",
            "bg=${s.backgroundTheme.name}"
        ).joinToString(";")
    }

    companion object {
        const val MIN_TIMEBASE_MS_PER_DIV = 0.2f
        const val MAX_TIMEBASE_MS_PER_DIV = 50.0f
        const val MIN_GAIN = 0.25f
        const val MAX_GAIN = 8.0f

        val PRESET_TIMEBASES_MS = listOf(0.2f, 0.5f, 1.0f, 2.0f, 5.0f, 10.0f, 20.0f, 50.0f)

        fun deserialize(raw: String?): OscilloscopeSettings? {
            if (raw.isNullOrBlank()) return null
            val map = HashMap<String, String>(24)
            for (token in raw.split(';')) {
                val eqIdx = token.indexOf('=')
                if (eqIdx > 0 && eqIdx < token.lastIndex) {
                    map[token.substring(0, eqIdx).trim()] = token.substring(eqIdx + 1).trim()
                }
            }
            if (map.isEmpty()) return null
            val defaults = OscilloscopeSettings()
            fun f(key: String, def: Float): Float = map[key]?.toFloatOrNull() ?: def
            fun b(key: String, def: Boolean): Boolean = map[key]?.toBooleanStrictOrNull() ?: def

            return OscilloscopeSettings(
                timebaseMsPerDiv = f("tb", defaults.timebaseMsPerDiv),
                amplitudeGain = f("gain", defaults.amplitudeGain),
                triggerLevel = f("trigLvl", defaults.triggerLevel),
                triggerSlope = map["trigSlope"]?.let {
                    runCatching { OscilloscopeTriggerSlope.valueOf(it) }.getOrNull()
                } ?: defaults.triggerSlope,
                triggerSource = map["trigSrc"]?.let {
                    runCatching { OscilloscopeTriggerSource.valueOf(it) }.getOrNull()
                } ?: defaults.triggerSource,
                channelDisplay = map["ch"]?.let {
                    runCatching { OscilloscopeChannelDisplay.valueOf(it) }.getOrNull()
                } ?: defaults.channelDisplay,
                showTriggerMarker = b("trigMark", defaults.showTriggerMarker),
                xyGain = f("xyGain", defaults.xyGain),
                xyRotationDeg = f("xyRot", defaults.xyRotationDeg),
                invertLeftChannel = b("invL", defaults.invertLeftChannel),
                invertRightChannel = b("invR", defaults.invertRightChannel),
                colorPreset = map["col"]?.let {
                    runCatching { OscilloscopeColorPreset.valueOf(it) }.getOrNull()
                } ?: defaults.colorPreset,
                customColorArgb = map["customCol"]?.toLongOrNull() ?: defaults.customColorArgb,
                traceThicknessPx = f("thick", defaults.traceThicknessPx),
                traceBrightness = f("bright", defaults.traceBrightness),
                glowIntensity = f("glow", defaults.glowIntensity),
                persistenceDurationMs = f("pers", defaults.persistenceDurationMs),
                decayStrength = f("decay", defaults.decayStrength),
                gridVisible = b("grid", defaults.gridVisible),
                gridBrightness = f("gridBright", defaults.gridBrightness),
                centerAxesVisible = b("axes", defaults.centerAxesVisible),
                showReadouts = b("readouts", defaults.showReadouts),
                backgroundTheme = map["bg"]?.let {
                    runCatching { OscilloscopeBackgroundTheme.valueOf(it) }.getOrNull()
                } ?: defaults.backgroundTheme
            ).sanitized()
        }
    }
}

data class OscilloscopeTelemetry(
    val peakLeft: Float = 0f,
    val peakRight: Float = 0f,
    val rmsLeft: Float = 0f,
    val rmsRight: Float = 0f,
    val triggered: Boolean = false,
    val triggerIndexOffset: Int = 0,
    val sampleRateHz: Int = 48000,
    val isActiveSignal: Boolean = false,
    val measuredFps: Int = 0,
    val estimatedFreqHz: Float = 0f,
    val stereoCorrelation: Float = 0f,
    val effectiveTimebaseMsPerDiv: Float = 0f
)
