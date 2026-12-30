package com.example.dspeq15.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import com.example.dspeq15.dsp.FifteenBandEqualizer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

class PcmAudioPlayer(
    context: Context,
    private val onStatus: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val requestedGains = AtomicReference(
        FloatArray(FifteenBandEqualizer.BAND_COUNT)
    )

    @Volatile
    private var activeSession: Session? = null

    @Synchronized
    fun setGainsDb(gainsDb: FloatArray) {
        require(gainsDb.size == FifteenBandEqualizer.BAND_COUNT) {
            "Expected 15 band gains."
        }
        requestedGains.set(gainsDb.copyOf())
    }

    @Synchronized
    fun play(uri: Uri) {
        stop()

        val session = Session()
        activeSession = session

        emitStatus("Opening audio…")

        val worker = Thread(
            { decodeAndPlay(session, uri) },
            "DspEqAudioPlayer"
        ).apply {
            isDaemon = true
        }

        session.thread = worker
        worker.start()
    }

    @Synchronized
    fun stop() {
        val session = activeSession
        if (session == null) {
            emitStatus("Stopped.")
            return
        }

        activeSession = null
        session.cancelled.set(true)
        session.thread?.interrupt()

        val track = session.audioTrack
        if (track != null) {
            try {
                track.pause()
            } catch (_: Exception) {
            }
            try {
                track.flush()
            } catch (_: Exception) {
            }
            try {
                track.stop()
            } catch (_: Exception) {
            }
        }

        emitStatus("Stopped.")
    }

    fun close() {
        stop()
    }

    private fun decodeAndPlay(session: Session, uri: Uri) {
        var extractor: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var decoderStarted = false
        var output: PcmOutput? = null

        try {
            val mediaExtractor = MediaExtractor()
            extractor = mediaExtractor
            mediaExtractor.setDataSource(appContext, uri, null)

            var audioTrackIndex = -1
            var selectedFormat: MediaFormat? = null

            for (index in 0 until mediaExtractor.trackCount) {
                val format = mediaExtractor.getTrackFormat(index)
                val mime = format.getString(MediaFormat.KEY_MIME)
                if (mime?.startsWith("audio/") == true) {
                    audioTrackIndex = index
                    selectedFormat = format
                    break
                }
            }

            if (audioTrackIndex < 0) {
                throw IllegalArgumentException("No audio track was found.")
            }

            val inputFormat = selectedFormat
                ?: throw IllegalArgumentException("Audio format is unavailable.")
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalArgumentException("Audio MIME type is unavailable.")

            mediaExtractor.selectTrack(audioTrackIndex)

            val mediaCodec = MediaCodec.createDecoderByType(mime)
            decoder = mediaCodec
            mediaCodec.configure(inputFormat, null, null, 0)
            mediaCodec.start()
            decoderStarted = true

            emitStatus("Decoding audio…")

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone && !session.cancelled.get()) {
                if (!inputDone) {
                    val inputIndex = mediaCodec.dequeueInputBuffer(10_000L)
                    if (inputIndex >= 0) {
                        val inputBuffer = mediaCodec.getInputBuffer(inputIndex)
                            ?: throw IllegalStateException(
                                "Decoder input buffer is unavailable."
                            )

                        inputBuffer.clear()
                        val sampleSize = mediaExtractor.readSampleData(
                            inputBuffer,
                            0
                        )

                        if (sampleSize < 0) {
                            mediaCodec.queueInputBuffer(
                                inputIndex,
                                0,
                                0,
                                0L,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            val presentationTime =
                                mediaExtractor.sampleTime.coerceAtLeast(0L)

                            mediaCodec.queueInputBuffer(
                                inputIndex,
                                0,
                                sampleSize,
                                presentationTime,
                                0
                            )
                            mediaExtractor.advance()
                        }
                    }
                }

                val outputIndex = mediaCodec.dequeueOutputBuffer(
                    bufferInfo,
                    10_000L
                )

                when {
                    outputIndex >= 0 -> {
                        val encodedBuffer = mediaCodec.getOutputBuffer(outputIndex)
                        if (encodedBuffer != null && bufferInfo.size > 0) {
                            val currentOutput = output
                                ?: createOutput(mediaCodec.outputFormat, session).also {
                                    output = it
                                    emitStatus(
                                        "Playing (${it.sampleRate} Hz, ${it.channelCount} ch, app-local DSP)"
                                    )
                                }

                            encodedBuffer.position(bufferInfo.offset)
                            encodedBuffer.limit(bufferInfo.offset + bufferInfo.size)
                            currentOutput.write(encodedBuffer, requestedGains.get())
                        }

                        mediaCodec.releaseOutputBuffer(outputIndex, false)

                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }

                    outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        output?.release()
                        val created = createOutput(mediaCodec.outputFormat, session)
                        output = created
                        emitStatus(
                            "Playing (${created.sampleRate} Hz, ${created.channelCount} ch, app-local DSP)"
                        )
                    }
                }
            }

            if (!session.cancelled.get()) {
                emitStatus("Finished playback.")
            }
        } catch (ex: Exception) {
            if (!session.cancelled.get()) {
                emitStatus("Playback error: ${ex.message ?: ex.javaClass.simpleName}")
            }
        } finally {
            output?.release()
            session.audioTrack = null

            if (decoder != null) {
                if (decoderStarted) {
                    try {
                        decoder.stop()
                    } catch (_: Exception) {
                    }
                }
                try {
                    decoder.release()
                } catch (_: Exception) {
                }
            }

            try {
                extractor?.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun createOutput(format: MediaFormat, session: Session): PcmOutput {
        val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        val channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val pcmEncoding = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            format.containsKey(MediaFormat.KEY_PCM_ENCODING)
        ) {
            format.getInteger(MediaFormat.KEY_PCM_ENCODING)
        } else {
            AudioFormat.ENCODING_PCM_16BIT
        }

        val channelMask = when (channelCount) {
            1 -> AudioFormat.CHANNEL_OUT_MONO
            2 -> AudioFormat.CHANNEL_OUT_STEREO
            4 -> AudioFormat.CHANNEL_OUT_QUAD
            6 -> AudioFormat.CHANNEL_OUT_5POINT1
            8 -> AudioFormat.CHANNEL_OUT_7POINT1_SURROUND
            else -> throw IllegalArgumentException(
                "Unsupported channel count: $channelCount"
            )
        }

        val minBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            channelMask,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(sampleRate / 10 * channelCount * 2)

        val audioTrack = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setChannelMask(channelMask)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(minBytes * 2)
            .build()

        session.audioTrack = audioTrack
        audioTrack.play()

        return PcmOutput(
            sampleRate = sampleRate,
            channelCount = channelCount,
            inputEncoding = pcmEncoding,
            audioTrack = audioTrack
        )
    }

    private fun emitStatus(message: String) {
        onStatus(message)
    }

    private class Session {
        val cancelled = AtomicBoolean(false)

        @Volatile
        var thread: Thread? = null

        @Volatile
        var audioTrack: AudioTrack? = null
    }

    private class PcmOutput(
        val sampleRate: Int,
        val channelCount: Int,
        private val inputEncoding: Int,
        private val audioTrack: AudioTrack
    ) {
        private val equalizer = FifteenBandEqualizer(sampleRate, channelCount)
        private var floatScratch = FloatArray(0)
        private var pcm16Scratch = ShortArray(0)

        fun write(source: ByteBuffer, gainsDb: FloatArray) {
            equalizer.setGainsDb(gainsDb)

            val ordered = source.slice().order(ByteOrder.LITTLE_ENDIAN)
            val sampleCount = when (inputEncoding) {
                AudioFormat.ENCODING_PCM_FLOAT -> ordered.remaining() / 4
                AudioFormat.ENCODING_PCM_16BIT -> ordered.remaining() / 2
                else -> throw IllegalArgumentException(
                    "Unsupported PCM encoding: $inputEncoding"
                )
            }

            val alignedCount = sampleCount - (sampleCount % channelCount)
            if (alignedCount <= 0) {
                return
            }

            if (floatScratch.size < alignedCount) {
                floatScratch = FloatArray(alignedCount)
            }
            val floatView = if (floatScratch.size == alignedCount) {
                floatScratch
            } else {
                FloatArray(alignedCount)
            }

            if (inputEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                for (i in 0 until alignedCount) {
                    floatView[i] = ordered.float
                }
            } else {
                for (i in 0 until alignedCount) {
                    floatView[i] = ordered.short / 32768f
                }
            }

            equalizer.processInPlace(floatView)

            if (pcm16Scratch.size < alignedCount) {
                pcm16Scratch = ShortArray(alignedCount)
            }
            for (i in 0 until alignedCount) {
                val clamped = floatView[i].coerceIn(-1f, 1f)
                pcm16Scratch[i] = (clamped * 32767f).roundToInt().toShort()
            }

            var written = 0
            while (written < alignedCount) {
                val result = audioTrack.write(
                    pcm16Scratch,
                    written,
                    alignedCount - written,
                    AudioTrack.WRITE_BLOCKING
                )
                if (result <= 0) {
                    break
                }
                written += result
            }
        }

        fun release() {
            try {
                audioTrack.pause()
            } catch (_: Exception) {
            }
            try {
                audioTrack.flush()
            } catch (_: Exception) {
            }
            try {
                audioTrack.stop()
            } catch (_: Exception) {
            }
            try {
                audioTrack.release()
            } catch (_: Exception) {
            }
        }
    }
}
