package com.example.dspeq15.data

import com.example.dspeq15.dsp.FifteenBandEqualizer

object GainCodec {
    fun encode(gainsDb: FloatArray): String {
        require(gainsDb.size == FifteenBandEqualizer.BAND_COUNT) {
            "Expected 15 band gains."
        }

        return gainsDb.joinToString(separator = ",") { gain ->
            require(gain.isFinite()) { "Gain values must be finite." }
            gain.coerceIn(
                FifteenBandEqualizer.MIN_GAIN_DB,
                FifteenBandEqualizer.MAX_GAIN_DB
            ).toString()
        }
    }

    fun decode(encoded: String?): FloatArray? {
        if (encoded.isNullOrBlank()) {
            return null
        }

        val parts = encoded.split(',')
        if (parts.size != FifteenBandEqualizer.BAND_COUNT) {
            return null
        }

        val result = FloatArray(FifteenBandEqualizer.BAND_COUNT)
        for (index in parts.indices) {
            val parsed = parts[index].trim().toFloatOrNull() ?: return null
            if (!parsed.isFinite()) {
                return null
            }

            result[index] = parsed.coerceIn(
                FifteenBandEqualizer.MIN_GAIN_DB,
                FifteenBandEqualizer.MAX_GAIN_DB
            )
        }

        return result
    }
}
