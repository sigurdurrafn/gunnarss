package com.gunnarss.kaleidoscope

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AudioAnalyzerTest {
    private val random = Random(1)

    @Test
    fun silenceIsStill() {
        val sounds = analyze(seconds = 2f) { random.nextFloat() * 0.0005f }
        assertTrue(sounds.all { it.blow == 0f && it.bass == 0f && it.beats == 0 })
    }

    @Test
    fun blowingIsRecognized() {
        var low = 0f
        // Brown noise with some hiss on top, which is roughly what wind on a microphone sounds like.
        val sounds = analyze(seconds = 1.5f) {
            low = low * 0.97f + (random.nextFloat() - 0.5f) * 0.3f
            low + (random.nextFloat() - 0.5f) * 0.05f
        }
        assertTrue(sounds.last().blow > 0.5f, "blow was ${sounds.last().blow}")
        assertTrue(sounds.last().bass < 0.8f, "Wind should not count as music")
    }

    @Test
    fun musicIsNotBlowing() {
        val sounds = analyze(seconds = 6f, sample = ::song)
        assertEquals(0f, sounds.maxOf { it.blow })
    }

    @Test
    fun hissIsNotBlowing() {
        val sounds = analyze(seconds = 1f) { (random.nextFloat() - 0.5f) * 0.6f }
        assertEquals(0f, sounds.maxOf { it.blow })
    }

    @Test
    fun beatsFollowTheKickDrum() {
        val sounds = analyze(seconds = 6f, sample = ::song)
        assertTrue(sounds.last().beats in 10..13, "Heard ${sounds.last().beats} beats out of 12")
    }

    @Test
    fun levelsDoNotDependOnVolume() {
        val loud = analyze(seconds = 4f, sample = ::song).takeLast(60).map { it.bass }.average()
        val quiet = analyze(seconds = 4f) { song(it) * 0.1f }.takeLast(60).map { it.bass }.average()
        assertEquals(loud, quiet, absoluteTolerance = 0.1)
    }

    /** Two kicks per second over a chord. */
    private fun song(t: Float): Float {
        val sinceKick = t % 0.5f
        val kick = 0.6f * exp(-sinceKick * 18) * sine(55f, sinceKick)
        return kick + 0.08f * (sine(220f, t) + sine(277.2f, t) + sine(329.6f, t) + sine(880f, t))
    }

    private fun sine(frequency: Float, t: Float) = sin(2 * PI * frequency * t).toFloat()

    private fun analyze(seconds: Float, sample: (Float) -> Float): List<Sound> {
        val analyzer = AudioAnalyzer(SAMPLE_RATE)
        val hops = (seconds * SAMPLE_RATE / AudioAnalyzer.HOP).toInt()
        return List(hops) { hop ->
            analyzer.process(FloatArray(AudioAnalyzer.HOP) { sample((hop * AudioAnalyzer.HOP + it) / SAMPLE_RATE.toFloat()) })
            analyzer.sound
        }
    }

    private companion object {
        const val SAMPLE_RATE = 44_100
    }
}
