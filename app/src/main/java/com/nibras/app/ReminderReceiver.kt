package com.nibras.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.KeyguardManager
import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.app.PendingIntent

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "نبراس"
        val body = intent.getStringExtra("body") ?: "تذكير بذكر الله"
        val id = intent.getIntExtra("id", 999)
        val playAthkar = intent.getBooleanExtra("playAthkar", false)
        val playAdhan = intent.getBooleanExtra("playAdhan", false)
        val prayerName = intent.getStringExtra("prayerName") ?: "الصلاة"
        val fajr = intent.getBooleanExtra("fajr", false)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = if (isPrayerReminder) "nibras_prayer_alerts" else "nibras_reminders"
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                channelId,
                if (isPrayerReminder) "تنبيهات الصلاة" else "تذكيرات نبراس",
                NotificationManager.IMPORTANCE_HIGH
            )
            if (isPrayerReminder) channel.setSound(null, null)
            manager.createNotificationChannel(channel)
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(context, channelId) else android.app.Notification.Builder(context)
        val screenOffOrLocked = isScreenOffOrLocked(context)
        val hasFullScreenAccess = isPrayerReminder && hasFullScreenAccess(context, manager, channelId)
        if (isPrayerReminder) {
            val prayerName = title.removePrefix("حان وقت صلاة ")
            val activityIntent = Intent(context, PrayerAlarmActivity::class.java).apply {
                putExtra("id", id)
                putExtra("prayerName", prayerName)
            }
            val activityPendingIntent = PendingIntent.getActivity(
                context,
                id,
                activityIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.setCategory(android.app.Notification.CATEGORY_ALARM)
                .setPriority(android.app.Notification.PRIORITY_MAX)
                .setContentIntent(activityPendingIntent)
            if (hasFullScreenAccess) builder.setFullScreenIntent(activityPendingIntent, true)
        }
        val notification = builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(body).setAutoCancel(true).build()
        try { manager.notify(id, notification) } catch (_: SecurityException) { }
        if (playAthkar) {
            val service = Intent(context, AthkarAudioService::class.java)
            if (Build.VERSION.SDK_INT >= 26) {
                context.startForegroundService(service)
            } else {
                context.startService(service)
            }
        }
        if (playAdhan) {
            val service = Intent(context, AdhanAudioService::class.java).apply {
                putExtra("fajr", fajr)
            }
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(service) else context.startService(service)

            val fullscreen = PendingIntent.getActivity(
                context, id, Intent(context, AdhanActivity::class.java).apply {
                    putExtra("prayerName", prayerName)
                    putExtra("fajr", fajr)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val adhanChannel = "nibras_adhan"
            if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(
                NotificationChannel(adhanChannel, "الأذان", NotificationManager.IMPORTANCE_HIGH)
            )
            val adhanBuilder = if (Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(context, adhanChannel)
            else android.app.Notification.Builder(context)
            adhanBuilder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("حان وقت صلاة $prayerName")
                .setContentText("الأذان")
                .setCategory(android.app.Notification.CATEGORY_ALARM)
                .setAutoCancel(false)
                .setFullScreenIntent(fullscreen, true)
                .setContentIntent(fullscreen)
            try { manager.notify(2000 + id, adhanBuilder.build()) } catch (_: SecurityException) { }
        }
        ReminderScheduler.scheduleAll(context)
    }

    private fun hasFullScreenAccess(context: Context, manager: NotificationManager, channelId: String): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        if (!manager.areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= 26 &&
            (manager.getNotificationChannel(channelId)?.importance
                ?: NotificationManager.IMPORTANCE_NONE) < NotificationManager.IMPORTANCE_HIGH
        ) return false
        return Build.VERSION.SDK_INT < 34 || manager.canUseFullScreenIntent()
    }

    private fun isScreenOffOrLocked(context: Context): Boolean {
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        return !power.isInteractive || keyguard.isKeyguardLocked
    }

    private companion object {
        private const val DUPLICATE_WINDOW_MS = 2_000L
        private val lastDeliveryById = mutableMapOf<Int, Long>()

        @Synchronized
        fun claimDelivery(id: Int, elapsedRealtime: Long): Boolean {
            val previous = lastDeliveryById[id]
            if (previous != null && elapsedRealtime >= previous &&
                elapsedRealtime - previous < DUPLICATE_WINDOW_MS
            ) {
                return false
            }
            lastDeliveryById[id] = elapsedRealtime
            return true
        }
    }
}
