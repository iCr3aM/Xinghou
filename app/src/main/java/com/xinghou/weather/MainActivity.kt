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
            androidx.compose.runtime.LaunchedEffect(Unit) {
                // 两段式首屏：开屏保持到目录就绪且选中目的地天气可用（最短 480ms），再切入首页。
                kotlinx.coroutines.coroutineScope {
                    val minSplash = if (motionEnabled) {
                        launch { kotlinx.coroutines.delay(480L) }
                    } else {
                        null
                    }
                    kotlinx.coroutines.withTimeoutOrNull(2500L) {
                        container.weatherRepository.observeReady().first { it }
                        container.weatherRepository.observeSelectedBody()
                            .filterNotNull()
                            .first()
                    }
                    minSplash?.join()
                }
                navReady = true
                showSplash = false
            }
            XinghouTheme(motionEnabled = motionEnabled) {
                Box(modifier = Modifier.semantics { testTagsAsResourceId = true }) {
                    // 开屏覆盖期间不组合首页十个目的地的完整页面，消除启动期主线程阻塞。
                    if (navReady) XinghouNavHost(container = container)
                    MotionAnimatedVisibility(
                        visible = showSplash,
                        exit = fadeOut(tween(160)),
                    ) {
                        SplashScreen(motionEnabled = motionEnabled)
                    }
                }
            }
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
