package com.gunnarss.kaleidoscope

import kotlin.math.max
import kotlin.math.min

/**
 * Draws a [Scene] in four steps:
 *
 * 1. Once, the shapes of all pieces go into an atlas.
 * 2. The pieces are drawn as sprites into the chamber, a texture that repeats seamlessly.
 * 3. The chamber is folded by the mirrors on top of a warped copy of the previous frame, which leaves trails.
 * 4. The background, the trails and a sharp fold of the chamber are combined on the screen.
 *
 * It holds GPU resources, so make a new one when the context is lost. The [Scene] can be kept.
 */
class Renderer(private val gpu: Gpu) {
    private val atlasProgram = gpu.createProgram(Shaders.FULLSCREEN_VERTEX, Shaders.ATLAS)
    private val photoProgram = gpu.createProgram(Shaders.FULLSCREEN_VERTEX, Shaders.PHOTO_GROUND)
    private val spriteProgram = gpu.createProgram(Shaders.SPRITE_VERTEX, Shaders.SPRITE_FRAGMENT)
    private val trailProgram = gpu.createProgram(Shaders.FULLSCREEN_VERTEX, Shaders.TRAILS)
    private val screenProgram = gpu.createProgram(Shaders.FULLSCREEN_VERTEX, Shaders.SCREEN)

    private val atlas = gpu.createTarget(ATLAS_SIZE, ATLAS_SIZE, mipmaps = true)
    private val chamber = gpu.createTarget(CHAMBER_SIZE, CHAMBER_SIZE, mipmaps = true, repeat = true)
    private var trails: Trails? = null

    private var width = 1
    private var height = 1

    init {
        gpu.blend(false)
        gpu.drawInto(atlas, ATLAS_SIZE, ATLAS_SIZE)
        gpu.use(atlasProgram)
        gpu.drawFullscreen()
        gpu.generateMipmaps(atlas)
    }

    fun resize(width: Int, height: Int) {
        this.width = max(width, 1)
        this.height = max(height, 1)
        trails?.let {
            gpu.deleteTarget(it.previous)
            gpu.deleteTarget(it.next)
        }
        val trailWidth = max(this.width / 2, 1)
        val trailHeight = max(this.height / 2, 1)
        trails = Trails(
            trailWidth,
            trailHeight,
            previous = gpu.createTarget(trailWidth, trailHeight),
            next = gpu.createTarget(trailWidth, trailHeight),
        )
    }

    /** @param photos a square texture with a 2x2 grid of photos, or null if there are none */
    fun draw(scene: Scene, photos: Int?) {
        val trails = checkNotNull(trails) { "resize() must be called before draw()" }
        drawChamber(scene, photos)
        drawTrails(scene, trails)
        drawScreen(scene, trails)
        trails.swap()
    }

    private fun drawChamber(scene: Scene, photos: Int?) {
        gpu.drawInto(chamber, CHAMBER_SIZE, CHAMBER_SIZE)
        gpu.clear()

        val photoAmount = if (photos == null) 0f else scene.mixThemes { if (it == Theme.PHOTOS) 1f else 0f }
        if (photos != null && photoAmount > 0f) {
            gpu.blend(false)
            gpu.use(photoProgram)
            gpu.bindTexture(0, "uPhotos", photos)
            gpu.uniform("uTime", scene.time)
            gpu.uniform("uMid", scene.sound.mid)
            gpu.uniform("uAmount", photoAmount)
            gpu.drawFullscreen()
        }

        gpu.blend(true)
        gpu.use(spriteProgram)
        gpu.bindTexture(0, "uAtlas", atlas)
        gpu.bindTexture(1, "uPhotos", photos ?: atlas)
        gpu.uniform("uHasPhotos", if (photos == null) 0f else 1f)
        gpu.uniform("uSwell", 1f + 0.22f * scene.pulse + 0.06f * scene.sound.bass)
        gpu.uniform("uSparkle", 0.7f + 0.5f * scene.sound.treble)
        gpu.drawSprites(scene.chamber.sprites, scene.chamber.spriteCount)
        gpu.blend(false)
        gpu.generateMipmaps(chamber)
    }

    private fun drawTrails(scene: Scene, trails: Trails) {
        gpu.drawInto(trails.next, trails.width, trails.height)
        gpu.use(trailProgram)
        setFold(scene)
        gpu.bindTexture(1, "uPrevious", trails.previous)
        gpu.uniform("uTrails", scene.mixThemes { it.trails })
        gpu.uniform("uHueDrift", scene.mixThemes { it.hueDrift })
        gpu.uniform("uSound", scene.sound.bass, scene.sound.mid, scene.sound.treble, scene.sound.blow)
        gpu.uniform("uTurnRate", scene.turnRate.coerceIn(-4f, 4f))
        gpu.uniformArray("uWave", scene.sound.wave)
        gpu.drawFullscreen()
    }

    private fun drawScreen(scene: Scene, trails: Trails) {
        gpu.drawInto(null, width, height)
        gpu.use(screenProgram)
        setFold(scene)
        gpu.bindTexture(1, "uTrailTexture", trails.next)
        gpu.uniform("uTrails", scene.mixThemes { it.trails })
        gpu.uniform("uPulse", scene.pulse)
        gpu.uniform("uCenter", scene.mixThemes { it.center.r }, scene.mixThemes { it.center.g }, scene.mixThemes { it.center.b })
        gpu.uniform("uEdge", scene.mixThemes { it.edge.r }, scene.mixThemes { it.edge.g }, scene.mixThemes { it.edge.b })
        gpu.drawFullscreen()
    }

    /** Sets what `look()` in the shaders needs. */
    private fun setFold(scene: Scene) {
        val short = min(width, height).toFloat()
        gpu.uniform("uAspect", width / short, height / short)
        gpu.uniform("uFrom", scene.fromMirrors.ordinal)
        gpu.uniform("uTo", scene.toMirrors.ordinal)
        gpu.uniform("uMorph", smoothstep(0f, 1f, scene.morph))
        gpu.uniform("uTurn", scene.turn)
        gpu.uniform("uTilt", scene.tiltX, scene.tiltY)
        gpu.uniform("uTime", scene.time)
        gpu.uniform("uTravel", scene.travel)
        gpu.bindTexture(0, "uChamber", chamber)
    }

    private inline fun Scene.mixThemes(value: (Theme) -> Float): Float {
        val from = value(fromTheme)
        return from + (value(toTheme) - from) * themeMorph
    }

    private class Trails(val width: Int, val height: Int, var previous: Int, var next: Int) {
        fun swap() {
            previous = next.also { next = previous }
        }
    }

    private companion object {
        const val ATLAS_SIZE = 2048
        const val CHAMBER_SIZE = 1024
    }
}
