package com.example.dspeq15.data

import android.content.Context
import com.example.dspeq15.dsp.FifteenBandEqualizer

class PresetStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    fun loadGainsDb(): FloatArray {
        return GainCodec.decode(preferences.getString(KEY_GAINS, null))
            ?: FloatArray(FifteenBandEqualizer.BAND_COUNT)
    }

    fun saveGainsDb(gainsDb: FloatArray) {
        preferences.edit()
            .putString(KEY_GAINS, GainCodec.encode(gainsDb))
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "dsp_eq_preferences"
        const val KEY_GAINS = "gains_db"
    }
}
