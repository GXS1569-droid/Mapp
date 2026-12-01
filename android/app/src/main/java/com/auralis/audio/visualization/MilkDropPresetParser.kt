package com.auralis.audio.visualization

import com.auralis.audio.domain.model.MilkDropCompatibilityStatus

data class ExtractedMilkDropEntry(
    val fileName: String,
    val fallbackName: String,
    val rawMilk: String,
    val fromContainer: Boolean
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
        if (rawContent.isBlank()) return emptyList()

        val extracted = mutableListOf<ExtractedMilkDropEntry>()
        var currentFileName: String? = null
        val buffer = mutableListOf<String>()
        var sawMarker = false

        for (line in rawContent.lineSequence()) {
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
                rawMilk = rawContent,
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
    val waveR: Float = 0.34f,
    val waveG: Float = 0.80f,
    val waveB: Float = 0.95f,
    val waveX: Float = 0.5f,
    val waveY: Float = 0.5f,
    val warpAnimSpeed: Float = 1.0f,
    val warpScale: Float = 1.33f,
    val zoom: Float = 1.01f,
    val rot: Float = 0.0f,
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    val dx: Float = 0.0f,
    val dy: Float = 0.0f,
    val warp: Float = 0.01f,
    val sx: Float = 1.0f,
    val sy: Float = 1.0f,
    val darkenCenter: Boolean = false,
    val brighten: Boolean = false,
    val darken: Boolean = false,
    val invert: Boolean = false,
    val solarize: Boolean = false,
    val videoEchoAlpha: Float = 0.0f,
    val videoEchoZoom: Float = 1.0f,
    val videoEchoOrientation: Int = 0,
    val motionVectorsAlpha: Float = 0.0f,
    val outerBorderAlpha: Float = 0.0f,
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
    val missingTextureRefs: List<String> = emptyList(),
    val supportedFeatures: List<String> = emptyList(),
    val partialFeatures: List<String> = emptyList(),
    val unsupportedFeatures: List<String> = emptyList(),
    val compatibility: MilkDropCompatibilityStatus = MilkDropCompatibilityStatus.FULL_MILKDROP_CORE,
    val compatibilityNote: String = "Core .milk parameters & per-frame equations active"
)

object MilkDropPresetParser {

    private val waveEqRegex = Regex("""^wave_([0-3])_(init|per_frame|per_point)(\d+)$""")
    private val shapeEqRegex = Regex("""^shape_([0-3])_per_frame(\d+)$""")
    private val samplerRegex = Regex("""sampler_([A-Za-z0-9_]+)""")
    private val blurRegex = Regex("""GetBlur[123]\s*\(""", RegexOption.IGNORE_CASE)
    private val mvAlphaAssignRegex = Regex("""\bmv_a\s*=""")

    fun parse(
        rawContent: String,
        fallbackName: String = "Imported Preset",
        fallbackAuthor: String = "Unknown"
    ): ParsedMilkDropPreset? {
        if (rawContent.isBlank()) return null

        val lines = rawContent.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("//") && !it.startsWith("#") }
            .toList()

        val hasHeader = lines.any {
            it.startsWith("[preset", ignoreCase = true) ||
                it.startsWith("fDecay=", ignoreCase = true) ||
                it.startsWith("zoom=", ignoreCase = true) ||
                it.startsWith("nWaveMode=", ignoreCase = true) ||
                it.startsWith("per_frame_", ignoreCase = true)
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
        val shapeFrameEq = Array(4) { mutableListOf<Pair<Int, String>>() }

        val textureRefs = mutableSetOf<String>()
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
                    inspectShaderLine(value, textureRefs, shaderBuiltinRefs)
                }
                lower.startsWith("comp_") -> {
                    val idx = lower.removePrefix("comp_").toIntOrNull() ?: compLines.size
                    if (value.isNotEmpty()) compLines.add(idx to value)
                    inspectShaderLine(value, textureRefs, shaderBuiltinRefs)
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
                    val lineNum = shapeMatch.groupValues[2].toIntOrNull() ?: 0
                    if (value.isNotEmpty()) {
                        shapeFrameEq[sIdx].add(lineNum to value)
                    }
                }
                else -> {
                    scalars[lower] = value
                }
            }
        }

        val customWaves = (0..3).mapNotNull { idx ->
            val enabled = scalars["wavecode_${idx}_enabled"]?.toFloatOrNull()?.let { it >= 0.5f } ?: false
            if (!enabled) return@mapNotNull null
            ParsedCustomWave(
                index = idx,
                enabled = true,
                samples = (scalars["wavecode_${idx}_samples"]?.toIntOrNull() ?: 256).coerceIn(16, 512),
                sep = (scalars["wavecode_${idx}_sep"]?.toIntOrNull() ?: 0).coerceIn(0, 256),
                spectrum = (scalars["wavecode_${idx}_bspectrum"]?.toIntOrNull() ?: 0) != 0,
                useDots = (scalars["wavecode_${idx}_busedots"]?.toIntOrNull() ?: 0) != 0,
                drawThick = (scalars["wavecode_${idx}_bdrawthick"]?.toIntOrNull() ?: 0) != 0,
                additive = (scalars["wavecode_${idx}_badditive"]?.toIntOrNull() ?: 0) != 0,
                scaling = (scalars["wavecode_${idx}_scaling"]?.toFloatOrNull() ?: 1.0f).coerceIn(0.05f, 16.0f),
                smoothing = (scalars["wavecode_${idx}_smoothing"]?.toFloatOrNull() ?: 0.5f).coerceIn(0f, 0.99f),
                r = (scalars["wavecode_${idx}_r"]?.toFloatOrNull() ?: 0.9f).coerceIn(0f, 1f),
                g = (scalars["wavecode_${idx}_g"]?.toFloatOrNull() ?: 0.9f).coerceIn(0f, 1f),
                b = (scalars["wavecode_${idx}_b"]?.toFloatOrNull() ?: 0.9f).coerceIn(0f, 1f),
                a = (scalars["wavecode_${idx}_a"]?.toFloatOrNull() ?: 0.8f).coerceIn(0f, 1f),
                initEquations = waveInitEq[idx].sortedBy { it.first }.map { it.second },
                perFrameEquations = waveFrameEq[idx].sortedBy { it.first }.map { it.second },
                perPointEquations = wavePointEq[idx].sortedBy { it.first }.map { it.second }
            )
        }

        val customShapes = (0..3).mapNotNull { idx ->
            val enabled = scalars["shapecode_${idx}_enabled"]?.toFloatOrNull()?.let { it >= 0.5f } ?: false
            if (!enabled) return@mapNotNull null
            ParsedCustomShape(
                index = idx,
                enabled = true,
                sides = (scalars["shapecode_${idx}_sides"]?.toIntOrNull() ?: 16).coerceIn(3, 100),
                additive = (scalars["shapecode_${idx}_additive"]?.toIntOrNull() ?: 0) != 0,
                thickOutline = (scalars["shapecode_${idx}_thickoutline"]?.toIntOrNull() ?: 0) != 0,
                textured = (scalars["shapecode_${idx}_textured"]?.toIntOrNull() ?: 0) != 0,
                numInst = (scalars["shapecode_${idx}_num_inst"]?.toIntOrNull() ?: 1).coerceIn(1, 64),
                radius = (scalars["shapecode_${idx}_rad"]?.toFloatOrNull() ?: 0.25f).coerceIn(0.01f, 2.0f),
                ang = scalars["shapecode_${idx}_ang"]?.toFloatOrNull() ?: 0f,
                x = (scalars["shapecode_${idx}_x"]?.toFloatOrNull() ?: 0.5f).coerceIn(0f, 1f),
                y = (scalars["shapecode_${idx}_y"]?.toFloatOrNull() ?: 0.5f).coerceIn(0f, 1f),
                r = (scalars["shapecode_${idx}_r"]?.toFloatOrNull() ?: 0.3f).coerceIn(0f, 1f),
                g = (scalars["shapecode_${idx}_g"]?.toFloatOrNull() ?: 0.8f).coerceIn(0f, 1f),
                b = (scalars["shapecode_${idx}_b"]?.toFloatOrNull() ?: 1.0f).coerceIn(0f, 1f),
                a = (scalars["shapecode_${idx}_a"]?.toFloatOrNull() ?: 0.6f).coerceIn(0f, 1f),
                r2 = (scalars["shapecode_${idx}_r2"]?.toFloatOrNull() ?: 0f).coerceIn(0f, 1f),
                g2 = (scalars["shapecode_${idx}_g2"]?.toFloatOrNull() ?: 0f).coerceIn(0f, 1f),
                b2 = (scalars["shapecode_${idx}_b2"]?.toFloatOrNull() ?: 0f).coerceIn(0f, 1f),
                a2 = (scalars["shapecode_${idx}_a2"]?.toFloatOrNull() ?: 0f).coerceIn(0f, 1f),
                borderR = (scalars["shapecode_${idx}_border_r"]?.toFloatOrNull() ?: 1f).coerceIn(0f, 1f),
                borderG = (scalars["shapecode_${idx}_border_g"]?.toFloatOrNull() ?: 1f).coerceIn(0f, 1f),
                borderB = (scalars["shapecode_${idx}_border_b"]?.toFloatOrNull() ?: 1f).coerceIn(0f, 1f),
                borderA = (scalars["shapecode_${idx}_border_a"]?.toFloatOrNull() ?: 0f).coerceIn(0f, 1f),
                perFrameEquations = shapeFrameEq[idx].sortedBy { it.first }.map { it.second }
            )
        }

        val sortedInit = initEq.sortedBy { it.first }.map { it.second }
        val sortedFrame = frameEq.sortedBy { it.first }.map { it.second }
        val sortedPixel = pixelEq.sortedBy { it.first }.map { it.second }
        val sortedWarp = warpLines.sortedBy { it.first }.map { it.second }
        val sortedComp = compLines.sortedBy { it.first }.map { it.second }

        val waveMode = (scalars["nwavemode"]?.toIntOrNull() ?: 0).coerceIn(0, 7)
        val waveDots = (scalars["bwavedots"]?.toIntOrNull() ?: 0) != 0
        val waveThick = (scalars["bwavethick"]?.toIntOrNull() ?: 0) != 0
        val additiveWaves = (scalars["badditivewaves"]?.toIntOrNull() ?: 0) != 0
        val modWaveAlphaByVolume = (scalars["bmodwavealphabyvolume"]?.toIntOrNull() ?: 0) != 0
        val brighten = (scalars["bbrighten"]?.toIntOrNull() ?: 0) != 0
        val darken = (scalars["bdarken"]?.toIntOrNull() ?: 0) != 0
        val videoEchoAlpha = (scalars["fvideoechoalpha"]?.toFloatOrNull() ?: 0f).coerceIn(0f, 1f)
        val videoEchoZoom = (scalars["fvideoechozoom"]?.toFloatOrNull() ?: 1f).coerceIn(0.25f, 4f)
        val videoEchoOrientation = (scalars["nvideoechoorientation"]?.toIntOrNull() ?: 0).coerceIn(0, 3)
        val mvAlpha = (scalars["mv_a"]?.toFloatOrNull() ?: 0f).coerceIn(0f, 1f)
        val obAlpha = (scalars["ob_a"]?.toFloatOrNull() ?: 0f).coerceIn(0f, 1f)
        val ibAlpha = (scalars["ib_a"]?.toFloatOrNull() ?: 0f).coerceIn(0f, 1f)

        val usesMotionVectors = mvAlpha > 0.001f || sortedFrame.any { mvAlphaAssignRegex.containsMatchIn(it.lowercase()) }
        val hasTexturedShapes = customShapes.any { it.textured }
        val hasCustomWaveEq = customWaves.any {
            it.initEquations.isNotEmpty() || it.perFrameEquations.isNotEmpty() || it.perPointEquations.isNotEmpty()
        }
        val hasCustomShapeEq = customShapes.any { it.perFrameEquations.isNotEmpty() }

        val supportedFeatures = mutableListOf("Core warp/zoom/rot/decay feedback & color grading")
        if (sortedFrame.isNotEmpty() || sortedInit.isNotEmpty()) {
            supportedFeatures.add("Per-frame EEL equations (${sortedFrame.size} frame, ${sortedInit.size} init)")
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
            supportedFeatures.add(
                "Custom shapes (${customShapes.size} active${if (hasCustomShapeEq) " with per-frame EEL" else ""})"
            )
        }

        val partialFeatures = mutableListOf<String>()
        if (sortedWarp.isNotEmpty()) {
            partialFeatures.add("HLSL warp_ PS2 shader (${sortedWarp.size} lines) -> GLSL ES feedback warp approximation")
        }
        if (sortedComp.isNotEmpty()) {
            partialFeatures.add("HLSL comp_ PS2 shader (${sortedComp.size} lines) -> standard gamma/composite fallback")
        }
        if (sortedPixel.isNotEmpty()) {
            partialFeatures.add("Per-pixel equations (${sortedPixel.size} lines) -> uniform radial warp approximation")
        }
        if (hasTexturedShapes) {
            partialFeatures.add("Textured custom shapes (shapecode_textured=1) -> untextured outline fallback")
        }
        if (darken) {
            partialFeatures.add("bDarken=1 -> approximated via gamma/decay scaling")
        }

        val unsupportedFeatures = mutableListOf<String>()
        if ("GetBlur" in shaderBuiltinRefs) {
            unsupportedFeatures.add("Multi-tap shader blur (GetBlur1/GetBlur2) unavailable in feedback fallback")
        }
        if ("sampler_noise" in shaderBuiltinRefs) {
            unsupportedFeatures.add("HLSL noise samplers (sampler_noise_lq/mq/hq) ignored without HLSL transpiler")
        }
        if (textureRefs.isNotEmpty()) {
            unsupportedFeatures.add("External preset textures (${textureRefs.joinToString()})")
        }
        if (videoEchoAlpha > 0.001f) {
            unsupportedFeatures.add("Video echo overlay (fVideoEchoAlpha=${String.format("%.2f", videoEchoAlpha)}, orientation=$videoEchoOrientation)")
        }
        if (usesMotionVectors) {
            unsupportedFeatures.add("Motion vectors overlay (mv_a / nMotionVectorsX/Y)")
        }
        if (obAlpha > 0.001f || ibAlpha > 0.001f) {
            unsupportedFeatures.add("Preset borders (ob_a / ib_a)")
        }
        if (brighten) {
            unsupportedFeatures.add("bBrighten=1 post-filter")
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
            decay = (scalars["fdecay"]?.toFloatOrNull() ?: 0.98f).coerceIn(0.50f, 1.0f),
            gammaAdj = (scalars["fgammaadj"]?.toFloatOrNull() ?: 1.0f).coerceIn(0.4f, 3.0f),
            waveAlpha = (scalars["fwavealpha"]?.toFloatOrNull() ?: 0.85f).coerceIn(0f, 100.0f),
            waveScale = (scalars["fwavescale"]?.toFloatOrNull() ?: 1.0f).coerceIn(0.005f, 32.0f),
            waveMode = waveMode,
            waveDots = waveDots,
            waveThick = waveThick,
            additiveWaves = additiveWaves,
            modWaveAlphaByVolume = modWaveAlphaByVolume,
            modWaveAlphaStart = (scalars["fmodwavealphastart"]?.toFloatOrNull() ?: 0.75f).coerceIn(0f, 4.0f),
            modWaveAlphaEnd = (scalars["fmodwavealpharend"]?.toFloatOrNull() ?: 0.95f).coerceIn(0f, 4.0f),
            waveR = (scalars["wave_r"]?.toFloatOrNull() ?: 0.34f).coerceIn(0f, 1.5f),
            waveG = (scalars["wave_g"]?.toFloatOrNull() ?: 0.80f).coerceIn(0f, 1.5f),
            waveB = (scalars["wave_b"]?.toFloatOrNull() ?: 0.95f).coerceIn(0f, 1.5f),
            waveX = (scalars["wave_x"]?.toFloatOrNull() ?: 0.5f).coerceIn(0f, 1f),
            waveY = (scalars["wave_y"]?.toFloatOrNull() ?: 0.5f).coerceIn(0f, 1f),
            warpAnimSpeed = (scalars["fwarpanimspeed"]?.toFloatOrNull() ?: 1.0f).coerceIn(0.1f, 8.0f),
            warpScale = (scalars["fwarpscale"]?.toFloatOrNull() ?: 1.33f).coerceIn(0.1f, 8.0f),
            zoom = (scalars["zoom"]?.toFloatOrNull() ?: 1.01f).coerceIn(0.75f, 1.35f),
            rot = (scalars["rot"]?.toFloatOrNull() ?: 0.0f).coerceIn(-0.4f, 0.4f),
            cx = (scalars["cx"]?.toFloatOrNull() ?: 0.5f).coerceIn(-0.5f, 1.5f),
            cy = (scalars["cy"]?.toFloatOrNull() ?: 0.5f).coerceIn(-0.5f, 1.5f),
            dx = (scalars["dx"]?.toFloatOrNull() ?: 0.0f).coerceIn(-0.25f, 0.25f),
            dy = (scalars["dy"]?.toFloatOrNull() ?: 0.0f).coerceIn(-0.25f, 0.25f),
            warp = (scalars["warp"]?.toFloatOrNull() ?: 0.01f).coerceIn(0f, 2.0f),
            sx = (scalars["sx"]?.toFloatOrNull() ?: 1.0f).coerceIn(0.75f, 1.35f),
            sy = (scalars["sy"]?.toFloatOrNull() ?: 1.0f).coerceIn(0.75f, 1.35f),
            darkenCenter = (scalars["bdarkencenter"]?.toIntOrNull() ?: 0) != 0,
            brighten = brighten,
            darken = darken,
            invert = (scalars["binvert"]?.toIntOrNull() ?: 0) != 0,
            solarize = (scalars["bsolarize"]?.toIntOrNull() ?: 0) != 0,
            videoEchoAlpha = videoEchoAlpha,
            videoEchoZoom = videoEchoZoom,
            videoEchoOrientation = videoEchoOrientation,
            motionVectorsAlpha = mvAlpha,
            outerBorderAlpha = obAlpha,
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
            missingTextureRefs = textureRefs.toList(),
            supportedFeatures = supportedFeatures,
            partialFeatures = partialFeatures,
            unsupportedFeatures = unsupportedFeatures,
            compatibility = compatibility,
            compatibilityNote = if (notes.isEmpty()) {
                "Core .milk parameters, waveforms & per-frame equations"
            } else {
                notes.joinToString(" · ")
            }
        )
    }

    private fun inspectShaderLine(
        value: String,
        textureRefs: MutableSet<String>,
        shaderBuiltinRefs: MutableSet<String>
    ) {
        if (blurRegex.containsMatchIn(value)) {
            shaderBuiltinRefs.add("GetBlur")
        }
        for (match in samplerRegex.findAll(value)) {
            val texName = match.groupValues[1]
            if (texName.startsWith("noise_")) {
                shaderBuiltinRefs.add("sampler_noise")
            } else if (texName !in setOf("main", "fc_main", "pw_main", "pc_main")) {
                textureRefs.add(texName)
            }
        }
    }
}
