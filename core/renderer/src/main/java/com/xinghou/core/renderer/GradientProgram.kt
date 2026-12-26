package com.xinghou.core.renderer

import android.opengl.GLES20
import android.opengl.GLES30

/** C0 渐变测试渲染器：验证 GLES 上下文、着色器编译、uniform 下发与逐帧绘制。 */
internal class GradientProgram {
    private var program = 0
    private var vao = 0
    private var uResolution = -1
    private var uPhase = -1
    private var uTilt = -1
    private var uTop = -1
    private var uMid = -1
    private var uBottom = -1
    private var spec = SceneRenderSpec(0xFF182238.toInt(), 0xFF283A62.toInt(), 0xFF10172C.toInt())

    fun create() {
        val vs = compile(GLES20.GL_VERTEX_SHADER, GlesShaders.VERTEX_GRADIENT)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, GlesShaders.FRAGMENT_GRADIENT)
        val created = GLES20.glCreateProgram()
        if (created == 0) throw GlesInitException("glCreateProgram failed")
        GLES20.glAttachShader(created, vs)
        GLES20.glAttachShader(created, fs)
        GLES20.glLinkProgram(created)
        val status = IntArray(1)
        GLES20.glGetProgramiv(created, GLES20.GL_LINK_STATUS, status, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetProgramInfoLog(created)
            GLES20.glDeleteProgram(created)
            throw GlesInitException("program link failed: $log")
        }
        program = created
        uResolution = GLES20.glGetUniformLocation(program, "uResolution")
        uPhase = GLES20.glGetUniformLocation(program, "uPhase")
        uTilt = GLES20.glGetUniformLocation(program, "uTilt")
        uTop = GLES20.glGetUniformLocation(program, "uTop")
        uMid = GLES20.glGetUniformLocation(program, "uMid")
        uBottom = GLES20.glGetUniformLocation(program, "uBottom")
        val arrays = IntArray(1)
        GLES30.glGenVertexArrays(1, arrays, 0)
        vao = arrays[0]
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) throw GlesInitException("glCreateShader failed type=$type")
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw GlesInitException("shader compile failed type=$type: $log")
        }
        return shader
    }

    fun setSpec(value: SceneRenderSpec) {
        spec = value
    }

    fun draw(width: Int, height: Int, phase: Float, tiltX: Float, tiltY: Float) {
        if (program == 0) return
        GLES20.glViewport(0, 0, width, height)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        if (uResolution >= 0) GLES20.glUniform2f(uResolution, width.toFloat(), height.toFloat())
        if (uPhase >= 0) GLES20.glUniform1f(uPhase, phase)
        if (uTilt >= 0) GLES20.glUniform2f(uTilt, tiltX, tiltY)
        if (uTop >= 0) setColor(uTop, spec.topArgb)
        if (uMid >= 0) setColor(uMid, spec.midArgb)
        if (uBottom >= 0) setColor(uBottom, spec.bottomArgb)
        GLES30.glBindVertexArray(vao)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)
        GLES20.glUseProgram(0)
    }

    private fun setColor(location: Int, argb: Int) {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        GLES20.glUniform3f(location, r, g, b)
    }

    fun release() {
        if (vao != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
            vao = 0
        }
        if (program != 0) {
            GLES20.glDeleteProgram(program)
            program = 0
        }
    }
}
