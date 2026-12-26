package com.gunnarss.kaleidoscope

import android.graphics.Bitmap
import android.opengl.GLES30.*
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** [Gpu] on OpenGL ES 3. Create it on the GL thread, once per context. */
class GlesGpu : Gpu {
    private val framebuffers = mutableMapOf<Int, Int>()
    private val uniforms = mutableMapOf<Int, MutableMap<String, Int>>()
    private var program = 0
    private val spriteBuffer = generate { glGenBuffers(1, it, 0) }
    private var spriteData = floatBuffer(0)

    override fun createProgram(vertexSource: String, fragmentSource: String): Int {
        val program = glCreateProgram()
        val shaders = listOf(
            compile(GL_VERTEX_SHADER, vertexSource),
            compile(GL_FRAGMENT_SHADER, fragmentSource),
        )
        shaders.forEach { glAttachShader(program, it) }
        glLinkProgram(program)
        val status = IntArray(1)
        glGetProgramiv(program, GL_LINK_STATUS, status, 0)
        check(status[0] == GL_TRUE) { "Program failed to link: ${glGetProgramInfoLog(program)}" }
        shaders.forEach { glDeleteShader(it) }
        return program
    }

    private fun compile(type: Int, source: String): Int {
        val shader = glCreateShader(type)
        glShaderSource(shader, source)
        glCompileShader(shader)
        val status = IntArray(1)
        glGetShaderiv(shader, GL_COMPILE_STATUS, status, 0)
        check(status[0] == GL_TRUE) { "Shader failed to compile: ${glGetShaderInfoLog(shader)}" }
        return shader
    }

    override fun use(program: Int) {
        this.program = program
        glUseProgram(program)
    }

    private fun location(name: String): Int =
        uniforms.getOrPut(program) { mutableMapOf() }.getOrPut(name) { glGetUniformLocation(program, name) }

    override fun uniform(name: String, vararg values: Float) {
        val location = location(name)
        when (values.size) {
            1 -> glUniform1fv(location, 1, values, 0)
            2 -> glUniform2fv(location, 1, values, 0)
            3 -> glUniform3fv(location, 1, values, 0)
            4 -> glUniform4fv(location, 1, values, 0)
            else -> error("$name has ${values.size} values")
        }
    }

    override fun uniform(name: String, value: Int) = glUniform1i(location(name), value)

    override fun uniformArray(name: String, values: FloatArray) = glUniform1fv(location(name), values.size, values, 0)

    override fun createTarget(width: Int, height: Int, mipmaps: Boolean, repeat: Boolean): Int {
        val texture = createTexture(mipmaps, if (repeat) GL_REPEAT else GL_CLAMP_TO_EDGE)
        val levels = if (mipmaps) Int.SIZE_BITS - maxOf(width, height).countLeadingZeroBits() else 1
        glTexStorage2D(GL_TEXTURE_2D, levels, GL_RGBA8, width, height)

        val framebuffer = generate { glGenFramebuffers(1, it, 0) }
        glBindFramebuffer(GL_FRAMEBUFFER, framebuffer)
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture, 0)
        clear()
        framebuffers[texture] = framebuffer
        return texture
    }

    override fun deleteTarget(target: Int) {
        glDeleteTextures(1, intArrayOf(target), 0)
        framebuffers.remove(target)?.let { glDeleteFramebuffers(1, intArrayOf(it), 0) }
    }

    /** Uploads a bitmap as a texture that can be sampled but not drawn into. */
    fun createTexture(bitmap: Bitmap): Int {
        val texture = createTexture(mipmaps = true, wrap = GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0)
        glGenerateMipmap(GL_TEXTURE_2D)
        return texture
    }

    fun deleteTexture(texture: Int) = glDeleteTextures(1, intArrayOf(texture), 0)

    private fun createTexture(mipmaps: Boolean, wrap: Int): Int {
        val texture = generate { glGenTextures(1, it, 0) }
        glBindTexture(GL_TEXTURE_2D, texture)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, if (mipmaps) GL_LINEAR_MIPMAP_LINEAR else GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, wrap)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, wrap)
        return texture
    }

    override fun drawInto(target: Int?, width: Int, height: Int) {
        glBindFramebuffer(GL_FRAMEBUFFER, target?.let(framebuffers::getValue) ?: 0)
        glViewport(0, 0, width, height)
    }

    override fun clear() {
        glClearColor(0f, 0f, 0f, 0f)
        glClear(GL_COLOR_BUFFER_BIT)
    }

    override fun generateMipmaps(target: Int) {
        glBindTexture(GL_TEXTURE_2D, target)
        glGenerateMipmap(GL_TEXTURE_2D)
    }

    override fun bindTexture(unit: Int, uniform: String, texture: Int) {
        glActiveTexture(GL_TEXTURE0 + unit)
        glBindTexture(GL_TEXTURE_2D, texture)
        uniform(uniform, unit)
    }

    override fun blend(enabled: Boolean) {
        if (enabled) {
            glEnable(GL_BLEND)
            glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        } else {
            glDisable(GL_BLEND)
        }
    }

    override fun drawFullscreen() = glDrawArrays(GL_TRIANGLES, 0, 3)

    override fun drawSprites(data: FloatArray, count: Int) {
        val floats = count * Sprites.FLOATS
        if (spriteData.capacity() < floats) spriteData = floatBuffer(data.size)
        spriteData.clear()
        spriteData.put(data, 0, floats).flip()

        glBindBuffer(GL_ARRAY_BUFFER, spriteBuffer)
        glBufferData(GL_ARRAY_BUFFER, floats * Float.SIZE_BYTES, spriteData, GL_STREAM_DRAW)
        val attributes = 0 until Sprites.FLOATS / 4
        for (attribute in attributes) {
            glEnableVertexAttribArray(attribute)
            glVertexAttribPointer(
                attribute, 4, GL_FLOAT, false,
                Sprites.FLOATS * Float.SIZE_BYTES, attribute * 4 * Float.SIZE_BYTES,
            )
            glVertexAttribDivisor(attribute, 1)
        }
        glDrawArraysInstanced(GL_TRIANGLE_STRIP, 0, 4, count)
        for (attribute in attributes) glDisableVertexAttribArray(attribute)
    }

    private inline fun generate(block: (IntArray) -> Unit): Int = IntArray(1).also(block)[0]

    private fun floatBuffer(size: Int): FloatBuffer =
        ByteBuffer.allocateDirect(size * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer()
}
