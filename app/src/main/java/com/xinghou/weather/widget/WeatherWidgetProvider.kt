package com.xinghou.weather.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import com.xinghou.weather.XinghouApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 桌面小组件入口：2×2 与 4×2 共用一份缓存与离线刷新逻辑。 */
class WeatherWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            AppWidgetManager.ACTION_APPWIDGET_UPDATE,
            AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED,
            -> {
                val ids = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
                    ?: intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                        .takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
                        ?.let { intArrayOf(it) }
                val appContext = context.applicationContext
                val scope = (appContext as? XinghouApplication)?.container?.applicationScope
                    ?: CoroutineScope(SupervisorJob() + Dispatchers.Default)
                val pending = goAsync()
                scope.launch {
                    try {
                        WeatherWidgetUpdater.updateAll(appContext, ids)
                    } finally {
                        runCatching { pending.finish() }
                    }
                }
            }
            else -> super.onReceive(context, intent)
        }
    }
}
