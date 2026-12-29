package com.eggfine.hypergo.alive.gl

import android.graphics.Bitmap
import android.opengl.GLES11Ext
import android.opengl.GLES30.*
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer

internal class GlProgram(vertex: String, fragment: String) {
    private val id: Int
    private val places = HashMap<String, Int>()

    init {
        val shaders = intArrayOf(compile(GL_VERTEX_SHADER, vertex), compile(GL_FRAGMENT_SHADER, fragment))
        id = glCreateProgram()
        shaders.forEach { glAttachShader(id, it) }
        // The same places for every program, so any mesh fits any program.
        glBindAttribLocation(id, POSITION, "aPosition")
        glBindAttribLocation(id, COORD, "aCoord")
        glLinkProgram(id)
        shaders.forEach { glDeleteShader(it) }
        val linked = IntArray(1)
        glGetProgramiv(id, GL_LINK_STATUS, linked, 0)
        check(linked[0] != 0) { "link: " + glGetProgramInfoLog(id) }
    }

    fun use() = glUseProgram(id)

    fun set(name: String, x: Float) = glUniform1f(at(name), x)
    fun set(name: String, x: Float, y: Float) = glUniform2f(at(name), x, y)
    fun set(name: String, x: Float, y: Float, z: Float) = glUniform3f(at(name), x, y, z)
    fun set(name: String, x: Float, y: Float, z: Float, w: Float) = glUniform4f(at(name), x, y, z, w)
    fun set2(name: String, v: FloatArray, from: Int = 0, count: Int = 1) = glUniform2fv(at(name), count, v, from)
    fun set3(name: String, v: FloatArray, from: Int = 0, count: Int = 1) = glUniform3fv(at(name), count, v, from)
    fun set4(name: String, v: FloatArray, from: Int = 0, count: Int = 1) = glUniform4fv(at(name), count, v, from)
    fun set1(name: String, v: FloatArray, count: Int = v.size) = glUniform1fv(at(name), count, v, 0)

    fun matrix(name: String, v: FloatArray) = glUniformMatrix4fv(at(name), 1, false, v, 0)

    fun texture(name: String, texture: GlTexture, unit: Int = 0) {
        glActiveTexture(GL_TEXTURE0 + unit)
        glBindTexture(texture.target, texture.id)
        glUniform1i(at(name), unit)
    }

    fun delete() = glDeleteProgram(id)

    private fun at(name: String) = places.getOrPut(name) { glGetUniformLocation(id, name) }

    private fun compile(type: Int, source: String): Int {
        val shader = glCreateShader(type)
        glShaderSource(shader, source)
        glCompileShader(shader)
        val done = IntArray(1)
        glGetShaderiv(shader, GL_COMPILE_STATUS, done, 0)
        check(done[0] != 0) { "compile: " + glGetShaderInfoLog(shader) }
        return shader
    }

    companion object {
        const val POSITION = 0
        const val COORD = 1
    }
}

internal class GlTexture private constructor(val target: Int) {
    val id: Int = IntArray(1).also { glGenTextures(1, it, 0) }[0]
    var width = 0
        private set
    var height = 0
        private set

    private fun filter(wrap: Int) {
        glTexParameteri(target, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
        glTexParameteri(target, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(target, GL_TEXTURE_WRAP_S, wrap)
        glTexParameteri(target, GL_TEXTURE_WRAP_T, wrap)
    }

    fun load(bitmap: Bitmap) {
        glBindTexture(target, id)
        GLUtils.texImage2D(target, 0, bitmap, 0)
        width = bitmap.width
        height = bitmap.height
    }

    /** Smaller copies for drawing the picture much smaller than it is. */
    fun shrinkable() {
        glBindTexture(target, id)
        glGenerateMipmap(target)
        glTexParameteri(target, GL_TEXTURE_MIN_FILTER, GL_LINEAR_MIPMAP_LINEAR)
    }

    fun delete() = glDeleteTextures(1, intArrayOf(id), 0)

    companion object {
        /** Frames of a film. */
        fun film() = GlTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES).apply {
            glBindTexture(target, id)
            filter(GL_CLAMP_TO_EDGE)
        }

        fun of(bitmap: Bitmap, wrap: Int = GL_CLAMP_TO_EDGE) = GlTexture(GL_TEXTURE_2D).apply {
            load(bitmap)
            filter(wrap)
        }

        /** Half floats, so that slow gradients show no steps. [rgba] holds four values per pixel. */
        fun of(rgba: FloatArray, width: Int, height: Int) = GlTexture(GL_TEXTURE_2D).apply {
            this.width = width
            this.height = height
            glBindTexture(target, id)
            glTexImage2D(target, 0, GL_RGBA16F, width, height, 0, GL_RGBA, GL_FLOAT, floats(rgba))
            filter(GL_REPEAT)
        }

        /** One or two bytes per pixel, for masks and noise. */
        fun of(bytes: ByteArray, channels: Int, width: Int, height: Int, wrap: Int) = GlTexture(GL_TEXTURE_2D).apply {
            this.width = width
            this.height = height
            glBindTexture(target, id)
            glPixelStorei(GL_UNPACK_ALIGNMENT, 1)
            val content = ByteBuffer.allocateDirect(bytes.size).apply { put(bytes); position(0) }
            glTexImage2D(target, 0, if (channels == 1) GL_R8 else GL_RG8, width, height, 0,
                if (channels == 1) GL_RED else GL_RG, GL_UNSIGNED_BYTE, content)
            glPixelStorei(GL_UNPACK_ALIGNMENT, 4)
            filter(wrap)
        }

        /** An empty picture to draw into. */
        fun empty(width: Int, height: Int) = GlTexture(GL_TEXTURE_2D).apply {
            this.width = width
            this.height = height
            glBindTexture(target, id)
            glTexImage2D(target, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, null)
            filter(GL_CLAMP_TO_EDGE)
        }
    }
}

/** Draws into a texture instead of the screen. */
internal class GlTarget(width: Int, height: Int) {
    val texture = GlTexture.empty(width, height)
    private val id = IntArray(1).also { glGenFramebuffers(1, it, 0) }[0]

    /** [block] covers all of it. */
    inline fun draw(block: () -> Unit) {
        val before = IntArray(5)
        glGetIntegerv(GL_FRAMEBUFFER_BINDING, before, 4)
        glGetIntegerv(GL_VIEWPORT, before, 0)
        bind()
        block()
        glBindFramebuffer(GL_FRAMEBUFFER, before[4])
        glViewport(before[0], before[1], before[2], before[3])
    }

    fun bind() {
        glBindFramebuffer(GL_FRAMEBUFFER, id)
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture.id, 0)
        glViewport(0, 0, texture.width, texture.height)
        // Otherwise the graphics chip fetches the old picture first, only to have it painted over.
        glInvalidateFramebuffer(GL_FRAMEBUFFER, 1, COLOR, 0)
    }

    fun delete() {
        glDeleteFramebuffers(1, intArrayOf(id), 0)
        texture.delete()
    }

    private companion object {
        val COLOR = intArrayOf(GL_COLOR_ATTACHMENT0)
    }
}

/** [position] has three values per point, [coord] two. */
internal class GlMesh(position: FloatArray, coord: FloatArray?, private val index: ShortArray) {
    private val array = IntArray(1).also { glGenVertexArrays(1, it, 0) }
    private val buffers = IntArray(3).also { glGenBuffers(3, it, 0) }

    init {
        glBindVertexArray(array[0])
        attribute(0, GlProgram.POSITION, 3, position)
        coord?.let { attribute(1, GlProgram.COORD, 2, it) }
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, buffers[2])
        glBufferData(GL_ELEMENT_ARRAY_BUFFER, index.size * 2, shorts(index), GL_STATIC_DRAW)
        glBindVertexArray(0)
    }

    private fun attribute(slot: Int, place: Int, size: Int, values: FloatArray) {
        glBindBuffer(GL_ARRAY_BUFFER, buffers[slot])
        glBufferData(GL_ARRAY_BUFFER, values.size * 4, floats(values), GL_STATIC_DRAW)
        glEnableVertexAttribArray(place)
        glVertexAttribPointer(place, size, GL_FLOAT, false, 0, 0)
    }

    fun draw() {
        glBindVertexArray(array[0])
        glDrawElements(GL_TRIANGLES, index.size, GL_UNSIGNED_SHORT, 0)
        glBindVertexArray(0)
    }

    fun delete() {
        glDeleteVertexArrays(1, array, 0)
        glDeleteBuffers(3, buffers, 0)
    }
}

internal fun floats(values: FloatArray): FloatBuffer = ByteBuffer.allocateDirect(values.size * 4)
    .order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(values); position(0) }

private fun shorts(values: ShortArray): ShortBuffer = ByteBuffer.allocateDirect(values.size * 2)
    .order(ByteOrder.nativeOrder()).asShortBuffer().apply { put(values); position(0) }
