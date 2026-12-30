package com.example.dspeq15.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.example.dspeq15.audio.PcmAudioPlayer
import com.example.dspeq15.data.PresetCatalog
import com.example.dspeq15.data.PresetStore
import com.example.dspeq15.dsp.FifteenBandEqualizer
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private lateinit var presetStore: PresetStore
    private lateinit var player: PcmAudioPlayer
    private lateinit var statusView: TextView
    private lateinit var gainsDb: FloatArray

    private val sliders = mutableListOf<SeekBar>()
    private val gainLabels = mutableListOf<TextView>()
    private var selectedUri: Uri? = null
    private var updatingSliders = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        presetStore = PresetStore(this)
        gainsDb = presetStore.loadGainsDb()

        player = PcmAudioPlayer(this) { status ->
            runOnUiThread {
                statusView.text = status
            }
        }
        player.setGainsDb(gainsDb)

        setContentView(buildContentView())
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_PICK_AUDIO && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            selectedUri = uri
            player.play(uri)
        }
    }

    override fun onDestroy() {
        player.close()
        super.onDestroy()
    }

    private fun buildContentView(): ScrollView {
        val density = resources.displayMetrics.density
        val pad = (16 * density).roundToInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        root.addView(
            TextView(this).apply {
                text = "15-Band DSP Equalizer"
                textSize = 22f
            }
        )

        root.addView(
            TextView(this).apply {
                text = "Applies custom 15-band peaking DSP only to audio played inside this app. Stock Android does not let regular third-party apps process every other app's system audio."
                textSize = 13f
                setPadding(0, (6 * density).roundToInt(), 0, (12 * density).roundToInt())
            }
        )

        val transportRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        transportRow.addView(
            Button(this).apply {
                text = "Pick & Play Audio"
                setOnClickListener { openAudioPicker() }
            }
        )

        transportRow.addView(
            Button(this).apply {
                text = "Replay"
                setOnClickListener { selectedUri?.let(player::play) }
            }
        )

        transportRow.addView(
            Button(this).apply {
                text = "Stop"
                setOnClickListener { player.stop() }
            }
        )

        root.addView(transportRow)

        statusView = TextView(this).apply {
            text = "Idle. Pick an audio file to begin."
            textSize = 13f
            setPadding(0, (8 * density).roundToInt(), 0, (12 * density).roundToInt())
        }
        root.addView(statusView)

        val presetScroll = HorizontalScrollView(this)
        val presetRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        for (preset in PresetCatalog.presets) {
            presetRow.addView(
                Button(this).apply {
                    text = preset.name
                    isAllCaps = false
                    setOnClickListener {
                        applyGains(preset.toFloatArray(), syncSliders = true)
                    }
                }
            )
        }
        presetScroll.addView(presetRow)
        root.addView(presetScroll)

        val maxProgress = ((FifteenBandEqualizer.MAX_GAIN_DB - FifteenBandEqualizer.MIN_GAIN_DB) * 2).roundToInt()

        for (band in 0 until FifteenBandEqualizer.BAND_COUNT) {
            val freqHz = FifteenBandEqualizer.CENTER_FREQUENCIES_HZ[band]
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, (4 * density).roundToInt(), 0, (4 * density).roundToInt())
            }

            val freqLabel = TextView(this).apply {
                text = formatFrequency(freqHz)
                width = (68 * density).roundToInt()
            }

            val valueLabel = TextView(this).apply {
                text = formatGain(gainsDb[band])
                width = (68 * density).roundToInt()
                gravity = Gravity.END
            }

            val seekBar = SeekBar(this).apply {
                max = maxProgress
                progress = gainToProgress(gainsDb[band])
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f
                )
                setOnSeekBarChangeListener(
                    object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(
                            bar: SeekBar?,
                            progress: Int,
                            fromUser: Boolean
                        ) {
                            if (updatingSliders || !fromUser) {
                                return
                            }
                            val updated = gainsDb.copyOf()
                            updated[band] = progressToGain(progress)
                            applyGains(updated, syncSliders = false)
                        }

                        override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                        override fun onStopTrackingTouch(bar: SeekBar?) = Unit
                    }
                )
            }

            sliders.add(seekBar)
            gainLabels.add(valueLabel)

            row.addView(freqLabel)
            row.addView(seekBar)
            row.addView(valueLabel)
            root.addView(row)
        }

        return ScrollView(this).apply {
            addView(root)
        }
    }

    private fun applyGains(newGains: FloatArray, syncSliders: Boolean) {
        gainsDb = newGains.copyOf()
        player.setGainsDb(gainsDb)
        presetStore.saveGainsDb(gainsDb)

        updatingSliders = true
        for (band in 0 until FifteenBandEqualizer.BAND_COUNT) {
            gainLabels[band].text = formatGain(gainsDb[band])
            if (syncSliders) {
                sliders[band].progress = gainToProgress(gainsDb[band])
            }
        }
        updatingSliders = false
    }

    private fun openAudioPicker() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQUEST_PICK_AUDIO)
    }

    private fun gainToProgress(gainDb: Float): Int =
        ((gainDb - FifteenBandEqualizer.MIN_GAIN_DB) * 2f).roundToInt()

    private fun progressToGain(progress: Int): Float =
        FifteenBandEqualizer.MIN_GAIN_DB + (progress / 2f)

    private fun formatFrequency(hz: Int): String =
        if (hz >= 1_000) {
            val khz = hz / 1_000.0
            if (hz % 1_000 == 0) "${hz / 1_000} kHz"
            else String.format(Locale.US, "%.1f kHz", khz)
        } else {
            "$hz Hz"
        }

    private fun formatGain(db: Float): String =
        String.format(Locale.US, "%+.1f dB", db)

    private companion object {
        const val REQUEST_PICK_AUDIO = 1001
    }
}
