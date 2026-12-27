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
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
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
import com.xinghou.core.renderer.RendererRuntime
import com.xinghou.core.scene.warmUpSceneShaders
import com.xinghou.weather.reminder.AlertReminderNotifications
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalComposeUiApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // GLES 默认启用；调试构建可通过 `am start --ez xinghou.agsl true` 强制回退 AGSL 做 A/B，
        // `xinghou.gles false` 亦保留兼容；正式构建忽略这些开关。
        if ((applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            val forceAgsL = intent?.getBooleanExtra(RendererRuntime.EXTRA_AGSL, false) == true
            val glesExtra = if (intent?.hasExtra(RendererRuntime.EXTRA_GLES) == true) {
                intent.getBooleanExtra(RendererRuntime.EXTRA_GLES, true)
            } else true
            RendererRuntime.glesEnabled = !forceAgsL && glesExtra
            RendererRuntime.forceGles30 = intent?.getBooleanExtra(RendererRuntime.EXTRA_GLES30, false) == true
            RendererRuntime.qualityOverride = RendererRuntime.parseQuality(intent?.getStringExtra(RendererRuntime.EXTRA_QUALITY))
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
            XinghouTheme(motionEnabled = motionEnabled) {
                Box(modifier = Modifier.semantics { testTagsAsResourceId = true }) {
                    XinghouNavHost(container = container)
                    MotionAnimatedVisibility(
                        visible = showSplash,
                        exit = fadeOut(tween(260)),
                    ) {
                        SplashScreen(
                            motionEnabled = motionEnabled,
                            onFinished = { showSplash = false },
                        )
                    }
                }
            }
        }
        // 首帧完成后延迟预热四份 AGSL 源码，既不拖慢冷启动，也避免首次切到云层/太阳天体时在滑动中编译。
        Handler(Looper.getMainLooper()).postDelayed({
            kotlin.concurrent.thread(name = "scene-shader-warmup", isDaemon = true) { warmUpSceneShaders() }
        }, 1500L)
        // GLES 路径：后台线程预热 3D 噪声与 LUT，避免首个 GL 帧等待噪声生成
        if (RendererRuntime.backendFor(this).isGles) {
            kotlin.concurrent.thread(name = "gles-warmup", isDaemon = true) { RendererRuntime.warmUp() }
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
