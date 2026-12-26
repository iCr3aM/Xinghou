package com.xinghou.core.scene

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.LightingState
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneThemeSpec

/** 场景渲染输入：包含天体的场景色、光照、天气与交互相位。 */
data class SceneState(
    val body: CelestialBody,
    val sceneKind: SceneKind,
    val lighting: LightingState? = null,
    val theme: SceneThemeSpec? = null,
    val weather: String = body.condition,
    val phase: Float = 0f,
    val daylight: Float = theme?.daylight ?: 1f,
    val dustTau: Double? = body.metrics.dustTau,
    val elevationM: Double = body.climateSpec?.elevationM ?: 0.0,
    val accentStartArgb: Long = body.scene.accentStartColor,
    val accentMidArgb: Long = body.scene.accentMidColor,
    val accentEndArgb: Long = body.scene.accentEndColor,
)

enum class SceneQuality { HIGH, MEDIUM, LOW, STATIC }

/**
 * 质量档对应的真实渲染参数：仅降采样与帧预算，不改噪声倍频/云层数/粒子数/构图/后期开关，
 * 避免切档或暂停降采样时画面细节、密度与亮度突变。
 */
data class SceneTier(
    val animate: Boolean,
    val resolutionScale: Float,
    val cloudSteps: Int,
    val layerCount: Int,
)

fun SceneQuality.tier(): SceneTier = when (this) {
    SceneQuality.HIGH -> SceneTier(animate = true, resolutionScale = 1f, cloudSteps = VISUAL_CLOUD_STEPS, layerCount = VISUAL_LAYER_COUNT)
    SceneQuality.MEDIUM -> SceneTier(animate = true, resolutionScale = 0.75f, cloudSteps = VISUAL_CLOUD_STEPS, layerCount = VISUAL_LAYER_COUNT)
    SceneQuality.LOW -> SceneTier(animate = true, resolutionScale = 0.5f, cloudSteps = VISUAL_CLOUD_STEPS, layerCount = VISUAL_LAYER_COUNT)
    SceneQuality.STATIC -> SceneTier(animate = false, resolutionScale = 0f, cloudSteps = VISUAL_CLOUD_STEPS, layerCount = VISUAL_LAYER_COUNT)
}

/** 所有档位共用的视觉求值预算：质量档只改变分辨率，不改变外观细节预算。 */
const val VISUAL_CLOUD_STEPS: Int = 5
const val VISUAL_LAYER_COUNT: Int = 2

/** 分层场景配置：按天体类型与当前天气选择天空/云/地形/遮蔽模型，质量档只降压步进不改风格。 */
data class SceneLayerConfig(
    val skyModel: String,
    val cloudModel: String,
    val terrainModel: String,
    val veilModel: String,
    val cloudSteps: Int,
    val cloudCover: Float,
    val storm: Float,
)

fun sceneLayerConfig(kind: SceneKind, condition: String, quality: SceneQuality): SceneLayerConfig {
    val steps = quality.tier().cloudSteps
    val storm = sceneStormFor(condition)
    val cover = sceneCloudCoverFor(condition)
    val skyModel = when (kind) {
        SceneKind.JUPITER_BANDS, SceneKind.SATURN_RINGS, SceneKind.URANUS_BANDS,
        SceneKind.NEPTUNE_BANDS, SceneKind.EXO_HOT_JUPITER, SceneKind.EXO_SUB_NEPTUNE,
        SceneKind.HOT_JUPITER -> "one_bar_scattering"
        SceneKind.EARTH_NIGHT_CLOUD -> "rayleigh_night"
        SceneKind.VENUS_CLOUD -> "sulfuric_haze"
        SceneKind.SUN_PHOTOSPHERE -> "photosphere"
        SceneKind.DEEP_SEA -> "abyssal_scatter"
        SceneKind.BLACK_HOLE -> "accretion_disk"
        else -> "airless_space"
    }
    val cloudModel = when (kind) {
        SceneKind.JUPITER_BANDS, SceneKind.SATURN_RINGS, SceneKind.URANUS_BANDS,
        SceneKind.NEPTUNE_BANDS, SceneKind.EXO_HOT_JUPITER, SceneKind.EXO_SUB_NEPTUNE,
        SceneKind.HOT_JUPITER -> "layered_cloud_deck"
        SceneKind.EARTH_NIGHT_CLOUD -> "fbm_cloud_layers"
        SceneKind.VENUS_CLOUD -> "sulfuric_haze"
        SceneKind.TITAN -> "methane_haze"
        else -> "none"
    }
    val terrainModel = when (kind) {
        SceneKind.MARS_TWILIGHT, SceneKind.MOON_NIGHT, SceneKind.MERCURY_SOLAR, SceneKind.PLUTO_ICE,
        SceneKind.TITAN, SceneKind.IO, SceneKind.ENCELADUS, SceneKind.LAVA_PLANET,
        SceneKind.EXO_ROCKY -> "perspective_relief_craters"
        SceneKind.EARTH_NIGHT_CLOUD -> "alpine_ridges"
        SceneKind.SUPERNOVA_REMNANT, SceneKind.SUPERNOVA_PROGENITOR,
        SceneKind.BLACK_HOLE, SceneKind.MAGNETAR, SceneKind.GALAXY -> "non_surface"
        else -> "cloud_deck"
    }
    val veilModel = when {
        storm >= 0.7f -> "dust_storm"
        condition.contains("雨") -> "rain_scrim"
        condition.contains("雪") -> "snow_scrim"
        condition.contains("霾") || kind == SceneKind.VENUS_CLOUD || kind == SceneKind.TITAN -> "haze_scrim"
        else -> "none"
    }
    return SceneLayerConfig(
        skyModel = skyModel,
        cloudModel = cloudModel,
        terrainModel = terrainModel,
        veilModel = veilModel,
        cloudSteps = steps,
        cloudCover = cover,
        storm = storm,
    )
}

/**
 * 渲染路径：AGSL（API 33+ 且着色器可用）、API<33/着色器失败的程序化写实回退（无真实图片资产），
 * STATIC 走程序化单帧合成。低多边形折线回退已彻底移除。
 */
enum class ScenePath { AGSL, FALLBACK_SOFT, STATIC_SOFT }

fun resolveScenePath(
    quality: SceneQuality,
    sdkInt: Int,
    agslReady: Boolean,
): ScenePath = when {
    quality == SceneQuality.STATIC -> ScenePath.STATIC_SOFT
    sdkInt >= Build.VERSION_CODES.TIRAMISU && agslReady -> ScenePath.AGSL
    else -> ScenePath.FALLBACK_SOFT
}

/** 渲染路径诊断日志：仅在路径/档位变化时输出一条，供 `adb logcat -s XinghouScene` 核对。 */
object SceneDiagnostics {
    private const val TAG = "XinghouScene"

    @Volatile
    private var lastKey: String? = null

    @Volatile
    private var lastFailure: String? = null

    fun logPath(path: ScenePath, quality: SceneQuality, sdkInt: Int, kind: SceneKind, shader: String) {
        val key = "$path|$quality|$sdkInt|$kind|$shader"
        if (key == lastKey) return
        lastKey = key
        val tier = quality.tier()
        Log.i(
            TAG,
            "path=$path quality=$quality sdk=$sdkInt kind=$kind shader=$shader " +
                "tier=[scale=${tier.resolutionScale},steps=${tier.cloudSteps},layers=${tier.layerCount},animate=${tier.animate}]",
        )
    }

    fun logShaderFailure(shader: String, error: Throwable) {
        val detail = "${error.javaClass.simpleName}: ${error.message}"
        if (detail == lastFailure) return
        lastFailure = detail
        Log.w(TAG, "shader=$shader unavailable, fallback engaged: $detail")
    }
}

/** 场景渲染器抽象：默认 AGSL，Filament 原型为可选高档位，失败自动回退写实路径。 */
interface SceneRenderer {
    val id: String
    val available: Boolean

    @Composable
    fun Render(
        state: SceneState,
        quality: SceneQuality,
        paused: Boolean,
        modifier: Modifier,
        phaseProvider: (() -> Float)? = null,
    )

    fun attach(host: SceneHostHandle) = Unit
    fun pause() = Unit
    fun resume() = Unit
    fun release() = Unit
}

interface SceneHostHandle {
    fun available(): Boolean
}

/** 默认实现：AGSL 写实场景，API 26–32 与着色器不可用时走写实回退。 */
object AgslSceneRenderer : SceneRenderer {
    override val id: String = "agsl"
    override val available: Boolean = true

    @Composable
    override fun Render(
        state: SceneState,
        quality: SceneQuality,
        paused: Boolean,
        modifier: Modifier,
        phaseProvider: (() -> Float)?,
    ) {
        HeroScene(
            body = state.body,
            phase = state.phase,
            modifier = modifier.fillMaxSize(),
            quality = quality,
            paused = paused,
            phaseProvider = phaseProvider,
        )
    }
}

/**
 * Filament 最小原型占位：依赖 filament-android 1.69.5 与 FilamentProbeView 探针已接入构建，
 * 但尚未接入首页渲染路径；保留同一 SceneRenderer 协议，量测体积 / 帧率 / 首帧后再替换 Render 实现。
 */
object FilamentSceneRenderer : SceneRenderer {
    override val id: String = "filament"
    override val available: Boolean = false

    @Composable
    override fun Render(
        state: SceneState,
        quality: SceneQuality,
        paused: Boolean,
        modifier: Modifier,
        phaseProvider: (() -> Float)?,
    ) {
        // 回退到 AGSL / 写实路径，保证任何设备都不出现黑屏。
        AgslSceneRenderer.Render(state, quality, paused, modifier, phaseProvider)
    }
}

/** 质量档位选择与滞回：低端设备降档，连续低于阈值 1s 才降、连续 3s 恢复才升。 */
class SceneQualitySelector(
    private val isLowRam: Boolean,
    private val sdkInt: Int,
) {
    private var lowFramesMs = 0L
    private var highFramesMs = 0L
    private var upgradeCooldownMs = 0L

    /**
     * 首档：API<33 走写实回退但仍连续渲染（MEDIUM/LOW），不再直接 STATIC；
     * STATIC 仅由连续低帧降档进入，或在动效关闭/暂停时停帧。
     */
    fun initialQuality(): SceneQuality = when {
        sdkInt < Build.VERSION_CODES.TIRAMISU -> if (isLowRam) SceneQuality.LOW else SceneQuality.MEDIUM
        isLowRam -> SceneQuality.LOW
        else -> SceneQuality.HIGH
    }

    /** 暂停 / 回到前台时清空滞回累计，避免旧帧耗时导致误降档或误升档。 */
    fun resetHysteresis() {
        lowFramesMs = 0L
        highFramesMs = 0L
        upgradeCooldownMs = 0L
    }

    fun onFrame(current: SceneQuality, frameMs: Long, targetFps: Int = 60): SceneQuality {
        val budget = 1000L / targetFps
        // 允许 4ms 抖动（60Hz 实际 vsync≈16.7ms、50Hz≈20ms），避免正常刷新被误判为中段帧
        val goodLimit = budget + 4L
        val slowLimit = budget * 2
        return when {
            frameMs > slowLimit -> {
                lowFramesMs += frameMs
                highFramesMs = 0L
                if (lowFramesMs >= 1000L) {
                    lowFramesMs = 0L
                    upgradeCooldownMs = DOWNGRADE_COOLDOWN_MS
                    downgrade(current)
                } else current
            }
            frameMs <= goodLimit -> {
                when {
                    upgradeCooldownMs > 0L -> upgradeCooldownMs = (upgradeCooldownMs - frameMs).coerceAtLeast(0L)
                    else -> {
                        highFramesMs += frameMs
                        if (highFramesMs >= 3000L) {
                            highFramesMs = 0L
                            return upgrade(current)
                        }
                    }
                }
                lowFramesMs = 0L
                current
            }
            else -> {
                // 介于容差与 2 倍预算之间的帧打断“连续”窗口，避免旧累计误触发降/升档
                lowFramesMs = 0L
                highFramesMs = 0L
                current
            }
        }
    }

    private fun downgrade(q: SceneQuality): SceneQuality = when (q) {
        SceneQuality.HIGH -> SceneQuality.MEDIUM
        SceneQuality.MEDIUM -> SceneQuality.LOW
        SceneQuality.LOW, SceneQuality.STATIC -> SceneQuality.STATIC
    }

    private fun upgrade(q: SceneQuality): SceneQuality = when (q) {
        SceneQuality.STATIC -> SceneQuality.LOW
        SceneQuality.LOW -> SceneQuality.MEDIUM
        SceneQuality.MEDIUM -> SceneQuality.HIGH
        SceneQuality.HIGH -> SceneQuality.HIGH
    }

    companion object {
        /** 降档后先稳定观察 6 秒再允许升档，避免 HIGH/MEDIUM/LOW 间来回振荡造成视觉跳变。 */
        const val DOWNGRADE_COOLDOWN_MS: Long = 6_000L

        fun forContext(context: Context): SceneQualitySelector {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            return SceneQualitySelector(am?.isLowRamDevice == true, Build.VERSION.SDK_INT)
        }

        fun select(context: Context): SceneQuality = forContext(context).initialQuality()
    }
}

/** 统一 Compose 宿主：按质量档位选择渲染器并下发暂停状态，高档位可切换 Filament 原型。 */
@Composable
fun SceneHost(
    state: SceneState,
    quality: SceneQuality,
    paused: Boolean,
    modifier: Modifier = Modifier,
    preferFilament: Boolean = false,
    phaseProvider: (() -> Float)? = null,
) {
    val renderer = remember(quality, preferFilament) {
        if (preferFilament && quality == SceneQuality.HIGH && FilamentSceneRenderer.available) {
            FilamentSceneRenderer
        } else {
            AgslSceneRenderer
        }
    }
    renderer.Render(state, quality, paused, modifier, phaseProvider)
}
