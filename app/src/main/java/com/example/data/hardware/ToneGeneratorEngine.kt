package com.example.data.hardware

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.annotation.StringRes
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

enum class ToneWaveform(@StringRes val labelRes: Int) {
    SINE(R.string.tone_wave_sine),
    SQUARE(R.string.tone_wave_square),
    TRIANGLE(R.string.tone_wave_triangle)
}

class ToneGeneratorEngine {
    private val sampleRate = 44100
    private var playJob: Job? = null
    private var audioTrack: AudioTrack? = null

    @Volatile
    private var targetFrequencyHz: Float = 440f

    @Volatile
    private var targetGain: Float = 0.5f

    @Volatile
    private var targetWaveform: ToneWaveform = ToneWaveform.SINE

    fun updateParams(frequencyHz: Float, gain: Float, waveform: ToneWaveform) {
        targetFrequencyHz = frequencyHz.coerceIn(20f, 18000f)
        targetGain = gain.coerceIn(0f, 1f)
        targetWaveform = waveform
    }

    fun start(scope: CoroutineScope) {
        if (playJob?.isActive == true) return
        playJob = scope.launch(Dispatchers.Default) {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            audioTrack = track
            val buffer = ShortArray(minBuf / 2)
            var phase = 0.0

            try {
                track.play()
                while (isActive) {
                    val freq = targetFrequencyHz.toDouble()
                    val amp = targetGain.toDouble() * Short.MAX_VALUE * 0.8
                    val wave = targetWaveform
                    val phaseIncrement = 2.0 * PI * freq / sampleRate

                    for (i in buffer.indices) {
                        val sample = when (wave) {
                            ToneWaveform.SINE -> sin(phase)
                            ToneWaveform.SQUARE -> if (sin(phase) >= 0.0) 0.7 else -0.7
                            ToneWaveform.TRIANGLE -> {
                                val normalized = phase / (2.0 * PI)
                                1.0 - 4.0 * abs((normalized + 0.25) % 1.0 - 0.5)
                            }
                        }
                        buffer[i] = (sample * amp).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        phase += phaseIncrement
                        if (phase >= 2.0 * PI) phase -= 2.0 * PI
                    }
                    track.write(buffer, 0, buffer.size)
                }
            } catch (_: Exception) {
            } finally {
                try {
                    track.stop()
                    track.release()
                } catch (_: Exception) {
                }
                audioTrack = null
            }
        }
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
    }
}
