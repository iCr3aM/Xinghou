package com.xinghou.weather.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.xinghou.core.domain.alerts.AlertReminderItem
import com.xinghou.core.domain.alerts.AlertReminderLevel
import com.xinghou.weather.MainActivity
import com.xinghou.weather.R

/** 本地预警通知：按蓝、黄、橙、红分渠道，点击回到对应目的地的首页。 */
object AlertReminderNotifications {
    const val EXTRA_OPEN_BODY_ID = "xinghou.open_body_id"
    private const val CHANNEL_PREFIX = "xinghou_alerts_"

    fun channelId(level: AlertReminderLevel): String = CHANNEL_PREFIX + level.key

    fun channelName(level: AlertReminderLevel): String = when (level) {
        AlertReminderLevel.BLUE -> "蓝色提示"
        AlertReminderLevel.YELLOW -> "黄色提示"
        AlertReminderLevel.ORANGE -> "橙色提醒"
        AlertReminderLevel.RED -> "红色预警"
    }

    private fun channelDescription(level: AlertReminderLevel): String = when (level) {
        AlertReminderLevel.BLUE -> "蓝色级别的环境与天气提示"
        AlertReminderLevel.YELLOW -> "黄色级别的天气风险提示"
        AlertReminderLevel.ORANGE -> "橙色级别的高影响天气风险"
        AlertReminderLevel.RED -> "红色级别的极端天气预警"
    }

    private fun importanceFor(level: AlertReminderLevel): Int = when (level) {
        AlertReminderLevel.BLUE -> NotificationManager.IMPORTANCE_LOW
        AlertReminderLevel.YELLOW -> NotificationManager.IMPORTANCE_DEFAULT
        AlertReminderLevel.ORANGE, AlertReminderLevel.RED -> NotificationManager.IMPORTANCE_HIGH
    }

    private fun priorityFor(level: AlertReminderLevel): Int = when (level) {
        AlertReminderLevel.BLUE -> NotificationCompat.PRIORITY_LOW
        AlertReminderLevel.YELLOW -> NotificationCompat.PRIORITY_DEFAULT
        AlertReminderLevel.ORANGE, AlertReminderLevel.RED -> NotificationCompat.PRIORITY_HIGH
    }

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        AlertReminderLevel.values().forEach { level ->
            val channel = NotificationChannel(
                channelId(level),
                channelName(level),
                importanceFor(level),
            ).apply {
                description = channelDescription(level)
                setShowBadge(level != AlertReminderLevel.BLUE)
            }
            manager.createNotificationChannel(channel)
        }
    }

    /** 设备通知开关与 Android 13+ 通知权限同时满足才可发送。 */
    fun canPost(context: Context): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        if (!manager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    fun post(context: Context, item: AlertReminderItem): Boolean {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        if (!canPost(context)) return false
        ensureChannels(context)
        val notificationId = item.key.hashCode()
        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra(EXTRA_OPEN_BODY_ID, item.bodyId)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, channelId(item.level))
            .setSmallIcon(R.drawable.ic_stat_xinghou)
            .setContentTitle(item.title)
            .setContentText(item.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.text))
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(priorityFor(item.level))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        return runCatching { manager.notify(notificationId, notification) }.isSuccess
    }
}
