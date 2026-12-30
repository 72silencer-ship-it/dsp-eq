package com.example.dspeq15.data

import com.example.dspeq15.dsp.FifteenBandEqualizer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GainCodecTest {
    @Test
    fun roundTripsClampedGains() {
        val input = FloatArray(FifteenBandEqualizer.BAND_COUNT) { it - 7f }
        val decoded = GainCodec.decode(GainCodec.encode(input))
        assertArrayEquals(input, decoded, 0.0001f)
    }

    @Test
    fun returnsNullForMalformedPayload() {
        assertNull(GainCodec.decode("1.0,2.0"))
        assertNull(GainCodec.decode(null))
    }
}
