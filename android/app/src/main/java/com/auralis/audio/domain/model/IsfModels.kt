package com.auralis.audio.domain.model

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Kotlin Interactive Shader Format (ISF v2) metadata parser, expression evaluator,
 * GLES 3.0 compatibility validator, GLSL ES 3.00 adapter, and input value codec.
 *
 * Intentionally free of Android framework / org.json / OpenGL ES imports so every component
 * is deterministic and unit-testable on a standard JVM.
 */

enum class IsfInputType(val specName: String, val displayName: String) {
    FLOAT("float", "Float"),
    LONG("long", "Integer / Enum"),
    BOOL("bool", "Boolean"),
    POINT_2D("point2D", "2D Point"),
    COLOR("color", "Color"),
    IMAGE("image", "Image"),
    EVENT("event", "Event");

    companion object {
        fun fromSpecName(raw: String?): IsfInputType? {
            if (raw.isNullOrBlank()) return null
            val norm = raw.trim()
            return entries.firstOrNull { it.specName.equals(norm, ignoreCase = true) }
        }
    }
}

enum class IsfCompatibilityStatus(val displayName: String) {
    COMPATIBLE("Compatible"),
    COMPATIBLE_WITH_WARNINGS("Compatible (Warnings)"),
    UNSUPPORTED("Unsupported")
}

data class IsfInputDefinition(
    val name: String,
    val type: IsfInputType,
    val label: String = name,
    val defaultFloat: Float = 0.5f,
    val minFloat: Float = 0f,
    val maxFloat: Float = 1f,
    val identityFloat: Float? = null,
    val clampFloat: Boolean = false,
    val defaultLong: Int = 0,
    val minLong: Int = 0,
    val maxLong: Int = 10,
    val values: List<Int> = emptyList(),
    val labels: List<String> = emptyList(),
    val defaultBool: Boolean = false,
    val defaultPointX: Float = 0.5f,
    val defaultPointY: Float = 0.5f,
    val minPointX: Float = 0f,
    val minPointY: Float = 0f,
    val maxPointX: Float = 1f,
    val maxPointY: Float = 1f,
    val defaultColorR: Float = 1f,
    val defaultColorG: Float = 1f,
    val defaultColorB: Float = 1f,
    val defaultColorA: Float = 1f,
    val unsupportedAttributes: Map<String, String> = emptyMap()
) {
    fun defaultValue(): IsfInputValue = when (type) {
        IsfInputType.FLOAT -> IsfInputValue.FloatValue(defaultFloat.coerceIn(minFloat, maxFloat))
        IsfInputType.LONG -> {
            val clamped = if (values.isNotEmpty()) {
                if (defaultLong in values) defaultLong else values.first()
            } else {
                defaultLong.coerceIn(minLong, maxLong)
            }
            IsfInputValue.LongValue(clamped)
        }
        IsfInputType.BOOL -> IsfInputValue.BoolValue(defaultBool)
        IsfInputType.POINT_2D -> IsfInputValue.Point2DValue(
            x = defaultPointX.coerceIn(minPointX, maxPointX),
            y = defaultPointY.coerceIn(minPointY, maxPointY)
        )
        IsfInputType.COLOR -> IsfInputValue.ColorValue(
            r = defaultColorR.coerceIn(0f, 1f),
            g = defaultColorG.coerceIn(0f, 1f),
            b = defaultColorB.coerceIn(0f, 1f),
            a = defaultColorA.coerceIn(0f, 1f)
        )
        IsfInputType.IMAGE -> IsfInputValue.ImageValue(uriString = null, displayName = null)
        IsfInputType.EVENT -> IsfInputValue.EventValue(triggerCount = 0L)
    }
}

sealed interface IsfInputValue {
    data class FloatValue(val value: Float) : IsfInputValue
    data class LongValue(val value: Int) : IsfInputValue
    data class BoolValue(val value: Boolean) : IsfInputValue
    data class Point2DValue(val x: Float, val y: Float) : IsfInputValue
    data class ColorValue(val r: Float, val g: Float, val b: Float, val a: Float) : IsfInputValue
    data class ImageValue(val uriString: String? = null, val displayName: String? = null) : IsfInputValue
    data class EventValue(val triggerCount: Long = 0L) : IsfInputValue

    companion object {
        const val AUDIO_TEXTURE_URI = "auralis://audio_fft_wave"
        const val NOISE_TEXTURE_URI = "auralis://procedural_noise"
    }
}

data class IsfPassDefinition(
    val index: Int,
    val target: String? = null,
    val persistent: Boolean = false,
    val widthExpr: String? = null,
    val heightExpr: String? = null,
    val floatTarget: Boolean = false,
    val filter: ShaderTextureFilter = ShaderTextureFilter.LINEAR,
    val wrap: ShaderTextureWrap = ShaderTextureWrap.CLAMP,
    val extraAttributes: Map<String, String> = emptyMap()
)

data class IsfShaderMetadata(
    val isfVersion: String = "2",
    val isfvsn: String? = null,
    val description: String = "",
    val categories: List<String> = emptyList(),
    val credit: String = "",
    val inputs: List<IsfInputDefinition> = emptyList(),
    val passes: List<IsfPassDefinition> = emptyList(),
    val importedAssets: Map<String, String> = emptyMap(),
    val unsupportedTopLevelKeys: Map<String, String> = emptyMap()
) {
    fun effectivePasses(): List<IsfPassDefinition> {
        return passes.ifEmpty {
            listOf(IsfPassDefinition(index = 0, target = null, persistent = false))
        }
    }

    fun defaultInputValues(): Map<String, IsfInputValue> {
        val map = LinkedHashMap<String, IsfInputValue>(inputs.size)
        for (input in inputs) {
            map[input.name] = input.defaultValue()
        }
        return map
    }
}

data class IsfParsedDocument(
    val isValidMetadata: Boolean,
    val metadata: IsfShaderMetadata,
    val rawJsonHeader: String,
    val glslBody: String,
    val rawSource: String,
    val headerStartLine: Int,
    val headerEndLine: Int,
    val glslBodyStartLine: Int,
    val diagnostics: List<ShaderDiagnostic>,
    val compatibilityStatus: IsfCompatibilityStatus
) {
    fun hasErrors(): Boolean = diagnostics.any { it.isError }
}

/**
 * Pure Kotlin strict JSON AST & parser with line/column diagnostics so ISF metadata parsing
 * never depends on Android's `org.json` stub in JVM unit tests.
 */
sealed interface IsfJsonValue {
    data object NullValue : IsfJsonValue
    data class BoolValue(val value: Boolean) : IsfJsonValue
    data class NumberValue(val value: Double, val raw: String) : IsfJsonValue
    data class StringValue(val value: String) : IsfJsonValue
    data class ArrayValue(val items: List<IsfJsonValue>) : IsfJsonValue
    data class ObjectValue(val entries: LinkedHashMap<String, IsfJsonValue>) : IsfJsonValue

    fun asStringOrNull(): String? = when (this) {
        is StringValue -> value
        is NumberValue -> raw
        is BoolValue -> value.toString()
        else -> null
    }

    fun asDoubleOrNull(): Double? = (this as? NumberValue)?.value
    fun asFloatOrNull(): Float? = (this as? NumberValue)?.value?.toFloat()
    fun asIntOrNull(): Int? = (this as? NumberValue)?.value?.roundToInt()
    fun asBoolOrNull(): Boolean? = when (this) {
        is BoolValue -> value
        is NumberValue -> value != 0.0
        else -> null
    }
    fun asArrayOrNull(): ArrayValue? = this as? ArrayValue
    fun asObjectOrNull(): ObjectValue? = this as? ObjectValue

    fun compactSummary(): String = when (this) {
        NullValue -> "null"
        is BoolValue -> value.toString()
        is NumberValue -> raw
        is StringValue -> "\"${value.take(60)}\""
        is ArrayValue -> "[${items.size} items]"
        is ObjectValue -> "{${entries.keys.joinToString(", ").take(80)}}"
    }
}

class IsfJsonParseException(
    val line: Int,
    val column: Int,
    override val message: String
) : RuntimeException("Line $line, Col $column: $message")

object IsfJsonParser {
    fun parse(input: String): IsfJsonValue {
        val reader = Reader(input)
        reader.skipWhitespace()
        if (reader.isEof()) {
            throw IsfJsonParseException(reader.line, reader.col, "Empty JSON metadata block.")
        }
        val value = reader.readValue()
        reader.skipWhitespace()
        if (!reader.isEof()) {
            throw IsfJsonParseException(
                reader.line,
                reader.col,
                "Unexpected trailing token '${reader.peek()}' after JSON object."
            )
        }
        return value
    }

    private class Reader(private val text: String) {
        var pos: Int = 0
        var line: Int = 1
        var col: Int = 1

        fun isEof(): Boolean = pos >= text.length
        fun peek(): Char = if (pos < text.length) text[pos] else '\u0000'

        private fun advance(): Char {
            val ch = text[pos++]
            if (ch == '\n') {
                line++
                col = 1
            } else {
                col++
            }
            return ch
        }

        fun skipWhitespace() {
            while (!isEof()) {
                val c = peek()
                if (c == ' ' || c == '\t' || c == '\r' || c == '\n') {
                    advance()
                } else {
                    break
                }
            }
        }

        fun readValue(): IsfJsonValue {
            skipWhitespace()
            if (isEof()) {
                throw IsfJsonParseException(line, col, "Unexpected end of JSON input.")
            }
            return when (val c = peek()) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> IsfJsonValue.StringValue(readString())
                't', 'f' -> readBoolean()
                'n' -> readNull()
                '-', in '0'..'9' -> readNumber()
                else -> throw IsfJsonParseException(line, col, "Unexpected character '$c' in JSON.")
            }
        }

        private fun readObject(): IsfJsonValue.ObjectValue {
            val startLine = line
            val startCol = col
            expect('{')
            skipWhitespace()
            val map = LinkedHashMap<String, IsfJsonValue>()
            if (!isEof() && peek() == '}') {
                advance()
                return IsfJsonValue.ObjectValue(map)
            }
            while (true) {
                skipWhitespace()
                if (isEof()) {
                    throw IsfJsonParseException(startLine, startCol, "Unterminated JSON object.")
                }
                if (peek() != '"') {
                    throw IsfJsonParseException(line, col, "Expected string key in JSON object, found '${peek()}'.")
                }
                val key = readString()
                skipWhitespace()
                expect(':')
                val value = readValue()
                map[key] = value
                skipWhitespace()
                if (isEof()) {
                    throw IsfJsonParseException(startLine, startCol, "Unterminated JSON object.")
                }
                when (val sep = peek()) {
                    ',' -> {
                        advance()
                        skipWhitespace()
                        // Allow trailing comma gracefully with no silent loss? Strict ISF JSON should fail on trailing comma
                        if (!isEof() && peek() == '}') {
                            throw IsfJsonParseException(line, col, "Trailing comma before '}' is invalid JSON.")
                        }
                    }
                    '}' -> {
                        advance()
                        return IsfJsonValue.ObjectValue(map)
                    }
                    else -> throw IsfJsonParseException(line, col, "Expected ',' or '}' in JSON object, found '$sep'.")
                }
            }
        }

        private fun readArray(): IsfJsonValue.ArrayValue {
            val startLine = line
            val startCol = col
            expect('[')
            skipWhitespace()
            val items = mutableListOf<IsfJsonValue>()
            if (!isEof() && peek() == ']') {
                advance()
                return IsfJsonValue.ArrayValue(items)
            }
            while (true) {
                items += readValue()
                skipWhitespace()
                if (isEof()) {
                    throw IsfJsonParseException(startLine, startCol, "Unterminated JSON array.")
                }
                when (val sep = peek()) {
                    ',' -> {
                        advance()
                        skipWhitespace()
                        if (!isEof() && peek() == ']') {
                            throw IsfJsonParseException(line, col, "Trailing comma before ']' is invalid JSON.")
                        }
                    }
                    ']' -> {
                        advance()
                        return IsfJsonValue.ArrayValue(items)
                    }
                    else -> throw IsfJsonParseException(line, col, "Expected ',' or ']' in JSON array, found '$sep'.")
                }
            }
        }

        private fun readString(): String {
            val startLine = line
            val startCol = col
            expect('"')
            val sb = StringBuilder()
            while (!isEof()) {
                val c = advance()
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (isEof()) {
                            throw IsfJsonParseException(line, col, "Unterminated escape sequence in JSON string.")
                        }
                        when (val esc = advance()) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > text.length) {
                                    throw IsfJsonParseException(line, col, "Incomplete \\uXXXX unicode escape.")
                                }
                                val hex = text.substring(pos, pos + 4)
                                val code = hex.toIntOrNull(16)
                                    ?: throw IsfJsonParseException(line, col, "Invalid \\u$hex escape.")
                                repeat(4) { advance() }
                                sb.append(code.toChar())
                            }
                            else -> throw IsfJsonParseException(line, col, "Invalid JSON escape '\\$esc'.")
                        }
                    }
                    else -> {
                        if (c.code < 0x20) {
                            throw IsfJsonParseException(line, col, "Unescaped control character in JSON string.")
                        }
                        sb.append(c)
                    }
                }
            }
            throw IsfJsonParseException(startLine, startCol, "Unterminated JSON string.")
        }

        private fun readBoolean(): IsfJsonValue.BoolValue {
            return if (text.startsWith("true", pos)) {
                repeat(4) { advance() }
                IsfJsonValue.BoolValue(true)
            } else if (text.startsWith("false", pos)) {
                repeat(5) { advance() }
                IsfJsonValue.BoolValue(false)
            } else {
                throw IsfJsonParseException(line, col, "Invalid boolean literal in JSON.")
            }
        }

        private fun readNull(): IsfJsonValue.NullValue {
            if (text.startsWith("null", pos)) {
                repeat(4) { advance() }
                return IsfJsonValue.NullValue
            }
            throw IsfJsonParseException(line, col, "Invalid null literal in JSON.")
        }

        private fun readNumber(): IsfJsonValue.NumberValue {
            val start = pos
            val startLine = line
            val startCol = col
            if (peek() == '-') advance()
            if (isEof() || peek() !in '0'..'9') {
                throw IsfJsonParseException(startLine, startCol, "Invalid number in JSON.")
            }
            if (peek() == '0') {
                advance()
            } else {
                while (!isEof() && peek() in '0'..'9') advance()
            }
            if (!isEof() && peek() == '.') {
                advance()
                if (isEof() || peek() !in '0'..'9') {
                    throw IsfJsonParseException(line, col, "Expected digit after decimal point.")
                }
                while (!isEof() && peek() in '0'..'9') advance()
            }
            if (!isEof() && (peek() == 'e' || peek() == 'E')) {
                advance()
                if (!isEof() && (peek() == '+' || peek() == '-')) advance()
                if (isEof() || peek() !in '0'..'9') {
                    throw IsfJsonParseException(line, col, "Expected exponent digits in JSON number.")
                }
                while (!isEof() && peek() in '0'..'9') advance()
            }
            val raw = text.substring(start, pos)
            val num = raw.toDoubleOrNull()
                ?: throw IsfJsonParseException(startLine, startCol, "Unparseable JSON number '$raw'.")
            if (!num.isFinite()) {
                throw IsfJsonParseException(startLine, startCol, "Non-finite JSON number '$raw'.")
            }
            return IsfJsonValue.NumberValue(num, raw)
        }

        private fun expect(expected: Char) {
            if (isEof() || peek() != expected) {
                throw IsfJsonParseException(
                    line,
                    col,
                    "Expected '$expected', found '${if (isEof()) "EOF" else peek()}'."
                )
            }
            advance()
        }
    }
}

/**
 * Parses ISF `.fs` shader files into structured [IsfParsedDocument]s with full metadata preservation,
 * strict diagnostics for malformed headers or unsupported fields, and GLES 3.0 validation.
 */
object IsfMetadataParser {

    private val SUPPORTED_TOP_LEVEL_KEYS = setOf(
        "ISF_VERSION",
        "ISFVSN",
        "VSN",
        "DESCRIPTION",
        "CATEGORIES",
        "CREDIT",
        "INPUTS",
        "PASSES",
        "IMPORTED"
    )

    private val SUPPORTED_INPUT_KEYS = setOf(
        "NAME", "TYPE", "LABEL", "DEFAULT", "MIN", "MAX",
        "IDENTITY", "VALUES", "LABELS", "CLAMP"
    )

    private val SUPPORTED_PASS_KEYS = setOf(
        "TARGET", "PERSISTENT", "WIDTH", "HEIGHT", "FLOAT", "FILTER", "WRAP"
    )

    private val VALID_GLSL_IDENT = Regex("""^[A-Za-z_][A-Za-z0-9_]*$""")

    fun parse(rawSource: String): IsfParsedDocument {
        val normalized = rawSource.replace("\r\n", "\n")
        val diagnostics = mutableListOf<ShaderDiagnostic>()

        if (normalized.isBlank()) {
            diagnostics += ShaderDiagnostic(
                stage = "ISF_META",
                lineNumber = 1,
                message = "ISF shader source is empty.",
                isError = true
            )
            return IsfParsedDocument(
                isValidMetadata = false,
                metadata = IsfShaderMetadata(),
                rawJsonHeader = "",
                glslBody = "",
                rawSource = normalized,
                headerStartLine = 1,
                headerEndLine = 1,
                glslBodyStartLine = 1,
                diagnostics = diagnostics,
                compatibilityStatus = IsfCompatibilityStatus.UNSUPPORTED
            )
        }

        val headerExtract = extractLeadingJsonHeader(normalized)
        if (headerExtract.errorMessage != null) {
            diagnostics += ShaderDiagnostic(
                stage = "ISF_META",
                lineNumber = headerExtract.startLine,
                message = headerExtract.errorMessage,
                isError = true
            )
            return IsfParsedDocument(
                isValidMetadata = false,
                metadata = IsfShaderMetadata(),
                rawJsonHeader = headerExtract.rawJson,
                glslBody = headerExtract.glslBody,
                rawSource = normalized,
                headerStartLine = headerExtract.startLine,
                headerEndLine = headerExtract.endLine,
                glslBodyStartLine = headerExtract.bodyStartLine,
                diagnostics = diagnostics,
                compatibilityStatus = IsfCompatibilityStatus.UNSUPPORTED
            )
        }

        val rootObj = try {
            val parsed = IsfJsonParser.parse(headerExtract.rawJson)
            parsed.asObjectOrNull() ?: run {
                diagnostics += ShaderDiagnostic(
                    stage = "ISF_META",
                    lineNumber = headerExtract.startLine,
                    message = "ISF metadata header must be a JSON object {...}.",
                    isError = true
                )
                null
            }
        } catch (ex: IsfJsonParseException) {
            diagnostics += ShaderDiagnostic(
                stage = "ISF_META",
                lineNumber = headerExtract.startLine + ex.line - 1,
                message = "Malformed ISF JSON metadata (col ${ex.column}): ${ex.message}",
                isError = true
            )
            null
        }

        if (rootObj == null) {
            return IsfParsedDocument(
                isValidMetadata = false,
                metadata = IsfShaderMetadata(),
                rawJsonHeader = headerExtract.rawJson,
                glslBody = headerExtract.glslBody,
                rawSource = normalized,
                headerStartLine = headerExtract.startLine,
                headerEndLine = headerExtract.endLine,
                glslBodyStartLine = headerExtract.bodyStartLine,
                diagnostics = diagnostics,
                compatibilityStatus = IsfCompatibilityStatus.UNSUPPORTED
            )
        }

        val entries = rootObj.entries

        val isfVersion = entries["ISF_VERSION"]?.asStringOrNull()
            ?: entries["ISFVSN"]?.asStringOrNull()
            ?: "2"
        val isfvsn = entries["ISFVSN"]?.asStringOrNull() ?: entries["ISF_VERSION"]?.asStringOrNull()
        val description = entries["DESCRIPTION"]?.asStringOrNull().orEmpty()
        val credit = entries["CREDIT"]?.asStringOrNull().orEmpty()

        val categories = mutableListOf<String>()
        entries["CATEGORIES"]?.let { catVal ->
            val arr = catVal.asArrayOrNull()
            if (arr == null) {
                diagnostics += ShaderDiagnostic(
                    stage = "ISF_META",
                    lineNumber = headerExtract.startLine,
                    message = "ISF 'CATEGORIES' must be an array of strings.",
                    isError = false
                )
            } else {
                for (item in arr.items) {
                    val str = item.asStringOrNull()
                    if (str != null) {
                        categories += str
                    } else {
                        diagnostics += ShaderDiagnostic(
                            stage = "ISF_META",
                            lineNumber = headerExtract.startLine,
                            message = "Non-string entry in ISF 'CATEGORIES': ${item.compactSummary()}",
                            isError = false
                        )
                    }
                }
            }
        }

        // Preserve IMPORTED asset declarations as diagnostics (never silently discarded)
        val importedAssets = LinkedHashMap<String, String>()
        entries["IMPORTED"]?.let { importedVal ->
            val obj = importedVal.asObjectOrNull()
            if (obj == null) {
                diagnostics += ShaderDiagnostic(
                    stage = "ISF_META",
                    lineNumber = headerExtract.startLine,
                    message = "ISF 'IMPORTED' must be a JSON object.",
                    isError = true
                )
            } else {
                for ((assetName, assetDesc) in obj.entries) {
                    val pathValue = assetDesc.asObjectOrNull()?.let { descObj ->
                        descObj.entries["PATH"]?.asStringOrNull()
                            ?: descObj.entries["path"]?.asStringOrNull()
                    } ?: assetDesc.asStringOrNull()
                    importedAssets[assetName] = pathValue?.trim()?.takeIf { it.isNotEmpty() }
                        ?: assetDesc.compactSummary()
                }
                if (importedAssets.isNotEmpty()) {
                    diagnostics += ShaderDiagnostic(
                        stage = "ISF_COMPAT",
                        lineNumber = headerExtract.startLine,
                        message = "Bundled external 'IMPORTED' assets (${importedAssets.keys.joinToString(", ")}) are not embedded in standalone .fs files; fallback texture will be used unless mapped.",
                        isError = false
                    )
                }
            }
        }

        // Preserve any unrecognized top-level metadata keys
        val unsupportedTopLevel = LinkedHashMap<String, String>()
        for ((key, value) in entries) {
            if (key !in SUPPORTED_TOP_LEVEL_KEYS) {
                unsupportedTopLevel[key] = value.asStringOrNull() ?: value.compactSummary()
                diagnostics += ShaderDiagnostic(
                    stage = "ISF_META",
                    lineNumber = headerExtract.startLine,
                    message = "Unsupported or custom ISF top-level metadata key '$key' preserved (${value.compactSummary()}).",
                    isError = false
                )
            }
        }

        val parsedInputs = parseInputs(entries["INPUTS"], headerExtract.startLine, diagnostics)
        val parsedPasses = parsePasses(entries["PASSES"], headerExtract.startLine, diagnostics)

        val metadata = IsfShaderMetadata(
            isfVersion = isfVersion,
            isfvsn = isfvsn,
            description = description,
            categories = categories,
            credit = credit,
            inputs = parsedInputs,
            passes = parsedPasses,
            importedAssets = importedAssets,
            unsupportedTopLevelKeys = unsupportedTopLevel
        )

        val initialDoc = IsfParsedDocument(
            isValidMetadata = diagnostics.none { it.isError },
            metadata = metadata,
            rawJsonHeader = headerExtract.rawJson,
            glslBody = headerExtract.glslBody,
            rawSource = normalized,
            headerStartLine = headerExtract.startLine,
            headerEndLine = headerExtract.endLine,
            glslBodyStartLine = headerExtract.bodyStartLine,
            diagnostics = diagnostics,
            compatibilityStatus = IsfCompatibilityStatus.COMPATIBLE
        )

        val compatReport = IsfCompatibilityAnalyzer.validate(initialDoc)
        val allDiagnostics = diagnostics + compatReport.diagnostics
        val finalStatus = when {
            allDiagnostics.any { it.isError } -> IsfCompatibilityStatus.UNSUPPORTED
            allDiagnostics.any { !it.isError } -> IsfCompatibilityStatus.COMPATIBLE_WITH_WARNINGS
            else -> IsfCompatibilityStatus.COMPATIBLE
        }

        return initialDoc.copy(
            isValidMetadata = !allDiagnostics.any { it.isError && it.stage == "ISF_META" },
            diagnostics = allDiagnostics,
            compatibilityStatus = finalStatus
        )
    }

    private fun parseInputs(
        inputsVal: IsfJsonValue?,
        headerLine: Int,
        diagnostics: MutableList<ShaderDiagnostic>
    ): List<IsfInputDefinition> {
        if (inputsVal == null) return emptyList()
        val arr = inputsVal.asArrayOrNull()
        if (arr == null) {
            diagnostics += ShaderDiagnostic(
                stage = "ISF_META",
                lineNumber = headerLine,
                message = "ISF 'INPUTS' must be a JSON array.",
                isError = true
            )
            return emptyList()
        }

        val results = mutableListOf<IsfInputDefinition>()
        val seenNames = HashSet<String>()

        for ((idx, item) in arr.items.withIndex()) {
            val obj = item.asObjectOrNull()
            if (obj == null) {
                diagnostics += ShaderDiagnostic(
                    stage = "ISF_META",
                    lineNumber = headerLine,
                    message = "INPUTS[$idx] must be a JSON object.",
                    isError = true
                )
                continue
            }
            val map = obj.entries
            val name = map["NAME"]?.asStringOrNull()?.trim().orEmpty()
            if (name.isEmpty()) {
                diagnostics += ShaderDiagnostic(
                    stage = "ISF_META",
                    lineNumber = headerLine,
                    message = "INPUTS[$idx] is missing required 'NAME' field.",
                    isError = true
                )
                continue
            }
            if (!VALID_GLSL_IDENT.matches(name)) {
                diagnostics += ShaderDiagnostic(
                    stage = "ISF_META",
                    lineNumber = headerLine,
                    message = "ISF input name '$name' is not a valid GLSL identifier.",
                    isError = true
                )
                continue
            }
            if (!seenNames.add(name)) {
                diagnostics += ShaderDiagnostic(
                    stage = "ISF_META",
                    lineNumber = headerLine,
                    message = "Duplicate ISF input name '$name'.",
                    isError = true
                )
                continue
            }

            val rawType = map["TYPE"]?.asStringOrNull()
            val type = IsfInputType.fromSpecName(rawType)
            if (type == null) {
                diagnostics += ShaderDiagnostic(
                    stage = "ISF_META",
                    lineNumber = headerLine,
                    message = "Input '$name' has missing or unsupported TYPE '${rawType ?: "<missing>"}'.",
                    isError = true
                )
                continue
            }

            val label = map["LABEL"]?.asStringOrNull()?.takeIf { it.isNotBlank() } ?: name
            val extraAttrs = LinkedHashMap<String, String>()
            for ((k, v) in map) {
                if (k !in SUPPORTED_INPUT_KEYS) {
                    extraAttrs[k] = v.asStringOrNull() ?: v.compactSummary()
                    diagnostics += ShaderDiagnostic(
                        stage = "ISF_META",
                        lineNumber = headerLine,
                        message = "Input '$name' contains extra metadata attribute '$k' = ${v.compactSummary()}.",
                        isError = false
                    )
                }
            }

            results += when (type) {
                IsfInputType.FLOAT -> parseFloatInput(name, label, map, extraAttrs, headerLine, diagnostics)
                IsfInputType.LONG -> parseLongInput(name, label, map, extraAttrs, headerLine, diagnostics)
                IsfInputType.BOOL -> parseBoolInput(name, label, map, extraAttrs, headerLine, diagnostics)
                IsfInputType.POINT_2D -> parsePoint2DInput(name, label, map, extraAttrs, headerLine, diagnostics)
                IsfInputType.COLOR -> parseColorInput(name, label, map, extraAttrs, headerLine, diagnostics)
                IsfInputType.IMAGE -> IsfInputDefinition(
                    name = name,
                    type = IsfInputType.IMAGE,
                    label = label,
                    unsupportedAttributes = extraAttrs
                )
                IsfInputType.EVENT -> IsfInputDefinition(
                    name = name,
                    type = IsfInputType.EVENT,
                    label = label,
                    unsupportedAttributes = extraAttrs
                )
            }
        }
        return results
    }

    private fun parseFloatInput(
        name: String,
        label: String,
        map: Map<String, IsfJsonValue>,
        extra: Map<String, String>,
        headerLine: Int,
        diagnostics: MutableList<ShaderDiagnostic>
    ): IsfInputDefinition {
        var minVal = map["MIN"]?.asFloatOrNull() ?: 0f
        var maxVal = map["MAX"]?.asFloatOrNull() ?: 1f
        if (map["MIN"] != null && map["MIN"]?.asFloatOrNull() == null) {
            diagnostics += ShaderDiagnostic("ISF_META", headerLine, "Float input '$name' has non-numeric MIN.", isError = true)
        }
        if (map["MAX"] != null && map["MAX"]?.asFloatOrNull() == null) {
            diagnostics += ShaderDiagnostic("ISF_META", headerLine, "Float input '$name' has non-numeric MAX.", isError = true)
        }
        if (minVal > maxVal) {
            diagnostics += ShaderDiagnostic("ISF_META", headerLine, "Float input '$name' has MIN ($minVal) > MAX ($maxVal).", isError = true)
            val tmp = minVal; minVal = maxVal; maxVal = tmp
        }
        val rawDefault = map["DEFAULT"]?.asFloatOrNull()
        if (map["DEFAULT"] != null && rawDefault == null) {
            diagnostics += ShaderDiagnostic("ISF_META", headerLine, "Float input '$name' has non-numeric DEFAULT.", isError = true)
        }
        val defVal = (rawDefault ?: ((minVal + maxVal) * 0.5f)).coerceIn(minVal, maxVal)
        val identity = map["IDENTITY"]?.asFloatOrNull()
        val clamp = map["CLAMP"]?.asBoolOrNull() ?: false
        return IsfInputDefinition(
            name = name,
            type = IsfInputType.FLOAT,
            label = label,
            defaultFloat = defVal,
            minFloat = minVal,
            maxFloat = maxVal,
            identityFloat = identity,
            clampFloat = clamp,
            unsupportedAttributes = extra
        )
    }

    private fun parseLongInput(
        name: String,
        label: String,
        map: Map<String, IsfJsonValue>,
        extra: Map<String, String>,
        headerLine: Int,
        diagnostics: MutableList<ShaderDiagnostic>
    ): IsfInputDefinition {
        val values = mutableListOf<Int>()
        map["VALUES"]?.let { v ->
            val arr = v.asArrayOrNull()
            if (arr == null) {
                diagnostics += ShaderDiagnostic("ISF_META", headerLine, "Long input '$name' VALUES must be an array.", isError = true)
            } else {
                for (el in arr.items) {
                    val intVal = el.asIntOrNull()
                    if (intVal != null) values += intVal
                    else diagnostics += ShaderDiagnostic("ISF_META", headerLine, "Long input '$name' VALUES contains non-integer ${el.compactSummary()}.", isError = true)
                }
            }
        }
        val labels = mutableListOf<String>()
        map["LABELS"]?.let { l ->
            val arr = l.asArrayOrNull()
            if (arr == null) {
                diagnostics += ShaderDiagnostic("ISF_META", headerLine, "Long input '$name' LABELS must be an array.", isError = true)
            } else {
                for (el in arr.items) {
                    labels += el.asStringOrNull() ?: el.compactSummary()
                }
            }
        }
        if (values.isNotEmpty() && labels.isNotEmpty() && values.size != labels.size) {
            diagnostics += ShaderDiagnostic(
                stage = "ISF_META",
                lineNumber = headerLine,
                message = "Long input '$name' has mismatched VALUES (${values.size}) and LABELS (${labels.size}) lengths.",
                isError = false
            )
        }

        var minVal = map["MIN"]?.asIntOrNull() ?: values.minOrNull() ?: 0
        var maxVal = map["MAX"]?.asIntOrNull() ?: values.maxOrNull() ?: 10
        if (minVal > maxVal) {
            diagnostics += ShaderDiagnostic("ISF_META", headerLine, "Long input '$name' has MIN ($minVal) > MAX ($maxVal).", isError = true)
            val tmp = minVal; minVal = maxVal; maxVal = tmp
        }
        val rawDef = map["DEFAULT"]?.asIntOrNull()
        if (map["DEFAULT"] != null && rawDef == null) {
            diagnostics += ShaderDiagnostic("ISF_META", headerLine, "Long input '$name' has non-integer DEFAULT.", isError = true)
        }
        val defVal = when {
            rawDef != null && values.isNotEmpty() -> if (rawDef in values) rawDef else values.first()
            rawDef != null -> rawDef.coerceIn(minVal, maxVal)
            values.isNotEmpty() -> values.first()
            else -> minVal
        }
        return IsfInputDefinition(
            name = name,
            type = IsfInputType.LONG,
            label = label,
            defaultLong = defVal,
            minLong = minVal,
            maxLong = maxVal,
            values = values,
            labels = labels,
            unsupportedAttributes = extra
        )
    }

    private fun parseBoolInput(
        name: String,
        label: String,
        map: Map<String, IsfJsonValue>,
        extra: Map<String, String>,
        headerLine: Int,
        diagnostics: MutableList<ShaderDiagnostic>
    ): IsfInputDefinition {
        val rawDef = map["DEFAULT"]
        val defBool = when (rawDef) {
            null -> false
            else -> rawDef.asBoolOrNull() ?: run {
                diagnostics += ShaderDiagnostic("ISF_META", headerLine, "Bool input '$name' has invalid DEFAULT.", isError = true)
                false
            }
        }
        return IsfInputDefinition(
            name = name,
            type = IsfInputType.BOOL,
            label = label,
            defaultBool = defBool,
            unsupportedAttributes = extra
        )
    }

    private fun parsePoint2DInput(
        name: String,
        label: String,
        map: Map<String, IsfJsonValue>,
        extra: Map<String, String>,
        headerLine: Int,
        diagnostics: MutableList<ShaderDiagnostic>
    ): IsfInputDefinition {
        fun readVec2(key: String, fallback: Pair<Float, Float>): Pair<Float, Float> {
            val v = map[key] ?: return fallback
            val arr = v.asArrayOrNull()
            if (arr != null && arr.items.size >= 2) {
                val x = arr.items[0].asFloatOrNull()
                val y = arr.items[1].asFloatOrNull()
                if (x != null && y != null) return x to y
            }
            diagnostics += ShaderDiagnostic(
                stage = "ISF_META",
                lineNumber = headerLine,
                message = "Point2D input '$name' $key must be a 2-number array [x, y].",
                isError = true
            )
            return fallback
        }

        var (minX, minY) = readVec2("MIN", 0f to 0f)
        var (maxX, maxY) = readVec2("MAX", 1f to 1f)
        if (minX > maxX) {
            diagnostics += ShaderDiagnostic("ISF_META", headerLine, "Point2D '$name' MIN.x > MAX.x.", isError = true)
            val t = minX; minX = maxX; maxX = t
        }
        if (minY > maxY) {
            diagnostics += ShaderDiagnostic("ISF_META", headerLine, "Point2D '$name' MIN.y > MAX.y.", isError = true)
            val t = minY; minY = maxY; maxY = t
        }
        val (defX, defY) = readVec2("DEFAULT", ((minX + maxX) * 0.5f) to ((minY + maxY) * 0.5f))
        return IsfInputDefinition(
            name = name,
            type = IsfInputType.POINT_2D,
            label = label,
            defaultPointX = defX.coerceIn(minX, maxX),
            defaultPointY = defY.coerceIn(minY, maxY),
            minPointX = minX,
            minPointY = minY,
            maxPointX = maxX,
            maxPointY = maxY,
            unsupportedAttributes = extra
        )
    }

    private fun parseColorInput(
        name: String,
        label: String,
        map: Map<String, IsfJsonValue>,
        extra: Map<String, String>,
        headerLine: Int,
        diagnostics: MutableList<ShaderDiagnostic>
    ): IsfInputDefinition {
        var r = 1f; var g = 1f; var b = 1f; var a = 1f
        map["DEFAULT"]?.let { defVal ->
            val arr = defVal.asArrayOrNull()
            if (arr != null && arr.items.size in 3..4) {
                val rf = arr.items[0].asFloatOrNull()
                val gf = arr.items[1].asFloatOrNull()
                val bf = arr.items[2].asFloatOrNull()
                val af = if (arr.items.size == 4) arr.items[3].asFloatOrNull() else 1f
                if (rf != null && gf != null && bf != null && af != null) {
                    r = rf.coerceIn(0f, 1f)
                    g = gf.coerceIn(0f, 1f)
                    b = bf.coerceIn(0f, 1f)
                    a = af.coerceIn(0f, 1f)
                } else {
                    diagnostics += ShaderDiagnostic("ISF_META", headerLine, "Color input '$name' DEFAULT contains non-numeric channel.", isError = true)
                }
            } else {
                diagnostics += ShaderDiagnostic("ISF_META", headerLine, "Color input '$name' DEFAULT must be [r, g, b, a].", isError = true)
            }
        }
        return IsfInputDefinition(
            name = name,
            type = IsfInputType.COLOR,
            label = label,
            defaultColorR = r,
            defaultColorG = g,
            defaultColorB = b,
            defaultColorA = a,
            unsupportedAttributes = extra
        )
    }

    private fun parsePasses(
        passesVal: IsfJsonValue?,
        headerLine: Int,
        diagnostics: MutableList<ShaderDiagnostic>
    ): List<IsfPassDefinition> {
        if (passesVal == null) return emptyList()
        val arr = passesVal.asArrayOrNull()
        if (arr == null) {
            diagnostics += ShaderDiagnostic("ISF_META", headerLine, "ISF 'PASSES' must be a JSON array.", isError = true)
            return emptyList()
        }

        val results = mutableListOf<IsfPassDefinition>()
        val seenTargets = HashSet<String>()

        for ((idx, item) in arr.items.withIndex()) {
            val obj = item.asObjectOrNull()
            if (obj == null) {
                diagnostics += ShaderDiagnostic("ISF_META", headerLine, "PASSES[$idx] must be a JSON object.", isError = true)
                continue
            }
            val map = obj.entries
            val target = map["TARGET"]?.asStringOrNull()?.trim()?.takeIf { it.isNotEmpty() }
            if (target != null) {
                if (!VALID_GLSL_IDENT.matches(target)) {
                    diagnostics += ShaderDiagnostic(
                        stage = "ISF_META",
                        lineNumber = headerLine,
                        message = "PASSES[$idx] TARGET '$target' is not a valid GLSL identifier.",
                        isError = true
                    )
                } else if (!seenTargets.add(target)) {
                    diagnostics += ShaderDiagnostic(
                        stage = "ISF_META",
                        lineNumber = headerLine,
                        message = "Duplicate ISF PASSES TARGET '$target'.",
                        isError = true
                    )
                }
            }

            val persistent = map["PERSISTENT"]?.asBoolOrNull() ?: false
            val floatTarget = map["FLOAT"]?.asBoolOrNull() ?: false
            val widthExpr = map["WIDTH"]?.asStringOrNull()?.trim()?.takeIf { it.isNotEmpty() }
            val heightExpr = map["HEIGHT"]?.asStringOrNull()?.trim()?.takeIf { it.isNotEmpty() }

            if (persistent && target == null) {
                diagnostics += ShaderDiagnostic(
                    stage = "ISF_META",
                    lineNumber = headerLine,
                    message = "PASSES[$idx] sets PERSISTENT=true without a TARGET name; feedback buffer cannot be addressed.",
                    isError = true
                )
            }

            val filter = when (val rawFilter = map["FILTER"]?.asStringOrNull()?.trim()?.uppercase()) {
                null, "LINEAR" -> ShaderTextureFilter.LINEAR
                "NEAREST" -> ShaderTextureFilter.NEAREST
                else -> {
                    diagnostics += ShaderDiagnostic(
                        stage = "ISF_META",
                        lineNumber = headerLine,
                        message = "PASSES[$idx] unsupported FILTER '$rawFilter'; falling back to LINEAR.",
                        isError = false
                    )
                    ShaderTextureFilter.LINEAR
                }
            }

            val wrap = when (val rawWrap = map["WRAP"]?.asStringOrNull()?.trim()?.uppercase()) {
                null, "CLAMP", "CLAMP_TO_EDGE" -> ShaderTextureWrap.CLAMP
                "REPEAT" -> ShaderTextureWrap.REPEAT
                else -> {
                    diagnostics += ShaderDiagnostic(
                        stage = "ISF_META",
                        lineNumber = headerLine,
                        message = "PASSES[$idx] unsupported WRAP '$rawWrap'; falling back to CLAMP.",
                        isError = false
                    )
                    ShaderTextureWrap.CLAMP
                }
            }

            val extraAttrs = LinkedHashMap<String, String>()
            for ((k, v) in map) {
                if (k !in SUPPORTED_PASS_KEYS) {
                    extraAttrs[k] = v.asStringOrNull() ?: v.compactSummary()
                    diagnostics += ShaderDiagnostic(
                        stage = "ISF_META",
                        lineNumber = headerLine,
                        message = "PASSES[$idx] contains unsupported option '$k' = ${v.compactSummary()}.",
                        isError = false
                    )
                }
            }

            results += IsfPassDefinition(
                index = idx,
                target = target,
                persistent = persistent,
                widthExpr = widthExpr,
                heightExpr = heightExpr,
                floatTarget = floatTarget,
                filter = filter,
                wrap = wrap,
                extraAttributes = extraAttrs
            )
        }
        return results
    }

    private data class HeaderExtraction(
        val rawJson: String,
        val glslBody: String,
        val startLine: Int,
        val endLine: Int,
        val bodyStartLine: Int,
        val errorMessage: String? = null
    )

    private fun extractLeadingJsonHeader(normalized: String): HeaderExtraction {
        var i = 0
        val n = normalized.length
        var line = 1

        fun advance(count: Int = 1) {
            repeat(count) {
                if (i < n) {
                    if (normalized[i] == '\n') line++
                    i++
                }
            }
        }

        // Skip leading whitespace and single-line comments before /*{ ... }*/
        while (i < n) {
            val c = normalized[i]
            val next = if (i + 1 < n) normalized[i + 1] else '\u0000'
            when {
                c == ' ' || c == '\t' || c == '\n' -> advance()
                c == '/' && next == '/' -> {
                    while (i < n && normalized[i] != '\n') advance()
                }
                else -> break
            }
        }

        if (i + 1 >= n || normalized[i] != '/' || normalized[i + 1] != '*') {
            return HeaderExtraction(
                rawJson = "",
                glslBody = normalized,
                startLine = line,
                endLine = line,
                bodyStartLine = 1,
                errorMessage = "Missing ISF metadata comment header '/*{ ... }*/'."
            )
        }

        val commentStartLine = line
        advance(2) // skip /*

        // Skip whitespace between /* and {
        while (i < n && (normalized[i] == ' ' || normalized[i] == '\t' || normalized[i] == '\n')) {
            advance()
        }
        if (i >= n || normalized[i] != '{') {
            return HeaderExtraction(
                rawJson = "",
                glslBody = normalized,
                startLine = commentStartLine,
                endLine = line,
                bodyStartLine = 1,
                errorMessage = "Leading block comment does not begin with ISF JSON object '/*{'."
            )
        }

        val jsonStart = i
        val closeIdx = normalized.indexOf("*/", jsonStart)
        if (closeIdx < 0) {
            return HeaderExtraction(
                rawJson = normalized.substring(jsonStart),
                glslBody = "",
                startLine = commentStartLine,
                endLine = normalized.lines().size,
                bodyStartLine = normalized.lines().size,
                errorMessage = "Unterminated ISF metadata header comment '/*{ ...' (missing '*/')."
            )
        }

        val rawJson = normalized.substring(jsonStart, closeIdx).trim()
        val headerPrefix = normalized.substring(0, closeIdx + 2)
        val endLine = headerPrefix.count { it == '\n' } + 1
        val body = normalized.substring(closeIdx + 2)
        val bodyTrimmedStart = body.trimStart('\n')
        val skippedNewlines = body.length - bodyTrimmedStart.length
        val bodyStartLine = endLine + skippedNewlines

        return HeaderExtraction(
            rawJson = rawJson,
            glslBody = bodyTrimmedStart,
            startLine = commentStartLine,
            endLine = endLine,
            bodyStartLine = bodyStartLine
        )
    }
}

/**
 * Evaluates ISF `WIDTH` and `HEIGHT` metadata expressions such as `"$WIDTH/2.0"`,
 * `"$HEIGHT * 0.5"`, or `"floor($WIDTH / 4.0)"`.
 */
object IsfPassSizeEvaluator {

    fun evaluate(
        expr: String?,
        surfaceWidth: Int,
        surfaceHeight: Int,
        fallbackDimension: Int
    ): Int {
        if (expr.isNullOrBlank()) return max(1, fallbackDimension)
        val substituted = expr
            .replace("\$WIDTH", surfaceWidth.toDouble().toString())
            .replace("\$HEIGHT", surfaceHeight.toDouble().toString())
        return runCatching {
            val value = ExprParser(substituted).parse()
            if (value.isFinite() && value >= 1.0) value.roundToInt() else max(1, fallbackDimension)
        }.getOrDefault(max(1, fallbackDimension))
    }

    fun isValidExpression(expr: String?): Boolean {
        if (expr.isNullOrBlank()) return true
        val substituted = expr
            .replace("\$WIDTH", "1920.0")
            .replace("\$HEIGHT", "1080.0")
        return runCatching {
            val value = ExprParser(substituted).parse()
            value.isFinite() && value > 0.0
        }.getOrDefault(false)
    }

    private class ExprParser(private val src: String) {
        private var pos = 0

        fun parse(): Double {
            val v = parseExpression()
            skipWs()
            if (pos < src.length) {
                throw IllegalArgumentException("Unexpected char '${src[pos]}'")
            }
            return v
        }

        private fun parseExpression(): Double {
            var left = parseTerm()
            while (true) {
                skipWs()
                if (pos >= src.length) break
                when (src[pos]) {
                    '+' -> { pos++; left += parseTerm() }
                    '-' -> { pos++; left -= parseTerm() }
                    else -> break
                }
            }
            return left
        }

        private fun parseTerm(): Double {
            var left = parseFactor()
            while (true) {
                skipWs()
                if (pos >= src.length) break
                when (src[pos]) {
                    '*' -> { pos++; left *= parseFactor() }
                    '/' -> {
                        pos++
                        val d = parseFactor()
                        left = if (d == 0.0) 0.0 else left / d
                    }
                    else -> break
                }
            }
            return left
        }

        private fun parseFactor(): Double {
            skipWs()
            if (pos >= src.length) throw IllegalArgumentException("Unexpected end of expression")
            if (src[pos] == '+') { pos++; return parseFactor() }
            if (src[pos] == '-') { pos++; return -parseFactor() }
            if (src[pos] == '(') {
                pos++
                val v = parseExpression()
                skipWs()
                if (pos >= src.length || src[pos] != ')') throw IllegalArgumentException("Missing ')'")
                pos++
                return v
            }
            if (src[pos].isLetter()) {
                val start = pos
                while (pos < src.length && (src[pos].isLetterOrDigit() || src[pos] == '_')) pos++
                val fn = src.substring(start, pos).lowercase()
                skipWs()
                if (pos >= src.length || src[pos] != '(') throw IllegalArgumentException("Expected '(' after $fn")
                pos++
                val arg1 = parseExpression()
                skipWs()
                val result = if (pos < src.length && src[pos] == ',') {
                    pos++
                    val arg2 = parseExpression()
                    skipWs()
                    if (pos >= src.length || src[pos] != ')') throw IllegalArgumentException("Missing ')'")
                    pos++
                    when (fn) {
                        "min" -> min(arg1, arg2)
                        "max" -> max(arg1, arg2)
                        else -> throw IllegalArgumentException("Unsupported function '$fn'")
                    }
                } else {
                    if (pos >= src.length || src[pos] != ')') throw IllegalArgumentException("Missing ')'")
                    pos++
                    when (fn) {
                        "floor" -> floor(arg1)
                        "ceil" -> ceil(arg1)
                        "round" -> arg1.roundToInt().toDouble()
                        else -> throw IllegalArgumentException("Unsupported function '$fn'")
                    }
                }
                return result
            }
            val start = pos
            while (pos < src.length && (src[pos].isDigit() || src[pos] == '.')) pos++
            if (start == pos) throw IllegalArgumentException("Expected number at pos $pos")
            return src.substring(start, pos).toDouble()
        }

        private fun skipWs() {
            while (pos < src.length && src[pos].isWhitespace()) pos++
        }
    }
}

data class IsfValidationReport(
    val isCompatible: Boolean,
    val status: IsfCompatibilityStatus,
    val diagnostics: List<ShaderDiagnostic>,
    val feedbackTargets: Set<String>
)

/**
 * Validates ISF GLSL compatibility against Android OpenGL ES 3.00 constraints, pass dependency
 * rules, and desktop GLSL constructs common in desktop ISF collections.
 */
object IsfCompatibilityAnalyzer {

    private val DESKTOP_ISF_UNSUPPORTED: List<Pair<Regex, String>> = listOf(
        Regex("""\bsampler2DRect\b|\btexture2DRect(?:Proj)?\s*\(""") to
            "Desktop ARB_texture_rectangle (sampler2DRect / texture2DRect) is unsupported in GLES 3.00; use IMG_PIXEL / IMG_NORM_PIXEL.",
        Regex("""\bsampler1D\b|\btexture1D\s*\(""") to
            "1D textures (sampler1D / texture1D) are unsupported in GLES 3.00.",
        Regex("""\bgl_FragDepthEXT\b""") to
            "gl_FragDepthEXT is unsupported in GLES 3.00 (use gl_FragDepth).",
        Regex("""\b(double|dvec2|dvec3|dvec4|dmat2|dmat3|dmat4)\b""") to
            "64-bit double precision GLSL types are unsupported in GLES 3.00.",
        Regex("""^\s*(attribute|varying)\s+""", RegexOption.MULTILINE) to
            "Legacy GLSL 1.20 'attribute' / 'varying' qualifiers in fragment shaders are unsupported in GLES 3.00."
    )

    private val MAIN_REGEX = Regex("""\bvoid\s+main\s*\(""")

    fun validate(doc: IsfParsedDocument): IsfValidationReport {
        val diagnostics = mutableListOf<ShaderDiagnostic>()
        val feedbackTargets = LinkedHashSet<String>()

        val strippedBody = ShaderSourceValidator.stripCommentsAndStrings(doc.glslBody)
        if (doc.glslBody.isBlank()) {
            diagnostics += ShaderDiagnostic(
                stage = "ISF_GLSL",
                lineNumber = doc.glslBodyStartLine,
                message = "ISF shader contains no GLSL fragment body after metadata header.",
                isError = true
            )
        } else if (!MAIN_REGEX.containsMatchIn(strippedBody)) {
            diagnostics += ShaderDiagnostic(
                stage = "ISF_GLSL",
                lineNumber = doc.glslBodyStartLine,
                message = "ISF fragment shader must define 'void main()'.",
                isError = true
            )
        }

        // Check standard GLES 3.0 compatibility rules on the body
        diagnostics += ShaderCompatibilityAnalyzer.analyze(
            rawSource = doc.glslBody,
            strippedSource = strippedBody,
            passKind = ShaderPassKind.ISF_PASS
        ).map { diag ->
            diag.copy(lineNumber = diag.lineNumber?.let { it + doc.glslBodyStartLine - 1 })
        }

        val lines = strippedBody.lines()
        for (idx in lines.indices) {
            val line = lines[idx]
            val srcLine = idx + doc.glslBodyStartLine
            for ((pattern, msg) in DESKTOP_ISF_UNSUPPORTED) {
                if (pattern.containsMatchIn(line)) {
                    diagnostics += ShaderDiagnostic(
                        stage = "ISF_COMPAT",
                        lineNumber = srcLine,
                        message = msg,
                        isError = true,
                        passKind = ShaderPassKind.ISF_PASS
                    )
                }
            }
        }

        // Validate WIDTH / HEIGHT expressions and pass dependencies
        val passes = doc.metadata.effectivePasses()
        val targetPassIndex = HashMap<String, Int>()
        val persistentTargets = HashSet<String>()

        for (pass in passes) {
            if (!IsfPassSizeEvaluator.isValidExpression(pass.widthExpr)) {
                diagnostics += ShaderDiagnostic(
                    stage = "ISF_PASS",
                    lineNumber = doc.headerStartLine,
                    message = "PASSES[${pass.index}] invalid WIDTH expression '${pass.widthExpr}'.",
                    isError = true
                )
            }
            if (!IsfPassSizeEvaluator.isValidExpression(pass.heightExpr)) {
                diagnostics += ShaderDiagnostic(
                    stage = "ISF_PASS",
                    lineNumber = doc.headerStartLine,
                    message = "PASSES[${pass.index}] invalid HEIGHT expression '${pass.heightExpr}'.",
                    isError = true
                )
            }
            if (pass.target != null) {
                targetPassIndex[pass.target] = pass.index
                if (pass.persistent) {
                    persistentTargets += pass.target
                    feedbackTargets += pass.target
                }
            }
        }

        // Check sampler count against GLES 3.0 minimum guaranteed 16 texture units
        val imageInputCount = doc.metadata.inputs.count { it.type == IsfInputType.IMAGE }
        val targetCount = targetPassIndex.size
        val totalSamplers = imageInputCount + targetCount + 1 // +1 for uAuralisAudio
        if (totalSamplers > 16) {
            diagnostics += ShaderDiagnostic(
                stage = "ISF_COMPAT",
                lineNumber = doc.headerStartLine,
                message = "Shader requires $totalSamplers simultaneous sampler2D units, exceeding GLES 3.0 guaranteed minimum of 16.",
                isError = true
            )
        }

        // Validate feedback / target usage references
        for (target in targetPassIndex.keys) {
            val pattern = Regex("""\b${Regex.escape(target)}\b""")
            val isReferenced = pattern.containsMatchIn(strippedBody)
            if (!isReferenced) {
                diagnostics += ShaderDiagnostic(
                    stage = "ISF_PASS",
                    lineNumber = doc.headerStartLine,
                    message = "Pass target '$target' is declared in PASSES but never sampled in GLSL.",
                    isError = false
                )
            }
        }

        // Check if PASSINDEX-branched passes appear to sample self/future non-persistent targets
        for (pass in passes) {
            val target = pass.target ?: continue
            if (!pass.persistent && passes.size == 1) {
                val pattern = Regex("""\b${Regex.escape(target)}\b""")
                if (pattern.containsMatchIn(strippedBody)) {
                    diagnostics += ShaderDiagnostic(
                        stage = "ISF_PASS",
                        lineNumber = doc.headerStartLine,
                        message = "Pass target '$target' is sampled without PERSISTENT=true; previous frame contents are not preserved unless PERSISTENT=true.",
                        isError = false
                    )
                }
            }
        }

        val hasError = diagnostics.any { it.isError }
        val hasWarning = diagnostics.any { !it.isError }
        val status = when {
            hasError -> IsfCompatibilityStatus.UNSUPPORTED
            hasWarning -> IsfCompatibilityStatus.COMPATIBLE_WITH_WARNINGS
            else -> IsfCompatibilityStatus.COMPATIBLE
        }
        return IsfValidationReport(
            isCompatible = !hasError,
            status = status,
            diagnostics = diagnostics,
            feedbackTargets = feedbackTargets
        )
    }
}

/**
 * Adapts an [IsfParsedDocument] into an OpenGL ES 3.00 fragment shader for a specific `PASSINDEX`.
 * Exposes ISF v2 standard uniforms, ISF texture sampling macros (`IMG_NORM_PIXEL`, `IMG_PIXEL`,
 * `IMG_THIS_PIXEL`, `IMG_THIS_NORM_PIXEL`, `IMG_SIZE`), declared ISF `INPUTS` & `PASSES` targets,
 * and Auralis's existing audio-reactive uniforms/texture (`uBass`, `uMid`, `uTreble`, `uRms`, `uAuralisAudio`).
 */
object IsfGlslAdapter {

    private val VERSION_DIRECTIVE_REGEX = Regex("""^\s*#version\s+.*$""", RegexOption.MULTILINE)
    private val PRECISION_DIRECTIVE_REGEX = Regex("""^\s*precision\s+(lowp|mediump|highp)\s+(float|int)\s*;""", RegexOption.MULTILINE)
    private val TEXTURE_2D_CALL_REGEX = Regex("""\btexture2D\s*\(""")
    private val TEXTURE_2D_LOD_REGEX = Regex("""\btexture2DLod(?:EXT)?\s*\(""")
    private val GL_FRAG_COLOR_REGEX = Regex("""\bgl_FragColor\b""")
    private val AURALIS_FRAG_COLOR_REGEX = Regex("""\bauralisFragColor\b""")
    private val VV_FRAG_NORM_REGEX = Regex("""\bvv_FragNormCoord\b""")
    private val ISF_FRAG_NORM_REGEX = Regex("""\bisf_FragNormCoord\b""")
    private val ISF_FRAG_COORD_REGEX = Regex("""\bisf_FragCoord\b""")

    private val RESERVED_UNIFORMS = setOf(
        "PASSINDEX", "RENDERSIZE", "TIME", "TIMEDELTA", "DATE", "FRAMEINDEX",
        "uBass", "uMid", "uTreble", "uBassAtt", "uMidAtt", "uTrebleAtt",
        "uRms", "uPeakLeft", "uPeakRight", "uStereoCorrelation",
        "uAudioActive", "uAudioSensitivity", "uBeatSensitivity", "uBrightness",
        "uAuralisAudio"
    )

    fun adaptFragmentShader(
        doc: IsfParsedDocument,
        passIndex: Int = 0
    ): AdaptedFragmentShader {
        val notices = mutableListOf<ShaderDiagnostic>()
        var cleaned = doc.glslBody
            .replace("\r\n", "\n")
            .replace(VERSION_DIRECTIVE_REGEX, "")
            .replace(PRECISION_DIRECTIVE_REGEX, "")

        val inputNames = doc.metadata.inputs.map { it.name }.toSet()
        val targetNames = doc.metadata.passes.mapNotNull { it.target }.toSet()
        val allManagedUniforms = RESERVED_UNIFORMS + inputNames + targetNames

        // Strip redundant user declarations of ISF-managed uniforms while keeping line numbers aligned
        val uniformLineRegex = Regex("""^\s*uniform\s+[A-Za-z_]\w*\s+([A-Za-z_]\w*)\s*;.*$""", RegexOption.MULTILINE)
        cleaned = cleaned.replace(uniformLineRegex) { match ->
            if (match.groupValues[1] in allManagedUniforms) "" else match.value
        }

        if (TEXTURE_2D_CALL_REGEX.containsMatchIn(cleaned)) {
            cleaned = cleaned.replace(TEXTURE_2D_CALL_REGEX, "texture(")
            notices += ShaderDiagnostic(
                stage = "ADAPT",
                message = "Adapted legacy texture2D() calls to GLSL ES 3.00 texture().",
                isError = false,
                passKind = ShaderPassKind.ISF_PASS
            )
        }
        if (TEXTURE_2D_LOD_REGEX.containsMatchIn(cleaned)) {
            cleaned = cleaned.replace(TEXTURE_2D_LOD_REGEX, "textureLod(")
            notices += ShaderDiagnostic(
                stage = "ADAPT",
                message = "Adapted legacy texture2DLod() calls to GLSL ES 3.00 textureLod().",
                isError = false,
                passKind = ShaderPassKind.ISF_PASS
            )
        }

        val stripped = ShaderSourceValidator.stripCommentsAndStrings(cleaned)
        val usesGlFragColorAlias = GL_FRAG_COLOR_REGEX.containsMatchIn(stripped) &&
            !AURALIS_FRAG_COLOR_REGEX.containsMatchIn(stripped)

        if (usesGlFragColorAlias) {
            notices += ShaderDiagnostic(
                stage = "ADAPT",
                message = "Mapped ISF gl_FragColor output to GLSL ES 3.00 fragment output.",
                isError = false,
                passKind = ShaderPassKind.ISF_PASS
            )
        }

        if (VV_FRAG_NORM_REGEX.containsMatchIn(stripped)) {
            notices += ShaderDiagnostic(
                stage = "ADAPT",
                message = "Mapped ISF v1 vv_FragNormCoord varying to normalized fragment UV.",
                isError = false,
                passKind = ShaderPassKind.ISF_PASS
            )
        }

        val header = buildString {
            appendLine("#version 300 es")
            appendLine("precision highp float;")
            appendLine("precision highp int;")
            appendLine()
            appendLine("// ISF v2 standard built-in uniforms")
            appendLine("uniform int PASSINDEX;")
            appendLine("uniform vec2 RENDERSIZE;")
            appendLine("uniform float TIME;")
            appendLine("uniform float TIMEDELTA;")
            appendLine("uniform vec4 DATE;")
            appendLine("uniform int FRAMEINDEX;")
            appendLine()
            appendLine("// Auralis audio analysis uniforms & 512x2 FFT/waveform texture")
            appendLine("uniform float uBass;")
            appendLine("uniform float uMid;")
            appendLine("uniform float uTreble;")
            appendLine("uniform float uBassAtt;")
            appendLine("uniform float uMidAtt;")
            appendLine("uniform float uTrebleAtt;")
            appendLine("uniform float uRms;")
            appendLine("uniform float uPeakLeft;")
            appendLine("uniform float uPeakRight;")
            appendLine("uniform float uStereoCorrelation;")
            appendLine("uniform float uAudioActive;")
            appendLine("uniform float uAudioSensitivity;")
            appendLine("uniform float uBeatSensitivity;")
            appendLine("uniform float uBrightness;")
            appendLine("uniform sampler2D uAuralisAudio;")
            appendLine()

            if (doc.metadata.inputs.isNotEmpty()) {
                appendLine("// ISF declared INPUTS")
                for (input in doc.metadata.inputs) {
                    when (input.type) {
                        IsfInputType.FLOAT -> appendLine("uniform float ${input.name};")
                        IsfInputType.LONG -> appendLine("uniform int ${input.name};")
                        IsfInputType.BOOL,
                        IsfInputType.EVENT -> appendLine("uniform bool ${input.name};")
                        IsfInputType.POINT_2D -> appendLine("uniform vec2 ${input.name};")
                        IsfInputType.COLOR -> appendLine("uniform vec4 ${input.name};")
                        IsfInputType.IMAGE -> {
                            appendLine("uniform sampler2D ${input.name};")
                            appendLine("uniform vec4 _${input.name}_imgRect;")
                            appendLine("uniform vec2 _${input.name}_imgSize;")
                            appendLine("uniform bool _${input.name}_flip;")
                        }
                    }
                }
                appendLine()
            }

            val targets = doc.metadata.passes.mapNotNull { it.target }.distinct()
            if (targets.isNotEmpty()) {
                appendLine("// ISF declared PASSES targets")
                for (target in targets) {
                    appendLine("uniform sampler2D $target;")
                    appendLine("uniform vec4 _${target}_imgRect;")
                    appendLine("uniform vec2 _${target}_imgSize;")
                    appendLine("uniform bool _${target}_flip;")
                }
                appendLine()
            }

            appendLine("in vec2 vUv;")
            appendLine("out vec4 auralisFragColor;")
            appendLine()
            appendLine("#define isf_FragNormCoord vUv")
            appendLine("#define vv_FragNormCoord vUv")
            appendLine("#define isf_FragCoord gl_FragCoord.xy")
            appendLine("#define IMG_SIZE(sampler) vec2(textureSize((sampler), 0))")
            appendLine("#define IMG_NORM_PIXEL(sampler, loc) texture((sampler), (loc))")
            appendLine("#define IMG_PIXEL(sampler, loc) texture((sampler), (loc) / max(vec2(textureSize((sampler), 0)), vec2(1.0)))")
            appendLine("#define IMG_THIS_PIXEL(sampler) texelFetch((sampler), clamp(ivec2(gl_FragCoord.xy), ivec2(0), max(textureSize((sampler), 0) - ivec2(1), ivec2(0))), 0)")
            appendLine("#define IMG_THIS_NORM_PIXEL(sampler) texture((sampler), vUv)")
            if (usesGlFragColorAlias) {
                appendLine("#define gl_FragColor auralisFragColor")
            }
            if (ISF_FRAG_NORM_REGEX.containsMatchIn(stripped) || ISF_FRAG_COORD_REGEX.containsMatchIn(stripped)) {
                appendLine("// Pass index $passIndex")
            }
        }

        val headerLines = header.lines().size
        val finalSource = buildString {
            append(header)
            append(cleaned.trimEnd())
            append('\n')
        }

        return AdaptedFragmentShader(
            source = finalSource,
            userCodeStartLine = headerLines,
            usesMainImageWrapper = false,
            notices = notices
        )
    }
}

/**
 * Pure Kotlin deterministic serializer/deserializer for per-shader ISF input values.
 */
object IsfInputValueCodec {
    fun serialize(values: Map<String, IsfInputValue>): String {
        if (values.isEmpty()) return ""
        return values.entries.joinToString("\n") { (name, value) ->
            val safeName = name.replace(":", "_").replace("\n", "")
            when (value) {
                is IsfInputValue.FloatValue -> "F:$safeName:${value.value}"
                is IsfInputValue.LongValue -> "L:$safeName:${value.value}"
                is IsfInputValue.BoolValue -> "B:$safeName:${value.value}"
                is IsfInputValue.Point2DValue -> "P:$safeName:${value.x},${value.y}"
                is IsfInputValue.ColorValue -> "C:$safeName:${value.r},${value.g},${value.b},${value.a}"
                is IsfInputValue.ImageValue -> {
                    val uri = value.uriString.orEmpty().replace("|", "%7C").replace("\n", "")
                    val disp = value.displayName.orEmpty().replace("|", " ").replace("\n", "")
                    "I:$safeName:$uri|$disp"
                }
                is IsfInputValue.EventValue -> "E:$safeName:0"
            }
        }
    }

    fun deserialize(
        raw: String?,
        inputs: List<IsfInputDefinition>
    ): Map<String, IsfInputValue> {
        val defaults = LinkedHashMap<String, IsfInputValue>(inputs.size)
        val inputByName = inputs.associateBy { it.name }
        for (input in inputs) {
            defaults[input.name] = input.defaultValue()
        }
        if (raw.isNullOrBlank()) return defaults

        for (line in raw.lines()) {
            if (line.isBlank()) continue
            val firstColon = line.indexOf(':')
            if (firstColon <= 0) continue
            val secondColon = line.indexOf(':', firstColon + 1)
            if (secondColon <= firstColon + 1) continue

            val typeCode = line.substring(0, firstColon)
            val name = line.substring(firstColon + 1, secondColon)
            val payload = line.substring(secondColon + 1)
            val def = inputByName[name] ?: continue

            val parsed: IsfInputValue? = when {
                typeCode == "F" && def.type == IsfInputType.FLOAT -> {
                    payload.toFloatOrNull()?.takeIf { it.isFinite() }?.let {
                        IsfInputValue.FloatValue(it.coerceIn(def.minFloat, def.maxFloat))
                    }
                }
                typeCode == "L" && def.type == IsfInputType.LONG -> {
                    payload.toIntOrNull()?.let { v ->
                        val clamped = if (def.values.isNotEmpty()) {
                            if (v in def.values) v else def.defaultLong
                        } else {
                            v.coerceIn(def.minLong, def.maxLong)
                        }
                        IsfInputValue.LongValue(clamped)
                    }
                }
                typeCode == "B" && def.type == IsfInputType.BOOL -> {
                    payload.toBooleanStrictOrNull()?.let { IsfInputValue.BoolValue(it) }
                }
                typeCode == "P" && def.type == IsfInputType.POINT_2D -> {
                    val parts = payload.split(',')
                    if (parts.size >= 2) {
                        val x = parts[0].toFloatOrNull()?.takeIf { it.isFinite() }
                        val y = parts[1].toFloatOrNull()?.takeIf { it.isFinite() }
                        if (x != null && y != null) {
                            IsfInputValue.Point2DValue(
                                x.coerceIn(def.minPointX, def.maxPointX),
                                y.coerceIn(def.minPointY, def.maxPointY)
                            )
                        } else null
                    } else null
                }
                typeCode == "C" && def.type == IsfInputType.COLOR -> {
                    val parts = payload.split(',')
                    if (parts.size >= 4) {
                        val r = parts[0].toFloatOrNull()?.takeIf { it.isFinite() }
                        val g = parts[1].toFloatOrNull()?.takeIf { it.isFinite() }
                        val b = parts[2].toFloatOrNull()?.takeIf { it.isFinite() }
                        val a = parts[3].toFloatOrNull()?.takeIf { it.isFinite() }
                        if (r != null && g != null && b != null && a != null) {
                            IsfInputValue.ColorValue(
                                r.coerceIn(0f, 1f),
                                g.coerceIn(0f, 1f),
                                b.coerceIn(0f, 1f),
                                a.coerceIn(0f, 1f)
                            )
                        } else null
                    } else null
                }
                typeCode == "I" && def.type == IsfInputType.IMAGE -> {
                    val sep = payload.indexOf('|')
                    if (sep >= 0) {
                        val uri = payload.substring(0, sep).replace("%7C", "|").takeIf { it.isNotBlank() }
                        val disp = payload.substring(sep + 1).takeIf { it.isNotBlank() }
                        IsfInputValue.ImageValue(uri, disp)
                    } else {
                        IsfInputValue.ImageValue(payload.takeIf { it.isNotBlank() }, null)
                    }
                }
                else -> null
            }
            if (parsed != null) {
                defaults[name] = parsed
            }
        }
        return defaults
    }
}
