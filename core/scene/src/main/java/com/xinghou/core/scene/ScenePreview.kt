package com.xinghou.core.scene

import com.xinghou.core.model.CelestialBody
import kotlin.math.max

/**
 * 目的地管理页卡片的共享场景静态帧：与首页 Hero 共用 [sceneLookFor] / [heroPalette] / [SceneSoftwareRenderer]，
 * 按 160×96 低分辨率生成，与条件、太阳高度/方位、月相与场景色板分桶缓存，不触发实时 GL/AGSL。
 */
object ScenePreview {
    const val WIDTH: Int = 160
    const val HEIGHT: Int = 96
    const val MAX_CACHE: Int = 32
    const val OCTAVES: Int = 3
    const val CLOUD_LAYERS: Int = 2

    /** 缓存键：目的地/场景/天气 + 太阳高度 2° 分桶 + 方位 5° 分桶 + 月相 1/30 分桶 + 海拔 250m 分桶。 */
    fun key(body: CelestialBody, epochMillis: Long): String {
        val elevationBucket = (body.solarElevationDeg / 2.0).roundToInt()
        val azimuthBucket = (body.solarAzimuthDeg / 5.0).roundToInt()
        val moonBucket = (MoonPhasePolicy.phaseFor(epochMillis) * 30f).roundToInt()
        val altitudeBucket = ((body.climateSpec?.elevationM ?: 0.0) / 250.0).roundToInt()
        return "${body.id}|${body.scene.kind}|${body.condition}|$elevationBucket|$azimuthBucket|$moonBucket|$altitudeBucket|${body.scene.hashCode()}"
    }

    fun centerCropRect(sourceWidth: Int, sourceHeight: Int, targetWidth: Int, targetHeight: Int): IntArray {
        require(sourceWidth > 0 && sourceHeight > 0 && targetWidth > 0 && targetHeight > 0)
        val sourceAspect = sourceWidth.toFloat() / sourceHeight
        val targetAspect = targetWidth.toFloat() / targetHeight
        return if (sourceAspect > targetAspect) {
            val cropWidth = max(1, (sourceHeight * targetAspect).toInt())
            intArrayOf((sourceWidth - cropWidth) / 2, 0, cropWidth, sourceHeight)
        } else {
            val cropHeight = max(1, (sourceWidth / targetAspect).toInt())
            intArrayOf(0, (sourceHeight - cropHeight) / 2, sourceWidth, cropHeight)
        }
    }

    fun renderPixels(
        body: CelestialBody,
        epochMillis: Long,
        out: IntArray,
        width: Int = WIDTH,
        height: Int = HEIGHT,
    ) {
        require(out.size >= width * height) { "out buffer too small" }
        val moonPhase = MoonPhasePolicy.phaseFor(epochMillis)
        val earthshine = MoonPhasePolicy.earthshine(moonPhase)
        val look = sceneLookFor(body, heroPalette(body), moonPhase = moonPhase, earthshine = earthshine, spin = 0f)
        SceneSoftwareRenderer.render(
            look = look,
            width = width,
            height = height,
            phase = 0f,
            octaves = OCTAVES,
            cloudLayers = CLOUD_LAYERS,
            out = out,
        )
    }
}
