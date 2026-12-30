package com.example.util

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Zero-asset synthesized wooden chess sound effects via AudioTrack.
 * Eliminates bundled audio files to keep APK size minimal.
 */
object ChessSound {
    private const val SAMPLE_RATE = 22050
    private val executor = Executors.newSingleThreadExecutor()

    private val movePcm by lazy { synthWoodTap(freq = 210.0, durationMs = 55, gain = 0.52) }
    private val capturePcm by lazy { synthWoodTap(freq = 145.0, durationMs = 78, gain = 0.72, secondHitMs = 28) }
    private val castlePcm by lazy { synthWoodTap(freq = 225.0, durationMs = 110, gain = 0.55, secondHitMs = 52) }
    private val checkPcm by lazy { synthChime(freqA = 587.3, freqB = 880.0, durationMs = 140, gain = 0.34) }
    private val gameOverPcm by lazy { synthChime(freqA = 392.0, freqB = 587.3, durationMs = 260, gain = 0.38) }

    fun playMove() = playAsync(movePcm)
    fun playCapture() = playAsync(capturePcm)
    fun playCastle() = playAsync(castlePcm)
    fun playCheck() = playAsync(checkPcm)
    fun playGameOver() = playAsync(gameOverPcm)

    private fun playAsync(pcm: ShortArray) {
        executor.execute {
            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep((pcm.size * 1000L) / SAMPLE_RATE + 40L)
                track.stop()
                track.release()
            } catch (_: Throwable) {
                // Ignore audio hardware unavailability silently
            }
        }
    }

    private fun synthWoodTap(
        freq: Double,
        durationMs: Int,
        gain: Double,
        secondHitMs: Int = -1
    ): ShortArray {
        val count = SAMPLE_RATE * durationMs / 1000
        val out = ShortArray(count)
        val secondStart = if (secondHitMs >= 0) SAMPLE_RATE * secondHitMs / 1000 else Int.MAX_VALUE
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 68.0)
            var s = (sin(2.0 * PI * freq * t) + 0.42 * sin(2.0 * PI * freq * 2.15 * t)) * env * gain
            if (i >= secondStart) {
                val t2 = (i - secondStart).toDouble() / SAMPLE_RATE
                val env2 = exp(-t2 * 60.0)
                s += (sin(2.0 * PI * (freq * 1.18) * t2) + 0.3 * sin(2.0 * PI * freq * 2.4 * t2)) * env2 * gain * 0.85
            }
            out[i] = (s.coerceIn(-1.0, 1.0) * 32000).toInt().toShort()
        }
        return out
    }

    private fun synthChime(freqA: Double, freqB: Double, durationMs: Int, gain: Double): ShortArray {
        val count = SAMPLE_RATE * durationMs / 1000
        val out = ShortArray(count)
        val half = count / 2
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = exp(-t * 14.0)
            val f = if (i < half) freqA else freqB
            val envLocal = if (i < half) exp(-t * 20.0) else exp(-((i - half).toDouble() / SAMPLE_RATE) * 15.0)
            val s = sin(2.0 * PI * f * t) * (0.65 * envLocal + 0.35 * env) * gain
            out[i] = (s.coerceIn(-1.0, 1.0) * 32000).toInt().toShort()
        }
        return out
    }
}
