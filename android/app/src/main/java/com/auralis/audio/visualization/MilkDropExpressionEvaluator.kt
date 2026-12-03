package com.auralis.audio.visualization

import kotlin.math.E
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

data class EvaluatedCustomShape(
    val x: Float,
    val y: Float,
    val radius: Float,
    val ang: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val a: Float,
    val sides: Int,
    val r2: Float = 0f,
    val g2: Float = 0f,
    val b2: Float = 0f,
    val a2: Float = 0f,
    val borderR: Float = 1f,
    val borderG: Float = 1f,
    val borderB: Float = 1f,
    val borderA: Float = 0f,
    val additive: Boolean = false,
    val thickOutline: Boolean = false,
    val textured: Boolean = false,
    val texAng: Float = 0f,
    val texZoom: Float = 1.0f
)

data class EvaluatedCustomWavePoint(
    val x: Float,
    val y: Float,
    val r: Float,
    val g: Float,
    val b: Float,
    val a: Float
)

/**
 * Evaluates MilkDrop EEL2-style expressions using a pre-compiled AST so `per_frame`,
 * `per_pixel`, `shape_M_per_frame`, and high-frequency `wave_M_per_point` loops execute cleanly
 * with minimal allocation on the GL render thread.
 */
class MilkDropExpressionEvaluator {
    val vars: MutableMap<String, Double> = HashMap(128)
    private var megabuf: DoubleArray? = null
    private var gmegabuf: DoubleArray? = null

    private var initStmts: List<ExprNode> = emptyList()
    private var frameStmts: List<ExprNode> = emptyList()
    private var pixelStmts: List<ExprNode> = emptyList()
    private var waveRuntimes: List<CompiledWaveRuntime> = emptyList()
    private var shapeRuntimes: List<CompiledShapeRuntime> = emptyList()

    // Snapshot of post-frame warp variables used as the starting state for each per-pixel vertex
    private var frameZoom = 1.0
    private var frameZoomExp = 1.0
    private var frameRot = 0.0
    private var frameCx = 0.5
    private var frameCy = 0.5
    private var frameDx = 0.0
    private var frameDy = 0.0
    private var frameSx = 1.0
    private var frameSy = 1.0
    private var frameWarp = 0.0
    private val pixelScratchVars: MutableMap<String, Double> = HashMap(128)

    val hasPerPixelEquations: Boolean
        get() = pixelStmts.isNotEmpty()

    fun reset(preset: ParsedMilkDropPreset) {
        vars.clear()
        megabuf = null
        gmegabuf = null

        seedPresetVars(preset, vars)
        vars["pi"] = PI
        vars["e"] = E
        for (i in 1..32) {
            vars["q$i"] = 0.0
        }

        initStmts = compileBlock(preset.initEquations)
        frameStmts = compileBlock(preset.perFrameEquations)
        pixelStmts = compileBlock(preset.perPixelEquations)
        executeStmts(initStmts, vars)

        waveRuntimes = preset.customWaves.map { wave ->
            val wVars = HashMap<String, Double>(96).apply {
                put("pi", PI)
                put("e", E)
                put("r", wave.r.toDouble())
                put("g", wave.g.toDouble())
                put("b", wave.b.toDouble())
                put("a", wave.a.toDouble())
                for (t in 1..8) put("t$t", 0.0)
            }
            val wInit = compileBlock(wave.initEquations)
            executeStmts(wInit, wVars)
            CompiledWaveRuntime(
                wave = wave,
                vars = wVars,
                perFrameStmts = compileBlock(wave.perFrameEquations),
                perPointStmts = compileBlock(wave.perPointEquations),
                smoothedSamples = FloatArray(1024)
            )
        }

        shapeRuntimes = preset.customShapes.map { shape ->
            val sVars = HashMap<String, Double>(96).apply {
                put("pi", PI)
                put("e", E)
                put("num_inst", shape.numInst.toDouble())
                put("instance", 0.0)
                for (t in 1..8) put("t$t", 0.0)
            }
            val sInit = compileBlock(shape.initEquations)
            executeStmts(sInit, sVars)
            CompiledShapeRuntime(
                shape = shape,
                vars = sVars,
                perFrameStmts = compileBlock(shape.perFrameEquations)
            )
        }
    }

    private fun seedPresetVars(preset: ParsedMilkDropPreset, target: MutableMap<String, Double>) {
        target["decay"] = preset.decay.toDouble()
        target["gamma"] = preset.gammaAdj.toDouble()
        target["wave_a"] = preset.waveAlpha.toDouble()
        target["wave_scale"] = preset.waveScale.toDouble()
        target["wave_mode"] = preset.waveMode.toDouble()
        target["wave_mystery"] = preset.waveParam.toDouble()
        target["wave_dots"] = if (preset.waveDots) 1.0 else 0.0
        target["wave_thick"] = if (preset.waveThick) 1.0 else 0.0
        target["wave_additive"] = if (preset.additiveWaves) 1.0 else 0.0
        target["wave_r"] = preset.waveR.toDouble()
        target["wave_g"] = preset.waveG.toDouble()
        target["wave_b"] = preset.waveB.toDouble()
        target["wave_x"] = preset.waveX.toDouble()
        target["wave_y"] = preset.waveY.toDouble()
        target["zoom"] = preset.zoom.toDouble()
        target["zoomexp"] = preset.zoomExp.toDouble()
        target["rot"] = preset.rot.toDouble()
        target["cx"] = preset.cx.toDouble()
        target["cy"] = preset.cy.toDouble()
        target["dx"] = preset.dx.toDouble()
        target["dy"] = preset.dy.toDouble()
        target["warp"] = preset.warp.toDouble()
        target["sx"] = preset.sx.toDouble()
        target["sy"] = preset.sy.toDouble()
        target["darken_center"] = if (preset.darkenCenter) 1.0 else 0.0
        target["brighten"] = if (preset.brighten) 1.0 else 0.0
        target["darken"] = if (preset.darken) 1.0 else 0.0
        target["invert"] = if (preset.invert) 1.0 else 0.0
        target["solarize"] = if (preset.solarize) 1.0 else 0.0
        target["echo_alpha"] = preset.videoEchoAlpha.toDouble()
        target["echo_zoom"] = preset.videoEchoZoom.toDouble()
        target["echo_orient"] = preset.videoEchoOrientation.toDouble()
        target["mv_x"] = preset.motionVectorsX.toDouble()
        target["mv_y"] = preset.motionVectorsY.toDouble()
        target["mv_dx"] = preset.mvDx.toDouble()
        target["mv_dy"] = preset.mvDy.toDouble()
        target["mv_l"] = preset.mvL.toDouble()
        target["mv_r"] = preset.mvR.toDouble()
        target["mv_g"] = preset.mvG.toDouble()
        target["mv_b"] = preset.mvB.toDouble()
        target["mv_a"] = preset.motionVectorsAlpha.toDouble()
        target["ob_size"] = preset.obSize.toDouble()
        target["ob_r"] = preset.obR.toDouble()
        target["ob_g"] = preset.obG.toDouble()
        target["ob_b"] = preset.obB.toDouble()
        target["ob_a"] = preset.outerBorderAlpha.toDouble()
        target["ib_size"] = preset.ibSize.toDouble()
        target["ib_r"] = preset.ibR.toDouble()
        target["ib_g"] = preset.ibG.toDouble()
        target["ib_b"] = preset.ibB.toDouble()
        target["ib_a"] = preset.innerBorderAlpha.toDouble()
    }

    fun evaluateFrame(
        preset: ParsedMilkDropPreset,
        timeSec: Double,
        frameCount: Int,
        fps: Double,
        bass: Double,
        mid: Double,
        treb: Double,
        bassAtt: Double,
        midAtt: Double,
        trebAtt: Double
    ) {
        seedPresetVars(preset, vars)

        vars["time"] = timeSec
        vars["frame"] = frameCount.toDouble()
        vars["fps"] = fps
        vars["bass"] = bass
        vars["mid"] = mid
        vars["treb"] = treb
        vars["bass_att"] = bassAtt
        vars["mid_att"] = midAtt
        vars["treb_att"] = trebAtt

        executeStmts(frameStmts, vars)

        frameZoom = getDouble("zoom", preset.zoom.toDouble())
        frameZoomExp = getDouble("zoomexp", preset.zoomExp.toDouble())
        frameRot = getDouble("rot", preset.rot.toDouble())
        frameCx = getDouble("cx", preset.cx.toDouble())
        frameCy = getDouble("cy", preset.cy.toDouble())
        frameDx = getDouble("dx", preset.dx.toDouble())
        frameDy = getDouble("dy", preset.dy.toDouble())
        frameSx = getDouble("sx", preset.sx.toDouble())
        frameSy = getDouble("sy", preset.sy.toDouble())
        frameWarp = getDouble("warp", preset.warp.toDouble())
    }

    fun beginPerPixelPass() {
        pixelScratchVars.clear()
        pixelScratchVars.putAll(vars)
    }

    /**
     * Evaluates `per_pixel` equations at normalized coordinates `(x, y, rad, ang)` and writes
     * `[zoom, zoomexp, rot, cx, cy, dx, dy, sx, sy, warp]` into [outParams] with zero heap allocation.
     */
    fun evaluatePerPixel(
        x: Double,
        y: Double,
        rad: Double,
        ang: Double,
        outParams: FloatArray
    ) {
        val pv = pixelScratchVars
        pv["x"] = x
        pv["y"] = y
        pv["rad"] = rad
        pv["ang"] = ang
        pv["zoom"] = frameZoom
        pv["zoomexp"] = frameZoomExp
        pv["rot"] = frameRot
        pv["cx"] = frameCx
        pv["cy"] = frameCy
        pv["dx"] = frameDx
        pv["dy"] = frameDy
        pv["sx"] = frameSx
        pv["sy"] = frameSy
        pv["warp"] = frameWarp

        executeStmts(pixelStmts, pv)

        outParams[0] = finiteFloat(pv["zoom"], frameZoom.toFloat())
        outParams[1] = finiteFloat(pv["zoomexp"], frameZoomExp.toFloat())
        outParams[2] = finiteFloat(pv["rot"], frameRot.toFloat())
        outParams[3] = finiteFloat(pv["cx"], frameCx.toFloat())
        outParams[4] = finiteFloat(pv["cy"], frameCy.toFloat())
        outParams[5] = finiteFloat(pv["dx"], frameDx.toFloat())
        outParams[6] = finiteFloat(pv["dy"], frameDy.toFloat())
        outParams[7] = finiteFloat(pv["sx"], frameSx.toFloat())
        outParams[8] = finiteFloat(pv["sy"], frameSy.toFloat())
        outParams[9] = finiteFloat(pv["warp"], frameWarp.toFloat())
    }

    private fun findShapeRuntime(index: Int): CompiledShapeRuntime? {
        for (i in shapeRuntimes.indices) {
            val rt = shapeRuntimes[i]
            if (rt.shape.index == index) return rt
        }
        return null
    }

    private fun findWaveRuntime(index: Int): CompiledWaveRuntime? {
        for (i in waveRuntimes.indices) {
            val rt = waveRuntimes[i]
            if (rt.wave.index == index) return rt
        }
        return null
    }

    fun evaluateCustomShape(index: Int, instance: Int = 0): EvaluatedCustomShape? {
        val scratch = FloatArray(22)
        if (!evaluateCustomShapeInto(index, instance, scratch)) return null
        return EvaluatedCustomShape(
            x = scratch[0],
            y = scratch[1],
            radius = scratch[2],
            ang = scratch[3],
            r = scratch[4],
            g = scratch[5],
            b = scratch[6],
            a = scratch[7],
            sides = scratch[8].toInt(),
            r2 = scratch[9],
            g2 = scratch[10],
            b2 = scratch[11],
            a2 = scratch[12],
            borderR = scratch[13],
            borderG = scratch[14],
            borderB = scratch[15],
            borderA = scratch[16],
            additive = scratch[17] >= 0.5f,
            thickOutline = scratch[18] >= 0.5f,
            textured = scratch[19] >= 0.5f,
            texAng = scratch[20],
            texZoom = scratch[21]
        )
    }

    /**
     * Evaluates `shape_M_per_frame` for [instance] and writes up to 22 floats into [outParams]
     * `[x, y, rad, ang, r, g, b, a, sides, r2, g2, b2, a2, borderR, borderG, borderB, borderA, additive, thick, textured, tex_ang, tex_zoom]`
     * with zero heap allocations. Callers passing a 20-element buffer remain supported.
     */
    fun evaluateCustomShapeInto(index: Int, instance: Int = 0, outParams: FloatArray): Boolean {
        if (outParams.size < 20) return false
        val rt = findShapeRuntime(index) ?: return false
        val s = rt.shape
        val sv = rt.vars
        for (q in 1..32) sv["q$q"] = vars["q$q"] ?: 0.0
        sv["time"] = vars["time"] ?: 0.0
        sv["frame"] = vars["frame"] ?: 0.0
        sv["fps"] = vars["fps"] ?: 60.0
        sv["bass"] = vars["bass"] ?: 0.0
        sv["mid"] = vars["mid"] ?: 0.0
        sv["treb"] = vars["treb"] ?: 0.0
        sv["bass_att"] = vars["bass_att"] ?: 0.0
        sv["mid_att"] = vars["mid_att"] ?: 0.0
        sv["treb_att"] = vars["treb_att"] ?: 0.0
        sv["num_inst"] = s.numInst.toDouble()
        sv["instance"] = instance.toDouble()
        sv["x"] = s.x.toDouble()
        sv["y"] = s.y.toDouble()
        sv["rad"] = s.radius.toDouble()
        sv["ang"] = s.ang.toDouble()
        sv["tex_ang"] = s.texAng.toDouble()
        sv["tex_zoom"] = s.texZoom.toDouble()
        sv["r"] = s.r.toDouble()
        sv["g"] = s.g.toDouble()
        sv["b"] = s.b.toDouble()
        sv["a"] = s.a.toDouble()
        sv["r2"] = s.r2.toDouble()
        sv["g2"] = s.g2.toDouble()
        sv["b2"] = s.b2.toDouble()
        sv["a2"] = s.a2.toDouble()
        sv["border_r"] = s.borderR.toDouble()
        sv["border_g"] = s.borderG.toDouble()
        sv["border_b"] = s.borderB.toDouble()
        sv["border_a"] = s.borderA.toDouble()
        sv["sides"] = s.sides.toDouble()
        sv["additive"] = if (s.additive) 1.0 else 0.0
        sv["thick"] = if (s.thickOutline) 1.0 else 0.0
        sv["textured"] = if (s.textured) 1.0 else 0.0

        executeStmts(rt.perFrameStmts, sv)

        outParams[0] = finiteFloat(sv["x"], s.x).coerceIn(-0.5f, 1.5f)
        outParams[1] = finiteFloat(sv["y"], s.y).coerceIn(-0.5f, 1.5f)
        outParams[2] = finiteFloat(sv["rad"], s.radius).coerceIn(0.002f, 2.5f)
        outParams[3] = finiteFloat(sv["ang"], s.ang)
        outParams[4] = finiteFloat(sv["r"], s.r).coerceIn(0f, 1f)
        outParams[5] = finiteFloat(sv["g"], s.g).coerceIn(0f, 1f)
        outParams[6] = finiteFloat(sv["b"], s.b).coerceIn(0f, 1f)
        outParams[7] = finiteFloat(sv["a"], s.a).coerceIn(0f, 1f)
        outParams[8] = (sv["sides"] ?: s.sides.toDouble()).toInt().coerceIn(3, 100).toFloat()
        outParams[9] = finiteFloat(sv["r2"], s.r2).coerceIn(0f, 1f)
        outParams[10] = finiteFloat(sv["g2"], s.g2).coerceIn(0f, 1f)
        outParams[11] = finiteFloat(sv["b2"], s.b2).coerceIn(0f, 1f)
        outParams[12] = finiteFloat(sv["a2"], s.a2).coerceIn(0f, 1f)
        outParams[13] = finiteFloat(sv["border_r"], s.borderR).coerceIn(0f, 1f)
        outParams[14] = finiteFloat(sv["border_g"], s.borderG).coerceIn(0f, 1f)
        outParams[15] = finiteFloat(sv["border_b"], s.borderB).coerceIn(0f, 1f)
        outParams[16] = finiteFloat(sv["border_a"], s.borderA).coerceIn(0f, 1f)
        outParams[17] = if ((sv["additive"] ?: 0.0) >= 0.5) 1f else 0f
        outParams[18] = if ((sv["thick"] ?: 0.0) >= 0.5) 1f else 0f
        outParams[19] = if ((sv["textured"] ?: 0.0) >= 0.5) 1f else 0f
        if (outParams.size > 20) {
            outParams[20] = finiteFloat(sv["tex_ang"], s.texAng)
        }
        if (outParams.size > 21) {
            val rawZoom = finiteFloat(sv["tex_zoom"], s.texZoom)
            outParams[21] = MilkDropCustomShapeGeometry.sanitizeTexZoom(rawZoom)
        }
        return true
    }

    fun evaluateCustomWavePoints(
        index: Int,
        waveL: FloatArray,
        waveR: FloatArray,
        maxPoints: Int = 256,
        spectrumBins: FloatArray? = null
    ): List<EvaluatedCustomWavePoint>? {
        val count = min(
            maxPoints,
            findWaveRuntime(index)?.wave?.samples ?: maxPoints
        ).coerceAtLeast(0)
        if (count == 0) return null
        val scratch = FloatArray(count * 6)
        val written = evaluateCustomWavePointsInto(
            index = index,
            waveL = waveL,
            waveR = waveR,
            spectrumBins = spectrumBins,
            outXyRgba = scratch,
            maxPoints = count
        )
        if (written <= 0) return null
        val out = ArrayList<EvaluatedCustomWavePoint>(written)
        for (i in 0 until written) {
            val base = i * 6
            out.add(
                EvaluatedCustomWavePoint(
                    x = scratch[base],
                    y = scratch[base + 1],
                    r = scratch[base + 2],
                    g = scratch[base + 3],
                    b = scratch[base + 4],
                    a = scratch[base + 5]
                )
            )
        }
        return out
    }

    /**
     * Evaluates `wave_M_per_frame` + `wave_M_per_point` directly into [outXyRgba] (`x,y,r,g,b,a`
     * interleaved) with zero per-point heap allocations. Returns the number of points written,
     * or `0` if this custom wave has no `per_point` equations.
     */
    fun evaluateCustomWavePointsInto(
        index: Int,
        waveL: FloatArray,
        waveR: FloatArray,
        spectrumBins: FloatArray?,
        outXyRgba: FloatArray,
        maxPoints: Int = 512
    ): Int {
        val rt = findWaveRuntime(index) ?: return 0
        val w = rt.wave
        val wv = rt.vars
        for (q in 1..32) wv["q$q"] = vars["q$q"] ?: 0.0
        wv["time"] = vars["time"] ?: 0.0
        wv["frame"] = vars["frame"] ?: 0.0
        wv["fps"] = vars["fps"] ?: 60.0
        wv["bass"] = vars["bass"] ?: 0.0
        wv["mid"] = vars["mid"] ?: 0.0
        wv["treb"] = vars["treb"] ?: 0.0
        wv["bass_att"] = vars["bass_att"] ?: 0.0
        wv["mid_att"] = vars["mid_att"] ?: 0.0
        wv["treb_att"] = vars["treb_att"] ?: 0.0
        wv["r"] = w.r.toDouble()
        wv["g"] = w.g.toDouble()
        wv["b"] = w.b.toDouble()
        wv["a"] = w.a.toDouble()
        wv["samples"] = w.samples.toDouble()

        executeStmts(rt.perFrameStmts, wv)
        if (rt.perPointStmts.isEmpty()) return 0

        val dynamicSamples = (wv["samples"] ?: w.samples.toDouble()).toInt().coerceIn(2, maxPoints)
        val count = min(dynamicSamples, outXyRgba.size / 6)
        if (count <= 0) return 0

        val baseR = wv["r"] ?: w.r.toDouble()
        val baseG = wv["g"] ?: w.g.toDouble()
        val baseB = wv["b"] ?: w.b.toDouble()
        val baseA = wv["a"] ?: w.a.toDouble()
        val maxIdxL = max(0, waveL.size - 1)
        val maxIdxR = max(0, waveR.size - 1)
        val specLen = spectrumBins?.size ?: 0
        val smooth = w.smoothing.coerceIn(0f, 0.99f)
        val sep = w.sep.coerceIn(0, max(0, maxIdxR))

        for (i in 0 until count) {
            val sampleT = if (count <= 1) 0.0 else i.toDouble() / (count - 1).toDouble()
            val raw1: Float
            val raw2: Float
            if (w.spectrum && spectrumBins != null && specLen > 0) {
                val sIdx = (sampleT * (specLen - 1)).toInt().coerceIn(0, specLen - 1)
                raw1 = spectrumBins[sIdx] * w.scaling
                raw2 = raw1
            } else {
                val idxL = (sampleT * maxIdxL).toInt().coerceIn(0, maxIdxL)
                val idxR = ((sampleT * maxIdxR).toInt() + sep).coerceIn(0, maxIdxR)
                raw1 = waveL.getOrElse(idxL) { 0f } * w.scaling
                raw2 = waveR.getOrElse(idxR) { 0f } * w.scaling
            }

            val v1: Double
            if (smooth > 0.001f) {
                val prev = rt.smoothedSamples[i]
                val blended = prev * smooth + raw1 * (1f - smooth)
                rt.smoothedSamples[i] = blended
                v1 = blended.toDouble()
            } else {
                v1 = raw1.toDouble()
            }
            val v2 = raw2.toDouble()

            wv["sample"] = sampleT
            wv["value1"] = v1
            wv["value2"] = v2
            wv["x"] = sampleT
            wv["y"] = 0.5 + v1 * 0.25
            wv["r"] = baseR
            wv["g"] = baseG
            wv["b"] = baseB
            wv["a"] = baseA

            executeStmts(rt.perPointStmts, wv)

            val outOffset = i * 6
            outXyRgba[outOffset] = finiteFloat(wv["x"], sampleT.toFloat()).coerceIn(-1.0f, 2.0f)
            outXyRgba[outOffset + 1] = finiteFloat(wv["y"], 0.5f).coerceIn(-1.0f, 2.0f)
            outXyRgba[outOffset + 2] = finiteFloat(wv["r"], baseR.toFloat()).coerceIn(0f, 1f)
            outXyRgba[outOffset + 3] = finiteFloat(wv["g"], baseG.toFloat()).coerceIn(0f, 1f)
            outXyRgba[outOffset + 4] = finiteFloat(wv["b"], baseB.toFloat()).coerceIn(0f, 1f)
            outXyRgba[outOffset + 5] = finiteFloat(wv["a"], baseA.toFloat()).coerceIn(0f, 1f)
        }
        return count
    }

    fun evaluateBlock(lines: List<String>) {
        executeStmts(compileBlock(lines), vars)
    }

    fun evaluateExpression(expr: String): Double {
        return evalNode(Compiler(expr).compile(), vars)
    }

    fun getDouble(name: String, default: Double): Double {
        val v = vars[name] ?: return default
        return if (v.isFinite()) v else default
    }

    private fun finiteFloat(v: Double?, default: Float): Float {
        if (v == null || !v.isFinite()) return default
        return v.toFloat()
    }

    private class CompiledWaveRuntime(
        val wave: ParsedCustomWave,
        val vars: MutableMap<String, Double>,
        val perFrameStmts: List<ExprNode>,
        val perPointStmts: List<ExprNode>,
        val smoothedSamples: FloatArray
    )

    private class CompiledShapeRuntime(
        val shape: ParsedCustomShape,
        val vars: MutableMap<String, Double>,
        val perFrameStmts: List<ExprNode>
    )

    private sealed class ExprNode {
        data class Num(val v: Double) : ExprNode()
        data class Var(val name: String) : ExprNode()
        data class Assign(val target: String, val value: ExprNode) : ExprNode()
        data class MemAssign(val isGlobal: Boolean, val indexExpr: ExprNode, val value: ExprNode) : ExprNode()
        data class Unary(val op: Char, val right: ExprNode) : ExprNode()
        data class Bin(val op: String, val left: ExprNode, val right: ExprNode) : ExprNode()
        data class Call(val fn: String, val args: List<ExprNode>) : ExprNode()
    }

    private fun stripComments(lines: List<String>): String {
        val joined = lines.joinToString("\n")
        val sb = StringBuilder(joined.length)
        var i = 0
        val n = joined.length
        while (i < n) {
            if (i + 1 < n && joined[i] == '/' && joined[i + 1] == '/') {
                while (i < n && joined[i] != '\n') i++
            } else if (i + 1 < n && joined[i] == '/' && joined[i + 1] == '*') {
                i += 2
                while (i + 1 < n && !(joined[i] == '*' && joined[i + 1] == '/')) i++
                i = min(n, i + 2)
                sb.append(' ')
            } else {
                sb.append(joined[i])
                i++
            }
        }
        return sb.toString()
    }

    private fun compileBlock(lines: List<String>): List<ExprNode> {
        if (lines.isEmpty()) return emptyList()
        val stripped = stripComments(lines)
        val out = mutableListOf<ExprNode>()
        for (rawStmt in stripped.split(';', '\n')) {
            val trimmed = rawStmt.trim()
            if (trimmed.isEmpty()) continue
            out.add(Compiler(trimmed).compile())
        }
        return out
    }

    private fun executeStmts(statements: List<ExprNode>, targetVars: MutableMap<String, Double>) {
        for (i in statements.indices) {
            evalNode(statements[i], targetVars)
        }
    }

    private fun readMegabuf(isGlobal: Boolean, idxRaw: Double): Double {
        val idx = idxRaw.toInt()
        if (idx < 0 || idx >= 65536) return 0.0
        val arr = if (isGlobal) gmegabuf else megabuf
        return arr?.get(idx) ?: 0.0
    }

    private fun writeMegabuf(isGlobal: Boolean, idxRaw: Double, value: Double): Double {
        val idx = idxRaw.toInt()
        if (idx < 0 || idx >= 65536 || !value.isFinite()) return value
        val arr = if (isGlobal) {
            gmegabuf ?: DoubleArray(65536).also { gmegabuf = it }
        } else {
            megabuf ?: DoubleArray(65536).also { megabuf = it }
        }
        val clamped = value.coerceIn(-1e6, 1e6)
        arr[idx] = clamped
        return clamped
    }

    private fun evalNode(node: ExprNode, targetVars: MutableMap<String, Double>): Double {
        return when (node) {
            is ExprNode.Num -> node.v
            is ExprNode.Var -> targetVars[node.name] ?: 0.0
            is ExprNode.Assign -> {
                val v = evalNode(node.value, targetVars)
                if (v.isFinite()) {
                    val clamped = v.coerceIn(-1e6, 1e6)
                    targetVars[node.target] = clamped
                    clamped
                } else {
                    targetVars[node.target] ?: 0.0
                }
            }
            is ExprNode.MemAssign -> {
                val idx = evalNode(node.indexExpr, targetVars)
                val v = evalNode(node.value, targetVars)
                writeMegabuf(node.isGlobal, idx, v)
            }
            is ExprNode.Unary -> {
                val r = evalNode(node.right, targetVars)
                when (node.op) {
                    '-' -> -r
                    '!' -> if (r == 0.0) 1.0 else 0.0
                    else -> r
                }
            }
            is ExprNode.Bin -> {
                val l = evalNode(node.left, targetVars)
                val r = evalNode(node.right, targetVars)
                when (node.op) {
                    "+" -> l + r
                    "-" -> l - r
                    "*" -> l * r
                    "/" -> if (abs(r) < 1e-12) 0.0 else l / r
                    "%" -> {
                        val d = r.toInt()
                        if (d == 0) 0.0 else (l.toInt() % d).toDouble()
                    }
                    "^" -> l.pow(r).let { if (it.isFinite()) it else 0.0 }
                    "||" -> if (l != 0.0 || r != 0.0) 1.0 else 0.0
                    "&&" -> if (l != 0.0 && r != 0.0) 1.0 else 0.0
                    "==" -> if (abs(l - r) < 1e-9) 1.0 else 0.0
                    "!=" -> if (abs(l - r) >= 1e-9) 1.0 else 0.0
                    "<=" -> if (l <= r) 1.0 else 0.0
                    ">=" -> if (l >= r) 1.0 else 0.0
                    "<" -> if (l < r) 1.0 else 0.0
                    ">" -> if (l > r) 1.0 else 0.0
                    else -> 0.0
                }
            }
            is ExprNode.Call -> {
                // Short-circuit control-flow and assignment intrinsics first
                when (node.fn) {
                    "if" -> {
                        val cond = if (node.args.isNotEmpty()) evalNode(node.args[0], targetVars) else 0.0
                        return if (abs(cond) > 1e-9) {
                            if (node.args.size > 1) evalNode(node.args[1], targetVars) else 0.0
                        } else {
                            if (node.args.size > 2) evalNode(node.args[2], targetVars) else 0.0
                        }
                    }
                    "exec2" -> {
                        if (node.args.isNotEmpty()) evalNode(node.args[0], targetVars)
                        return if (node.args.size > 1) evalNode(node.args[1], targetVars) else 0.0
                    }
                    "exec3" -> {
                        if (node.args.isNotEmpty()) evalNode(node.args[0], targetVars)
                        if (node.args.size > 1) evalNode(node.args[1], targetVars)
                        return if (node.args.size > 2) evalNode(node.args[2], targetVars) else 0.0
                    }
                    "assign" -> {
                        if (node.args.size < 2) return 0.0
                        val valResult = evalNode(node.args[1], targetVars)
                        return when (val dest = node.args[0]) {
                            is ExprNode.Var -> {
                                if (valResult.isFinite()) {
                                    val c = valResult.coerceIn(-1e6, 1e6)
                                    targetVars[dest.name] = c
                                    c
                                } else 0.0
                            }
                            is ExprNode.Call -> {
                                if (dest.fn == "megabuf" || dest.fn == "gmegabuf") {
                                    val idx = if (dest.args.isNotEmpty()) evalNode(dest.args[0], targetVars) else 0.0
                                    writeMegabuf(dest.fn == "gmegabuf", idx, valResult)
                                } else {
                                    valResult
                                }
                            }
                            else -> valResult
                        }
                    }
                    "megabuf" -> {
                        val idx = if (node.args.isNotEmpty()) evalNode(node.args[0], targetVars) else 0.0
                        return readMegabuf(false, idx)
                    }
                    "gmegabuf" -> {
                        val idx = if (node.args.isNotEmpty()) evalNode(node.args[0], targetVars) else 0.0
                        return readMegabuf(true, idx)
                    }
                }

                val a = if (node.args.isNotEmpty()) evalNode(node.args[0], targetVars) else 0.0
                val b = if (node.args.size > 1) evalNode(node.args[1], targetVars) else 0.0
                val c = if (node.args.size > 2) evalNode(node.args[2], targetVars) else 0.0
                when (node.fn) {
                    "sin" -> sin(a)
                    "cos" -> cos(a)
                    "tan" -> tan(a).coerceIn(-1e4, 1e4)
                    "asin" -> asin(a.coerceIn(-1.0, 1.0))
                    "acos" -> acos(a.coerceIn(-1.0, 1.0))
                    "atan" -> atan(a)
                    "atan2" -> atan2(a, b)
                    "abs" -> abs(a)
                    "sqrt" -> if (a <= 0.0) 0.0 else sqrt(a)
                    "sqr" -> a * a
                    "pow" -> a.pow(b).let { if (it.isFinite()) it else 0.0 }
                    "exp" -> exp(a.coerceIn(-20.0, 20.0))
                    "log" -> if (a <= 1e-9) 0.0 else ln(a)
                    "log10" -> if (a <= 1e-9) 0.0 else log10(a)
                    "sigmoid" -> {
                        val denom = 1.0 + exp((-a * b).coerceIn(-20.0, 20.0))
                        if (denom == 0.0) 0.0 else 1.0 / denom
                    }
                    "min" -> min(a, b)
                    "max" -> max(a, b)
                    "clamp" -> a.coerceIn(min(b, c), max(b, c))
                    "int", "floor" -> floor(a)
                    "ceil" -> ceil(a)
                    "sign" -> sign(a)
                    "bor" -> if (a != 0.0 || b != 0.0) 1.0 else 0.0
                    "band" -> if (a != 0.0 && b != 0.0) 1.0 else 0.0
                    "bnot" -> if (a == 0.0) 1.0 else 0.0
                    "bitor" -> (a.toInt() or b.toInt()).toDouble()
                    "bitand" -> (a.toInt() and b.toInt()).toDouble()
                    "equal" -> if (abs(a - b) < 1e-9) 1.0 else 0.0
                    "above" -> if (a > b) 1.0 else 0.0
                    "below" -> if (a < b) 1.0 else 0.0
                    "rand" -> if (a <= 0.0) 0.0 else Random.nextDouble() * a
                    else -> 0.0
                }
            }
        }
    }

    private class Compiler(private val src: String) {
        private var pos = 0

        fun compile(): ExprNode = parseAssignment()

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }

        private fun match(ch: Char): Boolean {
            skipWs()
            if (pos < src.length && src[pos] == ch) {
                pos++
                return true
            }
            return false
        }

        private fun matchAssignEquals(): Boolean {
            skipWs()
            if (pos < src.length && src[pos] == '=') {
                val next = if (pos + 1 < src.length) src[pos + 1] else ' '
                if (next != '=') {
                    pos++
                    return true
                }
            }
            return false
        }

        private fun matchTwo(a: Char, b: Char): Boolean {
            skipWs()
            if (pos + 1 < src.length && src[pos] == a && src[pos + 1] == b) {
                pos += 2
                return true
            }
            return false
        }

        private fun parseAssignment(): ExprNode {
            val left = parseOr()
            if ((left is ExprNode.Var ||
                    (left is ExprNode.Call && (left.fn == "megabuf" || left.fn == "gmegabuf"))) &&
                matchAssignEquals()
            ) {
                val value = parseAssignment()
                return when (left) {
                    is ExprNode.Var -> ExprNode.Assign(left.name, value)
                    is ExprNode.Call -> ExprNode.MemAssign(
                        isGlobal = left.fn == "gmegabuf",
                        indexExpr = left.args.firstOrNull() ?: ExprNode.Num(0.0),
                        value = value
                    )
                    else -> left
                }
            }
            return left
        }

        private fun parseOr(): ExprNode {
            var left = parseAnd()
            while (matchTwo('|', '|') || match('|')) {
                left = ExprNode.Bin("||", left, parseAnd())
            }
            return left
        }

        private fun parseAnd(): ExprNode {
            var left = parseComparison()
            while (matchTwo('&', '&') || match('&')) {
                left = ExprNode.Bin("&&", left, parseComparison())
            }
            return left
        }

        private fun parseComparison(): ExprNode {
            var left = parseAdditive()
            while (true) {
                left = when {
                    matchTwo('=', '=') -> ExprNode.Bin("==", left, parseAdditive())
                    matchTwo('!', '=') -> ExprNode.Bin("!=", left, parseAdditive())
                    matchTwo('<', '=') -> ExprNode.Bin("<=", left, parseAdditive())
                    matchTwo('>', '=') -> ExprNode.Bin(">=", left, parseAdditive())
                    match('<') -> ExprNode.Bin("<", left, parseAdditive())
                    match('>') -> ExprNode.Bin(">", left, parseAdditive())
                    else -> return left
                }
            }
        }

        private fun parseAdditive(): ExprNode {
            var left = parseMultiplicative()
            while (true) {
                left = when {
                    match('+') -> ExprNode.Bin("+", left, parseMultiplicative())
                    match('-') -> ExprNode.Bin("-", left, parseMultiplicative())
                    else -> return left
                }
            }
        }

        private fun parseMultiplicative(): ExprNode {
            var left = parsePower()
            while (true) {
                left = when {
                    match('*') -> ExprNode.Bin("*", left, parsePower())
                    match('/') -> ExprNode.Bin("/", left, parsePower())
                    match('%') -> ExprNode.Bin("%", left, parsePower())
                    else -> return left
                }
            }
        }

        private fun parsePower(): ExprNode {
            val base = parseUnary()
            return if (match('^')) ExprNode.Bin("^", base, parsePower()) else base
        }

        private fun parseUnary(): ExprNode {
            return when {
                match('-') -> ExprNode.Unary('-', parseUnary())
                match('+') -> ExprNode.Unary('+', parseUnary())
                match('!') -> ExprNode.Unary('!', parseUnary())
                else -> parsePrimary()
            }
        }

        private fun parsePrimary(): ExprNode {
            skipWs()
            if (pos >= src.length) return ExprNode.Num(0.0)

            if (match('(')) {
                val inner = parseAssignment()
                match(')')
                return inner
            }

            val start = pos
            val ch = src[pos]
            if (ch.isDigit() || ch == '.') {
                while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
                // Parse optional scientific notation exponent: 1e-5, 2.5E+3, 1e4
                if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                    val expPos = pos
                    var look = pos + 1
                    if (look < src.length && (src[look] == '+' || src[look] == '-')) look++
                    if (look < src.length && src[look].isDigit()) {
                        while (look < src.length && src[look].isDigit()) look++
                        pos = look
                    } else {
                        pos = expPos
                    }
                }
                return ExprNode.Num(src.substring(start, pos).toDoubleOrNull() ?: 0.0)
            }

            if (ch.isLetter() || ch == '_') {
                while (pos < src.length && (src[pos].isLetterOrDigit() || src[pos] == '_')) pos++
                val ident = src.substring(start, pos).lowercase()
                skipWs()
                if (pos < src.length && src[pos] == '(') {
                    pos++
                    val args = mutableListOf<ExprNode>()
                    skipWs()
                    if (pos < src.length && src[pos] != ')') {
                        args.add(parseAssignment())
                        while (match(',')) {
                            args.add(parseAssignment())
                        }
                    }
                    match(')')
                    return ExprNode.Call(ident, args)
                }
                return ExprNode.Var(ident)
            }

            pos++
            return ExprNode.Num(0.0)
        }
    }
}
