package com.example.dspeq15.dsp

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

class FifteenBandEqualizer(
    private val sampleRate: Int,
    private val channelCount: Int
) {
    companion object {
        const val BAND_COUNT = 15
        const val MIN_GAIN_DB = -12f
        const val MAX_GAIN_DB = 12f

        val CENTER_FREQUENCIES_HZ: List<Int> = listOf(
            25, 40, 63, 100, 160,
            250, 400, 630, 1_000, 1_600,
            2_500, 4_000, 6_300, 10_000, 16_000
        )
    }

    private val filters: Array<Array<Biquad>> =
        Array(channelCount) { Array(BAND_COUNT) { Biquad() } }

    private val currentGainsDb = FloatArray(BAND_COUNT)

    init {
        require(sampleRate > 0) { "Sample rate must be positive." }
        require(channelCount > 0) { "Channel count must be positive." }
    }

    @Synchronized
    fun setGainsDb(gainsDb: FloatArray) {
        require(gainsDb.size == BAND_COUNT) {
            "Expected $BAND_COUNT band gains."
        }

        for (band in 0 until BAND_COUNT) {
            val requested = gainsDb[band]
            require(requested.isFinite()) { "Gain values must be finite." }

            val bounded = requested.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
            if (bounded == currentGainsDb[band]) {
                continue
            }

            currentGainsDb[band] = bounded
            val centerHz = CENTER_FREQUENCIES_HZ[band].toDouble()

            for (channel in 0 until channelCount) {
                filters[channel][band].configurePeaking(
                    sampleRate = sampleRate,
                    frequencyHz = centerHz,
                    q = 1.41421356237,
                    gainDb = bounded.toDouble()
                )
            }
        }
    }

    @Synchronized
    fun gainsDb(): FloatArray = currentGainsDb.copyOf()

    fun reset() {
        for (channelFilters in filters) {
            for (filter in channelFilters) {
                filter.reset()
            }
        }
    }

    fun processInPlace(samples: FloatArray) {
        require(samples.size % channelCount == 0) {
            "Sample count must be divisible by channel count."
        }

        var frameStart = 0
        while (frameStart < samples.size) {
            for (channel in 0 until channelCount) {
                var value = samples[frameStart + channel]

                for (band in 0 until BAND_COUNT) {
                    value = filters[channel][band].process(value)
                }

                samples[frameStart + channel] =
                    if (value.isFinite()) value else 0f
            }

            frameStart += channelCount
        }
    }

    private class Biquad {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0

        private var z1 = 0.0
        private var z2 = 0.0

        fun configurePeaking(
            sampleRate: Int,
            frequencyHz: Double,
            q: Double,
            gainDb: Double
        ) {
            if (
                gainDb == 0.0 ||
                frequencyHz >= sampleRate.toDouble() * 0.49
            ) {
                setIdentity()
                return
            }

            val a = 10.0.pow(gainDb / 40.0)
            val omega = 2.0 * PI * frequencyHz / sampleRate.toDouble()
            val sinOmega = sin(omega)
            val cosOmega = cos(omega)
            val alpha = sinOmega / (2.0 * q)

            val rawB0 = 1.0 + alpha * a
            val rawB1 = -2.0 * cosOmega
            val rawB2 = 1.0 - alpha * a
            val rawA0 = 1.0 + alpha / a
            val rawA1 = -2.0 * cosOmega
            val rawA2 = 1.0 - alpha / a

            val inverseA0 = 1.0 / rawA0
            b0 = rawB0 * inverseA0
            b1 = rawB1 * inverseA0
            b2 = rawB2 * inverseA0
            a1 = rawA1 * inverseA0
            a2 = rawA2 * inverseA0
        }

        fun process(input: Float): Float {
            val x = input.toDouble()
            val output = b0 * x + z1
            z1 = b1 * x - a1 * output + z2
            z2 = b2 * x - a2 * output
            return output.toFloat()
        }

        fun reset() {
            z1 = 0.0
            z2 = 0.0
        }

        private fun setIdentity() {
            b0 = 1.0
            b1 = 0.0
            b2 = 0.0
            a1 = 0.0
            a2 = 0.0
            reset()
        }
    }
}
