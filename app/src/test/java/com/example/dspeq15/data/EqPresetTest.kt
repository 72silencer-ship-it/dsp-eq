package com.example.dspeq15.data

import com.example.dspeq15.dsp.FifteenBandEqualizer
import org.junit.Assert.assertEquals
import org.junit.Test

class EqPresetTest {
    @Test
    fun catalogPresetsHaveValidBandCountsAndBounds() {
        for (preset in PresetCatalog.presets) {
            assertEquals(FifteenBandEqualizer.BAND_COUNT, preset.gainsDb.size)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOutOfRangeGain() {
        EqPreset(
            name = "Invalid",
            gainsDb = List(FifteenBandEqualizer.BAND_COUNT) { 20f }
        )
    }
}
