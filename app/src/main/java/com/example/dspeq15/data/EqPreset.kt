package com.example.dspeq15.data

import com.example.dspeq15.dsp.FifteenBandEqualizer

data class EqPreset(
    val name: String,
    val gainsDb: List<Float>
) {
    init {
        require(name.isNotBlank()) { "Preset name must not be blank." }
        require(gainsDb.size == FifteenBandEqualizer.BAND_COUNT) {
            "A preset must contain exactly 15 gains."
        }
        require(
            gainsDb.all {
                it.isFinite() &&
                    it >= FifteenBandEqualizer.MIN_GAIN_DB &&
                    it <= FifteenBandEqualizer.MAX_GAIN_DB
            }
        ) {
            "Preset gains must be finite and within the supported range."
        }
    }

    fun toFloatArray(): FloatArray = gainsDb.toFloatArray()
}

object PresetCatalog {
    val presets: List<EqPreset> = listOf(
        EqPreset(
            name = "Flat",
            gainsDb = List(FifteenBandEqualizer.BAND_COUNT) { 0f }
        ),
        EqPreset(
            name = "Bass boost",
            gainsDb = listOf(
                6f, 5f, 4f, 3f, 2f,
                1f, 0f, 0f, 0f, 0f,
                0f, 0f, 0f, 0f, 0f
            )
        ),
        EqPreset(
            name = "Vocal",
            gainsDb = listOf(
                0f, 0f, 0f, -1f, -1f,
                0f, 2f, 4f, 4f, 2f,
                0f, -1f, 0f, 0f, 0f
            )
        ),
        EqPreset(
            name = "Rock",
            gainsDb = listOf(
                4f, 3f, 2f, 0f, -1f,
                -1f, 1f, 3f, 4f, 2f,
                0f, 1f, 3f, 4f, 4f
            )
        ),
        EqPreset(
            name = "Treble boost",
            gainsDb = listOf(
                0f, 0f, 0f, 0f, 0f,
                0f, 0f, 0f, 0f, 1f,
                2f, 3f, 4f, 5f, 5f
            )
        )
    )
}
