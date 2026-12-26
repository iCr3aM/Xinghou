package com.xinghou.core.scene

import com.xinghou.core.model.CelestialBody
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 鐩殑鍦扮鐞嗛〉鍗＄墖鐨勫叡浜満鏅潤鎬佸抚锛氫笌棣栭〉 Hero 鍏辩敤 [sceneLookFor] / [heroPalette] / [SceneSoftwareRenderer]锛?
 * 鎸?160脳96 浣庡垎杈ㄧ巼鐢熸垚锛屼笌鏉′欢銆佸お闃抽珮搴?鏂逛綅銆佹湀鐩镐笌鍦烘櫙鑹叉澘鍒嗘《缂撳瓨锛屼笉瑙﹀彂瀹炴椂 GL/AGSL銆?
 */
object ScenePreview {
    const val WIDTH: Int = 160
    const val HEIGHT: Int = 96
    const val MAX_CACHE: Int = 32
    const val OCTAVES: Int = 3
    const val CLOUD_LAYERS: Int = 2

    /** 缂撳瓨閿細鐩殑鍦?鍦烘櫙/澶╂皵 + 澶槼楂樺害 2掳 鍒嗘《 + 鏂逛綅 5掳 鍒嗘《 + 鏈堢浉 1/30 鍒嗘《 + 娴锋嫈 250m 鍒嗘《銆?*/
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
