package com.xinghou.weather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.xinghou.core.domain.widget.WeatherWidgetLayout
import com.xinghou.core.domain.widget.WeatherWidgetLayoutPolicy
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.weather.MainActivity
import com.xinghou.weather.R
import com.xinghou.weather.XinghouApplication
import com.xinghou.weather.reminder.AlertReminderNotifications
import kotlinx.coroutines.flow.first

/** 桌面小组件刷新：优先使用缓存内容，过期或缺失时用离线引擎重算并回写缓存。 */
object WeatherWidgetUpdater {
    private const val FRESH_WINDOW_MILLIS = 5L * 60L * 1000L

    suspend fun updateAll(context: Context, appWidgetIds: IntArray? = null) {
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        val ids = appWidgetIds?.takeIf { it.isNotEmpty() }
            ?: manager.getAppWidgetIds(ComponentName(appContext, WeatherWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val snapshot = loadSnapshot(appContext) ?: return
        ids.forEach { widgetId ->
            val options = manager.getAppWidgetOptions(widgetId)
            val widthDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).toFloat()
            val spec = WeatherWidgetLayoutPolicy.resolve(widthDp)
            manager.updateAppWidget(widgetId, buildRemoteViews(appContext, snapshot, spec.layout, spec.showDetailLine))
        }
    }

    suspend fun loadSnapshot(context: Context): WidgetSnapshot? {
        val store = WidgetSnapshotStore(context)
        val cached = store.load()
        val now = System.currentTimeMillis()
        if (cached != null && now - cached.savedAtMillis in 0 until FRESH_WINDOW_MILLIS) {
            return cached
        }
        val fresh = computeFresh(context, store, now)
        return fresh ?: cached
    }

    private suspend fun computeFresh(
        context: Context,
        store: WidgetSnapshotStore,
        nowMillis: Long,
    ): WidgetSnapshot? {
        val container = (context.applicationContext as? XinghouApplication)?.container ?: return null
        val body = runCatching { container.weatherRepository.snapshotSelectedBody(nowMillis) }.getOrNull()
            ?: return null
        val unit = runCatching { container.settingsRepository.observeTemperatureUnit().first() }
            .getOrDefault(TemperatureUnit.CELSIUS)
        val snapshot = WidgetSnapshotFactory.from(body, unit, nowMillis)
        store.save(snapshot)
        return snapshot
    }

    internal fun buildRemoteViews(
        context: Context,
        snapshot: WidgetSnapshot,
        layout: WeatherWidgetLayout,
        showDetailLine: Boolean,
    ): RemoteViews {
        val content = snapshot.content
        val layoutRes = when (layout) {
            WeatherWidgetLayout.SMALL -> R.layout.widget_weather_small
            WeatherWidgetLayout.WIDE -> R.layout.widget_weather_wide
        }
        val views = RemoteViews(context.packageName, layoutRes)
        views.setTextViewText(R.id.widget_title, content.title)
        views.setTextViewText(R.id.widget_condition, content.condition)
        views.setTextViewText(R.id.widget_temperature, content.temperature)
        views.setTextViewText(R.id.widget_range, context.getString(R.string.widget_range, content.high, content.low))
        views.setViewVisibility(
            R.id.widget_detail,
            if (layout == WeatherWidgetLayout.WIDE && showDetailLine) View.VISIBLE else View.GONE,
        )
        val detail = content.alertTitle?.takeIf { it.isNotBlank() } ?: content.pillText
        views.setTextViewText(R.id.widget_detail, detail)
        views.setTextColor(R.id.widget_detail, snapshot.accentColor)
        views.setOnClickPendingIntent(R.id.widget_root, openIntent(context, content.bodyId))
        return views
    }

    private fun openIntent(context: Context, bodyId: String): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("xinghou://destination/${Uri.encode(bodyId)}")
            putExtra(AlertReminderNotifications.EXTRA_OPEN_BODY_ID, bodyId)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            WIDGET_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private const val WIDGET_REQUEST_CODE = 7301
}
