package com.xinghou.core.weatherscene.gl

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLES30
import android.opengl.GLUtils
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.PrecipKind
import com.xinghou.core.weatherscene.QualityTier
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * 单通道 GLES 3.0 渲染程序：编译统一着色器、上传程序化云图集与噪声 LUT 并逐帧下发 [FramePlan]。
 * 所有纹理启动时一次性上传缓存，帧内不创建任何 GL 对象。
 */
internal class SceneGlProgram(private val assets: AssetManager) {
    private var program = 0
    private var vao = 0
    private var cloudAtlas = 0
    private var noiseLut = 0
    private val uniformMap = HashMap<String, Int>()

    fun create() {
        val vs = compile(GLES20.GL_VERTEX_SHADER, SceneShaders.VERTEX)
        val fs = compile(GLES20.GL_FRAGMENT_SHADER, SceneShaders.FRAGMENT)
        val created = GLES20.glCreateProgram()
        if (created == 0) throw SceneGlException("glCreateProgram failed")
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
            throw SceneGlException("program link failed: $log")
        }
        program = created
        val arrays = IntArray(1)
        GLES30.glGenVertexArrays(1, arrays, 0)
        vao = arrays[0]
        for (name in UNIFORM_NAMES) {
            uniformMap[name] = GLES20.glGetUniformLocation(program, name)
        }
        cloudAtlas = loadTexture("weatherscene/cloud_atlas.png", repeat = false, mipmap = true)
        noiseLut = loadTexture("weatherscene/noise_lut.png", repeat = true, mipmap = false)
    }

    private fun compile(type: Int, source: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) throw SceneGlException("glCreateShader failed type=$type")
        GLES20.glShaderSource(shader, source)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        if (status[0] != GLES20.GL_TRUE) {
            val log = GLES20.glGetShaderInfoLog(shader)
            GLES20.glDeleteShader(shader)
            throw SceneGlException("shader compile failed type=$type: $log")
        }
        return shader
    }

    private fun loadTexture(path: String, repeat: Boolean, mipmap: Boolean): Int {
        val bitmap: Bitmap = assets.open(path).use { BitmapFactory.decodeStream(it) }
            ?: throw SceneGlException("asset decode failed: $path")
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val tex = textures[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, if (mipmap) GLES20.GL_LINEAR_MIPMAP_LINEAR else GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        if (mipmap) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        bitmap.recycle()
        return tex
    }

    fun draw(
        plan: FramePlan,
        width: Int,
        height: Int,
        timeSeconds: Float,
        scrollFraction: Float,
        heroFraction: Float,
    ) {
        if (program == 0 || width <= 0 || height <= 0) return
        GLES20.glViewport(0, 0, width, height)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glUseProgram(program)
        GLES30.glBindVertexArray(vao)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cloudAtlas)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, noiseLut)
        setInt("uCloudAtlas", 0)
        setInt("uNoiseLut", 1)

        setVec2("uResolution", width.toFloat(), height.toFloat())
        setFloat("uTime", timeSeconds)
        setFloat("uAspect", width.toFloat() / height.toFloat())
        setFloat("uParallax", (scrollFraction * 0.30f).coerceIn(0f, 0.30f))
        val visibleEnd = (heroFraction - scrollFraction).coerceIn(0f, 1f)
        val fadeWidth = (heroFraction * 0.28f).coerceIn(0.02f, 0.35f)
        setFloat("uFadeEnd", visibleEnd)
        setFloat("uFadeStart", (visibleEnd - fadeWidth).coerceAtLeast(0f))
        setFloat("uLite", if (plan.tier == QualityTier.LITE) 1f else 0f)

        setColor3("uTop", plan.topArgb)
        setColor3("uMid", plan.midArgb)
        setColor3("uBottom", plan.bottomArgb)
        setColor3("uSunColor", plan.sunArgb)
        setColor3("uHazeColor", plan.hazeArgb)
        setColor3("uCloudLight", plan.cloudLightArgb)
        setColor3("uCloudDark", plan.cloudDarkArgb)
        setColor3("uCloudColor", plan.cloudColorArgb)
        setVec2("uSunPos", plan.sunX, plan.sunY)
        setVec2("uMoonPos", plan.moonX, plan.moonY)
        setFloat("uMode", plan.mode.toFloat())
        setFloat("uDeckStyle", plan.deckStyle.toFloat())
        setFloat("uDaylight", plan.daylight)
        setFloat("uTwilight", plan.twilight)
        setFloat("uNight", plan.night)
        setFloat("uExposure", plan.exposure)
        setFloat("uSpin", plan.spin)
        setFloat("uMoonPhase", plan.moonPhase)
        setFloat("uEarthshine", plan.earthshine)
        setFloat("uStarIntensity", plan.starIntensity)
        setFloat("uHazeDensity", plan.hazeDensity)
        setFloat("uDust", plan.dust)
        setInt("uFogSteps", plan.fogSteps)

        val cloudPos = FloatArray(MAX_CLOUDS * 4)
        val cloudParam = FloatArray(MAX_CLOUDS * 4)
        val layers = plan.cloudLayers.take(MAX_CLOUDS)
        layers.forEachIndexed { i, layer ->
            val base = i * 4
            cloudPos[base] = layer.x
            cloudPos[base + 1] = layer.y
            cloudPos[base + 2] = layer.width
            cloudPos[base + 3] = layer.height
            cloudParam[base] = layer.spriteIndex.toFloat()
            cloudParam[base + 1] = layer.alpha
            cloudParam[base + 2] = layer.drift
            cloudParam[base + 3] = if (layer.flip) 1f else 0f
        }
        setInt("uCloudCount", layers.size)
        setVec4Array("uCloudPos", cloudPos)
        setVec4Array("uCloudParam", cloudParam)

        val p = plan.phenomena
        setVec4("uPhenA", p.blueSunset, p.methaneRain, p.ironRain, p.rockRain)
        setVec4("uPhenB", p.glassRain, 0f, p.sulfuric, p.dustGrading)
        setVec4("uPhenC", p.frost, p.raindrop, p.mercurySodiumTail, p.plutoHeart)
        setVec4("uPhenD", p.venusSuperRotation, p.saturnRingGap, p.solarActivity, p.blackHoleBeaming)
        setVec4("uPhenE", p.galaxyArms, p.deepSeaSnow, p.hazeLayers.toFloat(), p.vortex)
        setFloat("uLightning", if (plan.lightningEnabled) p.lightning else 0f)

        val precip = plan.precip
        setVec4("uPrecip", precipKindCode(precip.kind), precip.intensity, precip.layers.toFloat(), precip.windSlope)
        setColor3("uPrecipColor", precip.colorArgb)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)
        GLES20.glUseProgram(0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
    }

    /** 把当前窗口缓冲读成 ARGB_8888 位图（用于页面转场定格帧）；必须在持有上下文的线程调用。 */
    fun readPixels(width: Int, height: Int): Bitmap? {
        if (width <= 0 || height <= 0) return null
        val buffer = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.nativeOrder())
        GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buffer)
        buffer.rewind()
        val pixels = IntArray(width * height)
        val row = ByteArray(width * 4)
        for (y in 0 until height) {
            buffer.get(row)
            val destRow = (height - 1 - y) * width
            var x = 0
            var offset = 0
            while (x < width) {
                val r = row[offset].toInt() and 0xFF
                val g = row[offset + 1].toInt() and 0xFF
                val b = row[offset + 2].toInt() and 0xFF
                val a = row[offset + 3].toInt() and 0xFF
                pixels[destRow + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                x += 1
                offset += 4
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun precipKindCode(kind: PrecipKind): Float = when (kind) {
        PrecipKind.NONE -> 0f
        PrecipKind.RAIN -> 1f
        PrecipKind.SNOW -> 2f
        PrecipKind.METHANE_RAIN -> 3f
        PrecipKind.IRON_RAIN -> 4f
        PrecipKind.ROCK_RAIN -> 5f
        PrecipKind.GLASS_RAIN -> 6f
    }

    private fun loc(name: String): Int = uniformMap[name] ?: -1

    private fun setFloat(name: String, v: Float) {
        val l = loc(name)
        if (l >= 0) GLES20.glUniform1f(l, v)
    }

    private fun setInt(name: String, v: Int) {
        val l = loc(name)
        if (l >= 0) GLES20.glUniform1i(l, v)
    }

    private fun setVec2(name: String, x: Float, y: Float) {
        val l = loc(name)
        if (l >= 0) GLES20.glUniform2f(l, x, y)
    }

    private fun setVec4(name: String, x: Float, y: Float, z: Float, w: Float) {
        val l = loc(name)
        if (l >= 0) GLES20.glUniform4f(l, x, y, z, w)
    }

    private fun setVec4Array(name: String, data: FloatArray) {
        val l = loc(name)
        if (l >= 0) GLES20.glUniform4fv(l, MAX_CLOUDS, data, 0)
    }

    private fun setColor3(name: String, argb: Int) {
        val l = loc(name)
        if (l < 0) return
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        GLES20.glUniform3f(l, r, g, b)
    }

    fun release() {
        if (cloudAtlas != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(cloudAtlas), 0)
            cloudAtlas = 0
        }
        if (noiseLut != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(noiseLut), 0)
            noiseLut = 0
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

    private companion object {
        const val MAX_CLOUDS = 12
        val UNIFORM_NAMES = arrayOf(
            "uResolution", "uTime", "uAspect", "uParallax", "uFadeStart", "uFadeEnd", "uLite",
            "uTop", "uMid", "uBottom", "uSunColor", "uHazeColor", "uCloudLight", "uCloudDark", "uCloudColor",
            "uSunPos", "uMoonPos", "uMode", "uDeckStyle", "uDaylight", "uTwilight", "uNight", "uExposure",
            "uSpin", "uMoonPhase", "uEarthshine", "uStarIntensity", "uHazeDensity", "uDust",
            "uFogSteps", "uCloudCount", "uCloudPos", "uCloudParam",
            "uPhenA", "uPhenB", "uPhenC", "uPhenD", "uPhenE", "uLightning", "uPrecip", "uPrecipColor",
            "uCloudAtlas", "uNoiseLut",
        )
    }
}
