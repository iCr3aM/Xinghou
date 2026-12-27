package com.xinghou.core.weatherscene

import android.app.ActivityManager
import android.content.Context
import android.os.Build

/** 设备能力输入：启动时一次性探测，运行期不自动降档。 */
data class DeviceCapabilities(
    val isLowRam: Boolean,
    val memoryClassMb: Int,
    val glEsVersion: Int,
    val sdkInt: Int,
    val cpuCores: Int,
) {
    companion object {
        const val GLES_2_0: Int = 0x20000
        const val GLES_3_0: Int = 0x30000

        fun probe(context: Context): DeviceCapabilities {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val gl = am?.deviceConfigurationInfo?.reqGlEsVersion ?: 0
            return DeviceCapabilities(
                isLowRam = am?.isLowRamDevice == true,
                memoryClassMb = am?.memoryClass ?: 0,
                glEsVersion = gl,
                sdkInt = Build.VERSION.SDK_INT,
                cpuCores = Runtime.getRuntime().availableProcessors(),
            )
        }
    }
}

/** 启动定档纯函数：HIGH/MEDIUM/LOW/LITE 四档 + 无 GL 兜底 STATIC。 */
object DeviceTierSelector {
    fun select(caps: DeviceCapabilities): QualityTier = when {
        caps.sdkInt < Build.VERSION_CODES.O -> QualityTier.STATIC
        caps.glEsVersion < DeviceCapabilities.GLES_3_0 -> QualityTier.STATIC
        !caps.isLowRam && caps.memoryClassMb >= 192 && caps.cpuCores >= 4 &&
            caps.sdkInt >= Build.VERSION_CODES.Q -> QualityTier.HIGH
        !caps.isLowRam && caps.memoryClassMb >= 128 -> QualityTier.MEDIUM
        caps.isLowRam && caps.memoryClassMb < 96 -> QualityTier.LITE
        else -> QualityTier.LOW
    }
}

/** 运行期只读档位持有者：初始化一次，不提供降档接口；调试构建可用 intent 覆盖启动档。 */
object WeatherSceneRuntime {
    const val EXTRA_TIER: String = "xinghou.scene_tier"
    const val EXTRA_FORCE_FALLBACK: String = "xinghou.scene_fallback"

    @Volatile
    private var overrideTier: QualityTier? = null

    @Volatile
    private var forceFallback: Boolean = false

    fun parseTier(raw: String?): QualityTier? = when (raw?.trim()?.lowercase()) {
        "high" -> QualityTier.HIGH
        "medium" -> QualityTier.MEDIUM
        "low" -> QualityTier.LOW
        "lite" -> QualityTier.LITE
        "static" -> QualityTier.STATIC
        else -> null
    }

    fun applyDebugOverride(tierRaw: String?, fallback: Boolean) {
        overrideTier = parseTier(tierRaw)
        forceFallback = fallback
    }

    fun tierFor(context: Context): QualityTier {
        if (forceFallback) return QualityTier.STATIC
        return overrideTier ?: DeviceTierSelector.select(DeviceCapabilities.probe(context))
    }

    fun reset() {
        overrideTier = null
        forceFallback = false
    }
}

/** 页面级会话状态机：只有真正离开页面/退出路由才进入 STOPPED；滚动只影响调度。 */
enum class SceneSessionState { IDLE, STARTING, RUNNING, PAUSED, OFFSCREEN, SURFACE_LOST, STOPPED }

enum class SceneSessionEvent {
    ATTACH,
    SURFACE_READY,
    SURFACE_LOST,
    VISIBILITY_HIDDEN,
    VISIBILITY_VISIBLE,
    APP_PAUSED,
    APP_RESUMED,
    RELEASE,
}

class SceneSessionStateMachine {
    var state: SceneSessionState = SceneSessionState.IDLE
        private set

    /** 返回 true 表示需要运行动画帧调度。 */
    fun transition(event: SceneSessionEvent): Boolean {
        val next = when (state) {
            SceneSessionState.STOPPED -> SceneSessionState.STOPPED
            SceneSessionState.IDLE -> when (event) {
                SceneSessionEvent.ATTACH -> SceneSessionState.STARTING
                SceneSessionEvent.RELEASE -> SceneSessionState.STOPPED
                else -> SceneSessionState.IDLE
            }
            SceneSessionState.STARTING -> when (event) {
                SceneSessionEvent.SURFACE_READY -> SceneSessionState.RUNNING
                SceneSessionEvent.SURFACE_LOST -> SceneSessionState.SURFACE_LOST
                SceneSessionEvent.VISIBILITY_HIDDEN -> SceneSessionState.OFFSCREEN
                SceneSessionEvent.APP_PAUSED -> SceneSessionState.PAUSED
                SceneSessionEvent.RELEASE -> SceneSessionState.STOPPED
                else -> state
            }
            SceneSessionState.RUNNING -> when (event) {
                SceneSessionEvent.VISIBILITY_HIDDEN -> SceneSessionState.OFFSCREEN
                SceneSessionEvent.APP_PAUSED -> SceneSessionState.PAUSED
                SceneSessionEvent.SURFACE_LOST -> SceneSessionState.SURFACE_LOST
                SceneSessionEvent.RELEASE -> SceneSessionState.STOPPED
                else -> state
            }
            SceneSessionState.PAUSED -> when (event) {
                SceneSessionEvent.APP_RESUMED -> if (stateWasOffscreen) SceneSessionState.OFFSCREEN else SceneSessionState.RUNNING
                SceneSessionEvent.VISIBILITY_HIDDEN -> SceneSessionState.OFFSCREEN
                SceneSessionEvent.SURFACE_LOST -> SceneSessionState.SURFACE_LOST
                SceneSessionEvent.RELEASE -> SceneSessionState.STOPPED
                else -> state
            }
            SceneSessionState.OFFSCREEN -> when (event) {
                SceneSessionEvent.VISIBILITY_VISIBLE -> if (appPaused) SceneSessionState.PAUSED else SceneSessionState.RUNNING
                SceneSessionEvent.APP_PAUSED -> SceneSessionState.PAUSED
                SceneSessionEvent.SURFACE_LOST -> SceneSessionState.SURFACE_LOST
                SceneSessionEvent.RELEASE -> SceneSessionState.STOPPED
                else -> state
            }
            SceneSessionState.SURFACE_LOST -> when (event) {
                SceneSessionEvent.SURFACE_READY -> if (offscreen) SceneSessionState.OFFSCREEN else if (appPaused) SceneSessionState.PAUSED else SceneSessionState.RUNNING
                SceneSessionEvent.RELEASE -> SceneSessionState.STOPPED
                else -> state
            }
        }
        state = next
        when (event) {
            SceneSessionEvent.VISIBILITY_HIDDEN -> offscreen = true
            SceneSessionEvent.VISIBILITY_VISIBLE -> offscreen = false
            SceneSessionEvent.APP_PAUSED -> appPaused = true
            SceneSessionEvent.APP_RESUMED -> appPaused = false
            else -> Unit
        }
        return shouldSchedule()
    }

    private var offscreen: Boolean = false
    private var appPaused: Boolean = false
    private val stateWasOffscreen: Boolean get() = offscreen

    fun shouldSchedule(): Boolean = state == SceneSessionState.RUNNING || state == SceneSessionState.STARTING

    fun reset() {
        state = SceneSessionState.IDLE
        offscreen = false
        appPaused = false
    }
}
