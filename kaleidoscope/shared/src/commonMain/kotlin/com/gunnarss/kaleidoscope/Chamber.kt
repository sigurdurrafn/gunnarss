package com.gunnarss.kaleidoscope

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * The loose pieces that the mirrors look at. They drift through thick liquid in a 1x1 space that wraps around
 * at the edges, so there is always something in view and the mirrors can look past the edge without a seam.
 */
class Chamber(private val random: Random = Random.Default) {
    private val pieces = List(PIECES) {
        // Start on a jittered grid, since pure chance leaves big gaps.
        Piece(
            x = (it % COLUMNS + random.nextFloat()) / COLUMNS,
            y = (it / COLUMNS + random.nextFloat()) / (PIECES / COLUMNS),
            phase = random.nextFloat() * TAU,
            weight = 0.5f + random.nextFloat(),
        )
    }
    private var clock = 0f

    /** Instance data for [Gpu.drawSprites]. A piece across an edge is drawn on both sides. */
    val sprites = FloatArray(PIECES * 4 * Sprites.FLOATS)
    var spriteCount = 0
        private set

    /** Swaps the contents. Pieces keep their place and shrink into their new look one by one. */
    fun fill(theme: Theme) {
        for (piece in pieces) {
            piece.nextLook = Look(
                tile = theme.tiles.random(random),
                color = theme.colors.random(random),
                // Squaring makes small pieces common and large ones rare.
                size = random.nextFloat().let { theme.sizes.start + it * it * (theme.sizes.endInclusive - theme.sizes.start) },
                opacity = theme.opacity,
                photoU = if (theme == Theme.PHOTOS) random.nextFloat() else -1f,
                photoV = random.nextFloat(),
            )
        }
    }

    /**
     * @param pullX sideways pull in g
     * @param pullY upward pull in g
     * @param turn radians that the device turned since the last step
     * @param jolt strength of a kick from the music, or 0
     */
    fun step(dt: Float, pullX: Float, pullY: Float, turn: Float, blow: Float, jolt: Float) {
        clock += dt
        for (piece in pieces) {
            // Two layers of sines make a cheap swirling current.
            val swirl = 0.02f + 0.5f * blow
            val currentX = swirl * sin(TAU * piece.y * 2 + clock * 0.7f + piece.phase * 0.3f)
            val currentY = swirl * cos(TAU * piece.x * 2 - clock * 0.5f + piece.phase * 0.3f)
            val targetX = pullX * SINK_SPEED * piece.weight + currentX
            val targetY = pullY * SINK_SPEED * piece.weight + currentY + blow * GUST_SPEED / piece.weight

            val follow = (dt * 3f).coerceAtMost(1f)
            piece.vx += (targetX - piece.vx) * follow
            piece.vy += (targetY - piece.vy) * follow

            val fromCenterX = piece.x - 0.5f
            val fromCenterY = piece.y - 0.5f
            // The device turns around the liquid, so seen from the device the liquid turns the other way.
            piece.vx += fromCenterY * turn * 0.8f
            piece.vy -= fromCenterX * turn * 0.8f

            if (jolt > 0f) {
                val angle = random.nextFloat() * TAU
                piece.vx += cos(angle) * jolt * 0.12f
                piece.vy += sin(angle) * jolt * 0.12f
                piece.spin += (random.nextFloat() - 0.5f) * jolt * 5f
            }

            val restingSpin = sin(piece.phase * 7) * 0.4f + (piece.vx - piece.vy) * 1.5f
            piece.spin += (restingSpin - piece.spin) * (dt * 1.5f).coerceAtMost(1f)
            piece.angle += piece.spin * dt
            piece.tumble += (0.3f + hypot(piece.vx, piece.vy) * 5f) * dt * piece.weight
        }
        keepApart(dt)
        for (piece in pieces) {
            piece.x = wrap(piece.x + piece.vx * dt)
            piece.y = wrap(piece.y + piece.vy * dt)
            piece.changeLook(dt)
        }
        writeSprites()
    }

    private fun keepApart(dt: Float) {
        for (i in pieces.indices) {
            for (j in i + 1 until pieces.size) {
                val a = pieces[i]
                val b = pieces[j]
                val dx = shortestWay(a.x - b.x)
                val dy = shortestWay(a.y - b.y)
                val distance = hypot(dx, dy)
                if (distance >= PERSONAL_SPACE || distance < 1e-5f) continue
                val push = (1 - distance / PERSONAL_SPACE) * dt * 0.5f / distance
                a.vx += dx * push
                a.vy += dy * push
                b.vx -= dx * push
                b.vy -= dy * push
            }
        }
    }

    private fun writeSprites() {
        spriteCount = 0
        for (piece in pieces) {
            val look = piece.look ?: continue
            val reach = look.size * piece.scale
            if (reach <= 0f) continue
            for (offsetY in -1..1) {
                val y = piece.y + offsetY
                if (y + reach < 0f || y - reach > 1f) continue
                for (offsetX in -1..1) {
                    val x = piece.x + offsetX
                    if (x + reach < 0f || x - reach > 1f) continue
                    write(piece, look, x, y, reach)
                }
            }
        }
    }

    private fun write(piece: Piece, look: Look, x: Float, y: Float, reach: Float) {
        var i = spriteCount++ * Sprites.FLOATS
        sprites[i++] = x
        sprites[i++] = y
        sprites[i++] = reach
        sprites[i++] = piece.angle
        sprites[i++] = look.color.r
        sprites[i++] = look.color.g
        sprites[i++] = look.color.b
        sprites[i++] = look.opacity
        sprites[i++] = look.tile.toFloat()
        sprites[i++] = piece.tumble
        sprites[i++] = look.photoU
        sprites[i] = look.photoV
    }

    private class Look(
        val tile: Int,
        val color: Rgb,
        val size: Float,
        val opacity: Float,
        val photoU: Float,
        val photoV: Float,
    )

    private class Piece(var x: Float, var y: Float, val phase: Float, val weight: Float) {
        var vx = 0f
        var vy = 0f
        var angle = phase
        var spin = 0f
        var tumble = phase * 3
        var scale = 0f
            private set
        var look: Look? = null
            private set
        var nextLook: Look? = null

        fun changeLook(dt: Float) {
            // The weight staggers the pieces, so that they don't all change at once.
            val rate = dt * 2.5f * weight
            if (nextLook != null) {
                scale -= rate
                if (scale <= 0f || look == null) {
                    scale = 0f
                    look = nextLook
                    nextLook = null
                }
            } else {
                scale = (scale + rate).coerceAtMost(1f)
            }
        }
    }

    companion object {
        private const val COLUMNS = 8
        private const val PIECES = COLUMNS * 9
        private const val PERSONAL_SPACE = 0.13f
        private const val SINK_SPEED = 0.09f
        private const val GUST_SPEED = 0.9f

        private fun wrap(value: Float): Float = value - floor(value)

        private fun shortestWay(delta: Float): Float = delta - floor(delta + 0.5f)
    }
}
