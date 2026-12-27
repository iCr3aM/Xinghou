package com.xinghou.weather.widget

import android.content.Context
import androidx.compose.ui.graphics.toArgb
import com.xinghou.core.domain.widget.WeatherWidgetContent
import com.xinghou.core.domain.widget.WeatherWidgetContentFactory
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.scene.heroPalette

/** 小组件缓存的展示内容与主题强调色，进程重建后直接从本机缓存渲染。 */
data class WidgetSnapshot(
    val content: WeatherWidgetContent,
    val accentColor: Int,
    val savedAtMillis: Long,
) {
    /** 内容签名用于判断是否需要刷新桌面卡片，忽略更新时间。 */
    fun signature(): String = listOf(
        content.bodyId, content.title, content.condition, content.temperature,
        content.high, content.low, content.pillText, content.alertTitle.orEmpty(),
        accentColor.toString(),
    ).joinToString("|")
}

object WidgetSnapshotFactory {
    fun from(body: CelestialBody, unit: TemperatureUnit, nowMillis: Long): WidgetSnapshot {
        val content = WeatherWidgetContentFactory.from(body, unit, nowMillis)
        val accent = heroPalette(body).accentStart.toArgb()
        return WidgetSnapshot(content = content, accentColor = accent, savedAtMillis = nowMillis)
    }
}

class WidgetSnapshotStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences("xinghou_widget_snapshot", Context.MODE_PRIVATE)

    fun load(): WidgetSnapshot? {
        if (!preferences.contains(KEY_BODY_ID)) return null
        val content = WeatherWidgetContent(
            bodyId = preferences.getString(KEY_BODY_ID, "").orEmpty(),
            title = preferences.getString(KEY_TITLE, "").orEmpty(),
            condition = preferences.getString(KEY_CONDITION, "").orEmpty(),
            temperature = preferences.getString(KEY_TEMPERATURE, "").orEmpty(),
            high = preferences.getString(KEY_HIGH, "").orEmpty(),
            low = preferences.getString(KEY_LOW, "").orEmpty(),
            pillText = preferences.getString(KEY_PILL, "").orEmpty(),
            alertTitle = preferences.getString(KEY_ALERT, null),
            updatedAtMillis = preferences.getLong(KEY_UPDATED_AT, 0L),
        )
        return WidgetSnapshot(
            content = content,
            accentColor = preferences.getInt(KEY_ACCENT, DEFAULT_ACCENT),
            savedAtMillis = preferences.getLong(KEY_SAVED_AT, 0L),
        )
    }

    /** 保存并返回内容是否发生变化。 */
    fun saveIfChanged(snapshot: WidgetSnapshot): Boolean {
        val old = load()
        if (old != null && old.signature() == snapshot.signature()) return false
        save(snapshot)
        return true
    }

    fun save(snapshot: WidgetSnapshot) {
        preferences.edit()
            .putString(KEY_BODY_ID, snapshot.content.bodyId)
            .putString(KEY_TITLE, snapshot.content.title)
            .putString(KEY_CONDITION, snapshot.content.condition)
            .putString(KEY_TEMPERATURE, snapshot.content.temperature)
            .putString(KEY_HIGH, snapshot.content.high)
            .putString(KEY_LOW, snapshot.content.low)
            .putString(KEY_PILL, snapshot.content.pillText)
            .putString(KEY_ALERT, snapshot.content.alertTitle)
            .putLong(KEY_UPDATED_AT, snapshot.content.updatedAtMillis)
            .putInt(KEY_ACCENT, snapshot.accentColor)
            .putLong(KEY_SAVED_AT, snapshot.savedAtMillis)
            .apply()
    }

    private companion object {
        const val KEY_BODY_ID = "body_id"
        const val KEY_TITLE = "title"
        const val KEY_CONDITION = "condition"
        const val KEY_TEMPERATURE = "temperature"
        const val KEY_HIGH = "high"
        const val KEY_LOW = "low"
        const val KEY_PILL = "pill"
        const val KEY_ALERT = "alert"
        const val KEY_UPDATED_AT = "updated_at"
        const val KEY_ACCENT = "accent"
        const val KEY_SAVED_AT = "saved_at"
        const val DEFAULT_ACCENT = 0xFFE3B98C.toInt()
    }
}
