package com.gunnarss.kaleidoscope

import kotlin.concurrent.Volatile
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What the microphone hears.
 *
 * [bass], [mid] and [treble] are relative to their own recent average, like in MilkDrop: around 1 for steady
 * music, above it on a hit and 0 in silence, regardless of the volume.
 */
class Sound(
    val bass: Float,
    val mid: Float,
    val treble: Float,
    /** Increases by one on every beat, so that a reader on another thread can't miss one. */
    val beats: Int,
    /** How hard someone blows on the microphone, from 0 to 1. */
    val blow: Float,
    /** The latest [WAVE_SIZE] points of the waveform, scaled to roughly -1..1. */
    val wave: FloatArray,
) {
    companion object {
        const val WAVE_SIZE = 64
        val SILENCE = Sound(0f, 0f, 0f, beats = 0, blow = 0f, wave = FloatArray(WAVE_SIZE))
    }
}

/** Turns microphone samples into [Sound]. Samples come in on the audio thread, and [sound] is safe to read on any. */
class AudioAnalyzer(private val sampleRate: Int) {
    @Volatile
    var sound: Sound = Sound.SILENCE
        private set

    private val history = FloatArray(FFT_SIZE)
    private val real = FloatArray(FFT_SIZE)
    private val imaginary = FloatArray(FFT_SIZE)
    private val power = FloatArray(FFT_SIZE / 2)
    private val window = FloatArray(FFT_SIZE) { 0.5f - 0.5f * cos(2 * PI * it / FFT_SIZE).toFloat() }

    private val bass = Band()
    private val mid = Band()
    private val treble = Band()

    private var beats = 0
    private var hopsSinceBeat = 0
    private var blowingHops = 0
    private var blow = 0f

    /** Takes the next [HOP] mono samples, in -1..1. */
    fun process(samples: FloatArray) {
        require(samples.size == HOP) { "Expected $HOP samples but got ${samples.size}" }
        history.copyInto(history, destinationOffset = 0, startIndex = HOP)
        samples.copyInto(history, destinationOffset = FFT_SIZE - HOP)

        val mean = history.average().toFloat()
        var energy = 0f
        for (i in history.indices) {
            val sample = history[i] - mean
            energy += sample * sample
            real[i] = sample * window[i]
            imaginary[i] = 0f
        }
        val rms = sqrt(energy / FFT_SIZE)
        fft(real, imaginary)
        for (i in power.indices) power[i] = real[i] * real[i] + imaginary[i] * imaginary[i]

        updateBlow(rms)

        // Wind noise swamps everything else, so music only counts while nobody blows.
        val audible = smoothstep(SILENCE_RMS, SILENCE_RMS * 3, rms) * (1 - blow)
        val previousBass = bass.level
        bass.update(energyBetween(30f, 180f))
        mid.update(energyBetween(180f, 2000f))
        treble.update(energyBetween(2000f, 10000f))

        hopsSinceBeat++
        val beat = bass.level > 1.35f && bass.level > previousBass * 1.15f
        if (beat && audible > 0.5f && hopsSinceBeat * HOP > sampleRate / 4) {
            beats++
            hopsSinceBeat = 0
        }

        sound = Sound(
            bass = bass.level * audible,
            mid = mid.level * audible,
            treble = treble.level * audible,
            beats = beats,
            blow = blow,
            wave = FloatArray(Sound.WAVE_SIZE) {
                val sample = history[FFT_SIZE - HOP + it * HOP / Sound.WAVE_SIZE] - mean
                (sample / max(rms * 2.5f, 1e-4f)).coerceIn(-1f, 1f) * audible
            },
        )
    }

    /**
     * Blowing is loud, leans heavily towards low frequencies, and is noise rather than notes all the way up.
     * It also lasts, unlike a drum hit.
     */
    private fun updateBlow(rms: Float) {
        val total = energyBetween(20f, 10000f)
        val lowShare = if (total > 0f) energyBetween(20f, 500f) / total else 0f
        val isWind = rms > BLOW_RMS && lowShare > 0.55f && noisiness(200f, 4000f) > 0.42f
        blowingHops = if (isWind) min(blowingHops + 1, 8) else max(blowingHops - 2, 0)

        val target = if (blowingHops >= 4) smoothstep(BLOW_RMS * 0.6f, BLOW_RMS * 5, rms) else 0f
        blow += (target - blow) * if (target > blow) 0.5f else 0.12f
        if (blow < 0.01f) blow = 0f
    }

    /**
     * Spectral flatness, averaged over narrow slices so that the overall slope of the spectrum doesn't matter.
     * Louder slices count for more, or the near silence between the notes of a song would pass for noise.
     * Noise lands near 0.56, and anything made of notes well below that.
     */
    private fun noisiness(from: Float, to: Float): Float {
        var sum = 0f
        var weights = 0f
        var start = bin(from)
        while (start + SLICE <= bin(to)) {
            var logs = 0f
            var total = 0f
            for (i in start until start + SLICE) {
                logs += ln(power[i] + 1e-12f)
                total += power[i] + 1e-12f
            }
            val weight = sqrt(total)
            sum += weight * exp(logs / SLICE) / (total / SLICE)
            weights += weight
            start += SLICE
        }
        return sum / weights
    }

    private fun energyBetween(from: Float, to: Float): Float {
        var sum = 0f
        for (i in bin(from)..bin(to)) sum += power[i]
        return sum
    }

    private fun bin(frequency: Float): Int =
        (frequency * FFT_SIZE / sampleRate).toInt().coerceIn(1, power.lastIndex)

    /** Follows the loudness of a frequency band relative to its average over the last few seconds. */
    private class Band {
        private var average = 0f
        var level = 0f
            private set

        fun update(energy: Float) {
            val amplitude = sqrt(energy)
            average += (amplitude - average) * if (amplitude > average) 0.03f else 0.01f
            val relative = if (average > 0f) min(amplitude / average, 3f) else 0f
            level += (relative - level) * if (relative > level) 0.7f else 0.25f
        }
    }

    companion object {
        /** Samples per call to [process]. */
        const val HOP = 1024
        private const val FFT_SIZE = 2 * HOP
        private const val SLICE = 16
        private const val SILENCE_RMS = 0.002f
        private const val BLOW_RMS = 0.05f
    }
}

/** In-place radix-2 FFT. The size must be a power of two. */
internal fun fft(real: FloatArray, imaginary: FloatArray) {
    val n = real.size
    var j = 0
    for (i in 1 until n) {
        var bit = n shr 1
        while (j and bit != 0) {
            j = j xor bit
            bit = bit shr 1
        }
        j = j xor bit
        if (i < j) {
            real[i] = real[j].also { real[j] = real[i] }
            imaginary[i] = imaginary[j].also { imaginary[j] = imaginary[i] }
        }
    }

    var length = 2
    while (length <= n) {
        val half = length / 2
        val step = -2 * PI / length
        for (k in 0 until half) {
            val c = cos(step * k).toFloat()
            val s = sin(step * k).toFloat()
            // A stepped range would allocate here, thousands of times per second.
            var a = k
            while (a < n) {
                val b = a + half
                val re = real[b] * c - imaginary[b] * s
                val im = real[b] * s + imaginary[b] * c
                real[b] = real[a] - re
                imaginary[b] = imaginary[a] - im
                real[a] += re
                imaginary[a] += im
                a += length
            }
        }
        length *= 2
    }
}

internal fun smoothstep(from: Float, to: Float, value: Float): Float {
    val t = ((value - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}
