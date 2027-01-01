package com.xinghou.weather

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.database.ContentObserver
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import com.xinghou.core.weatherscene.WeatherSceneSessionHolder
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.core.view.WindowCompat
import com.xinghou.core.designsystem.theme.MotionAnimatedVisibility
import com.xinghou.core.designsystem.theme.XinghouTheme
import com.xinghou.core.weatherscene.WeatherSceneRuntime
import com.xinghou.weather.reminder.AlertReminderNotifications
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 调试构建可通过 `am start --es xinghou.scene_tier low` 固定启动档位，或 `--ez xinghou.scene_fallback true`
        // 强制静态回退做对照；正式构建忽略这些开关。
        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            WeatherSceneRuntime.applyDebugOverride(
                tierRaw = intent?.getStringExtra(WeatherSceneRuntime.EXTRA_TIER),
                fallback = intent?.getBooleanExtra(WeatherSceneRuntime.EXTRA_FORCE_FALLBACK, false) == true,
            )
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        // 应用全部页面为深色：显式使用浅色系统图标，不依赖系统自动明暗翻转。
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        requestPeakRefreshRate()
        val container = (application as XinghouApplication).container
        handleReminderIntent(intent, container)
        setContent {
            var motionEnabled by remember { mutableStateOf(readAnimatorScale()) }
            DisposableEffect(Unit) {
                val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
                val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        motionEnabled = readAnimatorScale()
                    }
                }
                runCatching { contentResolver.registerContentObserver(uri, false, observer) }
                onDispose { runCatching { contentResolver.unregisterContentObserver(observer) } }
            }
            var showSplash by remember { mutableStateOf(true) }
            var navReady by remember { mutableStateOf(false) }
            val sceneHolder = remember { WeatherSceneSessionHolder() }
            androidx.compose.runtime.LaunchedEffect(Unit) {
                kotlinx.coroutines.coroutineScope {
                    // 数据、首页布局和着色器预热与开屏重叠。编译就绪不代表 Surface 已提交首帧。
                    val minSplash = launch { if (motionEnabled) kotlinx.coroutines.delay(480L) }
                    kotlinx.coroutines.withTimeoutOrNull(2500L) {
                        container.weatherRepository.observeReady().first { it }
                        container.weatherRepository.observeSelectedBody().filterNotNull().first()
                        navReady = true
                        kotlinx.coroutines.withTimeoutOrNull(850L) {
                            val status = sceneHolder.status
                            snapshotFlow { status.surfaceReady || status.staticReady }.first { it }
                        }
                        withFrameNanos { }
                    }
                    navReady = true
                    minSplash.join()
                }
                showSplash = false
            }
            XinghouTheme(motionEnabled = motionEnabled) {
                Box(modifier = Modifier.semantics { testTagsAsResourceId = true }) {
                    if (navReady) XinghouNavHost(container = container, sceneHolder = sceneHolder)
                    MotionAnimatedVisibility(
                        visible = showSplash,
                        exit = fadeOut(MotionTokens.Transition.splashReveal),
                    ) {
                        SplashScreen(motionEnabled = motionEnabled)
                    }
                }
            }
        }
    }

    /**
     * 高帧率适配（小米式跟随 + 封顶）：GL 场景挂 Choreographer 帧回调天然跟随显示刷新率，
     * 但系统省电策略可能把窗口切到低刷新档（60Hz）；这里把窗口请求到设备支持的最高刷新率
     * 显示模式（同分辨率），120Hz 设备即以 120fps 驱动 GL/Compose 全链路。
     * 粒子/动画均为变步长 deltaTime 补偿，帧率波动不改变运动观感。
     */
    private fun requestPeakRefreshRate() {
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) display else return
        runCatching {
            val current = display.mode
            val best = display.supportedModes
                .filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                .maxByOrNull { it.refreshRate }
                ?: return
            if (best.refreshRate > current.refreshRate + 0.5f) {
                window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
            }
        }
    }

    /** 省电模式等可能把窗口切回低刷新档，回前台时重申最高刷新率请求。 */
    override fun onResume() {
        super.onResume()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            requestPeakRefreshRate()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleReminderIntent(intent, (application as XinghouApplication).container)
    }

    /** 点击预警通知进入：切换到对应目的地首页。 */
    private fun handleReminderIntent(intent: Intent?, container: XinghouContainer) {
        val bodyId = intent?.getStringExtra(AlertReminderNotifications.EXTRA_OPEN_BODY_ID) ?: return
        intent.removeExtra(AlertReminderNotifications.EXTRA_OPEN_BODY_ID)
        container.applicationScope.launch {
            container.weatherRepository.selectBody(bodyId)
        }
    }

    private fun readAnimatorScale(): Boolean = runCatching {
        Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }.getOrDefault(true)
}
