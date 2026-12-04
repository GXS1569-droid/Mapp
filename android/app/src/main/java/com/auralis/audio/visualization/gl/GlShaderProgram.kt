package com.auralis.audio.visualization.gl

import android.opengl.GLES30
import android.util.Log

/**
 * Safe OpenGL ES 3.0 shader compiler and program wrapper with uniform location caching
 * and context-loss recovery.
 */
class GlShaderProgram(
    val name: String,
    private val vertexSource: String,
    private val fragmentSource: String
) {
    companion object {
        private const val TAG = "GlShaderProgram"
    }

    var programId: Int = 0
        private set

    var lastError: String? = null
        private set

    private val uniformCache = HashMap<String, Int>(16)
    private val attribCache = HashMap<String, Int>(8)

    fun compileIfNeeded(): Boolean {
        if (programId != 0) return true
        uniformCache.clear()
        attribCache.clear()

        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSource)
        if (vs == 0) return false

        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource)
        if (fs == 0) {
            GLES30.glDeleteShader(vs)
            return false
        }

        val prog = GLES30.glCreateProgram()
        if (prog == 0) {
            GLES30.glDeleteShader(vs)
            GLES30.glDeleteShader(fs)
            lastError = "glCreateProgram returned 0 for $name"
            return false
        }

        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)

        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)

        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(prog)
            GLES30.glDeleteProgram(prog)
            lastError = "Link error ($name): $log"
            runCatching { Log.e(TAG, lastError!!) }
            return false
        }

        programId = prog
        lastError = null
        return true
    }

    fun use() {
        if (programId != 0) {
            GLES30.glUseProgram(programId)
        }
    }

    fun uniformLocation(uniformName: String): Int {
        if (programId == 0) return -1
        return uniformCache.getOrPut(uniformName) {
            GLES30.glGetUniformLocation(programId, uniformName)
        }
    }

    fun attribLocation(attribName: String): Int {
        if (programId == 0) return -1
        return attribCache.getOrPut(attribName) {
            GLES30.glGetAttribLocation(programId, attribName)
        }
    }

    fun setFloat(name: String, v: Float) {
        val loc = uniformLocation(name)
        if (loc >= 0) GLES30.glUniform1f(loc, v)
    }

    fun setInt(name: String, v: Int) {
        val loc = uniformLocation(name)
        if (loc >= 0) GLES30.glUniform1i(loc, v)
    }

    fun setVec2(name: String, x: Float, y: Float) {
        val loc = uniformLocation(name)
        if (loc >= 0) GLES30.glUniform2f(loc, x, y)
    }

    fun setVec3(name: String, x: Float, y: Float, z: Float) {
        val loc = uniformLocation(name)
        if (loc >= 0) GLES30.glUniform3f(loc, x, y, z)
    }

    fun setVec4(name: String, x: Float, y: Float, z: Float, w: Float) {
        val loc = uniformLocation(name)
        if (loc >= 0) GLES30.glUniform4f(loc, x, y, z, w)
    }

    fun release() {
        if (programId != 0) {
            GLES30.glDeleteProgram(programId)
            programId = 0
        }
        uniformCache.clear()
        attribCache.clear()
    }

    fun onContextLost() {
        programId = 0
        uniformCache.clear()
        attribCache.clear()
    }

    private fun compileShader(type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        if (shader == 0) {
            lastError = "glCreateShader failed for $name"
            return 0
        }
        GLES30.glShaderSource(shader, source)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            val stage = if (type == GLES30.GL_VERTEX_SHADER) "vertex" else "fragment"
            lastError = "Compile $stage error ($name): $log"
            runCatching { Log.e(TAG, lastError!!) }
            return 0
        }
        return shader
    }
}
