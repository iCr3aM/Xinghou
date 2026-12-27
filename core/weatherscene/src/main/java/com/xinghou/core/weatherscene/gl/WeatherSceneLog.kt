package com.xinghou.core.weatherscene.gl

import android.util.Log
import com.xinghou.core.weatherscene.QualityTier
import java.util.concurrent.atomic.AtomicInteger

/** 新引擎诊断日志：会话初始化/附着/定格帧/释放均可通过 `adb logcat -s XinghouScene` 核对。 */
object WeatherSceneLog {
    private const val TAG = "XinghouScene"
    private val initCounter = AtomicInteger(0)

    @Volatile
    var totalGlInitCount: Int = 0
        private set

    fun glInit(tier: QualityTier, renderer: String, initMs: Long) {
        val index = initCounter.incrementAndGet()
        totalGlInitCount = index
        Log.i(TAG, "glInit#$index tier=${tier.label} renderer=$renderer initMs=$initMs")
    }

    fun surfaceAttach(tier: QualityTier, width: Int, height: Int) {
        Log.i(TAG, "surfaceAttach tier=${tier.label} size=${width}x$height")
    }

    fun surfaceDetach(tier: QualityTier) {
        Log.i(TAG, "surfaceDetach tier=${tier.label}")
    }

    fun surfaceLost(tier: QualityTier, detail: String) {
        Log.w(TAG, "surfaceLost tier=${tier.label} detail=$detail")
    }

    fun snapshot(tier: QualityTier, width: Int, height: Int) {
        Log.i(TAG, "snapshot tier=${tier.label} size=${width}x$height")
    }

    fun glRelease(tier: QualityTier) {
        Log.i(TAG, "glRelease tier=${tier.label}")
    }

    fun error(tier: QualityTier, detail: String) {
        Log.w(TAG, "error tier=${tier.label} detail=$detail")
    }

    fun resetCounterForTest() {
        initCounter.set(0)
        totalGlInitCount = 0
    }
}
