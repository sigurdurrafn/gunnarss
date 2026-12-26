package com.gunnarss.kaleidoscope

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SceneTest {
    @Test
    fun turningTheDeviceTurnsThePattern() {
        val still = Scene()
        val turned = Scene()
        val frames = 60
        repeat(frames) {
            val angle = (it + 1) * PI / 2 / frames
            turned.motion.onAcceleration((sin(angle) * 9.81).toFloat(), (cos(angle) * 9.81).toFloat())
            still.step()
            turned.step()
        }
        assertEquals(PI / 2, wrapAngle(turned.turn - still.turn).toDouble(), absoluteTolerance = 0.05)
    }

    @Test
    fun lyingFlatDoesNotSpin() {
        val motion = Motion()
        val random = Random(1)
        repeat(100) {
            motion.onAcceleration(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f)
            assertEquals(0f, motion.takeTurn(FRAME))
        }
    }

    @Test
    fun piecesSinkTheWayGravityPulls() {
        assertTrue(drift(pullX = 0f, pullY = -1f).second < -0.03f)
        assertTrue(drift(pullX = 1f, pullY = 0f).first > 0.03f)
    }

    @Test
    fun blowingLiftsPiecesAgainstGravity() {
        assertTrue(drift(pullX = 0f, pullY = -1f, blow = 1f).second > 0.1f)
    }

    @Test
    fun spritesStayFiniteWhenShaken() {
        val chamber = Chamber(Random(1)).apply { fill(Theme.NEON) }
        val random = Random(2)
        repeat(600) {
            chamber.step(0.05f, random.nextFloat() * 8 - 4, random.nextFloat() * 8 - 4, 0.3f, random.nextFloat(), 2f)
            for (i in 0 until chamber.spriteCount * Sprites.FLOATS) assertTrue(chamber.sprites[i].isFinite())
        }
        assertTrue(chamber.spriteCount > 0)
    }

    @Test
    fun quickTapsEndUpAtTheLastSelection() {
        val scene = Scene()
        repeat(4) {
            scene.mirrors = scene.mirrors.next()
            scene.theme = scene.theme.next(hasPhotos = false)
            scene.step()
        }
        repeat(180) { scene.step() }
        assertEquals(scene.mirrors, scene.toMirrors)
        assertEquals(scene.theme, scene.toTheme)
        assertEquals(1f, scene.morph)
    }

    @Test
    fun photosAreSkippedWithoutPhotos() {
        assertEquals(Theme.SNOW, Theme.NEON.next(hasPhotos = false))
        assertEquals(Theme.PHOTOS, Theme.NEON.next(hasPhotos = true))
    }

    private fun Scene.step() = update(FRAME, Sound.SILENCE, hasPhotos = false)

    /** Average velocity of all pieces in one step, after two seconds. */
    private fun drift(pullX: Float, pullY: Float, blow: Float = 0f): Pair<Float, Float> {
        val chamber = Chamber(Random(1)).apply { fill(Theme.SNOW) }
        fun step() = chamber.step(FRAME, pullX, pullY, turn = 0f, blow = blow, jolt = 0f)
        repeat(120) { step() }
        val before = chamber.positions()
        step()
        // Pieces that enter or leave the edge change the count and order, so only compare what lines up.
        val moves = before.zip(chamber.positions()) { a, b -> b.first - a.first to b.second - a.second }
            .filter { (x, y) -> abs(x) < 0.05f && abs(y) < 0.05f }
        return moves.map { it.first }.average().toFloat() / FRAME to moves.map { it.second }.average().toFloat() / FRAME
    }

    private fun Chamber.positions() =
        List(spriteCount) { sprites[it * Sprites.FLOATS] to sprites[it * Sprites.FLOATS + 1] }

    private companion object {
        const val FRAME = 1 / 60f
    }
}
