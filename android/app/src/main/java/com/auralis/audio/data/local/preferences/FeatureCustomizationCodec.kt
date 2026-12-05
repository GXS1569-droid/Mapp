package com.auralis.audio.data.local.preferences

import com.auralis.audio.domain.model.FeatureCustomizationState
import com.auralis.audio.domain.model.FeatureTileDestination
import com.auralis.audio.ui.features.FeatureTileRegistry

/**
 * Pure-Kotlin versioned JSON codec for persisting per-destination feature tile configurations.
 * Avoids Android framework `org.json` dependencies so JVM unit tests run directly without stubs.
 */
object FeatureCustomizationCodec {

    private const val MAX_JSON_BYTES = 128 * 1024
    private const val MAX_NESTING_DEPTH = 8

    fun serialize(state: FeatureCustomizationState): String = buildString {
        val sanitized = FeatureTileRegistry.sanitize(state)
        append("{\"schemaVersion\":")
        append(FeatureCustomizationState.CURRENT_SCHEMA_VERSION)
        append(",\"destinations\":{")
        val entries = FeatureTileDestination.entries
        entries.forEachIndexed { destIdx, dest ->
            val ids = sanitized.activeIdsFor(dest)
            append(jsonString(dest.id))
            append(":[")
            ids.forEachIndexed { idIdx, id ->
                append(jsonString(id))
                if (idIdx < ids.lastIndex) append(',')
            }
            append(']')
            if (destIdx < entries.lastIndex) append(',')
        }
        append("}}")
    }

    fun deserialize(rawJson: String?): FeatureCustomizationState {
        if (rawJson.isNullOrBlank() || rawJson.length > MAX_JSON_BYTES) {
            return FeatureTileRegistry.defaultState()
        }
        val parsed = runCatching { JsonReader(rawJson).parseValue() }.getOrNull() as? Map<*, *>
            ?: return FeatureTileRegistry.defaultState()

        val rawVersion = (parsed["schemaVersion"] as? Number)?.toInt()
        if (rawVersion != null && rawVersion < 1) {
            return FeatureTileRegistry.defaultState()
        }

        val destinationsObj = (parsed["destinations"] as? Map<*, *>) ?: parsed
        val decoded = LinkedHashMap<FeatureTileDestination, List<String>>()

        FeatureTileDestination.entries.forEach { dest ->
            val rawValue = destinationsObj[dest.id] ?: destinationsObj[dest.name]
            if (rawValue is List<*>) {
                val ids = rawValue.mapNotNull { it as? String }
                decoded[dest] = ids
            } else {
                decoded[dest] = FeatureTileRegistry.defaultActiveIdsFor(dest)
            }
        }

        return FeatureTileRegistry.sanitize(
            FeatureCustomizationState(
                configs = decoded,
                schemaVersion = FeatureCustomizationState.CURRENT_SCHEMA_VERSION
            )
        )
    }

    private fun jsonString(value: String): String = buildString(value.length + 4) {
        append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
        append('"')
    }

    private class JsonReader(private val input: String) {
        private var pos = 0

        fun parseValue(depth: Int = 0): Any? {
            if (depth > MAX_NESTING_DEPTH) error("Max depth exceeded")
            skipWs()
            if (pos >= input.length) error("Unexpected end")
            val result = when (val c = input[pos]) {
                '{' -> parseObject(depth + 1)
                '[' -> parseArray(depth + 1)
                '"' -> parseString()
                't', 'f' -> parseBoolean()
                'n' -> parseNull()
                '-', in '0'..'9' -> parseNumber()
                else -> error("Unexpected char '$c'")
            }
            if (depth == 0) {
                skipWs()
                if (pos < input.length) error("Trailing content")
            }
            return result
        }

        private fun parseObject(depth: Int): Map<String, Any?> {
            pos++
            skipWs()
            val map = LinkedHashMap<String, Any?>()
            if (pos < input.length && input[pos] == '}') {
                pos++
                return map
            }
            while (pos < input.length) {
                skipWs()
                if (pos >= input.length || input[pos] != '"') error("Expected key")
                val key = parseString()
                skipWs()
                if (pos >= input.length || input[pos] != ':') error("Expected :")
                pos++
                map[key] = parseValue(depth)
                skipWs()
                if (pos >= input.length) error("Unterminated object")
                when (input[pos]) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> error("Expected , or }")
                }
            }
            error("Unterminated object")
        }

        private fun parseArray(depth: Int): List<Any?> {
            pos++
            skipWs()
            val list = ArrayList<Any?>()
            if (pos < input.length && input[pos] == ']') {
                pos++
                return list
            }
            while (pos < input.length) {
                list += parseValue(depth)
                skipWs()
                if (pos >= input.length) error("Unterminated array")
                when (input[pos]) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> error("Expected , or ]")
                }
            }
            error("Unterminated array")
        }

        private fun parseString(): String {
            pos++
            val sb = StringBuilder()
            while (pos < input.length) {
                val c = input[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= input.length) error("Unterminated escape")
                        when (val esc = input[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                if (pos + 4 > input.length) error("Invalid unicode")
                                val hex = input.substring(pos, pos + 4).toIntOrNull(16) ?: error("Bad unicode")
                                sb.append(hex.toChar())
                                pos += 4
                            }
                            else -> error("Unknown escape")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            error("Unterminated string")
        }

        private fun parseBoolean(): Boolean =
            if (input.startsWith("true", pos)) {
                pos += 4
                true
            } else if (input.startsWith("false", pos)) {
                pos += 5
                false
            } else error("Invalid boolean")

        private fun parseNull(): Any? {
            if (input.startsWith("null", pos)) {
                pos += 4
                return null
            }
            error("Invalid null")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (input[pos] == '-') pos++
            while (pos < input.length && input[pos].isDigit()) pos++
            var isDouble = false
            if (pos < input.length && input[pos] == '.') {
                isDouble = true
                pos++
                while (pos < input.length && input[pos].isDigit()) pos++
            }
            val token = input.substring(start, pos)
            return if (isDouble) token.toDoubleOrNull() ?: error("Bad float")
            else token.toLongOrNull() ?: error("Bad int")
        }

        private fun skipWs() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }
    }
}
