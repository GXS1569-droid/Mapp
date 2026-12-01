package com.auralis.audio.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "audio_presets")
data class PresetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isBuiltIn: Boolean,
    val updatedAtEpochMs: Long,
    val eqEnabled: Boolean,
    val eqTopology: String,
    val preampDb: Float,
    val bassDb: Float,
    val trebleDb: Float,
    val gainRangeDb: Float,
    val stereoLinkEnabled: Boolean,
    val graphicBandGainsSerialized: String,
    val parametricBandsSerialized: String,
    val effectsMasterEnabled: Boolean,
    val bassBoostEnabled: Boolean,
    val bassBoostStrength: Float,
    val trebleBoostEnabled: Boolean,
    val trebleBoostStrength: Float,
    val stereoWidenerEnabled: Boolean,
    val stereoWidth: Float,
    val crossfeedEnabled: Boolean,
    val crossfeedAmount: Float,
    val reverbEnabled: Boolean,
    val reverbPreset: String,
    val reverbWetMix: Float,
    val limiterEnabled: Boolean,
    val limiterCeilingDb: Float,
    val stereoBalance: Float,
    val effectsSerialized: String = ""
)
