package com.nibras.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.graphics.BitmapFactory
import android.app.PendingIntent

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "نبراس"
        val body = intent.getStringExtra("body") ?: "تذكير بذكر الله"
        val id = intent.getIntExtra("id", 999)
        if (!claimDelivery(id, SystemClock.elapsedRealtime())) return
        val playAthkar = intent.getBooleanExtra("playAthkar", false)
        val playAdhan = intent.getBooleanExtra("playAdhan", false)
        val prayerName = intent.getStringExtra("prayerName") ?: "الصلاة"
        val fajr = intent.getBooleanExtra("fajr", false)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel("nibras_reminders", "تذكيرات نبراس", NotificationManager.IMPORTANCE_HIGH))
        val builder = if (Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(context, "nibras_reminders") else android.app.Notification.Builder(context)
        if (!playAdhan) {
            val notification = builder.setSmallIcon(R.mipmap.ic_launcher)
                .setLargeIcon(BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher))
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setGroup("nibras_text_reminders")
                .setCategory(android.app.Notification.CATEGORY_REMINDER)
                .build()
            try { manager.notify(id, notification) } catch (_: SecurityException) { }
        }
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
            adhanBuilder.setSmallIcon(R.mipmap.ic_launcher)
                .setLargeIcon(BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher))
                .setContentTitle("حان وقت صلاة $prayerName")
                .setContentText("الأذان")
                .setCategory(android.app.Notification.CATEGORY_ALARM)
                .setAutoCancel(false)
                .setFullScreenIntent(fullscreen, true)
                .setContentIntent(fullscreen)
            try { manager.notify(id, adhanBuilder.build()) } catch (_: SecurityException) { }
        }
        ReminderScheduler.scheduleAll(context)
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
