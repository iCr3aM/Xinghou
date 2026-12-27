package com.xinghou.core.renderer

import android.opengl.GLES20
import android.opengl.GLES30
import com.xinghou.core.scene.SceneQuality
import com.xinghou.core.scene.tier
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** C1/C2/C3 场景渲染器：编译天空+地形+云+气雾着色器、上传透射率 LUT 与 3D 云噪声并逐帧下发参数。 */
internal class SkyProgram {
    private var program = 0
    private var vao = 0
    private var lutTexture = 0
    private var cloudNoiseTexture = 0
    private var cloudDetailTexture = 0
    private var uResolution = -1
    private var uPhase = -1
    private var uTop = -1
    private var uMid = -1
    private var uBottom = -1
    private var uSunColor = -1
    private var uHazeColor = -1
    private var uSunPos = -1
    private var uMoonPos = -1
    private var uLightDir = -1
    private var uExposure = -1
    private var uSpin = -1
    private var uPhenomena = -1
    private var uPhenomena2 = -1
    private var uPhenomena3 = -1
    private var uPhenomena4 = -1
    private var uPhenomena5 = -1
    private var uPhenomena6 = -1
    private var uDeepSeaSnow = -1
    private var uDeckStyle = -1
    private var uHazeLayers = -1
    private var uDaylight = -1
    private var uMoonPhase = -1
    private var uEarthshine = -1
    private var uTwilight = -1
    private var uStarIntensity = -1
    private var uHazeDensity = -1
    private var uDust = -1
    private var uMode = -1
    private var uDetail = -1
    private var uFogDensity = -1
    private var uFogMie = -1
    private var uFogDrift = -1
    private var uTransmittanceLut = -1
    private var uCloudNoise = -1
    private var uCloudDetail = -1
    private var uCloudType = -1
    private var uCloudCoverage = -1
    private var uCloudDensity = -1
    private var uCloudAltitude = -1
    private var uCloudThickness = -1
    private var uCloudSteps = -1
    private var uCloudShadowSteps = -1
    private var uCloudWind = -1
    private var uCloudCut = -1
    private var uHorizonY = -1
    private var uGlassRain = -1
    private var uCloudColor = -1
    private var uPrecipMode = -1
    private var uPrecipHeavy = -1
    private var uPrecipQuality = -1
    private var uPrecipFront = -1
    private var uPrecipTime = -1
    private var uPrecipLut = -1
    private var uPrecipAtlas = -1
    private var precipLutTexture = 0
    private var precipAtlasTexture = 0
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
            fog = FogParams(density = 0f, mie = 0.55f, driftSpeed = 0.35f),
            cloud = CloudParams(CloudParams.TYPE_NONE, 0f, 0f, 0f, 0f, 0, 0, 0f),
            particle = ParticleParams(ParticleParams.TYPE_NONE, 0, 0f, 0f, 0f, 0f, 0xFFFFFFFF.toInt()),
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
        uTop = GLES20.glGetUniformLocation(program, "uTop")
        uMid = GLES20.glGetUniformLocation(program, "uMid")
        uBottom = GLES20.glGetUniformLocation(program, "uBottom")
        uSunColor = GLES20.glGetUniformLocation(program, "uSunColor")
        uHazeColor = GLES20.glGetUniformLocation(program, "uHazeColor")
        uSunPos = GLES20.glGetUniformLocation(program, "uSunPos")
        uMoonPos = GLES20.glGetUniformLocation(program, "uMoonPos")
        uLightDir = GLES20.glGetUniformLocation(program, "uLightDir")
        uExposure = GLES20.glGetUniformLocation(program, "uExposure")
        uSpin = GLES20.glGetUniformLocation(program, "uSpin")
        uPhenomena = GLES20.glGetUniformLocation(program, "uPhenomena")
        uPhenomena2 = GLES20.glGetUniformLocation(program, "uPhenomena2")
        uPhenomena3 = GLES20.glGetUniformLocation(program, "uPhenomena3")
        uPhenomena4 = GLES20.glGetUniformLocation(program, "uPhenomena4")
        uPhenomena5 = GLES20.glGetUniformLocation(program, "uPhenomena5")
        uPhenomena6 = GLES20.glGetUniformLocation(program, "uPhenomena6")
        uDeepSeaSnow = GLES20.glGetUniformLocation(program, "uDeepSeaSnow")
        uDeckStyle = GLES20.glGetUniformLocation(program, "uDeckStyle")
        uHazeLayers = GLES20.glGetUniformLocation(program, "uHazeLayers")
        uDaylight = GLES20.glGetUniformLocation(program, "uDaylight")
        uMoonPhase = GLES20.glGetUniformLocation(program, "uMoonPhase")
        uEarthshine = GLES20.glGetUniformLocation(program, "uEarthshine")
        uTwilight = GLES20.glGetUniformLocation(program, "uTwilight")
        uStarIntensity = GLES20.glGetUniformLocation(program, "uStarIntensity")
        uHazeDensity = GLES20.glGetUniformLocation(program, "uHazeDensity")
        uDust = GLES20.glGetUniformLocation(program, "uDust")
        uMode = GLES20.glGetUniformLocation(program, "uMode")
        uDetail = GLES20.glGetUniformLocation(program, "uDetail")
        uFogDensity = GLES20.glGetUniformLocation(program, "uFogDensity")
        uFogMie = GLES20.glGetUniformLocation(program, "uFogMie")
        uFogDrift = GLES20.glGetUniformLocation(program, "uFogDrift")
        uTransmittanceLut = GLES20.glGetUniformLocation(program, "uTransmittanceLut")
        uCloudNoise = GLES20.glGetUniformLocation(program, "uCloudNoise")
        uCloudDetail = GLES20.glGetUniformLocation(program, "uCloudDetail")
        uCloudType = GLES20.glGetUniformLocation(program, "uCloudType")
        uCloudCoverage = GLES20.glGetUniformLocation(program, "uCloudCoverage")
        uCloudDensity = GLES20.glGetUniformLocation(program, "uCloudDensity")
        uCloudAltitude = GLES20.glGetUniformLocation(program, "uCloudAltitude")
        uCloudThickness = GLES20.glGetUniformLocation(program, "uCloudThickness")
        uCloudSteps = GLES20.glGetUniformLocation(program, "uCloudSteps")
        uCloudShadowSteps = GLES20.glGetUniformLocation(program, "uCloudShadowSteps")
        uCloudWind = GLES20.glGetUniformLocation(program, "uCloudWind")
        uCloudCut = GLES20.glGetUniformLocation(program, "uCloudCut")
        uHorizonY = GLES20.glGetUniformLocation(program, "uHorizonY")
        uGlassRain = GLES20.glGetUniformLocation(program, "uGlassRain")
        uCloudColor = GLES20.glGetUniformLocation(program, "uCloudColor")
        uPrecipMode = GLES20.glGetUniformLocation(program, "uPrecipMode")
        uPrecipHeavy = GLES20.glGetUniformLocation(program, "uPrecipHeavy")
        uPrecipQuality = GLES20.glGetUniformLocation(program, "uPrecipQuality")
        uPrecipFront = GLES20.glGetUniformLocation(program, "uPrecipFront")
        uPrecipTime = GLES20.glGetUniformLocation(program, "uPrecipTime")
        uPrecipLut = GLES20.glGetUniformLocation(program, "uPrecipLut")
        uPrecipAtlas = GLES20.glGetUniformLocation(program, "uPrecipAtlas")
        val arrays = IntArray(1)
        GLES30.glGenVertexArrays(1, arrays, 0)
        vao = arrays[0]
        lutTexture = createLutTexture()
        cloudNoiseTexture = createCloudNoiseTexture(
            bytes = CloudNoise.shapeData(),
            size = CloudNoise.SHAPE_SIZE,
            internalFormat = GLES30.GL_R8,
            format = GLES30.GL_RED,
        )
        cloudDetailTexture = createCloudNoiseTexture(
            bytes = CloudNoise.detailData(),
            size = CloudNoise.DETAIL_SIZE,
            internalFormat = GLES30.GL_RG8,
            format = GLES30.GL_RG,
        )
        precipLutTexture = createMatrixTexture(PrecipTexture.lutBytes(), PrecipTexture.SIZE, repeat = true)
        precipAtlasTexture = createMatrixTexture(PrecipTexture.atlasBytes(), PrecipTexture.SIZE, repeat = false)
    }

    private fun createMatrixTexture(bytes: ByteArray, size: Int, repeat: Boolean): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val tex = textures[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buffer.put(bytes)
        buffer.position(0)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, size, size, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buffer)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        return tex
    }

    private fun createCloudNoiseTexture(bytes: ByteArray, size: Int, internalFormat: Int, format: Int): Int {
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val texture = textures[0]
        GLES20.glBindTexture(GLES30.GL_TEXTURE_3D, texture)
        GLES20.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES30.GL_TEXTURE_3D, GLES30.GL_TEXTURE_WRAP_R, GLES20.GL_REPEAT)
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buffer.put(bytes)
        buffer.position(0)
        GLES30.glTexImage3D(
            GLES30.GL_TEXTURE_3D,
            0,
            internalFormat,
            size,
            size,
            size,
            0,
            format,
            GLES20.GL_UNSIGNED_BYTE,
            buffer,
        )
        GLES20.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
        return texture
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
        val bytes = TransmittanceLut.lutData()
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

    fun draw(
        width: Int,
        height: Int,
        phase: Float,
        moonPhase: Float,
        earthshine: Float,
        cloudCut: Float = 0f,
        precipMode: Float = 0f,
        precipHeavy: Float = 0f,
        precipQuality: Float = 2f,
        precipFront: Float = 0f,
    ) {
        if (program == 0) return
        val sky = spec.sky
        val fog = spec.gpu.fog
        val cloud = spec.gpu.cloud
        GLES20.glViewport(0, 0, width, height)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(program)
        if (uResolution >= 0) GLES20.glUniform2f(uResolution, width.toFloat(), height.toFloat())
        if (uPhase >= 0) GLES20.glUniform1f(uPhase, phase)
        if (uTop >= 0) setColor(uTop, sky.topArgb)
        if (uMid >= 0) setColor(uMid, sky.midArgb)
        if (uBottom >= 0) setColor(uBottom, sky.bottomArgb)
        if (uSunColor >= 0) setColor(uSunColor, sky.sunArgb)
        if (uHazeColor >= 0) setColor(uHazeColor, sky.hazeArgb)
        // 色板 sunY 为自顶向下坐标，片元 uv.y 自底向上，上传前翻转保证太阳/月亮与 AGSL 构图一致
        if (uSunPos >= 0) GLES20.glUniform2f(uSunPos, sky.sunX, 1f - sky.sunY)
        if (uMoonPos >= 0) GLES20.glUniform2f(uMoonPos, sky.moonX, 1f - sky.moonY)
        if (uLightDir >= 0) GLES20.glUniform3f(uLightDir, sky.lightX, sky.lightY, sky.lightZ)
        if (uExposure >= 0) GLES20.glUniform1f(uExposure, sky.exposure)
        if (uSpin >= 0) GLES20.glUniform1f(uSpin, sky.spin)
        val ph = sky.phenomena
        if (uPhenomena >= 0) GLES20.glUniform4f(uPhenomena, ph.blueSunset, ph.methaneRain, ph.ironRain, ph.rockRain)
        if (uPhenomena2 >= 0) GLES20.glUniform4f(uPhenomena2, ph.lightning, ph.sulfuric, ph.icePlain, ph.vortex)
        if (uPhenomena3 >= 0) GLES20.glUniform4f(uPhenomena3, ph.frost, ph.raindrop, ph.methaneLake, ph.geyser)
        if (uPhenomena4 >= 0) GLES20.glUniform4f(uPhenomena4, ph.plume, ph.ring, ph.dustGrading, ph.venusSuperRotation)
        if (uPhenomena5 >= 0) GLES20.glUniform4f(uPhenomena5, ph.mercurySodiumTail, ph.saturnRingGap, ph.plutoHeart, ph.solarActivity)
        if (uPhenomena6 >= 0) GLES20.glUniform4f(uPhenomena6, ph.blackHoleBeaming, ph.supernovaFilaments, ph.magnetarArcs, ph.galaxyArms)
        if (uDeepSeaSnow >= 0) GLES20.glUniform1f(uDeepSeaSnow, ph.deepSeaSnow)
        if (uDeckStyle >= 0) GLES20.glUniform1f(uDeckStyle, sky.deckStyle.toFloat())
        if (uHazeLayers >= 0) GLES20.glUniform1f(uHazeLayers, ph.hazeLayers.toFloat())
        if (uDaylight >= 0) GLES20.glUniform1f(uDaylight, sky.daylight)
        if (uMoonPhase >= 0) GLES20.glUniform1f(uMoonPhase, moonPhase)
        if (uEarthshine >= 0) GLES20.glUniform1f(uEarthshine, earthshine)
        if (uTwilight >= 0) GLES20.glUniform1f(uTwilight, sky.twilight)
        if (uStarIntensity >= 0) GLES20.glUniform1f(uStarIntensity, sky.starIntensity)
        if (uHazeDensity >= 0) GLES20.glUniform1f(uHazeDensity, sky.hazeDensity)
        if (uDust >= 0) GLES20.glUniform1f(uDust, sky.dust)
        if (uMode >= 0) GLES20.glUniform1f(uMode, sky.mode.toFloat())
        if (uDetail >= 0) GLES20.glUniform1f(uDetail, detailLayers.toFloat())
        if (uFogDensity >= 0) GLES20.glUniform1f(uFogDensity, fog.density)
        if (uFogMie >= 0) GLES20.glUniform1f(uFogMie, fog.mie)
        if (uFogDrift >= 0) GLES20.glUniform1f(uFogDrift, fog.driftSpeed)
        if (uCloudType >= 0) GLES20.glUniform1f(uCloudType, cloud.type.toFloat())
        if (uCloudCoverage >= 0) GLES20.glUniform1f(uCloudCoverage, cloud.coverage)
        if (uCloudDensity >= 0) GLES20.glUniform1f(uCloudDensity, cloud.density)
        if (uCloudAltitude >= 0) GLES20.glUniform1f(uCloudAltitude, cloud.altitude)
        if (uCloudThickness >= 0) GLES20.glUniform1f(uCloudThickness, cloud.thickness)
        if (uCloudSteps >= 0) GLES20.glUniform1f(uCloudSteps, cloud.steps.toFloat())
        if (uCloudShadowSteps >= 0) GLES20.glUniform1f(uCloudShadowSteps, cloud.shadowSteps.toFloat())
        if (uCloudWind >= 0) GLES20.glUniform1f(uCloudWind, cloud.wind)
        if (uCloudCut >= 0) GLES20.glUniform1f(uCloudCut, cloudCut)
        if (uHorizonY >= 0) GLES20.glUniform1f(uHorizonY, 0.62f)
        if (uGlassRain >= 0) GLES20.glUniform1f(uGlassRain, ph.glassRain)
        if (uCloudColor >= 0) setColor(uCloudColor, sky.hazeArgb)
        if (uPrecipMode >= 0) GLES20.glUniform1f(uPrecipMode, precipMode)
        if (uPrecipHeavy >= 0) GLES20.glUniform1f(uPrecipHeavy, precipHeavy)
        if (uPrecipQuality >= 0) GLES20.glUniform1f(uPrecipQuality, precipQuality)
        if (uPrecipFront >= 0) GLES20.glUniform1f(uPrecipFront, precipFront)
        if (uPrecipTime >= 0) GLES20.glUniform1f(uPrecipTime, phase)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, precipLutTexture)
        if (uPrecipLut >= 0) GLES20.glUniform1i(uPrecipLut, 3)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE4)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, precipAtlasTexture)
        if (uPrecipAtlas >= 0) GLES20.glUniform1i(uPrecipAtlas, 4)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES30.GL_TEXTURE_3D, cloudNoiseTexture)
        if (uCloudNoise >= 0) GLES20.glUniform1i(uCloudNoise, 1)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES30.GL_TEXTURE_3D, cloudDetailTexture)
        if (uCloudDetail >= 0) GLES20.glUniform1i(uCloudDetail, 2)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTexture)
        if (uTransmittanceLut >= 0) GLES20.glUniform1i(uTransmittanceLut, 0)
        GLES30.glBindVertexArray(vao)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE4)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES30.GL_TEXTURE_3D, 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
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
        if (precipAtlasTexture != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(precipAtlasTexture), 0)
            precipAtlasTexture = 0
        }
        if (precipLutTexture != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(precipLutTexture), 0)
            precipLutTexture = 0
        }
        if (cloudDetailTexture != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(cloudDetailTexture), 0)
            cloudDetailTexture = 0
        }
        if (cloudNoiseTexture != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(cloudNoiseTexture), 0)
            cloudNoiseTexture = 0
        }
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
