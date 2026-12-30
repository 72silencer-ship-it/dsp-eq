package com.example.dspeq15.dsp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class FifteenBandEqualizerTest {
    @Test
    fun flatResponseLeavesSamplesUnchanged() {
        val eq = FifteenBandEqualizer(sampleRate = 48_000, channelCount = 2)
        val input = floatArrayOf(0.25f, -0.25f, 0.5f, -0.5f)
        val expected = input.copyOf()

        eq.processInPlace(input)
        assertArrayEquals(expected, input, 1e-6f)
    }

    @Test
    fun boostingOneKilohertzIncreasesPeakAmplitude() {
        val sampleRate = 48_000
        val eq = FifteenBandEqualizer(sampleRate = sampleRate, channelCount = 1)
        val gains = FloatArray(FifteenBandEqualizer.BAND_COUNT)
        gains[8] = 6f
        eq.setGainsDb(gains)

        val buffer = FloatArray(4_800) { i ->
            (0.2 * sin(2.0 * PI * 1_000.0 * i / sampleRate)).toFloat()
        }
        eq.processInPlace(buffer)

        val steadyPeak = buffer.drop(2_400).maxOf { abs(it) }
        assertTrue("Expected boosted peak > 0.3, got $steadyPeak", steadyPeak > 0.3f)
    }
}
