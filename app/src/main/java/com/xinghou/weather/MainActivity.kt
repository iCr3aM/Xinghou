package com.xinghou.weather

import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import com.xinghou.core.designsystem.theme.XinghouTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        val motionEnabled = Settings.Global.getFloat(
            contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) > 0f
        setContent {
            var showSplash by remember { mutableStateOf(true) }
            XinghouTheme(motionEnabled = motionEnabled) {
                Box {
                    XinghouNavHost(container = container)
                    AnimatedVisibility(
                        visible = showSplash,
                        exit = fadeOut(tween(if (motionEnabled) 260 else 0)),
                    ) {
                        SplashScreen(
                            motionEnabled = motionEnabled,
                            onFinished = { showSplash = false },
                        )
                    }
                }
            }
        }
    }
}
