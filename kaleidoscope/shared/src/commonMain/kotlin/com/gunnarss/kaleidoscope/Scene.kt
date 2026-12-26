package com.gunnarss.kaleidoscope

import kotlin.concurrent.Volatile
import kotlin.math.min

/**
 * Everything that changes over time, without any drawing. The UI may set [mirrors], [theme] and [auto] and call
 * [stir] from any thread. [update] and the values it computes belong to the render thread.
 */
class Scene(val motion: Motion = Motion()) {
    @Volatile
    var mirrors: Mirrors = Mirrors.STAR

    @Volatile
    var theme: Theme = Theme.SNOW

    /** Moves on to other mirrors and pieces now and then, on the beat if there is one. */
    @Volatile
    var auto: Boolean = false

    /** Called on the render thread when [auto] has changed [mirrors] or [theme]. */
    @Volatile
    var onAutoChange: () -> Unit = {}

    val chamber = Chamber()

    var sound: Sound = Sound.SILENCE
        private set
    var time = 0f
        private set

    /** How far the pattern has turned, in radians. */
    var turn = 0f
        private set

    /** Turning speed in rad/s, smoothed. */
    var turnRate = 0f
        private set
    var tiltX = 0f
        private set
    var tiltY = 0f
        private set

    /** Jumps to 1 on a beat and fades out. */
    var pulse = 0f
        private set

    /** Bass that has added up over time, so the pattern travels further when the music is loud. */
    var travel = 0f
        private set

    var fromMirrors: Mirrors = mirrors
        private set
    var toMirrors: Mirrors = mirrors
        private set

    /** Progress from [fromMirrors] to [toMirrors], from 0 to 1. */
    var morph = 1f
        private set

    var fromTheme: Theme = theme
        private set
    var toTheme: Theme = theme
        private set
    var themeMorph = 1f
        private set

    private var filledWith: Theme? = null
    private var lastBeat: Int? = null
    private var sinceAutoChange = 0f
    private var autoChanges = 0

    @Volatile
    private var stirred = Stir(0f, 0f)

    /** Pushes the pieces along with a finger. The distance is in screen widths, with y up. */
    fun stir(dx: Float, dy: Float) {
        stirred = Stir((stirred.x + dx).coerceIn(-1f, 1f), (stirred.y + dy).coerceIn(-1f, 1f))
    }

    fun update(elapsed: Float, heard: Sound, hasPhotos: Boolean) {
        // After a pause, carry on from the same place instead of jumping ahead.
        val dt = elapsed.coerceIn(0f, 0.05f)
        time += dt
        sound = heard

        val beat = lastBeat?.let { heard.beats != it } ?: false
        lastBeat = heard.beats
        pulse = if (beat) 1f else pulse * (1 - min(dt * 5f, 1f))
        travel += dt * (0.05f + 0.12f * heard.bass)

        val turned = motion.takeTurn(dt)
        turn = (turn + turned + dt * (0.03f + 0.08f * heard.mid)).mod(TAU)
        if (dt > 0f) turnRate += (turned / dt - turnRate) * min(dt * 8f, 1f)
        tiltX += (motion.pullX.coerceIn(-1.5f, 1.5f) - tiltX) * min(dt * 6f, 1f)
        tiltY += (motion.pullY.coerceIn(-1.5f, 1.5f) - tiltY) * min(dt * 6f, 1f)

        if (auto) changeNowAndThen(dt, beat, hasPhotos)
        followSelection(dt)

        val stir = stirred
        stirred = Stir(0f, 0f)
        chamber.step(
            dt = dt,
            pullX = motion.pullX + stir.x * STIR_FORCE,
            pullY = motion.pullY + stir.y * STIR_FORCE,
            turn = turned,
            blow = heard.blow,
            jolt = if (beat) min(heard.bass, 2f) else 0f,
        )
    }

    private fun changeNowAndThen(dt: Float, beat: Boolean, hasPhotos: Boolean) {
        sinceAutoChange += dt
        if (sinceAutoChange < AUTO_MIN_SECONDS || !beat && sinceAutoChange < AUTO_MAX_SECONDS) return
        sinceAutoChange = 0f
        autoChanges++
        mirrors = mirrors.next()
        if (autoChanges % 2 == 0) theme = theme.next(hasPhotos)
        onAutoChange()
    }

    private fun followSelection(dt: Float) {
        // Let a running transition finish first, so that quick taps never make the picture jump.
        if (morph >= 1f && mirrors != toMirrors) {
            fromMirrors = toMirrors
            toMirrors = mirrors
            morph = 0f
        }
        morph = min(morph + dt / 0.7f, 1f)

        if (themeMorph >= 1f && theme != toTheme) {
            fromTheme = toTheme
            toTheme = theme
            themeMorph = 0f
        }
        themeMorph = min(themeMorph + dt / 1.2f, 1f)
        if (filledWith != toTheme) {
            chamber.fill(toTheme)
            filledWith = toTheme
        }
    }

    private class Stir(val x: Float, val y: Float)

    private companion object {
        const val STIR_FORCE = 60f
        const val AUTO_MIN_SECONDS = 14f
        const val AUTO_MAX_SECONDS = 22f
    }
}
