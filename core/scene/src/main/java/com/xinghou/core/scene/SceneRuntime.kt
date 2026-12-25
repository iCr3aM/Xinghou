package com.xinghou.core.scene

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
    val tilt: Offset = Offset.Zero,
    val daylight: Float = theme?.daylight ?: 1f,
    val dustTau: Double? = body.metrics.dustTau,
    val elevationM: Double = body.climateSpec?.elevationM ?: 0.0,
    val accentStartArgb: Long = body.scene.accentStartColor,
    val accentMidArgb: Long = body.scene.accentMidColor,
    val accentEndArgb: Long = body.scene.accentEndColor,
)

enum class SceneQuality { HIGH, MEDIUM, LOW, STATIC }

/** 场景渲染器抽象：默认 AGSL，Filament 原型为可选高档位，失败自动回退。 */
interface SceneRenderer {
    val id: String
    val available: Boolean

    @Composable
    fun Render(state: SceneState, modifier: Modifier)

    fun attach(host: SceneHostHandle) = Unit
    fun pause() = Unit
    fun resume() = Unit
    fun release() = Unit
}

interface SceneHostHandle {
    fun available(): Boolean
}

/** 默认实现：迁移自 designsystem 的 AGSL / API26–32 回退渲染。 */
object AgslSceneRenderer : SceneRenderer {
    override val id: String = "agsl"
    override val available: Boolean = true

    @Composable
    override fun Render(state: SceneState, modifier: Modifier) {
        HeroScene(
            body = state.body,
            phase = state.phase,
            modifier = modifier.fillMaxSize(),
            tilt = state.tilt,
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
    override fun Render(state: SceneState, modifier: Modifier) {
        // 回退到 AGSL，保证任何设备都不出现黑屏。
        AgslSceneRenderer.Render(state, modifier)
    }
}

/** 质量档位选择与滞回：低端设备降档，连续低于阈值 1s 才降、连续 3s 恢复才升。 */
class SceneQualitySelector(
    private val isLowRam: Boolean,
    private val sdkInt: Int,
) {
    private var lowFramesMs = 0L
    private var highFramesMs = 0L

    fun initialQuality(): SceneQuality = when {
        sdkInt < Build.VERSION_CODES.TIRAMISU -> SceneQuality.STATIC
        isLowRam -> SceneQuality.LOW
        else -> SceneQuality.HIGH
    }

    fun onFrame(current: SceneQuality, frameMs: Long, targetFps: Int = 60): SceneQuality {
        val budget = 1000L / targetFps
        return when {
            frameMs > budget * 2 -> {
                lowFramesMs += frameMs
                highFramesMs = 0L
                if (lowFramesMs >= 1000L) {
                    lowFramesMs = 0L
                    downgrade(current)
                } else current
            }
            frameMs <= budget -> {
                highFramesMs += frameMs
                lowFramesMs = 0L
                if (highFramesMs >= 3000L) {
                    highFramesMs = 0L
                    upgrade(current)
                } else current
            }
            else -> current
        }
    }

    private fun downgrade(q: SceneQuality): SceneQuality = when (q) {
        SceneQuality.HIGH -> SceneQuality.MEDIUM
        SceneQuality.MEDIUM -> SceneQuality.LOW
        SceneQuality.LOW, SceneQuality.STATIC -> SceneQuality.STATIC
    }

    private fun upgrade(q: SceneQuality): SceneQuality = when (q) {
        SceneQuality.STATIC, SceneQuality.LOW -> SceneQuality.MEDIUM
        SceneQuality.MEDIUM -> SceneQuality.HIGH
        SceneQuality.HIGH -> SceneQuality.HIGH
    }

    companion object {
        fun forContext(context: Context): SceneQualitySelector {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            return SceneQualitySelector(am?.isLowRamDevice == true, Build.VERSION.SDK_INT)
        }

        fun select(context: Context): SceneQuality = forContext(context).initialQuality()
    }
}

/** 统一 Compose 宿主：按质量档位选择渲染器，高档位可切换 Filament 原型（不满足条件回退 AGSL）。 */
@Composable
fun SceneHost(
    state: SceneState,
    quality: SceneQuality,
    modifier: Modifier = Modifier,
    preferFilament: Boolean = false,
) {
    val renderer = remember(quality, preferFilament) {
        if (preferFilament && quality == SceneQuality.HIGH && FilamentSceneRenderer.available) {
            FilamentSceneRenderer
        } else {
            AgslSceneRenderer
        }
    }
    renderer.Render(state, modifier)
}
