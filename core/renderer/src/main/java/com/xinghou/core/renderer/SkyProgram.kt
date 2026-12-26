package com.xinghou.core.renderer

import android.opengl.GLES20
import android.opengl.GLES30
import com.xinghou.core.scene.SceneQuality
import com.xinghou.core.scene.tier
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** C1/C2 场景渲染器：编译天空+地形+气雾着色器、上传透射率 LUT 并逐帧下发调色板与地形/气雾参数。 */
internal class SkyProgram {
    private var program = 0
    private var vao = 0
    private var lutTexture = 0
    private var uResolution = -1
    private var uPhase = -1
    private var uTilt = -1
    private var uTop = -1
    private var uMid = -1
    private var uBottom = -1
    private var uSunColor = -1
    private var uHazeColor = -1
    private var uSunPos = -1
    private var uDaylight = -1
    private var uTwilight = -1
    private var uStarIntensity = -1
    private var uHazeDensity = -1
    private var uDust = -1
    private var uMode = -1
    private var uTerrainMode = -1
    private var uRidgeStrength = -1
    private var uHorizonY = -1
    private var uParallax = -1
    private var uSnowLine = -1
    private var uDetail = -1
    private var uFogDensity = -1
    private var uFogMie = -1
    private var uFogDrift = -1
    private var uTransmittanceLut = -1
    private var detailLayers = 3
    private var spec = SceneRenderSpec(
        sky = SkyFramePalette(
            topArgb = 0xFF182238.toInt(),
            midArgb = 0xFF283A62.toInt(),
            bottomArgb = 0xFF10172C.toInt(),
            sunArgb = 0xFFF4F7FF.toInt(),
            hazeArgb = 0xFF3A6289.toInt(),
            sunX = 0.8f,
            sunY = 0.25f,
            sunElevationDeg = 35f,
            daylight = 1f,
            twilight = 0f,
            night = 0f,
            starIntensity = 0f,
            hazeDensity = 0.3f,
            dust = 0f,
            mode = SkyFramePalette.MODE_ATMOSPHERE,
        ),
        gpu = SceneGpuParams(
            terrain = TerrainParams(SceneGpuParams.TERRAIN_NONE, 0f, 0.70f, 0f, 0f),
            fog = FogParams(density = 0f, mie = 0.55f, driftSpeed = 0.35f),
            detailLayers = 3,
        ),
    )

    fun create() {
        val vs = compile(GLES20.GL_VERTEX_SHADER, GlesShaders.VERTEX_SKY)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, GlesShaders.FRAGMENT_SKY)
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
        uSunColor = GLES20.glGetUniformLocation(program, "uSunColor")
        uHazeColor = GLES20.glGetUniformLocation(program, "uHazeColor")
        uSunPos = GLES20.glGetUniformLocation(program, "uSunPos")
        uDaylight = GLES20.glGetUniformLocation(program, "uDaylight")
        uTwilight = GLES20.glGetUniformLocation(program, "uTwilight")
        uStarIntensity = GLES20.glGetUniformLocation(program, "uStarIntensity")
        uHazeDensity = GLES20.glGetUniformLocation(program, "uHazeDensity")
        uDust = GLES20.glGetUniformLocation(program, "uDust")
        uMode = GLES20.glGetUniformLocation(program, "uMode")
        uTerrainMode = GLES20.glGetUniformLocation(program, "uTerrainMode")
        uRidgeStrength = GLES20.glGetUniformLocation(program, "uRidgeStrength")
        uHorizonY = GLES20.glGetUniformLocation(program, "uHorizonY")
        uParallax = GLES20.glGetUniformLocation(program, "uParallax")
        uSnowLine = GLES20.glGetUniformLocation(program, "uSnowLine")
        uDetail = GLES20.glGetUniformLocation(program, "uDetail")
        uFogDensity = GLES20.glGetUniformLocation(program, "uFogDensity")
        uFogMie = GLES20.glGetUniformLocation(program, "uFogMie")
        uFogDrift = GLES20.glGetUniformLocation(program, "uFogDrift")
        uTransmittanceLut = GLES20.glGetUniformLocation(program, "uTransmittanceLut")
        val arrays = IntArray(1)
        GLES30.glGenVertexArrays(1, arrays, 0)
        vao = arrays[0]
        lutTexture = createLutTexture()
    }

    private fun createLutTexture(): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val texture = textures[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        val bytes = TransmittanceLut.generate()
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buffer.put(bytes)
        buffer.position(0)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            TransmittanceLut.WIDTH,
            TransmittanceLut.HEIGHT,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            buffer,
        )
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        return texture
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

    fun setQuality(quality: SceneQuality) {
        detailLayers = quality.tier().layerCount.coerceAtLeast(1)
    }

    fun draw(width: Int, height: Int, phase: Float, tiltX: Float, tiltY: Float) {
        if (program == 0) return
        val sky = spec.sky
        val terrain = spec.gpu.terrain
        val fog = spec.gpu.fog
        GLES20.glViewport(0, 0, width, height)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        if (uResolution >= 0) GLES20.glUniform2f(uResolution, width.toFloat(), height.toFloat())
        if (uPhase >= 0) GLES20.glUniform1f(uPhase, phase)
        if (uTilt >= 0) GLES20.glUniform2f(uTilt, tiltX, tiltY)
        if (uTop >= 0) setColor(uTop, sky.topArgb)
        if (uMid >= 0) setColor(uMid, sky.midArgb)
        if (uBottom >= 0) setColor(uBottom, sky.bottomArgb)
        if (uSunColor >= 0) setColor(uSunColor, sky.sunArgb)
        if (uHazeColor >= 0) setColor(uHazeColor, sky.hazeArgb)
        if (uSunPos >= 0) GLES20.glUniform2f(uSunPos, sky.sunX, sky.sunY)
        if (uDaylight >= 0) GLES20.glUniform1f(uDaylight, sky.daylight)
        if (uTwilight >= 0) GLES20.glUniform1f(uTwilight, sky.twilight)
        if (uStarIntensity >= 0) GLES20.glUniform1f(uStarIntensity, sky.starIntensity)
        if (uHazeDensity >= 0) GLES20.glUniform1f(uHazeDensity, sky.hazeDensity)
        if (uDust >= 0) GLES20.glUniform1f(uDust, sky.dust)
        if (uMode >= 0) GLES20.glUniform1f(uMode, sky.mode.toFloat())
        if (uTerrainMode >= 0) GLES20.glUniform1f(uTerrainMode, terrain.mode.toFloat())
        if (uRidgeStrength >= 0) GLES20.glUniform1f(uRidgeStrength, terrain.ridgeStrength)
        if (uHorizonY >= 0) GLES20.glUniform1f(uHorizonY, terrain.horizonY)
        if (uParallax >= 0) GLES20.glUniform1f(uParallax, terrain.parallax)
        if (uSnowLine >= 0) GLES20.glUniform1f(uSnowLine, terrain.snowLine)
        if (uDetail >= 0) GLES20.glUniform1f(uDetail, detailLayers.toFloat())
        if (uFogDensity >= 0) GLES20.glUniform1f(uFogDensity, fog.density)
        if (uFogMie >= 0) GLES20.glUniform1f(uFogMie, fog.mie)
        if (uFogDrift >= 0) GLES20.glUniform1f(uFogDrift, fog.driftSpeed)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexture)
        if (uTransmittanceLut >= 0) GLES20.glUniform1i(uTransmittanceLut, 0)
        GLES30.glBindVertexArray(vao)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glUseProgram(0)
    }

    private fun setColor(location: Int, argb: Int) {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        GLES20.glUniform3f(location, r, g, b)
    }

    fun release() {
        if (lutTexture != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(lutTexture), 0)
            lutTexture = 0
        }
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
