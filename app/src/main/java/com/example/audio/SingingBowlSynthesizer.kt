package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Synthesizes authentic multi-harmonic Tibetan singing bowl tones into PCM audio
 * played on USAGE_ALARM so chimes remain clearly audible even during Android Do Not Disturb.
 */
object SingingBowlSynthesizer {
    private const val TAG = "SingingBowlSynth"
    private const val SAMPLE_RATE = 44100
    private val audioScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun playOpeningBowl() {
        audioScope.launch {
            playBowlStrike(baseFreqHz = 216.0, durationSeconds = 5.5, gain = 0.78)
        }
    }

    fun playClosingCadence() {
        audioScope.launch {
            playBowlStrike(baseFreqHz = 216.0, durationSeconds = 4.2, gain = 0.80)
            delay(1600)
            playBowlStrike(baseFreqHz = 216.0, durationSeconds = 6.0, gain = 0.85)
        }
    }

    fun playMindfulChime() {
        audioScope.launch {
            playBowlStrike(baseFreqHz = 288.0, durationSeconds = 5.0, gain = 0.75)
        }
    }

    suspend fun playMindfulChimeBlocking() {
        playBowlStrike(baseFreqHz = 288.0, durationSeconds = 4.6, gain = 0.78)
    }

    fun triggerMindfulVibration(context: Context) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (!vibrator.hasVibrator()) return

            // Gentle, unhurried meditative double-pulse (inhale pause exhale)
            val timings = longArrayOf(0L, 260L, 380L, 420L)
            val amplitudes = intArrayOf(0, 110, 0, 150)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(timings, -1)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Unable to trigger mindful vibration", e)
        }
    }

    private fun playBowlStrike(baseFreqHz: Double, durationSeconds: Double, gain: Double) {
        val totalSamples = (SAMPLE_RATE * durationSeconds).toInt()
        val pcm = ShortArray(totalSamples)

        // Tibetan singing bowl metallic partial ratios & decay constants
        val partials = doubleArrayOf(1.0, 2.756, 5.404, 8.933)
        val partialAmps = doubleArrayOf(0.58, 0.25, 0.11, 0.05)
        val decayTau = doubleArrayOf(2.45, 1.45, 0.78, 0.36)
        val beatHz = doubleArrayOf(0.85, 1.65, 2.4, 3.1)

        val attackSamples = (SAMPLE_RATE * 0.022).toInt().coerceAtLeast(1)
        val fadeOutStart = (totalSamples * 0.88).toInt()

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / SAMPLE_RATE
            val attackEnv = if (i < attackSamples) {
                0.5 * (1.0 - cos(PI * i / attackSamples))
            } else {
                1.0
            }
            val tailFade = if (i >= fadeOutStart) {
                val progress = (i - fadeOutStart).toDouble() / (totalSamples - fadeOutStart).coerceAtLeast(1)
                0.5 * (1.0 + cos(PI * progress))
            } else {
                1.0
            }

            var sample = 0.0
            for (p in partials.indices) {
                val freq = baseFreqHz * partials[p]
                val decay = exp(-t / decayTau[p])
                val shimmer = 0.86 + 0.14 * sin(2.0 * PI * beatHz[p] * t)
                val tone = sin(2.0 * PI * freq * t) + 0.22 * sin(2.0 * PI * (freq + 0.65) * t)
                sample += partialAmps[p] * decay * shimmer * tone
            }

            val scaled = (sample * attackEnv * tailFade * gain * Short.MAX_VALUE)
                .coerceIn(Short.MIN_VALUE.toDouble(), Short.MAX_VALUE.toDouble())
            pcm[i] = scaled.toInt().toShort()
        }

        var track: AudioTrack? = null
        try {
            val byteLength = pcm.size * 2
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            track = AudioTrack.Builder()
                .setAudioAttributes(attributes)
                .setAudioFormat(format)
                .setBufferSizeInBytes(byteLength)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()

            val sleepMs = (durationSeconds * 1000).toLong() + 120L
            Thread.sleep(sleepMs)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to play singing bowl audio", e)
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Exception) {
            }
        }
    }
}
