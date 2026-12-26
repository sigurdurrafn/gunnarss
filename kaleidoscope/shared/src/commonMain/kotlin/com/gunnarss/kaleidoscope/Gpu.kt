package com.gunnarss.kaleidoscope

/**
 * The sliver of OpenGL ES 3.0 / WebGL 2 that [Renderer] needs. Programs and textures are plain
 * handles owned by the implementation, and all calls must come from the thread that owns the context.
 */
interface Gpu {
    fun createProgram(vertexSource: String, fragmentSource: String): Int

    fun use(program: Int)

    /** Sets a float, vec2, vec3 or vec4 on the program in use, depending on how many values are given. */
    fun uniform(name: String, vararg values: Float)
    fun uniform(name: String, value: Int)

    /** Sets a `float[]`. */
    fun uniformArray(name: String, values: FloatArray)

    /** Creates an RGBA8 texture that can be both drawn into and sampled. */
    fun createTarget(width: Int, height: Int, mipmaps: Boolean = false, repeat: Boolean = false): Int
    fun deleteTarget(target: Int)

    /** Directs drawing at [target], or at the screen when it is null. */
    fun drawInto(target: Int?, width: Int, height: Int)
    fun clear()
    fun generateMipmaps(target: Int)
    fun bindTexture(unit: Int, uniform: String, texture: Int)

    /** Turns premultiplied alpha blending on or off. */
    fun blend(enabled: Boolean)

    /** Draws one triangle that covers the viewport. The vertex shader derives it from `gl_VertexID`. */
    fun drawFullscreen()

    /** Draws [count] quads as instances, each reading [Sprites.FLOATS] floats as vec4 attributes 0, 1 and 2. */
    fun drawSprites(data: FloatArray, count: Int)
}

/** Layout of the per-instance data that goes from [Chamber] to the sprite shader. */
object Sprites {
    /** x, y, size, angle | r, g, b, alpha | tile, tumble, photo u, photo v (negative u means no photo) */
    const val FLOATS = 12
}
