package com.xinghou.core.designsystem.component

import android.os.Build
import android.view.View
import android.view.WindowInsetsController
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView

/** 独立 Dialog 窗口（底部 Sheet）内清除浅色系统栏标记，保持深色页面浅色图标。 */
@Composable
fun DarkDialogSystemBars() {
    val view = LocalView.current
    DisposableEffect(view) {
        val apply = Runnable {
            val root = view.rootView
            val lightFlags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
                View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            @Suppress("DEPRECATION")
            root.systemUiVisibility = root.systemUiVisibility and lightFlags.inv()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                root.windowInsetsController?.setSystemBarsAppearance(
                    0,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                        WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                )
            }
        }
        view.post(apply)
        onDispose { }
    }
}
