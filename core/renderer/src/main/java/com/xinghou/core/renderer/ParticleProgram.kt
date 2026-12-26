package com.xinghou.core.renderer

import android.opengl.GLES20
import android.opengl.GLES30
import android.opengl.GLES31
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * C4 粒子渲染器：GLES 3.1 走 compute shader + SSBO 状态机（初始化后固定步长预热），
 * GLES 3.0 走无状态顶点回退；两者共用同一片元着色器与预乘 alpha 混合，绘制在天空/云/地形之后。
 */
internal class ParticleProgram(computePath: Boolean) {
    private var computePath = computePath
    private var computeProgram = 0
    private var renderProgram = 0
    private var vao = 0
    private var ssbo = 0
    private var activeType = -1
    private var activeCount = 0

    /** 实际生效的粒子路径：compute（GLES31 SSBO）或 instanced（GLES30 顶点回退）。 */
    val mode: String get() = if (computePath) "compute" else "instanced"

    private var uComputeDt = -1
    private var uComputeTime = -1
    private var uComputeType = -1
    private var uComputeWind = -1
    private var uComputeSpeed = -1
    private var uComputeCount = -1
    private var uResolution = -1
    private var uSize = -1
    private var uType = -1
    private var uTime = -1
    private var uWind = -1
    private var uSpeed = -1
    private var uColor = -1
    private var uOpacity = -1

    fun create() {
        val arrays = IntArray(1)
        GLES30.glGenVertexArrays(1, arrays, 0)
        vao = arrays[0]
        if (computePath) {
            try {
                computeProgram = linkCompute(ParticleShaders.COMPUTE)
                renderProgram = linkRender(ParticleShaders.VERTEX_SSBO, ParticleShaders.fragment("310 es"))
                uComputeDt = GLES20.glGetUniformLocation(computeProgram, "uDt")
                uComputeTime = GLES20.glGetUniformLocation(computeProgram, "uTime")
                uComputeType = GLES20.glGetUniformLocation(computeProgram, "uType")
                uComputeWind = GLES20.glGetUniformLocation(computeProgram, "uWind")
                uComputeSpeed = GLES20.glGetUniformLocation(computeProgram, "uSpeed")
                uComputeCount = GLES20.glGetUniformLocation(computeProgram, "uCount")
            } catch (t: Throwable) {
                // compute 编译/链接失败时降级到无状态顶点回退，而不是让整个粒子层失效
                computePath = false
                if (computeProgram != 0) {
                    GLES20.glDeleteProgram(computeProgram)
                    computeProgram = 0
                }
                if (renderProgram != 0) {
                    GLES20.glDeleteProgram(renderProgram)
                    renderProgram = 0
                }
            }
        }
        if (!computePath) {
            renderProgram = linkRender(ParticleShaders.VERTEX_INSTANCED, ParticleShaders.fragment("300 es"))
        }
        uResolution = GLES20.glGetUniformLocation(renderProgram, "uResolution")
        uSize = GLES20.glGetUniformLocation(renderProgram, "uSize")
        uType = GLES20.glGetUniformLocation(renderProgram, "uType")
        uTime = GLES20.glGetUniformLocation(renderProgram, "uTime")
        uWind = GLES20.glGetUniformLocation(renderProgram, "uWind")
        uSpeed = GLES20.glGetUniformLocation(renderProgram, "uSpeed")
        uColor = GLES20.glGetUniformLocation(renderProgram, "uColor")
        uOpacity = GLES20.glGetUniformLocation(renderProgram, "uOpacity")
    }

    /** 每帧推进：类型/数量变化时重建 SSBO 并预热；dt=0 时只保留静态状态（暂停帧）。 */
    fun update(dt: Float, time: Float, params: ParticleParams) {
        if (params.type == ParticleParams.TYPE_NONE || params.count <= 0) {
            activeType = ParticleParams.TYPE_NONE
            activeCount = 0
            return
        }
        if (params.type != activeType || params.count != activeCount) {
            activeType = params.type
            activeCount = params.count
            if (computePath) {
                uploadSeeds(params)
                for (step in 0 until PREWARM_STEPS) computeStep(1f / 60f, 0f, params)
            }
        }
        if (computePath && dt > 0f) {
            computeStep(dt.coerceIn(0f, MAX_DT), time, params)
        }
    }

    fun draw(width: Int, height: Int, time: Float, params: ParticleParams) {
        if (renderProgram == 0 || params.type == ParticleParams.TYPE_NONE || params.count <= 0) return
        if (computePath && activeCount <= 0) return
        GLES20.glUseProgram(renderProgram)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        if (uResolution >= 0) GLES20.glUniform2f(uResolution, width.toFloat(), height.toFloat())
        if (uSize >= 0) GLES20.glUniform1f(uSize, params.size)
        if (uType >= 0) GLES20.glUniform1f(uType, params.type.toFloat())
        if (uTime >= 0) GLES20.glUniform1f(uTime, time)
        if (uWind >= 0) GLES20.glUniform1f(uWind, params.wind)
        if (uSpeed >= 0) GLES20.glUniform1f(uSpeed, params.speed)
        if (uOpacity >= 0) GLES20.glUniform1f(uOpacity, params.opacity)
        if (uColor >= 0) {
            val argb = params.colorArgb
            GLES20.glUniform3f(
                uColor,
                ((argb shr 16) and 0xFF) / 255f,
                ((argb shr 8) and 0xFF) / 255f,
                (argb and 0xFF) / 255f,
            )
        }
        if (computePath) GLES31.glBindBufferBase(GLES31.GL_SHADER_STORAGE_BUFFER, 0, ssbo)
        GLES30.glBindVertexArray(vao)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, params.count)
        GLES30.glBindVertexArray(0)
        if (computePath) GLES31.glBindBufferBase(GLES31.GL_SHADER_STORAGE_BUFFER, 0, 0)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(0)
    }

    private fun computeStep(dt: Float, time: Float, params: ParticleParams) {
        if (computeProgram == 0 || activeCount <= 0) return
        GLES20.glUseProgram(computeProgram)
        GLES31.glBindBufferBase(GLES31.GL_SHADER_STORAGE_BUFFER, 0, ssbo)
        if (uComputeDt >= 0) GLES20.glUniform1f(uComputeDt, dt)
        if (uComputeTime >= 0) GLES20.glUniform1f(uComputeTime, time)
        if (uComputeType >= 0) GLES20.glUniform1f(uComputeType, params.type.toFloat())
        if (uComputeWind >= 0) GLES20.glUniform1f(uComputeWind, params.wind)
        if (uComputeSpeed >= 0) GLES20.glUniform1f(uComputeSpeed, params.speed)
        if (uComputeCount >= 0) GLES20.glUniform1i(uComputeCount, activeCount)
        GLES31.glDispatchCompute((activeCount + 63) / 64, 1, 1)
        GLES31.glMemoryBarrier(GLES31.GL_SHADER_STORAGE_BARRIER_BIT or GLES31.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT)
        GLES31.glBindBufferBase(GLES31.GL_SHADER_STORAGE_BUFFER, 0, 0)
        GLES20.glUseProgram(0)
    }

    private fun uploadSeeds(params: ParticleParams) {
        if (ssbo == 0) {
            val buffers = IntArray(1)
            GLES31.glGenBuffers(1, buffers, 0)
            ssbo = buffers[0]
        }
        val data = seedBuffer(params.count, params.type)
        val bytes = data.size * 4
        val direct = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())
        direct.asFloatBuffer().put(data)
        direct.position(0)
        GLES31.glBindBuffer(GLES31.GL_SHADER_STORAGE_BUFFER, ssbo)
        GLES31.glBufferData(GLES31.GL_SHADER_STORAGE_BUFFER, bytes, direct, GLES31.GL_DYNAMIC_DRAW)
        GLES31.glBindBuffer(GLES31.GL_SHADER_STORAGE_BUFFER, 0)
    }

    /** 确定性 LCG 初始化：posSeed = (x, y, seed, kind)，四通道均在 [0,1)。 */
    private fun seedBuffer(count: Int, type: Int): FloatArray {
        val data = FloatArray(count * 4)
        var state = 0x2F6E2B1 + type * 7919
        for (i in 0 until count * 4) {
            state = state * 1664525 + 1013904223
            data[i] = ((state ushr 8) and 0xFFFF) / 65536f
        }
        return data
    }

    private fun linkCompute(source: String): Int {
        val shader = compile(GLES31.GL_COMPUTE_SHADER, source)
        val program = GLES20.glCreateProgram()
        if (program == 0) {
            GLES20.glDeleteShader(shader)
            throw GlesInitException("particle compute program creation failed")
        }
        GLES20.glAttachShader(program, shader)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        GLES20.glDeleteShader(shader)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            throw GlesInitException("particle compute link failed: $log")
        }
        return program
    }

    private fun linkRender(vertexSource: String, fragmentSource: String): Int {
        val vs = compile(GLES20.GL_VERTEX_SHADER, vertexSource)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, fragmentSource)
        val program = GLES20.glCreateProgram()
        if (program == 0) {
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)
            throw GlesInitException("particle render program creation failed")
        }
        GLES20.glAttachShader(program, vs)
        GLES20.glAttachShader(program, fs)
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetProgramInfoLog(program)
            GLES20.glDeleteProgram(program)
            throw GlesInitException("particle render link failed: $log")
        }
        return program
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) throw GlesInitException("particle glCreateShader failed type=$type")
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw GlesInitException("particle shader compile failed type=$type: $log")
        }
        return shader
    }

    fun release() {
        if (ssbo != 0) {
            GLES31.glDeleteBuffers(1, intArrayOf(ssbo), 0)
            ssbo = 0
        }
        if (vao != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
            vao = 0
        }
        if (renderProgram != 0) {
            GLES20.glDeleteProgram(renderProgram)
            renderProgram = 0
        }
        if (computeProgram != 0) {
            GLES20.glDeleteProgram(computeProgram)
            computeProgram = 0
        }
    }

    private companion object {
        const val PREWARM_STEPS = 45
        const val MAX_DT = 0.05f
    }
}
