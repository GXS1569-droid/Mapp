package com.auralis.audio.domain.model

import kotlin.math.roundToInt

enum class VisualizationCategory(
    val code: String,
    val displayName: String,
    val shortName: String,
    val description: String
) {
    A_OSCILLOSCOPE(
        code = "A",
        displayName = "Oscilloscope",
        shortName = "Scope",
        description = "Time-domain waveform & phase-accurate Stereo XY vectorscope"
    ),
    B_SPECTRUM(
        code = "B",
        displayName = "Spectrum",
        shortName = "Spectrum",
        description = "Log-frequency bars, radial analyzers, mountains & 3D landscapes"
    ),
    C_WAVEFORM(
        code = "C",
        displayName = "Waveform",
        shortName = "Waveform",
        description = "Neon ribbons, dual-channel traces, circular & particle waveforms"
    ),
    D_PARTICLE(
        code = "D",
        displayName = "Particle",
        shortName = "Particles",
        description = "Audio-reactive fields, vortices, streams & beat explosions"
    ),
    E_GEOMETRIC(
        code = "E",
        displayName = "Geometric",
        shortName = "Geometric",
        description = "Sacred rings, polygons, tunnels, wireframes & fractal symmetries"
    ),
    F_ABSTRACT(
        code = "F",
        displayName = "Abstract",
        shortName = "Abstract",
        description = "Fluid color fields, organic waves, light caustics & ribbons"
    ),
    G_RETRO_DIGITAL(
        code = "G",
        displayName = "Retro & Digital",
        shortName = "Retro",
        description = "LED matrices, phosphor grids, digital meters & vector HUDs"
    ),
    H_STEREO_SPATIAL(
        code = "H",
        displayName = "Stereo & Spatial",
        shortName = "Spatial",
        description = "Mid/Side energy, stereo correlation, L/R separation & orbits"
    );

    companion object {
        fun fromCodeOrName(raw: String?): VisualizationCategory? {
            if (raw.isNullOrBlank()) return null
            val t = raw.trim()
            return entries.firstOrNull {
                it.name.equals(t, ignoreCase = true) ||
                    it.code.equals(t, ignoreCase = true) ||
                    it.displayName.equals(t, ignoreCase = true)
            }
        }
    }
}

enum class VisualizationRenderTech(val label: String) {
    OPENGL_ES_OSCILLOSCOPE("OpenGL ES 3.0 Dual-Mode Phosphor Oscilloscope"),
    OPENGL_ES_GEOMETRY("OpenGL ES 3.0 Dynamic Geometry & FBO Trails"),
    OPENGL_ES_SHADER_FIELD("OpenGL ES 3.0 Procedural Audio-Reactive Field"),
    OPENGL_ES_HYBRID("OpenGL ES 3.0 Hybrid Geometry & Procedural Bloom")
}

enum class AuralisColorPalette(
    val displayName: String,
    val primaryArgb: Long,
    val secondaryArgb: Long,
    val accentArgb: Long,
    val backgroundArgb: Long
) {
    AURORA(
        displayName = "Aurora",
        primaryArgb = 0xFF2AF598L,
        secondaryArgb = 0xFF009EFDL,
        accentArgb = 0xFFA6FFCBL,
        backgroundArgb = 0xFF060B14L
    ),
    NEON(
        displayName = "Neon",
        primaryArgb = 0xFFFF2A85L,
        secondaryArgb = 0xFF00F0FFL,
        accentArgb = 0xFFFFE600L,
        backgroundArgb = 0xFF090612L
    ),
    CYBERPUNK(
        displayName = "Cyberpunk",
        primaryArgb = 0xFFFF006EL,
        secondaryArgb = 0xFF3A86FFL,
        accentArgb = 0xFFFFBE0BL,
        backgroundArgb = 0xFF0A0518L
    ),
    ICE_BLUE(
        displayName = "Ice Blue",
        primaryArgb = 0xFF7DD3FCL,
        secondaryArgb = 0xFF38BDF8L,
        accentArgb = 0xFFE0F2FEL,
        backgroundArgb = 0xFF050B16L
    ),
    VIOLET(
        displayName = "Violet",
        primaryArgb = 0xFFC084FCL,
        secondaryArgb = 0xFF7C3AEDL,
        accentArgb = 0xFFF472B6L,
        backgroundArgb = 0xFF090516L
    ),
    EMBER(
        displayName = "Ember",
        primaryArgb = 0xFFFF5E3AL,
        secondaryArgb = 0xFFFFB703L,
        accentArgb = 0xFFFFD166L,
        backgroundArgb = 0xFF120706L
    ),
    EMERALD(
        displayName = "Emerald",
        primaryArgb = 0xFF10B981L,
        secondaryArgb = 0xFF34D399L,
        accentArgb = 0xFFA7F3D0L,
        backgroundArgb = 0xFF04100CL
    ),
    MONOCHROME(
        displayName = "Monochrome",
        primaryArgb = 0xFFF1F5F9L,
        secondaryArgb = 0xFF94A3B8L,
        accentArgb = 0xFFFFFFFFL,
        backgroundArgb = 0xFF080A0EL
    ),
    CUSTOM(
        displayName = "Custom",
        primaryArgb = 0xFF38E8FFL,
        secondaryArgb = 0xFFA855F7L,
        accentArgb = 0xFF2AF598L,
        backgroundArgb = 0xFF060A12L
    );

    companion object {
        fun fromName(raw: String?): AuralisColorPalette {
            if (raw.isNullOrBlank()) return AURORA
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: AURORA
        }
    }
}

enum class VisualizationParameterId(
    val label: String,
    val min: Float,
    val max: Float,
    val defaultValue: Float,
    val unitSuffix: String = ""
) {
    SPEED("Speed", 0.2f, 2.5f, 1.0f, "x"),
    SENSITIVITY("Reactivity", 0.3f, 2.5f, 1.0f, "x"),
    DENSITY("Density", 0.25f, 2.0f, 1.0f, "x"),
    INTENSITY("Intensity", 0.3f, 2.0f, 1.0f, "x"),
    SCALE("Scale", 0.5f, 1.8f, 1.0f, "x"),
    SMOOTHING("Smoothing", 0.0f, 0.95f, 0.45f, ""),
    ROTATION("Rotation", -1.5f, 1.5f, 0.35f, ""),
    THICKNESS("Line Thickness", 0.5f, 2.5f, 1.0f, "x"),
    GLOW("Glow / Bloom", 0.0f, 1.5f, 0.75f, "x"),
    TRAIL_DECAY("Trail Persistence", 0.0f, 0.96f, 0.65f, ""),
    MIRROR_SYMMETRY("Symmetry", 0.0f, 1.0f, 0.5f, ""),
    DEPTH_PERSPECTIVE("3D Depth", 0.2f, 2.0f, 1.0f, "x"),
    COLOR_CYCLE_SPEED("Color Cycle", 0.0f, 2.0f, 0.4f, "x"),
    PARTICLE_COUNT("Particle Count", 0.25f, 2.0f, 1.0f, "x"),
    FREQUENCY_FOCUS("Freq Focus", 0.0f, 1.0f, 0.5f, "")
}

data class VisualizationConfig(
    val palette: AuralisColorPalette = AuralisColorPalette.AURORA,
    val customPrimaryArgb: Long = AuralisColorPalette.CUSTOM.primaryArgb,
    val customSecondaryArgb: Long = AuralisColorPalette.CUSTOM.secondaryArgb,
    val customAccentArgb: Long = AuralisColorPalette.CUSTOM.accentArgb,
    val speed: Float = VisualizationParameterId.SPEED.defaultValue,
    val sensitivity: Float = VisualizationParameterId.SENSITIVITY.defaultValue,
    val density: Float = VisualizationParameterId.DENSITY.defaultValue,
    val intensity: Float = VisualizationParameterId.INTENSITY.defaultValue,
    val scale: Float = VisualizationParameterId.SCALE.defaultValue,
    val smoothing: Float = VisualizationParameterId.SMOOTHING.defaultValue,
    val rotation: Float = VisualizationParameterId.ROTATION.defaultValue,
    val thickness: Float = VisualizationParameterId.THICKNESS.defaultValue,
    val glow: Float = VisualizationParameterId.GLOW.defaultValue,
    val trailDecay: Float = VisualizationParameterId.TRAIL_DECAY.defaultValue,
    val mirrorSymmetry: Float = VisualizationParameterId.MIRROR_SYMMETRY.defaultValue,
    val depthPerspective: Float = VisualizationParameterId.DEPTH_PERSPECTIVE.defaultValue,
    val colorCycleSpeed: Float = VisualizationParameterId.COLOR_CYCLE_SPEED.defaultValue,
    val particleCount: Float = VisualizationParameterId.PARTICLE_COUNT.defaultValue,
    val frequencyFocus: Float = VisualizationParameterId.FREQUENCY_FOCUS.defaultValue
) {
    fun effectivePrimaryArgb(): Long =
        if (palette == AuralisColorPalette.CUSTOM) ensureOpaqueArgb(customPrimaryArgb) else palette.primaryArgb

    fun effectiveSecondaryArgb(): Long =
        if (palette == AuralisColorPalette.CUSTOM) ensureOpaqueArgb(customSecondaryArgb) else palette.secondaryArgb

    fun effectiveAccentArgb(): Long =
        if (palette == AuralisColorPalette.CUSTOM) ensureOpaqueArgb(customAccentArgb) else palette.accentArgb

    fun effectiveBackgroundArgb(): Long = palette.backgroundArgb

    fun getParameter(id: VisualizationParameterId): Float = when (id) {
        VisualizationParameterId.SPEED -> speed
        VisualizationParameterId.SENSITIVITY -> sensitivity
        VisualizationParameterId.DENSITY -> density
        VisualizationParameterId.INTENSITY -> intensity
        VisualizationParameterId.SCALE -> scale
        VisualizationParameterId.SMOOTHING -> smoothing
        VisualizationParameterId.ROTATION -> rotation
        VisualizationParameterId.THICKNESS -> thickness
        VisualizationParameterId.GLOW -> glow
        VisualizationParameterId.TRAIL_DECAY -> trailDecay
        VisualizationParameterId.MIRROR_SYMMETRY -> mirrorSymmetry
        VisualizationParameterId.DEPTH_PERSPECTIVE -> depthPerspective
        VisualizationParameterId.COLOR_CYCLE_SPEED -> colorCycleSpeed
        VisualizationParameterId.PARTICLE_COUNT -> particleCount
        VisualizationParameterId.FREQUENCY_FOCUS -> frequencyFocus
    }

    fun withParameter(id: VisualizationParameterId, value: Float): VisualizationConfig {
        val clean = if (value.isFinite()) value.coerceIn(id.min, id.max) else id.defaultValue
        return when (id) {
            VisualizationParameterId.SPEED -> copy(speed = clean)
            VisualizationParameterId.SENSITIVITY -> copy(sensitivity = clean)
            VisualizationParameterId.DENSITY -> copy(density = clean)
            VisualizationParameterId.INTENSITY -> copy(intensity = clean)
            VisualizationParameterId.SCALE -> copy(scale = clean)
            VisualizationParameterId.SMOOTHING -> copy(smoothing = clean)
            VisualizationParameterId.ROTATION -> copy(rotation = clean)
            VisualizationParameterId.THICKNESS -> copy(thickness = clean)
            VisualizationParameterId.GLOW -> copy(glow = clean)
            VisualizationParameterId.TRAIL_DECAY -> copy(trailDecay = clean)
            VisualizationParameterId.MIRROR_SYMMETRY -> copy(mirrorSymmetry = clean)
            VisualizationParameterId.DEPTH_PERSPECTIVE -> copy(depthPerspective = clean)
            VisualizationParameterId.COLOR_CYCLE_SPEED -> copy(colorCycleSpeed = clean)
            VisualizationParameterId.PARTICLE_COUNT -> copy(particleCount = clean)
            VisualizationParameterId.FREQUENCY_FOCUS -> copy(frequencyFocus = clean)
        }
    }

    fun sanitized(): VisualizationConfig {
        fun clean(v: Float, id: VisualizationParameterId): Float =
            if (v.isFinite()) v.coerceIn(id.min, id.max) else id.defaultValue
        return copy(
            customPrimaryArgb = ensureOpaqueArgb(customPrimaryArgb),
            customSecondaryArgb = ensureOpaqueArgb(customSecondaryArgb),
            customAccentArgb = ensureOpaqueArgb(customAccentArgb),
            speed = clean(speed, VisualizationParameterId.SPEED),
            sensitivity = clean(sensitivity, VisualizationParameterId.SENSITIVITY),
            density = clean(density, VisualizationParameterId.DENSITY),
            intensity = clean(intensity, VisualizationParameterId.INTENSITY),
            scale = clean(scale, VisualizationParameterId.SCALE),
            smoothing = clean(smoothing, VisualizationParameterId.SMOOTHING),
            rotation = clean(rotation, VisualizationParameterId.ROTATION),
            thickness = clean(thickness, VisualizationParameterId.THICKNESS),
            glow = clean(glow, VisualizationParameterId.GLOW),
            trailDecay = clean(trailDecay, VisualizationParameterId.TRAIL_DECAY),
            mirrorSymmetry = clean(mirrorSymmetry, VisualizationParameterId.MIRROR_SYMMETRY),
            depthPerspective = clean(depthPerspective, VisualizationParameterId.DEPTH_PERSPECTIVE),
            colorCycleSpeed = clean(colorCycleSpeed, VisualizationParameterId.COLOR_CYCLE_SPEED),
            particleCount = clean(particleCount, VisualizationParameterId.PARTICLE_COUNT),
            frequencyFocus = clean(frequencyFocus, VisualizationParameterId.FREQUENCY_FOCUS)
        )
    }

    fun serializeCompact(): String {
        val s = sanitized()
        return listOf(
            "pal=${s.palette.name}",
            "cp=${s.customPrimaryArgb}",
            "cs=${s.customSecondaryArgb}",
            "ca=${s.customAccentArgb}",
            "spd=${s.speed}",
            "sen=${s.sensitivity}",
            "den=${s.density}",
            "int=${s.intensity}",
            "scl=${s.scale}",
            "smt=${s.smoothing}",
            "rot=${s.rotation}",
            "thk=${s.thickness}",
            "glw=${s.glow}",
            "trl=${s.trailDecay}",
            "sym=${s.mirrorSymmetry}",
            "dep=${s.depthPerspective}",
            "cyc=${s.colorCycleSpeed}",
            "ptc=${s.particleCount}",
            "foc=${s.frequencyFocus}"
        ).joinToString(";")
    }

    companion object {
        private fun ensureOpaqueArgb(argb: Long): Long = (argb and 0x00FFFFFFL) or 0xFF000000L

        fun deserializeCompact(raw: String?): VisualizationConfig? {
            if (raw.isNullOrBlank()) return null
            val map = HashMap<String, String>(20)
            for (part in raw.split(';')) {
                val eq = part.indexOf('=')
                if (eq > 0 && eq < part.lastIndex) {
                    map[part.substring(0, eq).trim()] = part.substring(eq + 1).trim()
                }
            }
            if (map.isEmpty()) return null
            val def = VisualizationConfig()
            fun f(k: String, d: Float): Float = map[k]?.toFloatOrNull() ?: d
            return VisualizationConfig(
                palette = AuralisColorPalette.fromName(map["pal"]),
                customPrimaryArgb = map["cp"]?.toLongOrNull() ?: def.customPrimaryArgb,
                customSecondaryArgb = map["cs"]?.toLongOrNull() ?: def.customSecondaryArgb,
                customAccentArgb = map["ca"]?.toLongOrNull() ?: def.customAccentArgb,
                speed = f("spd", def.speed),
                sensitivity = f("sen", def.sensitivity),
                density = f("den", def.density),
                intensity = f("int", def.intensity),
                scale = f("scl", def.scale),
                smoothing = f("smt", def.smoothing),
                rotation = f("rot", def.rotation),
                thickness = f("thk", def.thickness),
                glow = f("glw", def.glow),
                trailDecay = f("trl", def.trailDecay),
                mirrorSymmetry = f("sym", def.mirrorSymmetry),
                depthPerspective = f("dep", def.depthPerspective),
                colorCycleSpeed = f("cyc", def.colorCycleSpeed),
                particleCount = f("ptc", def.particleCount),
                frequencyFocus = f("foc", def.frequencyFocus)
            ).sanitized()
        }
    }
}

data class VisualizationDescriptor(
    val id: String,
    val name: String,
    val category: VisualizationCategory,
    val description: String,
    val renderTech: VisualizationRenderTech,
    val supportedParameters: Set<VisualizationParameterId>,
    val defaultConfig: VisualizationConfig = VisualizationConfig(),
    val isBuiltInOscilloscope: Boolean = false
)

data class VisualPreset(
    val id: String,
    val name: String,
    val visualizationId: String,
    val config: VisualizationConfig,
    val isBuiltIn: Boolean = false,
    val createdAtEpochMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L
)

sealed class VisualPresetValidationResult {
    data class Valid(val preset: VisualPreset) : VisualPresetValidationResult()
    data class Invalid(val error: String) : VisualPresetValidationResult()
}

/**
 * Pure-Kotlin versioned JSON serializer/validator for Auralis Visual Presets.
 * Avoids `org.json` so unit tests run directly on JVM without Android stubs, and enforces strict
 * schema validation, parameter sanitization, and rejection of executable or malformed inputs.
 */
object VisualPresetJsonCodec {
    const val SCHEMA_VERSION = 1
    private const val FORMAT_TAG = "auralis-visual-preset"

    fun toJson(preset: VisualPreset): String {
        val c = preset.config.sanitized()
        val sb = StringBuilder(512)
        sb.append("{\n")
        sb.append("  \"format\": \"").append(FORMAT_TAG).append("\",\n")
        sb.append("  \"schemaVersion\": ").append(SCHEMA_VERSION).append(",\n")
        sb.append("  \"id\": \"").append(escapeJson(preset.id)).append("\",\n")
        sb.append("  \"name\": \"").append(escapeJson(preset.name)).append("\",\n")
        sb.append("  \"visualizationId\": \"").append(escapeJson(preset.visualizationId)).append("\",\n")
        sb.append("  \"palette\": \"").append(c.palette.name).append("\",\n")
        sb.append("  \"customColors\": {\n")
        sb.append("    \"primary\": \"").append(argbToHex(c.customPrimaryArgb)).append("\",\n")
        sb.append("    \"secondary\": \"").append(argbToHex(c.customSecondaryArgb)).append("\",\n")
        sb.append("    \"accent\": \"").append(argbToHex(c.customAccentArgb)).append("\"\n")
        sb.append("  },\n")
        sb.append("  \"parameters\": {\n")
        sb.append("    \"speed\": ").append(fmt(c.speed)).append(",\n")
        sb.append("    \"sensitivity\": ").append(fmt(c.sensitivity)).append(",\n")
        sb.append("    \"density\": ").append(fmt(c.density)).append(",\n")
        sb.append("    \"intensity\": ").append(fmt(c.intensity)).append(",\n")
        sb.append("    \"scale\": ").append(fmt(c.scale)).append(",\n")
        sb.append("    \"smoothing\": ").append(fmt(c.smoothing)).append(",\n")
        sb.append("    \"rotation\": ").append(fmt(c.rotation)).append(",\n")
        sb.append("    \"thickness\": ").append(fmt(c.thickness)).append(",\n")
        sb.append("    \"glow\": ").append(fmt(c.glow)).append(",\n")
        sb.append("    \"trailDecay\": ").append(fmt(c.trailDecay)).append(",\n")
        sb.append("    \"mirrorSymmetry\": ").append(fmt(c.mirrorSymmetry)).append(",\n")
        sb.append("    \"depthPerspective\": ").append(fmt(c.depthPerspective)).append(",\n")
        sb.append("    \"colorCycleSpeed\": ").append(fmt(c.colorCycleSpeed)).append(",\n")
        sb.append("    \"particleCount\": ").append(fmt(c.particleCount)).append(",\n")
        sb.append("    \"frequencyFocus\": ").append(fmt(c.frequencyFocus)).append("\n")
        sb.append("  }\n")
        sb.append("}")
        return sb.toString()
    }

    fun fromJson(
        rawJson: String,
        isKnownVisualizationId: (String) -> Boolean
    ): VisualPresetValidationResult {
        if (rawJson.isBlank()) {
            return VisualPresetValidationResult.Invalid("Preset JSON is empty.")
        }
        val root = try {
            parseJsonObject(rawJson)
        } catch (ex: IllegalArgumentException) {
            return VisualPresetValidationResult.Invalid("Malformed JSON: ${ex.message}")
        }

        val format = root["format"] as? String
        if (format != null && !format.equals(FORMAT_TAG, ignoreCase = true)) {
            return VisualPresetValidationResult.Invalid("Unsupported preset format '$format'.")
        }

        val versionNum = (root["schemaVersion"] as? Number)?.toInt()
            ?: return VisualPresetValidationResult.Invalid("Missing or invalid numeric 'schemaVersion'.")
        if (versionNum != SCHEMA_VERSION) {
            return VisualPresetValidationResult.Invalid("Unsupported preset schemaVersion $versionNum.")
        }

        val name = (root["name"] as? String)?.trim().orEmpty()
        if (name.isBlank() || name.length > 80) {
            return VisualPresetValidationResult.Invalid("Preset 'name' must be 1..80 characters.")
        }

        val visId = (root["visualizationId"] as? String)?.trim().orEmpty()
        if (visId.isBlank() || !isKnownVisualizationId(visId)) {
            return VisualPresetValidationResult.Invalid("Unknown visualizationId '$visId'.")
        }

        val paletteRaw = root["palette"] as? String
        val palette = AuralisColorPalette.fromName(paletteRaw)

        val customColors = (root["customColors"] as? Map<*, *>) ?: emptyMap<String, Any?>()
        val def = VisualizationConfig()
        val cp = parseHexArgb(customColors["primary"] as? String) ?: def.customPrimaryArgb
        val cs = parseHexArgb(customColors["secondary"] as? String) ?: def.customSecondaryArgb
        val ca = parseHexArgb(customColors["accent"] as? String) ?: def.customAccentArgb

        val params = (root["parameters"] as? Map<*, *>)
            ?: return VisualPresetValidationResult.Invalid("Missing 'parameters' object.")

        fun paramFloat(key: String, id: VisualizationParameterId): Float {
            val rawVal = params[key] ?: return id.defaultValue
            val num = (rawVal as? Number)?.toFloat()
                ?: throw IllegalArgumentException("Parameter '$key' must be numeric")
            if (!num.isFinite()) throw IllegalArgumentException("Parameter '$key' must be finite")
            return num.coerceIn(id.min, id.max)
        }

        val config = try {
            VisualizationConfig(
                palette = palette,
                customPrimaryArgb = cp,
                customSecondaryArgb = cs,
                customAccentArgb = ca,
                speed = paramFloat("speed", VisualizationParameterId.SPEED),
                sensitivity = paramFloat("sensitivity", VisualizationParameterId.SENSITIVITY),
                density = paramFloat("density", VisualizationParameterId.DENSITY),
                intensity = paramFloat("intensity", VisualizationParameterId.INTENSITY),
                scale = paramFloat("scale", VisualizationParameterId.SCALE),
                smoothing = paramFloat("smoothing", VisualizationParameterId.SMOOTHING),
                rotation = paramFloat("rotation", VisualizationParameterId.ROTATION),
                thickness = paramFloat("thickness", VisualizationParameterId.THICKNESS),
                glow = paramFloat("glow", VisualizationParameterId.GLOW),
                trailDecay = paramFloat("trailDecay", VisualizationParameterId.TRAIL_DECAY),
                mirrorSymmetry = paramFloat("mirrorSymmetry", VisualizationParameterId.MIRROR_SYMMETRY),
                depthPerspective = paramFloat("depthPerspective", VisualizationParameterId.DEPTH_PERSPECTIVE),
                colorCycleSpeed = paramFloat("colorCycleSpeed", VisualizationParameterId.COLOR_CYCLE_SPEED),
                particleCount = paramFloat("particleCount", VisualizationParameterId.PARTICLE_COUNT),
                frequencyFocus = paramFloat("frequencyFocus", VisualizationParameterId.FREQUENCY_FOCUS)
            ).sanitized()
        } catch (ex: IllegalArgumentException) {
            return VisualPresetValidationResult.Invalid(ex.message ?: "Invalid parameter value.")
        }

        val id = (root["id"] as? String)?.trim()?.takeIf { it.isNotBlank() } ?: ""
        return VisualPresetValidationResult.Valid(
            VisualPreset(
                id = id,
                name = name,
                visualizationId = visId,
                config = config,
                isBuiltIn = false
            )
        )
    }

    private fun fmt(v: Float): String {
        val rounded = (v * 1000f).roundToInt() / 1000f
        return rounded.toString()
    }

    private fun argbToHex(argb: Long): String {
        val rgb = (argb and 0xFFFFFFL).toString(16).uppercase().padStart(6, '0')
        return "#$rgb"
    }

    private fun parseHexArgb(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val clean = raw.trim().removePrefix("#").removePrefix("0x").removePrefix("0X")
        if (clean.length != 6 && clean.length != 8) return null
        val parsed = clean.toLongOrNull(16) ?: return null
        return if (clean.length == 6) parsed or 0xFF000000L else (parsed and 0x00FFFFFFL) or 0xFF000000L
    }

    private fun escapeJson(value: String): String {
        val sb = StringBuilder(value.length + 8)
        for (ch in value) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (ch.code < 0x20) {
                    sb.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    sb.append(ch)
                }
            }
        }
        return sb.toString()
    }

    private fun parseJsonObject(input: String): Map<String, Any?> {
        val parser = JsonReader(input)
        val obj = parser.readObject()
        parser.skipWhitespace()
        if (!parser.isAtEnd()) throw IllegalArgumentException("Unexpected trailing characters")
        return obj
    }

    private class JsonReader(private val src: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos >= src.length

        fun skipWhitespace() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        fun readValue(): Any? {
            skipWhitespace()
            if (isAtEnd()) throw IllegalArgumentException("Unexpected end of JSON")
            return when (val c = src[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't', 'f' -> readBoolean()
                'n' -> readNull()
                '-', in '0'..'9' -> readNumber()
                else -> throw IllegalArgumentException("Unexpected token '$c' at $pos")
            }
        }

        fun readObject(): Map<String, Any?> {
            skipWhitespace()
            if (isAtEnd() || src[pos] != '{') throw IllegalArgumentException("Expected '{' at $pos")
            pos++
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (!isAtEnd() && src[pos] == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                val key = readString()
                skipWhitespace()
                if (isAtEnd() || src[pos] != ':') throw IllegalArgumentException("Expected ':' after key at $pos")
                pos++
                val value = readValue()
                map[key] = value
                skipWhitespace()
                if (isAtEnd()) throw IllegalArgumentException("Unterminated JSON object")
                when (src[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at $pos")
                }
            }
        }

        private fun readArray(): List<Any?> {
            pos++ // skip '['
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (!isAtEnd() && src[pos] == ']') {
                pos++
                return list
            }
            while (true) {
                list.add(readValue())
                skipWhitespace()
                if (isAtEnd()) throw IllegalArgumentException("Unterminated JSON array")
                when (src[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at $pos")
                }
            }
        }

        private fun readString(): String {
            if (isAtEnd() || src[pos] != '"') throw IllegalArgumentException("Expected '\"' at $pos")
            pos++
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) throw IllegalArgumentException("Invalid unicode escape")
                                val hex = src.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16)
                                    ?: throw IllegalArgumentException("Invalid unicode escape '$hex'")
                                sb.append(code.toChar())
                                pos += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated string")
        }

        private fun readNumber(): Double {
            val start = pos
            while (pos < src.length && src[pos] in "0123456789+-.eE") {
                pos++
            }
            val token = src.substring(start, pos)
            val num = token.toDoubleOrNull() ?: throw IllegalArgumentException("Invalid number '$token'")
            if (!num.isFinite()) throw IllegalArgumentException("Non-finite number '$token'")
            return num
        }

        private fun readBoolean(): Boolean {
            return if (src.startsWith("true", pos)) {
                pos += 4
                true
            } else if (src.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                throw IllegalArgumentException("Invalid boolean at $pos")
            }
        }

        private fun readNull(): Any? {
            if (src.startsWith("null", pos)) {
                pos += 4
                return null
            }
            throw IllegalArgumentException("Invalid literal at $pos")
        }
    }
}
