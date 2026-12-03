package com.auralis.audio.visualization

import com.auralis.audio.domain.model.MilkDropCompatibilityStatus
import kotlin.math.roundToInt

data class ExtractedMilkDropEntry(
    val fileName: String,
    val fallbackName: String,
    val rawMilk: String,
    val fromContainer: Boolean
)

data class MilkDropShaderCompositeHints(
    val hasMirrorX: Boolean = false,
    val hasEdgeGlow: Boolean = false,
    val edgeGain: Float = 1.0f,
    val hasKaleidoscope: Boolean = false,
    val kaleidoscopeFins: Int = 0,
    val desaturateAmount: Float = 0.0f,
    val outputMultiplier: Float = 1.0f,
    val outputBias: Float = 0.0f,
    val swizzleBgr: Boolean = false
)

enum class MilkDropTextureFilter {
    POINT,
    LINEAR
}

enum class MilkDropTextureWrap {
    WRAP,
    CLAMP
}

enum class MilkDropSamplerCategory {
    MAIN_FEEDBACK,
    BLUR_PYRAMID,
    NOISE_2D,
    NOISE_3D_VOLUME,
    EXTERNAL_TEXTURE
}

data class MilkDropSamplerRef(
    val samplerSymbol: String,
    val rawName: String,
    val resolvedName: String,
    val prefix: String?,
    val filter: MilkDropTextureFilter,
    val wrap: MilkDropTextureWrap,
    val category: MilkDropSamplerCategory,
    val hasExplicitSamplingPrefix: Boolean
)

object MilkDropCollectionSplitter {
    private val beginRegex = Regex("""^=+\s*BEGIN\s+PRESET:\s*(.+?)\s*=+$""", RegexOption.IGNORE_CASE)
    private val endRegex = Regex("""^=+\s*END\s+PRESET:\s*(.+?)\s*=+$""", RegexOption.IGNORE_CASE)

    /**
     * Splits a multi-preset `.txt` container into distinct `.milk` preset definitions
     * delimited by `===== BEGIN PRESET: <filename> =====` / `===== END PRESET: <filename> =====`
     * while preserving every preset's original text, equations, and shaders verbatim.
     */
    fun split(rawContent: String, sourceFileName: String = "preset.milk"): List<ExtractedMilkDropEntry> {
        val normalizedContent = rawContent.removePrefix("\uFEFF")
        if (normalizedContent.isBlank()) return emptyList()

        val extracted = mutableListOf<ExtractedMilkDropEntry>()
        var currentFileName: String? = null
        val buffer = mutableListOf<String>()
        var sawMarker = false

        for (line in normalizedContent.lineSequence()) {
            val trimmed = line.trim()
            val beginMatch = beginRegex.matchEntire(trimmed)
            if (beginMatch != null) {
                sawMarker = true
                if (currentFileName != null && buffer.any { it.isNotBlank() }) {
                    val body = buffer.joinToString("\n").trim()
                    extracted.add(
                        ExtractedMilkDropEntry(
                            fileName = currentFileName,
                            fallbackName = currentFileName.removeSuffix(".milk").ifBlank { "Imported Preset" },
                            rawMilk = body,
                            fromContainer = true
                        )
                    )
                }
                currentFileName = beginMatch.groupValues[1].trim().ifBlank { "Imported.milk" }
                buffer.clear()
                continue
            }

            val endMatch = endRegex.matchEntire(trimmed)
            if (endMatch != null && currentFileName != null) {
                val body = buffer.joinToString("\n").trim()
                if (body.isNotEmpty()) {
                    extracted.add(
                        ExtractedMilkDropEntry(
                            fileName = currentFileName,
                            fallbackName = currentFileName.removeSuffix(".milk").ifBlank { "Imported Preset" },
                            rawMilk = body,
                            fromContainer = true
                        )
                    )
                }
                currentFileName = null
                buffer.clear()
                continue
            }

            if (currentFileName != null) {
                buffer.add(line)
            }
        }

        if (currentFileName != null && buffer.any { it.isNotBlank() }) {
            val body = buffer.joinToString("\n").trim()
            extracted.add(
                ExtractedMilkDropEntry(
                    fileName = currentFileName,
                    fallbackName = currentFileName.removeSuffix(".milk").ifBlank { "Imported Preset" },
                    rawMilk = body,
                    fromContainer = true
                )
            )
        }

        if (sawMarker) return extracted

        val fallback = sourceFileName
            .substringBeforeLast('.')
            .ifBlank { "Imported Preset" }
        return listOf(
            ExtractedMilkDropEntry(
                fileName = sourceFileName,
                fallbackName = fallback,
                rawMilk = normalizedContent,
                fromContainer = false
            )
        )
    }
}

data class ParsedCustomWave(
    val index: Int,
    val enabled: Boolean,
    val samples: Int,
    val sep: Int = 0,
    val spectrum: Boolean = false,
    val useDots: Boolean = false,
    val drawThick: Boolean = false,
    val additive: Boolean = false,
    val scaling: Float = 1.0f,
    val smoothing: Float = 0.5f,
    val r: Float,
    val g: Float,
    val b: Float,
    val a: Float,
    val initEquations: List<String> = emptyList(),
    val perFrameEquations: List<String> = emptyList(),
    val perPointEquations: List<String> = emptyList()
)

data class ParsedCustomShape(
    val index: Int,
    val enabled: Boolean,
    val sides: Int,
    val additive: Boolean = false,
    val thickOutline: Boolean = false,
    val textured: Boolean = false,
    val numInst: Int = 1,
    val radius: Float,
    val ang: Float = 0f,
    val texAng: Float = 0f,
    val texZoom: Float = 1.0f,
    val textureRef: String? = null,
    val x: Float,
    val y: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val a: Float,
    val r2: Float = 0f,
    val g2: Float = 0f,
    val b2: Float = 0f,
    val a2: Float = 0f,
    val borderR: Float = 1f,
    val borderG: Float = 1f,
    val borderB: Float = 1f,
    val borderA: Float = 0f,
    val initEquations: List<String> = emptyList(),
    val perFrameEquations: List<String> = emptyList()
)

data class ParsedMilkDropPreset(
    val name: String,
    val author: String,
    val decay: Float = 0.98f,
    val gammaAdj: Float = 1.0f,
    val waveAlpha: Float = 0.85f,
    val waveScale: Float = 1.0f,
    val waveMode: Int = 0,
    val waveDots: Boolean = false,
    val waveThick: Boolean = false,
    val additiveWaves: Boolean = false,
    val modWaveAlphaByVolume: Boolean = false,
    val modWaveAlphaStart: Float = 0.75f,
    val modWaveAlphaEnd: Float = 0.95f,
    val maximizeWaveColor: Boolean = false,
    val waveParam: Float = 0.0f,
    val waveSmoothing: Float = 0.75f,
    val waveR: Float = 0.34f,
    val waveG: Float = 0.80f,
    val waveB: Float = 0.95f,
    val waveX: Float = 0.5f,
    val waveY: Float = 0.5f,
    val warpAnimSpeed: Float = 1.0f,
    val warpScale: Float = 1.33f,
    val zoomExp: Float = 1.0f,
    val zoom: Float = 1.01f,
    val rot: Float = 0.0f,
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    val dx: Float = 0.0f,
    val dy: Float = 0.0f,
    val warp: Float = 0.01f,
    val sx: Float = 1.0f,
    val sy: Float = 1.0f,
    val texWrap: Boolean = true,
    val darkenCenter: Boolean = false,
    val brighten: Boolean = false,
    val darken: Boolean = false,
    val invert: Boolean = false,
    val solarize: Boolean = false,
    val videoEchoAlpha: Float = 0.0f,
    val videoEchoZoom: Float = 1.0f,
    val videoEchoOrientation: Int = 0,
    val motionVectorsX: Float = 12.0f,
    val motionVectorsY: Float = 9.0f,
    val mvDx: Float = 0.0f,
    val mvDy: Float = 0.0f,
    val mvL: Float = 0.9f,
    val mvR: Float = 1.0f,
    val mvG: Float = 1.0f,
    val mvB: Float = 1.0f,
    val motionVectorsAlpha: Float = 0.0f,
    val obSize: Float = 0.01f,
    val obR: Float = 0.0f,
    val obG: Float = 0.0f,
    val obB: Float = 0.0f,
    val outerBorderAlpha: Float = 0.0f,
    val ibSize: Float = 0.01f,
    val ibR: Float = 0.25f,
    val ibG: Float = 0.25f,
    val ibB: Float = 0.25f,
    val innerBorderAlpha: Float = 0.0f,
    val initEquations: List<String> = emptyList(),
    val perFrameEquations: List<String> = emptyList(),
    val perPixelEquations: List<String> = emptyList(),
    val warpShaderLines: List<String> = emptyList(),
    val compShaderLines: List<String> = emptyList(),
    val customWaves: List<ParsedCustomWave> = emptyList(),
    val customShapes: List<ParsedCustomShape> = emptyList(),
    val hasHlslShaders: Boolean = false,
    val hasPerPixelEquations: Boolean = false,
    val shaderHints: MilkDropShaderCompositeHints = MilkDropShaderCompositeHints(),
    val samplerRefs: List<MilkDropSamplerRef> = emptyList(),
    val externalTextureRefs: List<String> = emptyList(),
    val missingTextureRefs: List<String> = emptyList(),
    val supportedFeatures: List<String> = emptyList(),
    val partialFeatures: List<String> = emptyList(),
    val unsupportedFeatures: List<String> = emptyList(),
    val compatibility: MilkDropCompatibilityStatus = MilkDropCompatibilityStatus.FULL_MILKDROP_CORE,
    val compatibilityNote: String = "Core .milk parameters & per-frame equations active"
)

object MilkDropPresetParser {

    val BUNDLED_TEXTURE_NAMES: Set<String> = setOf("cells", "clouds")

    private val MAIN_NAMES: Set<String> = setOf("main")
    private val BLUR_NAMES: Set<String> = setOf("blur1", "blur2", "blur3")
    private val NOISE_2D_NAMES: Set<String> = setOf("noise_lq", "noise_lq_lite", "noise_mq", "noise_hq")
    private val NOISE_3D_NAMES: Set<String> = setOf("noisevol_lq", "noisevol_hq")

    private val waveEqRegex = Regex("""^wave_([0-3])_(init|per_frame|per_point)_?(\d+)$""")
    private val shapeEqRegex = Regex("""^shape_([0-3])_(init|per_frame)_?(\d+)$""")
    private val samplerRegex = Regex("""\bsampler_([A-Za-z0-9_]+)""")
    private val blurRegex = Regex("""GetBlur[123]\s*\(""", RegexOption.IGNORE_CASE)
    private val mvAlphaAssignRegex = Regex("""\bmv_a\s*=""")

    /**
     * Parses a MilkDrop sampler suffix (the part after `sampler_`) or full `sampler_*` symbol,
     * stripping `pw_`, `pc_`, `fw_`, `fc_` sampling prefixes case-insensitively and preserving
     * filtering/wrapping modes.
     */
    fun parseSamplerReference(rawToken: String): MilkDropSamplerRef {
        val trimmed = rawToken.trim()
        val withoutSampler = if (trimmed.startsWith("sampler_", ignoreCase = true)) {
            trimmed.substring(8)
        } else {
            trimmed
        }
        val cleaned = withoutSampler.ifEmpty { "main" }
        val lower = cleaned.lowercase()
        val prefix = when {
            lower.startsWith("pw_") && lower.length > 3 -> "pw"
            lower.startsWith("pc_") && lower.length > 3 -> "pc"
            lower.startsWith("fw_") && lower.length > 3 -> "fw"
            lower.startsWith("fc_") && lower.length > 3 -> "fc"
            else -> null
        }
        val resolvedName = if (prefix != null) lower.substring(3) else lower
        val category = when (resolvedName) {
            in MAIN_NAMES -> MilkDropSamplerCategory.MAIN_FEEDBACK
            in BLUR_NAMES -> MilkDropSamplerCategory.BLUR_PYRAMID
            in NOISE_2D_NAMES -> MilkDropSamplerCategory.NOISE_2D
            in NOISE_3D_NAMES -> MilkDropSamplerCategory.NOISE_3D_VOLUME
            else -> MilkDropSamplerCategory.EXTERNAL_TEXTURE
        }
        val filter = when (prefix) {
            "pw", "pc" -> MilkDropTextureFilter.POINT
            "fw", "fc" -> MilkDropTextureFilter.LINEAR
            else -> MilkDropTextureFilter.LINEAR
        }
        val wrap = when (prefix) {
            "pw", "fw" -> MilkDropTextureWrap.WRAP
            "pc", "fc" -> MilkDropTextureWrap.CLAMP
            else -> if (category == MilkDropSamplerCategory.BLUR_PYRAMID) {
                MilkDropTextureWrap.CLAMP
            } else {
                MilkDropTextureWrap.WRAP
            }
        }
        return MilkDropSamplerRef(
            samplerSymbol = "sampler_$cleaned",
            rawName = cleaned,
            resolvedName = resolvedName,
            prefix = prefix,
            filter = filter,
            wrap = wrap,
            category = category,
            hasExplicitSamplingPrefix = prefix != null
        )
    }

    private fun parseFloatFlex(raw: String?, def: Float): Float {
        if (raw == null) return def
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return def
        val parsed = cleaned.toDoubleOrNull() ?: return def
        return if (parsed.isFinite()) parsed.toFloat() else def
    }

    private fun parseIntFlex(raw: String?, def: Int): Int {
        if (raw == null) return def
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return def
        val parsed = cleaned.toDoubleOrNull() ?: return def
        return if (parsed.isFinite()) parsed.roundToInt() else def
    }

    private fun parseBoolFlex(raw: String?, def: Boolean = false): Boolean {
        if (raw == null) return def
        val cleaned = raw.trim().lowercase()
        if (cleaned == "true") return true
        if (cleaned == "false") return false
        val num = cleaned.toDoubleOrNull() ?: return def
        return num.isFinite() && kotlin.math.abs(num) >= 0.5
    }

    fun parse(
        rawContent: String,
        fallbackName: String = "Imported Preset",
        fallbackAuthor: String = "Unknown",
        availableTextureNames: Set<String> = BUNDLED_TEXTURE_NAMES
    ): ParsedMilkDropPreset? {
        val stripped = rawContent.removePrefix("\uFEFF")
        if (stripped.isBlank()) return null

        val lines = stripped.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("//") && !it.startsWith("#") && !it.startsWith(";") }
            .toList()

        val hasHeader = lines.any {
            it.startsWith("[preset", ignoreCase = true) ||
                it.startsWith("MILKDROP_PRESET_VERSION=", ignoreCase = true) ||
                it.startsWith("fDecay=", ignoreCase = true) ||
                it.startsWith("fGammaAdj=", ignoreCase = true) ||
                it.startsWith("zoom=", ignoreCase = true) ||
                it.startsWith("nWaveMode=", ignoreCase = true) ||
                it.startsWith("per_frame_", ignoreCase = true) ||
                it.startsWith("per_pixel_", ignoreCase = true) ||
                it.startsWith("wavecode_", ignoreCase = true) ||
                it.startsWith("shapecode_", ignoreCase = true)
        }
        if (!hasHeader) return null

        val scalars = mutableMapOf<String, String>()
        val initEq = mutableListOf<Pair<Int, String>>()
        val frameEq = mutableListOf<Pair<Int, String>>()
        val pixelEq = mutableListOf<Pair<Int, String>>()
        val warpLines = mutableListOf<Pair<Int, String>>()
        val compLines = mutableListOf<Pair<Int, String>>()

        val waveInitEq = Array(4) { mutableListOf<Pair<Int, String>>() }
        val waveFrameEq = Array(4) { mutableListOf<Pair<Int, String>>() }
        val wavePointEq = Array(4) { mutableListOf<Pair<Int, String>>() }
        val shapeInitEq = Array(4) { mutableListOf<Pair<Int, String>>() }
        val shapeFrameEq = Array(4) { mutableListOf<Pair<Int, String>>() }

        val normalizedAvailableTextures = availableTextureNames.mapTo(HashSet()) { it.lowercase() }
        val samplerRefsByKey = LinkedHashMap<String, MilkDropSamplerRef>()
        val externalTextureRefs = linkedSetOf<String>()
        val missingTextureRefs = linkedSetOf<String>()
        val shaderBuiltinRefs = mutableSetOf<String>()

        for (line in lines) {
            if (line.startsWith("[")) continue
            val eqIdx = line.indexOf('=')
            if (eqIdx <= 0) continue

            val key = line.substring(0, eqIdx).trim()
            val value = line.substring(eqIdx + 1).trim()
            val lower = key.lowercase()

            val waveMatch = waveEqRegex.matchEntire(lower)
            val shapeMatch = shapeEqRegex.matchEntire(lower)

            when {
                lower.startsWith("per_frame_init_") -> {
                    val idx = lower.removePrefix("per_frame_init_").toIntOrNull() ?: initEq.size
                    if (value.isNotEmpty()) initEq.add(idx to value)
                }
                lower.startsWith("per_frame_") -> {
                    val idx = lower.removePrefix("per_frame_").toIntOrNull() ?: frameEq.size
                    if (value.isNotEmpty()) frameEq.add(idx to value)
                }
                lower.startsWith("per_pixel_") -> {
                    val idx = lower.removePrefix("per_pixel_").toIntOrNull() ?: pixelEq.size
                    if (value.isNotEmpty()) pixelEq.add(idx to value)
                }
                lower.startsWith("warp_") -> {
                    val idx = lower.removePrefix("warp_").toIntOrNull() ?: warpLines.size
                    if (value.isNotEmpty()) warpLines.add(idx to value)
                    inspectShaderLine(
                        value = value,
                        availableTextureNames = normalizedAvailableTextures,
                        samplerRefsByKey = samplerRefsByKey,
                        externalTextureRefs = externalTextureRefs,
                        missingTextureRefs = missingTextureRefs,
                        shaderBuiltinRefs = shaderBuiltinRefs
                    )
                }
                lower.startsWith("comp_") -> {
                    val idx = lower.removePrefix("comp_").toIntOrNull() ?: compLines.size
                    if (value.isNotEmpty()) compLines.add(idx to value)
                    inspectShaderLine(
                        value = value,
                        availableTextureNames = normalizedAvailableTextures,
                        samplerRefsByKey = samplerRefsByKey,
                        externalTextureRefs = externalTextureRefs,
                        missingTextureRefs = missingTextureRefs,
                        shaderBuiltinRefs = shaderBuiltinRefs
                    )
                }
                waveMatch != null -> {
                    val wIdx = waveMatch.groupValues[1].toInt()
                    val section = waveMatch.groupValues[2]
                    val lineNum = waveMatch.groupValues[3].toIntOrNull() ?: 0
                    if (value.isNotEmpty()) {
                        when (section) {
                            "init" -> waveInitEq[wIdx].add(lineNum to value)
                            "per_frame" -> waveFrameEq[wIdx].add(lineNum to value)
                            "per_point" -> wavePointEq[wIdx].add(lineNum to value)
                        }
                    }
                }
                shapeMatch != null -> {
                    val sIdx = shapeMatch.groupValues[1].toInt()
                    val section = shapeMatch.groupValues[2]
                    val lineNum = shapeMatch.groupValues[3].toIntOrNull() ?: 0
                    if (value.isNotEmpty()) {
                        when (section) {
                            "init" -> shapeInitEq[sIdx].add(lineNum to value)
                            "per_frame" -> shapeFrameEq[sIdx].add(lineNum to value)
                        }
                    }
                }
                else -> {
                    scalars[lower] = value
                }
            }
        }

        val customWaves = (0..3).mapNotNull { idx ->
            val enabled = parseBoolFlex(scalars["wavecode_${idx}_enabled"], false)
            if (!enabled) return@mapNotNull null
            ParsedCustomWave(
                index = idx,
                enabled = true,
                samples = parseIntFlex(scalars["wavecode_${idx}_samples"], 512).coerceIn(2, 1024),
                sep = parseIntFlex(scalars["wavecode_${idx}_sep"], 0).coerceIn(0, 256),
                spectrum = parseBoolFlex(scalars["wavecode_${idx}_bspectrum"], false),
                useDots = parseBoolFlex(scalars["wavecode_${idx}_busedots"], false),
                drawThick = parseBoolFlex(scalars["wavecode_${idx}_bdrawthick"], false),
                additive = parseBoolFlex(scalars["wavecode_${idx}_badditive"], false),
                scaling = parseFloatFlex(scalars["wavecode_${idx}_scaling"], 1.0f),
                smoothing = parseFloatFlex(scalars["wavecode_${idx}_smoothing"], 0.5f).coerceIn(0f, 0.99f),
                r = parseFloatFlex(scalars["wavecode_${idx}_r"], 1.0f),
                g = parseFloatFlex(scalars["wavecode_${idx}_g"], 1.0f),
                b = parseFloatFlex(scalars["wavecode_${idx}_b"], 1.0f),
                a = parseFloatFlex(scalars["wavecode_${idx}_a"], 1.0f),
                initEquations = waveInitEq[idx].sortedBy { it.first }.map { it.second },
                perFrameEquations = waveFrameEq[idx].sortedBy { it.first }.map { it.second },
                perPointEquations = wavePointEq[idx].sortedBy { it.first }.map { it.second }
            )
        }

        val customShapes = (0..3).mapNotNull { idx ->
            val enabled = parseBoolFlex(scalars["shapecode_${idx}_enabled"], false)
            if (!enabled) return@mapNotNull null
            val rawTexRef = (
                scalars["shapecode_${idx}_texture"]
                    ?: scalars["shapecode_${idx}_image"]
                    ?: scalars["shapecode_${idx}_tex"]
                )?.trim()?.takeIf { it.isNotEmpty() }
            if (rawTexRef != null) {
                inspectShapeTextureRef(
                    rawTextureRef = rawTexRef,
                    availableTextureNames = normalizedAvailableTextures,
                    samplerRefsByKey = samplerRefsByKey,
                    externalTextureRefs = externalTextureRefs,
                    missingTextureRefs = missingTextureRefs,
                    shaderBuiltinRefs = shaderBuiltinRefs
                )
            }
            ParsedCustomShape(
                index = idx,
                enabled = true,
                sides = parseIntFlex(scalars["shapecode_${idx}_sides"], 4).coerceIn(3, 100),
                additive = parseBoolFlex(scalars["shapecode_${idx}_additive"], false),
                thickOutline = parseBoolFlex(scalars["shapecode_${idx}_thickoutline"], false),
                textured = parseBoolFlex(scalars["shapecode_${idx}_textured"], false),
                numInst = parseIntFlex(scalars["shapecode_${idx}_num_inst"], 1).coerceIn(1, 128),
                radius = parseFloatFlex(scalars["shapecode_${idx}_rad"], 0.1f),
                ang = parseFloatFlex(scalars["shapecode_${idx}_ang"], 0f),
                texAng = parseFloatFlex(scalars["shapecode_${idx}_tex_ang"], 0f),
                texZoom = parseFloatFlex(scalars["shapecode_${idx}_tex_zoom"], 1.0f),
                textureRef = rawTexRef,
                x = parseFloatFlex(scalars["shapecode_${idx}_x"], 0.5f),
                y = parseFloatFlex(scalars["shapecode_${idx}_y"], 0.5f),
                r = parseFloatFlex(scalars["shapecode_${idx}_r"], 1.0f),
                g = parseFloatFlex(scalars["shapecode_${idx}_g"], 0.0f),
                b = parseFloatFlex(scalars["shapecode_${idx}_b"], 0.0f),
                a = parseFloatFlex(scalars["shapecode_${idx}_a"], 1.0f),
                r2 = parseFloatFlex(scalars["shapecode_${idx}_r2"], 0f),
                g2 = parseFloatFlex(scalars["shapecode_${idx}_g2"], 1.0f),
                b2 = parseFloatFlex(scalars["shapecode_${idx}_b2"], 0f),
                a2 = parseFloatFlex(scalars["shapecode_${idx}_a2"], 0f),
                borderR = parseFloatFlex(scalars["shapecode_${idx}_border_r"], 1f),
                borderG = parseFloatFlex(scalars["shapecode_${idx}_border_g"], 1f),
                borderB = parseFloatFlex(scalars["shapecode_${idx}_border_b"], 1f),
                borderA = parseFloatFlex(scalars["shapecode_${idx}_border_a"], 0.1f),
                initEquations = shapeInitEq[idx].sortedBy { it.first }.map { it.second },
                perFrameEquations = shapeFrameEq[idx].sortedBy { it.first }.map { it.second }
            )
        }

        val sortedInit = initEq.sortedBy { it.first }.map { it.second }
        val sortedFrame = frameEq.sortedBy { it.first }.map { it.second }
        val sortedPixel = pixelEq.sortedBy { it.first }.map { it.second }
        val sortedWarp = warpLines.sortedBy { it.first }.map { it.second }
        val sortedComp = compLines.sortedBy { it.first }.map { it.second }

        val waveMode = parseIntFlex(scalars["nwavemode"], 0).coerceIn(0, 7)
        val waveDots = parseBoolFlex(scalars["bwavedots"], false)
        val waveThick = parseBoolFlex(scalars["bwavethick"], false)
        val additiveWaves = parseBoolFlex(scalars["badditivewaves"], false)
        val modWaveAlphaByVolume = parseBoolFlex(scalars["bmodwavealphabyvolume"], false)
        val maximizeWaveColor = parseBoolFlex(scalars["bmaximizewavecolor"], false)
        val texWrap = parseBoolFlex(scalars["btexwrap"], true)
        val darkenCenter = parseBoolFlex(scalars["bdarkencenter"], false)
        val brighten = parseBoolFlex(scalars["bbrighten"], false)
        val darken = parseBoolFlex(scalars["bdarken"], false)
        val invert = parseBoolFlex(scalars["binvert"], false)
        val solarize = parseBoolFlex(scalars["bsolarize"], false)

        val videoEchoAlpha = parseFloatFlex(scalars["fvideoechoalpha"], 0f)
        val videoEchoZoom = parseFloatFlex(scalars["fvideoechozoom"], 1f)
        val videoEchoOrientation = parseIntFlex(scalars["nvideoechoorientation"], 0).coerceIn(0, 3)

        val motionVectorsX = parseFloatFlex(scalars["nmotionvectorsx"], 12f)
        val motionVectorsY = parseFloatFlex(scalars["nmotionvectorsy"], 9f)
        val mvDx = parseFloatFlex(scalars["mv_dx"], 0f)
        val mvDy = parseFloatFlex(scalars["mv_dy"], 0f)
        val mvL = parseFloatFlex(scalars["mv_l"], 0.9f)
        val mvR = parseFloatFlex(scalars["mv_r"], 1f)
        val mvG = parseFloatFlex(scalars["mv_g"], 1f)
        val mvB = parseFloatFlex(scalars["mv_b"], 1f)
        val mvAlpha = parseFloatFlex(scalars["mv_a"], 0f)

        val obSize = parseFloatFlex(scalars["ob_size"], 0.01f)
        val obR = parseFloatFlex(scalars["ob_r"], 0f)
        val obG = parseFloatFlex(scalars["ob_g"], 0f)
        val obB = parseFloatFlex(scalars["ob_b"], 0f)
        val obAlpha = parseFloatFlex(scalars["ob_a"], 0f)

        val ibSize = parseFloatFlex(scalars["ib_size"], 0.01f)
        val ibR = parseFloatFlex(scalars["ib_r"], 0.25f)
        val ibG = parseFloatFlex(scalars["ib_g"], 0.25f)
        val ibB = parseFloatFlex(scalars["ib_b"], 0.25f)
        val ibAlpha = parseFloatFlex(scalars["ib_a"], 0f)

        val usesMotionVectors = mvAlpha > 0.001f || sortedFrame.any { mvAlphaAssignRegex.containsMatchIn(it.lowercase()) }
        val hasCustomWaveEq = customWaves.any {
            it.initEquations.isNotEmpty() || it.perFrameEquations.isNotEmpty() || it.perPointEquations.isNotEmpty()
        }
        val hasCustomShapeEq = customShapes.any {
            it.initEquations.isNotEmpty() || it.perFrameEquations.isNotEmpty()
        }

        val shaderHints = extractShaderHints(sortedWarp, sortedComp)

        val supportedFeatures = mutableListOf("Core warp/zoom/rot/decay feedback & single-pass color grading")
        if (sortedFrame.isNotEmpty() || sortedInit.isNotEmpty()) {
            supportedFeatures.add("Per-frame EEL equations (${sortedFrame.size} frame, ${sortedInit.size} init)")
        }
        if (sortedPixel.isNotEmpty()) {
            supportedFeatures.add("Per-pixel EEL equations (${sortedPixel.size} lines) on deformed warp mesh")
        }
        supportedFeatures.add(
            buildString {
                append("Main waveform (mode $waveMode")
                if (waveDots) append(", dots")
                if (waveThick) append(", thick")
                if (additiveWaves) append(", additive")
                append(')')
            }
        )
        if (customWaves.isNotEmpty()) {
            supportedFeatures.add(
                "Custom waves (${customWaves.size} active${if (hasCustomWaveEq) " with init/per-frame/per-point EEL" else ""})"
            )
        }
        if (customShapes.isNotEmpty()) {
            val texturedCount = customShapes.count { it.textured }
            supportedFeatures.add(
                "Custom shapes (${customShapes.size} active${if (hasCustomShapeEq) " with init/per-frame EEL" else ""})"
            )
            if (texturedCount > 0) {
                supportedFeatures.add("Textured custom shapes ($texturedCount textured with tex_ang/tex_zoom)")
            }
        }
        if (videoEchoAlpha > 0.001f) {
            supportedFeatures.add("Video echo overlay (alpha=${String.format("%.2f", videoEchoAlpha)}, orientation=$videoEchoOrientation)")
        }
        if (usesMotionVectors) {
            supportedFeatures.add("Motion vectors overlay")
        }
        if (obAlpha > 0.001f || ibAlpha > 0.001f) {
            supportedFeatures.add("Outer/inner preset borders")
        }
        if (brighten || darken || invert || solarize) {
            val activeMods = buildList {
                if (brighten) add("brighten")
                if (darken) add("darken")
                if (invert) add("invert")
                if (solarize) add("solarize")
            }.joinToString(", ")
            supportedFeatures.add("Post-process color modes ($activeMods)")
        }

        val partialFeatures = mutableListOf<String>()
        if (sortedWarp.isNotEmpty()) {
            partialFeatures.add("HLSL warp_ PS2 shader (${sortedWarp.size} lines) -> GLSL ES feedback warp approximation")
        }
        if (sortedComp.isNotEmpty()) {
            partialFeatures.add("HLSL comp_ PS2 shader (${sortedComp.size} lines) -> composite shader fallback")
        }

        val unsupportedFeatures = mutableListOf<String>()
        if ("GetBlur" in shaderBuiltinRefs) {
            unsupportedFeatures.add("Full multi-pass HLSL blur pyramid (GetBlur1/GetBlur2/GetBlur3)")
        }
        if ("shape_3d" in shaderBuiltinRefs) {
            unsupportedFeatures.add("3D volume textures on 2D custom shapes -> neutral fallback")
        }
        if ("sampler_noise" in shaderBuiltinRefs) {
            unsupportedFeatures.add("HLSL noise samplers prepared in texture registry; pending custom HLSL shader execution")
        }
        if (missingTextureRefs.isNotEmpty()) {
            unsupportedFeatures.add("Missing external preset textures (${missingTextureRefs.joinToString()})")
        }

        val notes = partialFeatures + unsupportedFeatures
        val compatibility = if (notes.isNotEmpty()) {
            MilkDropCompatibilityStatus.PARTIAL_SHADER_FALLBACK
        } else {
            MilkDropCompatibilityStatus.FULL_MILKDROP_CORE
        }

        val cleanName = scalars["name"]?.takeIf { it.isNotBlank() } ?: fallbackName
        val cleanAuthor = scalars["author"]?.takeIf { it.isNotBlank() } ?: fallbackAuthor

        return ParsedMilkDropPreset(
            name = cleanName,
            author = cleanAuthor,
            decay = parseFloatFlex(scalars["fdecay"], 0.98f),
            gammaAdj = parseFloatFlex(scalars["fgammaadj"], 1.0f),
            waveAlpha = parseFloatFlex(scalars["fwavealpha"], 0.85f),
            waveScale = parseFloatFlex(scalars["fwavescale"], 1.0f),
            waveMode = waveMode,
            waveDots = waveDots,
            waveThick = waveThick,
            additiveWaves = additiveWaves,
            modWaveAlphaByVolume = modWaveAlphaByVolume,
            modWaveAlphaStart = parseFloatFlex(scalars["fmodwavealphastart"], 0.75f),
            modWaveAlphaEnd = parseFloatFlex(scalars["fmodwavealphaend"], 0.95f),
            maximizeWaveColor = maximizeWaveColor,
            waveParam = parseFloatFlex(scalars["fwaveparam"], 0.0f),
            waveSmoothing = parseFloatFlex(scalars["fwavesmoothing"], 0.75f),
            waveR = parseFloatFlex(scalars["wave_r"], 0.34f),
            waveG = parseFloatFlex(scalars["wave_g"], 0.80f),
            waveB = parseFloatFlex(scalars["wave_b"], 0.95f),
            waveX = parseFloatFlex(scalars["wave_x"], 0.5f),
            waveY = parseFloatFlex(scalars["wave_y"], 0.5f),
            warpAnimSpeed = parseFloatFlex(scalars["fwarpanimspeed"], 1.0f),
            warpScale = parseFloatFlex(scalars["fwarpscale"], 1.33f),
            zoomExp = parseFloatFlex(scalars["fzoomexponent"], 1.0f),
            zoom = parseFloatFlex(scalars["zoom"], 1.01f),
            rot = parseFloatFlex(scalars["rot"], 0.0f),
            cx = parseFloatFlex(scalars["cx"], 0.5f),
            cy = parseFloatFlex(scalars["cy"], 0.5f),
            dx = parseFloatFlex(scalars["dx"], 0.0f),
            dy = parseFloatFlex(scalars["dy"], 0.0f),
            warp = parseFloatFlex(scalars["warp"], 0.01f),
            sx = parseFloatFlex(scalars["sx"], 1.0f),
            sy = parseFloatFlex(scalars["sy"], 1.0f),
            texWrap = texWrap,
            darkenCenter = darkenCenter,
            brighten = brighten,
            darken = darken,
            invert = invert,
            solarize = solarize,
            videoEchoAlpha = videoEchoAlpha,
            videoEchoZoom = videoEchoZoom,
            videoEchoOrientation = videoEchoOrientation,
            motionVectorsX = motionVectorsX,
            motionVectorsY = motionVectorsY,
            mvDx = mvDx,
            mvDy = mvDy,
            mvL = mvL,
            mvR = mvR,
            mvG = mvG,
            mvB = mvB,
            motionVectorsAlpha = mvAlpha,
            obSize = obSize,
            obR = obR,
            obG = obG,
            obB = obB,
            outerBorderAlpha = obAlpha,
            ibSize = ibSize,
            ibR = ibR,
            ibG = ibG,
            ibB = ibB,
            innerBorderAlpha = ibAlpha,
            initEquations = sortedInit,
            perFrameEquations = sortedFrame,
            perPixelEquations = sortedPixel,
            warpShaderLines = sortedWarp,
            compShaderLines = sortedComp,
            customWaves = customWaves,
            customShapes = customShapes,
            hasHlslShaders = sortedWarp.isNotEmpty() || sortedComp.isNotEmpty(),
            hasPerPixelEquations = sortedPixel.isNotEmpty(),
            shaderHints = shaderHints,
            samplerRefs = samplerRefsByKey.values.toList(),
            externalTextureRefs = externalTextureRefs.toList(),
            missingTextureRefs = missingTextureRefs.toList(),
            supportedFeatures = supportedFeatures,
            partialFeatures = partialFeatures,
            unsupportedFeatures = unsupportedFeatures,
            compatibility = compatibility,
            compatibilityNote = if (notes.isEmpty()) {
                "Core .milk parameters, waveforms, shapes & equations"
            } else {
                notes.joinToString(" · ")
            }
        )
    }

    private fun extractShaderHints(
        warpLines: List<String>,
        compLines: List<String>
    ): MilkDropShaderCompositeHints {
        val warpSrc = warpLines.joinToString("\n") { it.removePrefix("`").substringBefore("//") }
        val compSrc = compLines.joinToString("\n") { it.removePrefix("`").substringBefore("//") }

        val hasMirrorX = compSrc.contains("1-uv.x", ignoreCase = true) ||
            compSrc.contains("1.0-uv.x", ignoreCase = true)
        val hasEdgeGlow = compSrc.contains("abs(", ignoreCase = true) &&
            blurRegex.containsMatchIn(compSrc)
        val edgeGain = if (hasEdgeGlow) 2.2f else 1.0f
        val hasKaleidoscope = (compSrc.contains("fins", ignoreCase = true) ||
            compSrc.contains("ang2", ignoreCase = true)) &&
            compSrc.contains("frac(", ignoreCase = true)
        val kaleidoscopeFins = if (hasKaleidoscope) 5 else 0
        val swizzleBgr = compSrc.contains(".zyx", ignoreCase = true) || compSrc.contains(".bgr", ignoreCase = true)

        var desaturate = 0f
        if (warpSrc.contains("lum(", ignoreCase = true) && warpSrc.contains("lerp(", ignoreCase = true)) {
            desaturate = 0.08f
        }

        var mult = 1.0f
        var bias = 0.0f
        if (compSrc.contains("ret *= 1.333") || compSrc.contains("ret*=1.333")) {
            mult = 1.25f
        } else if (compSrc.contains("ret = ret*2-0.3") || compSrc.contains("ret*2-0.3")) {
            mult = 1.35f
            bias = -0.10f
        }

        return MilkDropShaderCompositeHints(
            hasMirrorX = hasMirrorX,
            hasEdgeGlow = hasEdgeGlow,
            edgeGain = edgeGain,
            hasKaleidoscope = hasKaleidoscope,
            kaleidoscopeFins = kaleidoscopeFins,
            desaturateAmount = desaturate,
            outputMultiplier = mult,
            outputBias = bias,
            swizzleBgr = swizzleBgr
        )
    }

    private fun inspectShaderLine(
        value: String,
        availableTextureNames: Set<String>,
        samplerRefsByKey: MutableMap<String, MilkDropSamplerRef>,
        externalTextureRefs: MutableSet<String>,
        missingTextureRefs: MutableSet<String>,
        shaderBuiltinRefs: MutableSet<String>
    ) {
        val uncommented = value.removePrefix("`").substringBefore("//")
        if (uncommented.isBlank()) return

        if (blurRegex.containsMatchIn(uncommented)) {
            shaderBuiltinRefs.add("GetBlur")
        }
        for (match in samplerRegex.findAll(uncommented)) {
            val rawSuffix = match.groupValues[1]
            val ref = parseSamplerReference(rawSuffix)
            val dedupeKey = "${ref.prefix.orEmpty()}_${ref.resolvedName}"
            samplerRefsByKey.putIfAbsent(dedupeKey, ref)

            when (ref.category) {
                MilkDropSamplerCategory.MAIN_FEEDBACK -> Unit
                MilkDropSamplerCategory.BLUR_PYRAMID -> {
                    shaderBuiltinRefs.add("GetBlur")
                }
                MilkDropSamplerCategory.NOISE_2D,
                MilkDropSamplerCategory.NOISE_3D_VOLUME -> {
                    shaderBuiltinRefs.add("sampler_noise")
                }
                MilkDropSamplerCategory.EXTERNAL_TEXTURE -> {
                    externalTextureRefs.add(ref.resolvedName)
                    if (ref.resolvedName !in availableTextureNames) {
                        missingTextureRefs.add(ref.resolvedName)
                    }
                }
            }
        }
    }

    private fun inspectShapeTextureRef(
        rawTextureRef: String,
        availableTextureNames: Set<String>,
        samplerRefsByKey: MutableMap<String, MilkDropSamplerRef>,
        externalTextureRefs: MutableSet<String>,
        missingTextureRefs: MutableSet<String>,
        shaderBuiltinRefs: MutableSet<String>
    ) {
        val trimmed = rawTextureRef.trim()
        if (trimmed.isEmpty()) return
        if (trimmed.contains("..") || trimmed.contains('\\') || trimmed.startsWith('.')) {
            missingTextureRefs.add(trimmed)
            return
        }
        val ref = parseSamplerReference(trimmed)
        val dedupeKey = "${ref.prefix.orEmpty()}_${ref.resolvedName}"
        samplerRefsByKey.putIfAbsent(dedupeKey, ref)

        when (ref.category) {
            MilkDropSamplerCategory.MAIN_FEEDBACK,
            MilkDropSamplerCategory.NOISE_2D -> Unit
            MilkDropSamplerCategory.BLUR_PYRAMID -> {
                shaderBuiltinRefs.add("GetBlur")
            }
            MilkDropSamplerCategory.NOISE_3D_VOLUME -> {
                shaderBuiltinRefs.add("shape_3d")
            }
            MilkDropSamplerCategory.EXTERNAL_TEXTURE -> {
                val baseName = ref.resolvedName.substringBeforeLast('.')
                val displayName = if (baseName.isNotEmpty() && ref.resolvedName.contains('.')) baseName else ref.resolvedName
                externalTextureRefs.add(displayName)
                if (ref.resolvedName !in availableTextureNames && displayName !in availableTextureNames) {
                    missingTextureRefs.add(displayName)
                }
            }
        }
    }
}
