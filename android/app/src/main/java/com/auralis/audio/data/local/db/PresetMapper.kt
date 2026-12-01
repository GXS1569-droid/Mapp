package com.auralis.audio.data.local.db

import com.auralis.audio.domain.model.AudioEffectsState
import com.auralis.audio.domain.model.AudioPreset
import com.auralis.audio.domain.model.CompressorDetectorMode
import com.auralis.audio.domain.model.EffectPreset
import com.auralis.audio.domain.model.EqChannelAssignment
import com.auralis.audio.domain.model.EqualizerState
import com.auralis.audio.domain.model.EqualizerTopology
import com.auralis.audio.domain.model.GraphicEqBand
import com.auralis.audio.domain.model.ParametricEqBand
import com.auralis.audio.domain.model.ParametricFilterType
import com.auralis.audio.domain.model.ReverbPreset

object PresetMapper {

    fun toDomain(entity: PresetEntity): AudioPreset {
        val topology = runCatching { EqualizerTopology.valueOf(entity.eqTopology) }
            .getOrDefault(EqualizerTopology.GRAPHIC)
        val reverbPreset = runCatching { ReverbPreset.valueOf(entity.reverbPreset) }
            .getOrDefault(ReverbPreset.NONE)

        val graphicBands = deserializeGraphicBands(entity.graphicBandGainsSerialized)
        val parametricBands = deserializeParametricBands(entity.parametricBandsSerialized)
        val parsedEffects = entity.effectsSerialized
            .takeIf { it.isNotBlank() }
            ?.let(::deserializeEffectsSnapshot)
            ?: AudioEffectsState(
                effectsMasterEnabled = entity.effectsMasterEnabled,
                bassBoostEnabled = entity.bassBoostEnabled,
                bassBoostStrength = entity.bassBoostStrength,
                trebleBoostEnabled = entity.trebleBoostEnabled,
                trebleBoostStrength = entity.trebleBoostStrength,
                stereoWidenerEnabled = entity.stereoWidenerEnabled,
                stereoWidth = entity.stereoWidth,
                crossfeedEnabled = entity.crossfeedEnabled,
                crossfeedAmount = entity.crossfeedAmount,
                reverbEnabled = entity.reverbEnabled,
                reverbPreset = reverbPreset,
                reverbWetMix = entity.reverbWetMix,
                limiterEnabled = entity.limiterEnabled,
                limiterCeilingDb = entity.limiterCeilingDb,
                stereoBalance = entity.stereoBalance,
                isDspEngineActive = false
            )

        return AudioPreset(
            id = entity.id,
            name = entity.name,
            isBuiltIn = entity.isBuiltIn,
            updatedAtEpochMs = entity.updatedAtEpochMs,
            equalizerState = EqualizerState(
                enabled = entity.eqEnabled,
                topology = topology,
                preampDb = entity.preampDb,
                bassDb = entity.bassDb,
                trebleDb = entity.trebleDb,
                gainRangeDb = entity.gainRangeDb,
                stereoLinkEnabled = entity.stereoLinkEnabled,
                graphicBands = graphicBands,
                parametricBands = parametricBands,
                selectedParametricBandId = parametricBands.firstOrNull()?.id ?: "peq_1",
                activePresetId = entity.id,
                isDspEngineActive = false
            ),
            effectsState = parsedEffects
        )
    }

    fun toEntity(preset: AudioPreset): PresetEntity {
        val eq = preset.equalizerState
        val fx = preset.effectsState
        return PresetEntity(
            id = preset.id,
            name = preset.name,
            isBuiltIn = preset.isBuiltIn,
            updatedAtEpochMs = preset.updatedAtEpochMs,
            eqEnabled = eq.enabled,
            eqTopology = eq.topology.name,
            preampDb = eq.preampDb,
            bassDb = eq.bassDb,
            trebleDb = eq.trebleDb,
            gainRangeDb = eq.gainRangeDb,
            stereoLinkEnabled = eq.stereoLinkEnabled,
            graphicBandGainsSerialized = serializeGraphicBands(eq.graphicBands),
            parametricBandsSerialized = serializeParametricBands(eq.parametricBands),
            effectsMasterEnabled = fx.effectsMasterEnabled,
            bassBoostEnabled = fx.bassBoostEnabled,
            bassBoostStrength = fx.bassBoostStrength,
            trebleBoostEnabled = fx.trebleBoostEnabled,
            trebleBoostStrength = fx.trebleBoostStrength,
            stereoWidenerEnabled = fx.stereoWidenerEnabled,
            stereoWidth = fx.stereoWidth,
            crossfeedEnabled = fx.crossfeedEnabled,
            crossfeedAmount = fx.crossfeedAmount,
            reverbEnabled = fx.reverbEnabled,
            reverbPreset = fx.reverbPreset.name,
            reverbWetMix = fx.reverbWetMix,
            limiterEnabled = fx.limiterEnabled,
            limiterCeilingDb = fx.limiterCeilingDb,
            stereoBalance = fx.stereoBalance,
            effectsSerialized = serializeEffectsSnapshot(fx)
        )
    }

    fun toEffectPresetDomain(entity: EffectPresetEntity): EffectPreset {
        val state = deserializeEffectsSnapshot(entity.effectsSerialized)
            ?.copy(activeEffectPresetId = entity.id, isDspEngineActive = false)
            ?: AudioEffectsState(activeEffectPresetId = entity.id)
        return EffectPreset(
            id = entity.id,
            name = entity.name,
            isBuiltIn = entity.isBuiltIn,
            updatedAtEpochMs = entity.updatedAtEpochMs,
            effectsState = state
        )
    }

    fun toEffectPresetEntity(preset: EffectPreset): EffectPresetEntity =
        EffectPresetEntity(
            id = preset.id,
            name = preset.name,
            isBuiltIn = preset.isBuiltIn,
            updatedAtEpochMs = preset.updatedAtEpochMs,
            effectsSerialized = serializeEffectsSnapshot(preset.effectsState)
        )

    fun serializeEffectsSnapshot(fx: AudioEffectsState): String = buildString {
        append(fx.effectsMasterEnabled).append('|')      // 0
        append(fx.preampDb).append('|')                  // 1
        append(fx.outputGainDb).append('|')              // 2
        append(fx.bassBoostEnabled).append('|')          // 3
        append(fx.bassBoostStrength).append('|')         // 4
        append(fx.bassCenterFreqHz).append('|')          // 5
        append(fx.trebleBoostEnabled).append('|')        // 6
        append(fx.trebleBoostStrength).append('|')       // 7
        append(fx.trebleCenterFreqHz).append('|')        // 8
        append(fx.stereoWidenerEnabled).append('|')      // 9
        append(fx.stereoWidth).append('|')               // 10
        append(fx.stereoBalance).append('|')             // 11
        append(fx.leftChannelGainDb).append('|')         // 12
        append(fx.rightChannelGainDb).append('|')        // 13
        append(fx.swapChannels).append('|')              // 14
        append(fx.invertLeftPhase).append('|')           // 15
        append(fx.invertRightPhase).append('|')          // 16
        append(fx.monoSum).append('|')                   // 17
        append(fx.crossfeedEnabled).append('|')          // 18
        append(fx.crossfeedAmount).append('|')           // 19
        append(fx.compressorEnabled).append('|')         // 20
        append(fx.compressorThresholdDb).append('|')     // 21
        append(fx.compressorRatio).append('|')           // 22
        append(fx.compressorAttackMs).append('|')        // 23
        append(fx.compressorReleaseMs).append('|')       // 24
        append(fx.compressorKneeDb).append('|')          // 25
        append(fx.compressorMakeupGainDb).append('|')    // 26
        append(fx.compressorStereoLinked).append('|')    // 27
        append(fx.compressorDetectorMode.name).append('|') // 28
        append(fx.reverbEnabled).append('|')             // 29
        append(fx.reverbPreset.name).append('|')         // 30
        append(fx.reverbRoomSize).append('|')            // 31
        append(fx.reverbDecaySeconds).append('|')        // 32
        append(fx.reverbDamping).append('|')             // 33
        append(fx.reverbWetMix).append('|')              // 34
        append(fx.reverbDryLevel).append('|')            // 35
        append(fx.reverbPreDelayMs).append('|')          // 36
        append(fx.limiterEnabled).append('|')            // 37
        append(fx.limiterCeilingDb).append('|')          // 38
        append(fx.limiterReleaseMs).append('|')          // 39
        append(fx.activeEffectPresetId.orEmpty())        // 40
    }

    fun deserializeEffectsSnapshot(raw: String): AudioEffectsState? {
        if (raw.isBlank()) return null
        val p = raw.split("|")
        if (p.size < 40) return null
        val master = p[0].toBooleanStrictOrNull() ?: return null
        val detMode = runCatching { CompressorDetectorMode.valueOf(p[28]) }
            .getOrDefault(CompressorDetectorMode.RMS)
        val revPreset = runCatching { ReverbPreset.valueOf(p[30]) }
            .getOrDefault(ReverbPreset.NONE)
        return AudioEffectsState(
            effectsMasterEnabled = master,
            preampDb = p[1].toFloatOrNull() ?: 0f,
            outputGainDb = p[2].toFloatOrNull() ?: 0f,
            bassBoostEnabled = p[3].toBooleanStrictOrNull() ?: false,
            bassBoostStrength = p[4].toFloatOrNull() ?: 0f,
            bassCenterFreqHz = p[5].toFloatOrNull() ?: 85f,
            trebleBoostEnabled = p[6].toBooleanStrictOrNull() ?: false,
            trebleBoostStrength = p[7].toFloatOrNull() ?: 0f,
            trebleCenterFreqHz = p[8].toFloatOrNull() ?: 9500f,
            stereoWidenerEnabled = p[9].toBooleanStrictOrNull() ?: false,
            stereoWidth = p[10].toFloatOrNull() ?: 1.0f,
            stereoBalance = p[11].toFloatOrNull() ?: 0f,
            leftChannelGainDb = p[12].toFloatOrNull() ?: 0f,
            rightChannelGainDb = p[13].toFloatOrNull() ?: 0f,
            swapChannels = p[14].toBooleanStrictOrNull() ?: false,
            invertLeftPhase = p[15].toBooleanStrictOrNull() ?: false,
            invertRightPhase = p[16].toBooleanStrictOrNull() ?: false,
            monoSum = p[17].toBooleanStrictOrNull() ?: false,
            crossfeedEnabled = p[18].toBooleanStrictOrNull() ?: false,
            crossfeedAmount = p[19].toFloatOrNull() ?: 0.35f,
            compressorEnabled = p[20].toBooleanStrictOrNull() ?: false,
            compressorThresholdDb = p[21].toFloatOrNull() ?: -18f,
            compressorRatio = p[22].toFloatOrNull() ?: 3.0f,
            compressorAttackMs = p[23].toFloatOrNull() ?: 10f,
            compressorReleaseMs = p[24].toFloatOrNull() ?: 150f,
            compressorKneeDb = p[25].toFloatOrNull() ?: 6f,
            compressorMakeupGainDb = p[26].toFloatOrNull() ?: 0f,
            compressorStereoLinked = p[27].toBooleanStrictOrNull() ?: true,
            compressorDetectorMode = detMode,
            reverbEnabled = p[29].toBooleanStrictOrNull() ?: false,
            reverbPreset = revPreset,
            reverbRoomSize = p[31].toFloatOrNull() ?: 0.45f,
            reverbDecaySeconds = p[32].toFloatOrNull() ?: 1.4f,
            reverbDamping = p[33].toFloatOrNull() ?: 0.4f,
            reverbWetMix = p[34].toFloatOrNull() ?: 0.25f,
            reverbDryLevel = p[35].toFloatOrNull() ?: 0.9f,
            reverbPreDelayMs = p[36].toFloatOrNull() ?: 14f,
            limiterEnabled = p[37].toBooleanStrictOrNull() ?: true,
            limiterCeilingDb = p[38].toFloatOrNull() ?: -0.3f,
            limiterReleaseMs = p[39].toFloatOrNull() ?: 50f,
            activeEffectPresetId = p.getOrNull(40)?.ifBlank { null },
            isDspEngineActive = false
        )
    }

    fun serializeEqualizerSnapshot(eq: EqualizerState): String = buildString {
        append(eq.enabled).append('|')
        append(eq.topology.name).append('|')
        append(eq.preampDb).append('|')
        append(eq.bassDb).append('|')
        append(eq.trebleDb).append('|')
        append(eq.gainRangeDb).append('|')
        append(eq.stereoLinkEnabled).append('|')
        append(eq.selectedParametricBandId).append('|')
        append(eq.activePresetId.orEmpty()).append('|')
        append(serializeGraphicBands(eq.graphicBands)).append('|')
        append(serializeParametricBands(eq.parametricBands))
    }

    fun deserializeEqualizerSnapshot(raw: String): EqualizerState? {
        if (raw.isBlank()) return null
        val parts = raw.split("|")
        if (parts.size != 11) return null
        val enabled = parts[0].toBooleanStrictOrNull() ?: return null
        val topology = runCatching { EqualizerTopology.valueOf(parts[1]) }.getOrDefault(EqualizerTopology.GRAPHIC)
        val preampDb = parts[2].toFloatOrNull() ?: 0f
        val bassDb = parts[3].toFloatOrNull() ?: 0f
        val trebleDb = parts[4].toFloatOrNull() ?: 0f
        val gainRangeDb = parts[5].toFloatOrNull() ?: 15f
        val stereoLink = parts[6].toBooleanStrictOrNull() ?: true
        val selectedId = parts[7].ifBlank { "peq_1" }
        val activePresetId = parts[8].ifBlank { null }
        val graphic = deserializeGraphicBands(parts[9])
        val parametric = deserializeParametricBands(parts[10])
        return EqualizerState(
            enabled = enabled,
            topology = topology,
            preampDb = preampDb,
            bassDb = bassDb,
            trebleDb = trebleDb,
            gainRangeDb = gainRangeDb,
            stereoLinkEnabled = stereoLink,
            graphicBands = graphic,
            parametricBands = parametric,
            selectedParametricBandId = selectedId,
            activePresetId = activePresetId,
            isDspEngineActive = false
        )
    }

    private fun serializeGraphicBands(bands: List<GraphicEqBand>): String =
        bands.joinToString(separator = ";") { "${it.index}:${it.centerFrequencyHz}:${it.gainDb}:${it.enabled}" }

    private fun deserializeGraphicBands(raw: String): List<GraphicEqBand> {
        if (raw.isBlank()) return EqualizerState.defaultTenBandGraphicEq()
        val parsed = raw.split(";").mapNotNull { token ->
            val parts = token.split(":")
            if (parts.size < 3) return@mapNotNull null
            val index = parts[0].toIntOrNull() ?: return@mapNotNull null
            val freq = parts[1].toFloatOrNull()?.coerceIn(20f, 20000f) ?: return@mapNotNull null
            val gain = parts[2].toFloatOrNull()?.coerceIn(-24f, 24f) ?: return@mapNotNull null
            val enabled = if (parts.size >= 4) parts[3].toBooleanStrictOrNull() ?: true else true
            GraphicEqBand(index = index, centerFrequencyHz = freq, gainDb = gain, enabled = enabled)
        }
        return parsed.ifEmpty { EqualizerState.defaultTenBandGraphicEq() }
    }

    private fun serializeParametricBands(bands: List<ParametricEqBand>): String =
        bands.joinToString(separator = ";") {
            "${it.id}:${it.enabled}:${it.frequencyHz}:${it.gainDb}:${it.qFactor}:${it.filterType.name}:${it.channel.name}"
        }

    private fun deserializeParametricBands(raw: String): List<ParametricEqBand> {
        if (raw.isBlank()) return EqualizerState.defaultParametricEq()
        val parsed = raw.split(";").mapNotNull { token ->
            val parts = token.split(":")
            if (parts.size < 6) return@mapNotNull null
            val id = parts[0].ifBlank { "peq_${parts.hashCode()}" }
            val enabled = parts[1].toBooleanStrictOrNull() ?: true
            val freq = parts[2].toFloatOrNull()?.coerceIn(20f, 20000f) ?: return@mapNotNull null
            val gain = parts[3].toFloatOrNull()?.coerceIn(-24f, 24f) ?: return@mapNotNull null
            val q = parts[4].toFloatOrNull()?.coerceIn(0.2f, 12f) ?: return@mapNotNull null
            val type = runCatching { ParametricFilterType.valueOf(parts[5]) }
                .getOrDefault(ParametricFilterType.PEAKING)
            val channel = if (parts.size >= 7) {
                runCatching { EqChannelAssignment.valueOf(parts[6]) }
                    .getOrDefault(EqChannelAssignment.STEREO_LINKED)
            } else {
                EqChannelAssignment.STEREO_LINKED
            }
            ParametricEqBand(
                id = id,
                enabled = enabled,
                frequencyHz = freq,
                gainDb = gain,
                qFactor = q,
                filterType = type,
                channel = channel
            )
        }
        return parsed.ifEmpty { EqualizerState.defaultParametricEq() }
    }

    fun exportAudioPresetJson(preset: AudioPreset): String = buildString {
        append("{\n")
        append("  \"schema\": ").append(escapeJsonString("auralis.audio_preset.v1")).append(",\n")
        append("  \"name\": ").append(escapeJsonString(preset.name)).append(",\n")
        append("  \"eq\": ").append(escapeJsonString(serializeEqualizerSnapshot(preset.equalizerState))).append(",\n")
        append("  \"fx\": ").append(escapeJsonString(serializeEffectsSnapshot(preset.effectsState))).append("\n")
        append("}")
    }

    fun importAudioPresetJson(rawJson: String, newId: String): AudioPreset? {
        val fields = parseFlatJsonObject(rawJson) ?: return null
        if (fields["schema"] != "auralis.audio_preset.v1") return null
        val name = fields["name"]?.trim()?.ifEmpty { "Imported EQ Preset" } ?: "Imported EQ Preset"
        val eqRaw = fields["eq"] ?: return null
        val eqState = deserializeEqualizerSnapshot(eqRaw) ?: return null
        val fxRaw = fields["fx"].orEmpty()
        val fxState = deserializeEffectsSnapshot(fxRaw) ?: AudioEffectsState()
        return AudioPreset(
            id = newId,
            name = name,
            isBuiltIn = false,
            updatedAtEpochMs = System.currentTimeMillis(),
            equalizerState = eqState.copy(activePresetId = newId, isDspEngineActive = false),
            effectsState = fxState.copy(isDspEngineActive = false)
        )
    }

    fun exportEffectPresetJson(preset: EffectPreset): String = buildString {
        append("{\n")
        append("  \"schema\": ").append(escapeJsonString("auralis.effect_preset.v1")).append(",\n")
        append("  \"name\": ").append(escapeJsonString(preset.name)).append(",\n")
        append("  \"fx\": ").append(escapeJsonString(serializeEffectsSnapshot(preset.effectsState))).append("\n")
        append("}")
    }

    fun importEffectPresetJson(rawJson: String, newId: String): EffectPreset? {
        val fields = parseFlatJsonObject(rawJson) ?: return null
        if (fields["schema"] != "auralis.effect_preset.v1") return null
        val name = fields["name"]?.trim()?.ifEmpty { "Imported Effect Preset" } ?: "Imported Effect Preset"
        val fxRaw = fields["fx"] ?: return null
        val fxState = deserializeEffectsSnapshot(fxRaw) ?: return null
        return EffectPreset(
            id = newId,
            name = name,
            isBuiltIn = false,
            updatedAtEpochMs = System.currentTimeMillis(),
            effectsState = fxState.copy(activeEffectPresetId = newId, isDspEngineActive = false)
        )
    }

    private fun escapeJsonString(value: String): String = buildString(value.length + 8) {
        append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> {
                    if (ch.code < 0x20) {
                        append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                    } else {
                        append(ch)
                    }
                }
            }
        }
        append('"')
    }

    private fun parseFlatJsonObject(raw: String): Map<String, String>? {
        val s = raw.trim()
        if (s.length < 2 || s.first() != '{' || s.last() != '}') return null
        val result = linkedMapOf<String, String>()
        var idx = 1

        fun skipWhitespace() {
            while (idx < s.length && s[idx].isWhitespace()) idx++
        }

        fun readJsonString(): String? {
            if (idx >= s.length || s[idx] != '"') return null
            idx++
            val sb = StringBuilder()
            while (idx < s.length) {
                val c = s[idx++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (idx >= s.length) return null
                        when (val esc = s[idx++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'u' -> {
                                if (idx + 4 > s.length) return null
                                val code = s.substring(idx, idx + 4).toIntOrNull(16) ?: return null
                                sb.append(code.toChar())
                                idx += 4
                            }
                            else -> return null
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return null
        }

        skipWhitespace()
        if (idx < s.length && s[idx] == '}') {
            return if (idx == s.lastIndex) result else null
        }
        while (idx < s.length) {
            skipWhitespace()
            val key = readJsonString() ?: return null
            skipWhitespace()
            if (idx >= s.length || s[idx] != ':') return null
            idx++
            skipWhitespace()
            val value = readJsonString() ?: return null
            result[key] = value
            skipWhitespace()
            if (idx >= s.length) return null
            when (s[idx]) {
                ',' -> idx++
                '}' -> {
                    idx++
                    skipWhitespace()
                    return if (idx == s.length) result else null
                }
                else -> return null
            }
        }
        return null
    }
}
