package com.xinghou.weather

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.ParcelFileDescriptor
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.xinghou.core.domain.alerts.AlertReminderItem
import com.xinghou.core.domain.alerts.AlertReminderLevel
import com.xinghou.core.domain.widget.WeatherWidgetContent
import com.xinghou.core.domain.widget.WeatherWidgetLayout
import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.HazardCategory
import com.xinghou.core.model.HazardKind
import com.xinghou.core.model.WeatherAlert
import com.xinghou.weather.reminder.AlertReminderNotifications
import com.xinghou.weather.reminder.AlertReminderReceiver
import com.xinghou.weather.reminder.AlertReminderScheduler
import com.xinghou.weather.reminder.AlertReminderStore
import com.xinghou.weather.widget.WeatherWidgetUpdater
import com.xinghou.weather.widget.WidgetSnapshot
import com.xinghou.weather.widget.WidgetSnapshotStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NextBatchRuntimeTest {

    private fun setNotificationPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val command = "pm grant ${context.packageName} ${Manifest.permission.POST_NOTIFICATIONS}"
            ParcelFileDescriptor.AutoCloseInputStream(
                instrumentation.uiAutomation.executeShellCommand(command),
            ).use { it.readBytes() }
        }
    }

    @Test
    fun reminderChannelsAndLocalNotificationDispatch() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        setNotificationPermission(context)
        AlertReminderNotifications.ensureChannels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val names = AlertReminderLevel.values().map { level ->
            val channel = manager.getNotificationChannel(AlertReminderNotifications.channelId(level))
            assertNotNull("missing channel ${level.key}", channel)
            channel.name.toString()
        }
        assertEquals(listOf("蓝色提示", "黄色提示", "橙色提醒", "红色预警"), names)

        val alert = WeatherAlert(
            id = "runtime-test-alert",
            dedupeKey = "runtime-test",
            title = "高温提示",
            severity = AlertSeverity.WARN,
            updatedAtMillis = System.currentTimeMillis(),
            body = "户外活动注意补水并避开正午时段。",
            kind = HazardKind.RISK,
            category = HazardCategory.THERMAL,
        )
        val item = AlertReminderItem(
            key = "earth_everest|runtime-test-alert",
            bodyId = "earth_everest",
            displayTitle = "珠穆朗玛峰",
            alert = alert,
            level = AlertReminderLevel.ORANGE,
        )
        if (AlertReminderNotifications.canPost(context)) {
            assertTrue(AlertReminderNotifications.post(context, item))
            val active = manager.activeNotifications.firstOrNull {
                it.notification.channelId == AlertReminderNotifications.channelId(AlertReminderLevel.ORANGE)
            }
            assertNotNull("posted notification should exist", active)
            assertEquals("高温提示", active?.notification?.extras?.getCharSequence("android.title")?.toString())
            manager.cancel(item.key.hashCode())
        }

        val store = AlertReminderStore(context)
        store.saveNotifiedKeys(setOf("a|b", "c|d"))
        assertEquals(setOf("a|b", "c|d"), store.notifiedKeys())
        store.clear()
        assertTrue(store.notifiedKeys().isEmpty())
    }

    @Test
    fun reminderSchedulerRegistersAndCancelsLocalAlarm() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(context, AlertReminderReceiver::class.java)
            .setAction(AlertReminderReceiver.ACTION_CHECK)
        fun pending(): PendingIntent? = PendingIntent.getBroadcast(
            context,
            AlertReminderScheduler.REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        AlertReminderScheduler.scheduleNext(context)
        assertNotNull(pending())
        AlertReminderScheduler.cancel(context)
        assertNull(pending())
    }

    @Test
    fun widgetSnapshotStoreRoundTripAndChangeDetection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = WidgetSnapshotStore(context)
        val content = WeatherWidgetContent(
            bodyId = "earth_everest",
            title = "珠穆朗玛峰",
            condition = "晴",
            temperature = "−8°",
            high = "−2°",
            low = "−14°",
            pillText = "高海拔环境",
            alertTitle = null,
            updatedAtMillis = 100L,
        )
        val snapshot = WidgetSnapshot(content = content, accentColor = 0xFFCDE3A6.toInt(), savedAtMillis = 1000L)
        assertTrue(store.saveIfChanged(snapshot))
        val loaded = store.load()
        assertNotNull(loaded)
        assertEquals("珠穆朗玛峰", loaded?.content?.title)
        assertEquals("−8°", loaded?.content?.temperature)
        assertEquals(0xFFCDE3A6.toInt(), loaded?.accentColor)
        assertEquals(1000L, loaded?.savedAtMillis)
        assertFalse(
            "same content with new timestamp should not refresh widget",
            store.saveIfChanged(snapshot.copy(savedAtMillis = 2000L)),
        )
        assertTrue(
            "changed temperature should refresh widget",
            store.saveIfChanged(
                snapshot.copy(
                    content = content.copy(temperature = "−9°"),
                    savedAtMillis = 3000L,
                ),
            ),
        )
    }

    @Test
    fun widgetRemoteViewsInflateForSmallAndWide() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val content = WeatherWidgetContent(
            bodyId = "mars_029",
            title = "火星 耶泽罗撞击坑",
            condition = "晴 扬尘",
            temperature = "−31°",
            high = "−19°",
            low = "−73°",
            pillText = "扬尘 2 级",
            alertTitle = "高温提示",
            updatedAtMillis = System.currentTimeMillis(),
        )
        val snapshot = WidgetSnapshot(content = content, accentColor = 0xFFE3B98C.toInt(), savedAtMillis = 1L)

        val small = WeatherWidgetUpdater.buildRemoteViews(
            context, snapshot, WeatherWidgetLayout.SMALL, showDetailLine = false,
        ).apply(context, FrameLayout(context))
        assertEquals("火星 耶泽罗撞击坑", small.findViewById<TextView>(R.id.widget_title).text.toString())
        assertEquals("−31°", small.findViewById<TextView>(R.id.widget_temperature).text.toString())
        assertEquals("晴 扬尘", small.findViewById<TextView>(R.id.widget_condition).text.toString())
        assertEquals(View.GONE, small.findViewById<TextView>(R.id.widget_detail).visibility)

        val wide = WeatherWidgetUpdater.buildRemoteViews(
            context, snapshot, WeatherWidgetLayout.WIDE, showDetailLine = true,
        ).apply(context, FrameLayout(context))
        assertEquals("火星 耶泽罗撞击坑", wide.findViewById<TextView>(R.id.widget_title).text.toString())
        assertEquals("高温提示", wide.findViewById<TextView>(R.id.widget_detail).text.toString())
        assertEquals(View.VISIBLE, wide.findViewById<TextView>(R.id.widget_detail).visibility)
        assertEquals(
            context.getString(R.string.widget_range, "−19°", "−73°"),
            wide.findViewById<TextView>(R.id.widget_range).text.toString(),
        )

        val wideHidden = WeatherWidgetUpdater.buildRemoteViews(
            context, snapshot, WeatherWidgetLayout.WIDE, showDetailLine = false,
        ).apply(context, FrameLayout(context))
        assertEquals(View.GONE, wideHidden.findViewById<TextView>(R.id.widget_detail).visibility)
    }
}
