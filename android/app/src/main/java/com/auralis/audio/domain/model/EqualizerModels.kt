package com.auralis.audio.domain.model

enum class EqualizerTopology(val displayName: String) {
    GRAPHIC("Graphic EQ"),
    PARAMETRIC("Parametric EQ")
}

enum class ParametricFilterType(val label: String, val shortLabel: String) {
    PEAKING("Peaking", "PK"),
    LOW_SHELF("Low Shelf", "LS"),
    HIGH_SHELF("High Shelf", "HS"),
    LOW_PASS("Low Pass", "LP"),
    HIGH_PASS("High Pass", "HP"),
    BAND_PASS("Band Pass", "BP"),
    NOTCH("Notch", "NT")
}

enum class EqChannelAssignment(val label: String, val shortLabel: String) {
    STEREO_LINKED("Stereo (L+R)", "L+R"),
    LEFT_ONLY("Left Channel", "L"),
    RIGHT_ONLY("Right Channel", "R")
}

data class GraphicEqBand(
    val index: Int,
    val centerFrequencyHz: Float,
    val gainDb: Float = 0f,
    val enabled: Boolean = true
)

data class ParametricEqBand(
    val id: String,
    val enabled: Boolean = true,
    val frequencyHz: Float,
    val gainDb: Float = 0f,
    val qFactor: Float = 1.0f,
    val filterType: ParametricFilterType = ParametricFilterType.PEAKING,
    val channel: EqChannelAssignment = EqChannelAssignment.STEREO_LINKED
)

/**
 * Unified Equalizer state shared across Basic, Advanced, and Expert modes,
 * and across both Graphic EQ and Parametric EQ topologies.
 * Switching topologies or control modes never discards any band or global values.
 */
data class EqualizerState(
    val enabled: Boolean = false,
    val topology: EqualizerTopology = EqualizerTopology.GRAPHIC,
    val preampDb: Float = 0f,
    val bassDb: Float = 0f,
    val trebleDb: Float = 0f,
    val gainRangeDb: Float = 15f,
    val stereoLinkEnabled: Boolean = true,
    val graphicBands: List<GraphicEqBand> = defaultTenBandGraphicEq(),
    val parametricBands: List<ParametricEqBand> = defaultParametricEq(),
    val selectedParametricBandId: String = "peq_1",
    val activePresetId: String? = null,
    val isDspEngineActive: Boolean = false
) {
    companion object {
        const val MAX_PARAMETRIC_BANDS = 12
        val SUPPORTED_GAIN_RANGES_DB = listOf(6f, 12f, 15f, 24f)

        val TEN_BAND_FREQUENCIES_HZ = listOf(
            31.25f, 62.5f, 125f, 250f, 500f,
            1000f, 2000f, 4000f, 8000f, 16000f
        )

        fun defaultTenBandGraphicEq(): List<GraphicEqBand> =
            TEN_BAND_FREQUENCIES_HZ.mapIndexed { index, freq ->
                GraphicEqBand(index = index, centerFrequencyHz = freq, gainDb = 0f)
            }

        fun defaultParametricEq(): List<ParametricEqBand> = listOf(
            ParametricEqBand(
                id = "peq_1",
                enabled = true,
                frequencyHz = 60f,
                gainDb = 0f,
                qFactor = 0.71f,
                filterType = ParametricFilterType.LOW_SHELF,
                channel = EqChannelAssignment.STEREO_LINKED
            ),
            ParametricEqBand(
                id = "peq_2",
                enabled = true,
                frequencyHz = 220f,
                gainDb = 0f,
                qFactor = 1.2f,
                filterType = ParametricFilterType.PEAKING,
                channel = EqChannelAssignment.STEREO_LINKED
            ),
            ParametricEqBand(
                id = "peq_3",
                enabled = true,
                frequencyHz = 1000f,
                gainDb = 0f,
                qFactor = 1.0f,
                filterType = ParametricFilterType.PEAKING,
                channel = EqChannelAssignment.STEREO_LINKED
            ),
            ParametricEqBand(
                id = "peq_4",
                enabled = true,
                frequencyHz = 4200f,
                gainDb = 0f,
                qFactor = 1.4f,
                filterType = ParametricFilterType.PEAKING,
                channel = EqChannelAssignment.STEREO_LINKED
            ),
            ParametricEqBand(
                id = "peq_5",
                enabled = true,
                frequencyHz = 11500f,
                gainDb = 0f,
                qFactor = 0.71f,
                filterType = ParametricFilterType.HIGH_SHELF,
                channel = EqChannelAssignment.STEREO_LINKED
            )
        )
    }
}
