package com.xinghou.core.weatherscene.gl

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES20
import android.opengl.GLES30
import android.opengl.GLUtils
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.IlluminatorKind
import com.xinghou.core.weatherscene.PrecipKind
import com.xinghou.core.weatherscene.QualityTier
import com.xinghou.core.weatherscene.SceneClock
import com.xinghou.core.weatherscene.SceneFrame
import com.xinghou.core.weatherscene.TransitionMask
import java.nio.ByteBuffer
import java.nio.ByteOrder

// 横卡取上层天气的一个等比视窗，不把整片纵深压入短边。竖屏（含离屏对照帧）不裁切。
internal fun sceneSpan(aspect: Float, opaque: Boolean): Float =
    if (opaque && aspect > 1f) 0.72f / aspect else 1f

/**
 * 单程序 GLES 3.0 渲染程序：编译统一着色器、上传程序化云图集与噪声 LUT 并逐帧下发 [FramePlan]。
 * 所有纹理启动时一次性上传缓存，帧内不创建任何 GL 对象。
 */
internal class SceneGlProgram(private val assets: AssetManager) {
    private var program = 0
    private var vao = 0
    private var cloudOvercast = 0
    private var cloudCumulo = 0
    private var cloudThin = 0
    private var noiseLut = 0
    private var snowTex = 0
    private var rainTex = 0
    private var fbo = 0
    private var fboTexture = 0
    private var fboWidth = 0
    private var fboHeight = 0
    private val layerA = FloatArray(3 * 4)
    private val layerB = FloatArray(3 * 4)
    private var mipmapsReady = false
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
        // 首帧先以 GL_LINEAR 解码云片，mipmap 延后到首帧之后空闲补齐，缩短冷启动 GL 阻塞。
        cloudOvercast = loadTexture("weatherscene/cloud_overcast.png", repeat = true, mipmap = false)
        cloudCumulo = loadTexture("weatherscene/cloud_cumulonimbus.png", repeat = true, mipmap = false)
        cloudThin = loadTexture("weatherscene/cloud_thin.png", repeat = true, mipmap = false)
        noiseLut = loadTexture("weatherscene/noise_lut.png", repeat = true, mipmap = false)
        snowTex = loadTexture("weatherscene/snow_atlas.png", repeat = false, mipmap = false)
        rainTex = loadTexture("weatherscene/rain_streak.png", repeat = false, mipmap = false)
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
        // 云的 RGB 为深度、受光和密度，而非已乘覆盖率的显示颜色。
        val cloud = path.startsWith("weatherscene/cloud_")
        val options = BitmapFactory.Options().apply { inPremultiplied = !cloud && !path.endsWith("noise_lut.png") }
        val bitmap: Bitmap = assets.open(path).use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw SceneGlException("asset decode failed: $path")
        val textures = IntArray(1)
        GLES20.glGenTextures(1, textures, 0)
        val tex = textures[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, if (mipmap) GLES20.GL_LINEAR_MIPMAP_LINEAR else GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, if (cloud) GLES20.GL_CLAMP_TO_EDGE else wrap)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        if (mipmap) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        bitmap.recycle()
        return tex
    }

    /** 同一窗口背缓冲中先写左页，再以常量权重混入右页；只交换一次，不读回、不分配全屏纹理。 */
    fun draw(frame: SceneFrame, width: Int, height: Int, clock: SceneClock) {
        val left = frame.left
        drawInternal(
            left.plan, width, height, clock.time(left.plan.bodyId), left.scrollFraction,
            frame.heroFraction, opaque = false, fullBleed = true, swipeOffset = frame.leftOffset,
        )
        val right = frame.right ?: return
        drawInternal(
            right.plan, width, height, clock.time(right.plan.bodyId), right.scrollFraction,
            frame.heroFraction, opaque = false, fullBleed = true, swipeOffset = frame.rightOffset,
            mixWeight = frame.rightWeight,
        )
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    /**
     * 离屏渲染单帧定格帧（用于卡片预览、转场源/目标与横滑跟手背景）。
     * [opaque] = true 时关闭底部渐隐与内容色 scrim，输出不透明场景帧；
     * 调用前必须由持有上下文的线程绑定可用 EGLSurface（窗口或 pbuffer）；不触碰窗口默认帧缓冲。
     */
    fun renderSnapshot(
        plan: FramePlan,
        width: Int,
        height: Int,
        heroFraction: Float,
        scrollFraction: Float = 0f,
        timeSeconds: Float = 0f,
        opaque: Boolean = false,
    ): Bitmap? {
        if (program == 0 || width <= 0 || height <= 0) return null
        if (!ensureFramebuffer(width, height)) return null
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        // 实时横滑档的竖屏帧仅供共享容器使用，沿用窗口不透明 scrim；低档跟手位图仍需透明底。
        drawInternal(
            plan, width, height, timeSeconds, scrollFraction, heroFraction,
            opaque = opaque, fullBleed = plan.tier.liveSwipe && !opaque,
        )
        val bitmap = readPixels(width, height)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        return bitmap
    }

    private fun ensureFramebuffer(width: Int, height: Int): Boolean {
        if (fbo == 0) {
            val ids = IntArray(1)
            GLES20.glGenFramebuffers(1, ids, 0)
            fbo = ids[0]
            GLES20.glGenTextures(1, ids, 0)
            fboTexture = ids[0]
        }
        if (fbo == 0 || fboTexture == 0) return false
        if (fboWidth == width && fboHeight == height) return true
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, fboTexture)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D,
            0,
            GLES20.GL_RGBA,
            width,
            height,
            0,
            GLES20.GL_RGBA,
            GLES20.GL_UNSIGNED_BYTE,
            null,
        )
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER,
            GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D,
            fboTexture,
            0,
        )
        val complete = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (!complete) return false
        fboWidth = width
        fboHeight = height
        return true
    }

    private fun drawInternal(
        plan: FramePlan,
        width: Int,
        height: Int,
        timeSeconds: Float,
        scrollFraction: Float,
        heroFraction: Float,
        opaque: Boolean,
        fullBleed: Boolean = false,
        swipeOffset: Float = 0f,
        mixWeight: Float = 1f,
    ) {
        if (program == 0 || width <= 0 || height <= 0) return
        GLES20.glViewport(0, 0, width, height)
        if (mixWeight < 1f) {
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendColor(0f, 0f, 0f, mixWeight)
            GLES20.glBlendFunc(GLES20.GL_CONSTANT_ALPHA, GLES20.GL_ONE_MINUS_CONSTANT_ALPHA)
        } else {
            GLES20.glDisable(GLES20.GL_BLEND)
        }
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glUseProgram(program)
        GLES30.glBindVertexArray(vao)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cloudOvercast)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cloudCumulo)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, cloudThin)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, noiseLut)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE4)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, snowTex)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE5)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, rainTex)
        setInt("uCloudOvercast", 0)
        setInt("uCloudCumulo", 1)
        setInt("uCloudThin", 2)
        setInt("uNoiseLut", 3)
        setInt("uSnowTex", 4)
        setInt("uRainTex", 5)

        setVec2("uResolution", width.toFloat(), height.toFloat())
        setFloat("uTime", timeSeconds)
        setFloat("uSwipeOffset", swipeOffset)
        val aspect = width.toFloat() / height
        val span = sceneSpan(aspect, opaque)
        setFloat("uAspect", aspect)
        setVec2("uSceneWindow", (0.185f - span * 0.5f).coerceAtLeast(0f), span)
        setFloat("uParallax", (scrollFraction * heroFraction * 0.30f).coerceIn(0f, 0.30f))
        val (fadeStart, fadeEnd) = TransitionMask.fadeRange(heroFraction, scrollFraction)
        // 不透明卡片帧：让 fade/scrim 溶解窗口落在屏幕之外，保留完整云层与光照。
        setFloat("uFadeStart", if (opaque) 1f else fadeStart)
        setFloat("uFadeEnd", if (opaque) 2f else fadeEnd)
        setFloat("uFullBleed", if (fullBleed && !opaque) 1f else 0f)
        setFloat("uLite", if (plan.tier == QualityTier.LITE) 1f else 0f)

        setColor3("uTop", plan.topArgb)
        setColor3("uMid", plan.midArgb)
        setColor3("uBottom", plan.bottomArgb)
        setColor3("uContentTop", plan.contentTopArgb)
        setColor3("uContentMid", plan.contentMidArgb)
        setColor3("uContentBottom", plan.contentBottomArgb)
        val illum = plan.illuminator
        setColor3("uSunColor", if (illum.kind != IlluminatorKind.NONE) illum.colorArgb else plan.sunArgb)
        setColor3("uHazeColor", plan.hazeArgb)
        setColor3("uCloudLight", plan.cloudLightArgb)
        setColor3("uCloudDark", plan.cloudDarkArgb)
        setColor3("uCloudColor", plan.cloudColorArgb)
        setVec2("uSunPos", if (illum.kind != IlluminatorKind.NONE) illum.x else plan.sunX, if (illum.kind != IlluminatorKind.NONE) illum.y else plan.sunY)
        setFloat("uSunAngularDeg", illum.angularDeg)
        setFloat("uIllumHalo", illum.halo)
        setFloat("uIllumIntensity", illum.intensity)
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
        setFloat("uScintillation", plan.scintillation)
        setFloat("uHazeDensity", plan.hazeDensity)
        setFloat("uDust", plan.dust)
        setInt("uFogSteps", plan.fogSteps)

        setFloat("uCloudCover", plan.cloudCover)
        setFloat("uCloudMorph", plan.cloudMorph.toFloat())
        setFloat("uSkyVisibility", plan.skyVisibility.code)
        setFloat("uShowMoon", if (plan.showMoon) 1f else 0f)
        setFloat("uSunVisible", if (illum.visible && illum.kind != IlluminatorKind.NONE) 1f else 0f)
        for (i in 0 until minOf(3, plan.cloudBankLayers.size)) {
            val layer = plan.cloudBankLayers[i]
            val base = i * 4
            layerA[base] = layer.bank.toFloat()
            layerA[base + 1] = layer.scaleW
            layerA[base + 2] = layer.yTop
            layerA[base + 3] = layer.alpha
            layerB[base] = layer.phase
            layerB[base + 1] = layer.breatheSpeed
        }
        setInt("uCloudLayerCount", plan.cloudBankLayers.size.coerceAtMost(3))
        setVec4Array("uCloudLayerA", layerA)
        setVec4Array("uCloudLayerB", layerB)

        val p = plan.phenomena
        setVec4("uPhenA", p.blueSunset, p.methaneRain, p.ironRain, p.rockRain)
        setVec4("uPhenB", p.glassRain, p.plume, p.sulfuric, p.dustGrading)
        setVec4("uPhenC", p.frost, p.raindrop, p.mercurySodiumTail, p.thinHaze)
        setVec4("uPhenD", p.venusSuperRotation, p.geyser, p.solarActivity, p.supernovaFilaments)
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
                // 着色器写入预乘 RGB（col*fade）；ARGB_8888 Bitmap 按 straight-alpha 语义存储，
                // 必须在此 unpremultiply 一次：否则 Skia 绘制时二次预乘，渐隐带有效亮度约 col*fade² 变暗，
                // 与 live GL 交接帧出现亮度/条带跳变。
                val sr = if (a > 0) ((r * 255) / a).coerceAtMost(255) else 0
                val sg = if (a > 0) ((g * 255) / a).coerceAtMost(255) else 0
                val sb = if (a > 0) ((b * 255) / a).coerceAtMost(255) else 0
                pixels[destRow + x] = (a shl 24) or (sr shl 16) or (sg shl 8) or sb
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
        if (l >= 0) GLES20.glUniform4fv(l, 3, data, 0)
    }

    private fun setColor3(name: String, argb: Int) {
        val l = loc(name)
        if (l < 0) return
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        GLES20.glUniform3f(l, r, g, b)
    }

    /** 首帧绘制完成后补齐三张云片的 mipmap，避免阻塞启动第一帧。 */
    fun ensureMipmaps() {
        if (mipmapsReady) return
        for (tex in intArrayOf(cloudOvercast, cloudCumulo, cloudThin)) {
            if (tex == 0) return
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        mipmapsReady = true
    }

    fun release() {
        if (fbo != 0) {
            GLES20.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
            fbo = 0
        }
        if (fboTexture != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(fboTexture), 0)
            fboTexture = 0
        }
        fboWidth = 0
        fboHeight = 0
        for (tex in intArrayOf(cloudOvercast, cloudCumulo, cloudThin, noiseLut)) {
            if (tex != 0) GLES20.glDeleteTextures(1, intArrayOf(tex), 0)
        }
        cloudOvercast = 0
        cloudCumulo = 0
        cloudThin = 0
        if (noiseLut != 0) noiseLut = 0
        if (snowTex != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(snowTex), 0)
            snowTex = 0
        }
        if (rainTex != 0) {
            GLES20.glDeleteTextures(1, intArrayOf(rainTex), 0)
            rainTex = 0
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
        const val GL_FRAMEBUFFER_COMPLETE = 0x8CD5

        val UNIFORM_NAMES = arrayOf(
            "uResolution", "uTime", "uSwipeOffset", "uAspect", "uSceneWindow", "uParallax", "uFadeStart", "uFadeEnd", "uFullBleed", "uLite",
            "uTop", "uMid", "uBottom", "uContentTop", "uContentMid", "uContentBottom",
            "uSunColor", "uHazeColor", "uCloudLight", "uCloudDark", "uCloudColor",
            "uSunPos", "uSunAngularDeg", "uMoonPos", "uMode", "uDeckStyle", "uDaylight", "uTwilight", "uNight", "uExposure",
            "uSpin", "uMoonPhase", "uEarthshine", "uStarIntensity", "uScintillation", "uHazeDensity", "uDust",
            "uFogSteps", "uCloudCover", "uCloudMorph", "uSkyVisibility", "uShowMoon", "uSunVisible",
            "uIllumHalo", "uIllumIntensity",
            "uCloudLayerCount", "uCloudLayerA", "uCloudLayerB",
            "uPhenA", "uPhenB", "uPhenC", "uPhenD", "uPhenE", "uLightning", "uPrecip", "uPrecipColor",
            "uCloudOvercast", "uCloudCumulo", "uCloudThin", "uNoiseLut", "uSnowTex", "uRainTex",
        )
    }
}
