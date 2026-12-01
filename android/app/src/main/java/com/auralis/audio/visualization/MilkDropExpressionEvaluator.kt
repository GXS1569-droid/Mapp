package com.auralis.audio.visualization

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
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
    val sides: Int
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
 * Evaluates MilkDrop EEL-style expressions using a pre-compiled AST so both
 * `per_frame` and high-frequency `wave_M_per_point` loops execute cleanly without
 * per-point string re-parsing or reflection.
 */
class MilkDropExpressionEvaluator {
    val vars: MutableMap<String, Double> = HashMap(96)

    private var initStmts: List<CompiledStatement> = emptyList()
    private var frameStmts: List<CompiledStatement> = emptyList()
    private var waveRuntimes: List<CompiledWaveRuntime> = emptyList()
    private var shapeRuntimes: List<CompiledShapeRuntime> = emptyList()

    fun reset(preset: ParsedMilkDropPreset) {
        vars.clear()
        vars["decay"] = preset.decay.toDouble()
        vars["gamma"] = preset.gammaAdj.toDouble()
        vars["wave_a"] = preset.waveAlpha.toDouble()
        vars["wave_scale"] = preset.waveScale.toDouble()
        vars["wave_mode"] = preset.waveMode.toDouble()
        vars["wave_r"] = preset.waveR.toDouble()
        vars["wave_g"] = preset.waveG.toDouble()
        vars["wave_b"] = preset.waveB.toDouble()
        vars["wave_x"] = preset.waveX.toDouble()
        vars["wave_y"] = preset.waveY.toDouble()
        vars["wave_mystery"] = 0.0
        vars["zoom"] = preset.zoom.toDouble()
        vars["rot"] = preset.rot.toDouble()
        vars["cx"] = preset.cx.toDouble()
        vars["cy"] = preset.cy.toDouble()
        vars["dx"] = preset.dx.toDouble()
        vars["dy"] = preset.dy.toDouble()
        vars["warp"] = preset.warp.toDouble()
        vars["sx"] = preset.sx.toDouble()
        vars["sy"] = preset.sy.toDouble()
        vars["mv_a"] = preset.motionVectorsAlpha.toDouble()
        vars["mv_r"] = 1.0
        vars["mv_g"] = 1.0
        vars["mv_b"] = 1.0
        vars["pi"] = PI
        for (i in 1..32) {
            vars["q$i"] = 0.0
        }

        initStmts = compileBlock(preset.initEquations)
        frameStmts = compileBlock(preset.perFrameEquations)
        executeBlock(initStmts, vars)

        waveRuntimes = preset.customWaves.map { wave ->
            val wVars = HashMap<String, Double>(64).apply {
                put("pi", PI)
                put("r", wave.r.toDouble())
                put("g", wave.g.toDouble())
                put("b", wave.b.toDouble())
                put("a", wave.a.toDouble())
                for (t in 1..8) put("t$t", 0.0)
            }
            val wInit = compileBlock(wave.initEquations)
            executeBlock(wInit, wVars)
            CompiledWaveRuntime(
                wave = wave,
                vars = wVars,
                perFrameStmts = compileBlock(wave.perFrameEquations),
                perPointStmts = compileBlock(wave.perPointEquations)
            )
        }

        shapeRuntimes = preset.customShapes.map { shape ->
            val sVars = HashMap<String, Double>(64).apply { put("pi", PI) }
            CompiledShapeRuntime(
                shape = shape,
                vars = sVars,
                perFrameStmts = compileBlock(shape.perFrameEquations)
            )
        }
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
        vars["decay"] = preset.decay.toDouble()
        vars["wave_a"] = preset.waveAlpha.toDouble()
        vars["wave_r"] = preset.waveR.toDouble()
        vars["wave_g"] = preset.waveG.toDouble()
        vars["wave_b"] = preset.waveB.toDouble()
        vars["wave_x"] = preset.waveX.toDouble()
        vars["wave_y"] = preset.waveY.toDouble()
        vars["zoom"] = preset.zoom.toDouble()
        vars["rot"] = preset.rot.toDouble()
        vars["cx"] = preset.cx.toDouble()
        vars["cy"] = preset.cy.toDouble()
        vars["dx"] = preset.dx.toDouble()
        vars["dy"] = preset.dy.toDouble()
        vars["warp"] = preset.warp.toDouble()
        vars["sx"] = preset.sx.toDouble()
        vars["sy"] = preset.sy.toDouble()

        vars["time"] = timeSec
        vars["frame"] = frameCount.toDouble()
        vars["fps"] = fps
        vars["bass"] = bass
        vars["mid"] = mid
        vars["treb"] = treb
        vars["bass_att"] = bassAtt
        vars["mid_att"] = midAtt
        vars["treb_att"] = trebAtt

        executeBlock(frameStmts, vars)
    }

    fun evaluateCustomShape(index: Int): EvaluatedCustomShape? {
        val rt = waveFindShape(index) ?: return null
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
        sv["x"] = s.x.toDouble()
        sv["y"] = s.y.toDouble()
        sv["rad"] = s.radius.toDouble()
        sv["ang"] = s.ang.toDouble()
        sv["r"] = s.r.toDouble()
        sv["g"] = s.g.toDouble()
        sv["b"] = s.b.toDouble()
        sv["a"] = s.a.toDouble()
        sv["r2"] = s.r2.toDouble()
        sv["g2"] = s.g2.toDouble()
        sv["b2"] = s.b2.toDouble()
        sv["a2"] = s.a2.toDouble()
        sv["sides"] = s.sides.toDouble()

        executeBlock(rt.perFrameStmts, sv)

        return EvaluatedCustomShape(
            x = (sv["x"] ?: s.x.toDouble()).toFloat().coerceIn(-0.5f, 1.5f),
            y = (sv["y"] ?: s.y.toDouble()).toFloat().coerceIn(-0.5f, 1.5f),
            radius = (sv["rad"] ?: s.radius.toDouble()).toFloat().coerceIn(0.01f, 2.0f),
            ang = (sv["ang"] ?: s.ang.toDouble()).toFloat(),
            r = (sv["r"] ?: s.r.toDouble()).toFloat().coerceIn(0f, 1f),
            g = (sv["g"] ?: s.g.toDouble()).toFloat().coerceIn(0f, 1f),
            b = (sv["b"] ?: s.b.toDouble()).toFloat().coerceIn(0f, 1f),
            a = (sv["a"] ?: s.a.toDouble()).toFloat().coerceIn(0f, 1f),
            sides = (sv["sides"] ?: s.sides.toDouble()).toInt().coerceIn(3, 100)
        )
    }

    fun evaluateCustomWavePoints(
        index: Int,
        waveL: FloatArray,
        waveR: FloatArray,
        maxPoints: Int = 256
    ): List<EvaluatedCustomWavePoint>? {
        val rt = waveRuntimes.find { it.wave.index == index } ?: return null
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

        executeBlock(rt.perFrameStmts, wv)
        if (rt.perPointStmts.isEmpty()) return null

        val count = min(w.samples, maxPoints)
        val out = ArrayList<EvaluatedCustomWavePoint>(count)
        val baseR = wv["r"] ?: w.r.toDouble()
        val baseG = wv["g"] ?: w.g.toDouble()
        val baseB = wv["b"] ?: w.b.toDouble()
        val baseA = wv["a"] ?: w.a.toDouble()
        val maxIdxL = max(0, waveL.size - 1)
        val maxIdxR = max(0, waveR.size - 1)

        for (i in 0 until count) {
            val sampleT = if (count <= 1) 0.0 else i.toDouble() / (count - 1).toDouble()
            val idxL = (sampleT * maxIdxL).toInt().coerceIn(0, maxIdxL)
            val idxR = (sampleT * maxIdxR).toInt().coerceIn(0, maxIdxR)
            val v1 = (waveL.getOrElse(idxL) { 0f } * w.scaling).toDouble()
            val v2 = (waveR.getOrElse(idxR) { 0f } * w.scaling).toDouble()

            wv["sample"] = sampleT
            wv["value1"] = v1
            wv["value2"] = v2
            wv["x"] = sampleT
            wv["y"] = 0.5 + v1 * 0.25
            wv["r"] = baseR
            wv["g"] = baseG
            wv["b"] = baseB
            wv["a"] = baseA

            executeBlock(rt.perPointStmts, wv)

            out.add(
                EvaluatedCustomWavePoint(
                    x = (wv["x"] ?: sampleT).toFloat().coerceIn(-0.5f, 1.5f),
                    y = (wv["y"] ?: 0.5).toFloat().coerceIn(-0.5f, 1.5f),
                    r = (wv["r"] ?: baseR).toFloat().coerceIn(0f, 1f),
                    g = (wv["g"] ?: baseG).toFloat().coerceIn(0f, 1f),
                    b = (wv["b"] ?: baseB).toFloat().coerceIn(0f, 1f),
                    a = (wv["a"] ?: baseA).toFloat().coerceIn(0f, 1f)
                )
            )
        }
        return out
    }

    private fun waveFindShape(index: Int): CompiledShapeRuntime? =
        shapeRuntimes.find { it.shape.index == index }

    fun evaluateBlock(lines: List<String>) {
        executeBlock(compileBlock(lines), vars)
    }

    fun evaluateExpression(expr: String): Double {
        return evalNode(Compiler(expr).compile(), vars)
    }

    fun getDouble(name: String, default: Double): Double {
        val v = vars[name] ?: return default
        return if (v.isFinite()) v else default
    }

    private data class CompiledWaveRuntime(
        val wave: ParsedCustomWave,
        val vars: MutableMap<String, Double>,
        val perFrameStmts: List<CompiledStatement>,
        val perPointStmts: List<CompiledStatement>
    )

    private data class CompiledShapeRuntime(
        val shape: ParsedCustomShape,
        val vars: MutableMap<String, Double>,
        val perFrameStmts: List<CompiledStatement>
    )

    private data class CompiledStatement(
        val target: String,
        val expr: ExprNode
    )

    private sealed class ExprNode {
        data class Num(val v: Double) : ExprNode()
        data class Var(val name: String) : ExprNode()
        data class Unary(val op: Char, val right: ExprNode) : ExprNode()
        data class Bin(val op: String, val left: ExprNode, val right: ExprNode) : ExprNode()
        data class Call(val fn: String, val args: List<ExprNode>) : ExprNode()
    }

    private fun compileBlock(lines: List<String>): List<CompiledStatement> {
        val out = mutableListOf<CompiledStatement>()
        for (line in lines) {
            val cleaned = line.substringBefore("//").trim()
            if (cleaned.isEmpty()) continue
            val statements = cleaned.split(';')
            for (stmt in statements) {
                val trimmed = stmt.trim()
                if (trimmed.isEmpty()) continue
                val eqIdx = findAssignmentEquals(trimmed)
                if (eqIdx > 0) {
                    val target = trimmed.substring(0, eqIdx).trim().lowercase()
                    val rhs = trimmed.substring(eqIdx + 1).trim()
                    if (target.isNotEmpty() && rhs.isNotEmpty()) {
                        out.add(CompiledStatement(target, Compiler(rhs).compile()))
                    }
                }
            }
        }
        return out
    }

    private fun executeBlock(statements: List<CompiledStatement>, targetVars: MutableMap<String, Double>) {
        for (st in statements) {
            val value = evalNode(st.expr, targetVars)
            if (value.isFinite()) {
                targetVars[st.target] = value.coerceIn(-1e6, 1e6)
            }
        }
    }

    private fun findAssignmentEquals(stmt: String): Int {
        var i = 0
        while (i < stmt.length) {
            if (stmt[i] == '=') {
                val prev = if (i > 0) stmt[i - 1] else ' '
                val next = if (i + 1 < stmt.length) stmt[i + 1] else ' '
                if (prev != '!' && prev != '<' && prev != '>' && prev != '=' && next != '=') {
                    return i
                }
            }
            i++
        }
        return -1
    }

    private fun evalNode(node: ExprNode, targetVars: Map<String, Double>): Double {
        return when (node) {
            is ExprNode.Num -> node.v
            is ExprNode.Var -> targetVars[node.name] ?: 0.0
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
                    "/" -> if (abs(r) < 1e-9) 0.0 else l / r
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
                    "min" -> min(a, b)
                    "max" -> max(a, b)
                    "clamp" -> a.coerceIn(min(b, c), max(b, c))
                    "int" -> floor(a)
                    "sign" -> sign(a)
                    "if" -> if (abs(a) > 1e-9) b else c
                    "bor" -> if (a != 0.0 || b != 0.0) 1.0 else 0.0
                    "band" -> if (a != 0.0 && b != 0.0) 1.0 else 0.0
                    "bnot" -> if (a == 0.0) 1.0 else 0.0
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

        fun compile(): ExprNode = parseOr()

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

        private fun matchTwo(a: Char, b: Char): Boolean {
            skipWs()
            if (pos + 1 < src.length && src[pos] == a && src[pos + 1] == b) {
                pos += 2
                return true
            }
            return false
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
                val inner = parseOr()
                match(')')
                return inner
            }

            val start = pos
            val ch = src[pos]
            if (ch.isDigit() || ch == '.') {
                while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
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
                        args.add(parseOr())
                        while (match(',')) {
                            args.add(parseOr())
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
