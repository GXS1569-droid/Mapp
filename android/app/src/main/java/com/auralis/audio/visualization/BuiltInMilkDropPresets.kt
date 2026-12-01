package com.auralis.audio.visualization

/**
 * Curated built-in presets authored as genuine MilkDrop `.milk` INI files so they
 * execute through the exact same parser and OpenGL ES 3.0 renderer as user-imported files.
 */
object BuiltInMilkDropPresets {

    data class BuiltInMilkEntry(
        val id: String,
        val rawMilk: String
    )

    val entries: List<BuiltInMilkEntry> = listOf(
        BuiltInMilkEntry(
            id = "milk_builtin_cyan_tunnel",
            rawMilk = """
                [preset00]
                name=Auralis Cyan Tunnel
                author=Auralis Audio Labs
                fDecay=0.975
                fGammaAdj=1.35
                fWaveAlpha=0.92
                fWaveScale=1.15
                nWaveMode=0
                wave_r=0.34
                wave_g=0.80
                wave_b=0.95
                zoom=1.035
                rot=0.014
                cx=0.5
                cy=0.5
                warp=0.18
                per_frame_1=zoom = zoom + 0.032 * bass;
                per_frame_2=rot = rot + 0.025 * sin(time * 0.65) + 0.015 * treb;
                per_frame_3=wave_r = 0.28 + 0.35 * treb;
                per_frame_4=wave_g = 0.72 + 0.22 * sin(time * 0.8);
                per_frame_5=wave_b = 0.90 + 0.10 * cos(time * 0.5);
                shapecode_0_enabled=1
                shapecode_0_sides=32
                shapecode_0_rad=0.22
                shapecode_0_r=0.34
                shapecode_0_g=0.80
                shapecode_0_b=0.95
                shapecode_0_a=0.45
            """.trimIndent()
        ),
        BuiltInMilkEntry(
            id = "milk_builtin_solaris_warp",
            rawMilk = """
                [preset00]
                name=Solaris Beat Warp
                author=Auralis Audio Labs
                fDecay=0.968
                fGammaAdj=1.45
                fWaveAlpha=0.95
                fWaveScale=1.25
                nWaveMode=2
                wave_r=0.95
                wave_g=0.68
                wave_b=0.30
                zoom=1.02
                rot=-0.018
                warp=0.32
                bDarkenCenter=1
                per_frame_1=zoom = 1.01 + 0.055 * max(0, bass_att - 0.35);
                per_frame_2=rot = -0.02 * cos(time * 0.9) + 0.022 * mid;
                per_frame_3=dx = 0.008 * sin(time * 1.1);
                per_frame_4=dy = 0.008 * cos(time * 0.9);
                per_frame_5=wave_r = 0.92 + 0.08 * bass;
                per_frame_6=wave_g = 0.45 + 0.45 * mid;
                per_frame_7=wave_b = 0.20 + 0.55 * treb;
                shapecode_0_enabled=1
                shapecode_0_sides=6
                shapecode_0_rad=0.28
                shapecode_0_r=0.95
                shapecode_0_g=0.70
                shapecode_0_b=0.35
                shapecode_0_a=0.55
            """.trimIndent()
        ),
        BuiltInMilkEntry(
            id = "milk_builtin_bass_scope",
            rawMilk = """
                [preset00]
                name=Deep Bass Oscilloscope
                author=Auralis Audio Labs
                fDecay=0.952
                fGammaAdj=1.25
                fWaveAlpha=1.0
                fWaveScale=1.45
                nWaveMode=6
                wave_r=0.40
                wave_g=0.95
                wave_b=0.72
                zoom=0.992
                rot=0.004
                warp=0.06
                per_frame_1=zoom = 0.985 + 0.04 * bass;
                per_frame_2=wave_y = 0.5 + 0.06 * sin(time * 1.5);
                per_frame_3=wave_g = 0.78 + 0.22 * bass;
                per_frame_4=wave_b = 0.55 + 0.40 * treb;
            """.trimIndent()
        ),
        BuiltInMilkEntry(
            id = "milk_builtin_chromatic_spiral",
            rawMilk = """
                [preset00]
                name=Chromatic Spiral Drift
                author=Auralis Audio Labs
                fDecay=0.982
                fGammaAdj=1.30
                fWaveAlpha=0.88
                fWaveScale=1.10
                nWaveMode=1
                wave_r=0.85
                wave_g=0.38
                wave_b=0.95
                zoom=1.028
                rot=0.032
                warp=0.24
                per_frame_1=q1 = sin(time * 0.42);
                per_frame_2=rot = 0.028 * q1 + 0.02 * treb_att;
                per_frame_3=zoom = 1.022 + 0.03 * mid_att;
                per_frame_4=wave_r = 0.5 + 0.5 * sin(time * 0.7);
                per_frame_5=wave_g = 0.5 + 0.5 * sin(time * 0.9 + 2.1);
                per_frame_6=wave_b = 0.5 + 0.5 * sin(time * 1.1 + 4.2);
                shapecode_0_enabled=1
                shapecode_0_sides=4
                shapecode_0_rad=0.18
                shapecode_0_r=0.85
                shapecode_0_g=0.38
                shapecode_0_b=0.95
                shapecode_0_a=0.40
            """.trimIndent()
        ),
        BuiltInMilkEntry(
            id = "milk_builtin_harmonic_matrix",
            rawMilk = """
                [preset00]
                name=Harmonic Matrix Pulse
                author=Auralis Audio Labs
                fDecay=0.960
                fGammaAdj=1.40
                fWaveAlpha=0.90
                fWaveScale=1.30
                nWaveMode=4
                wave_r=0.35
                wave_g=0.88
                wave_b=1.0
                zoom=1.015
                rot=0.0
                sx=1.01
                sy=0.992
                warp=0.14
                per_frame_1=sx = 1.0 + 0.025 * bass * sin(time);
                per_frame_2=sy = 1.0 + 0.025 * mid * cos(time);
                per_frame_3=dx = 0.004 * cos(time * 2.0) * treb;
                per_frame_4=dy = 0.004 * sin(time * 2.0) * bass;
                wavecode_0_enabled=1
                wavecode_0_samples=256
                wavecode_0_r=0.95
                wavecode_0_g=0.72
                wavecode_0_b=0.36
                wavecode_0_a=0.65
            """.trimIndent()
        ),
        BuiltInMilkEntry(
            id = "milk_builtin_ambient_nebula",
            rawMilk = """
                [preset00]
                name=Ambient Nebula Drift
                author=Auralis Audio Labs
                fDecay=0.986
                fGammaAdj=1.22
                fWaveAlpha=0.76
                fWaveScale=0.95
                nWaveMode=0
                wave_r=0.48
                wave_g=0.72
                wave_b=0.96
                zoom=1.012
                rot=0.008
                warp=0.28
                bDarkenCenter=1
                per_frame_1=zoom = 1.008 + 0.018 * bass_att;
                per_frame_2=rot = 0.006 * sin(time * 0.3);
                per_frame_3=cx = 0.5 + 0.08 * sin(time * 0.25);
                per_frame_4=cy = 0.5 + 0.08 * cos(time * 0.31);
                per_frame_5=wave_r = 0.42 + 0.25 * treb_att;
                per_frame_6=wave_g = 0.65 + 0.25 * mid_att;
                per_frame_7=wave_b = 0.92;
            """.trimIndent()
        )
    )
}
