package com.nibras.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONObject

class PrayerAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = try { JSONObject(intent.getStringExtra("event") ?: return) } catch (_: Exception) { return }
        val name = event.optString("name")
        if (event.optBoolean("notify") && !event.optBoolean("play")) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(
                NotificationChannel("nibras_prayer", "مواقيت الصلاة", NotificationManager.IMPORTANCE_HIGH))
            val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, "nibras_prayer") else Notification.Builder(context)
            val notification = builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("نبراس الحق").setContentText("حان وقت صلاة " + name).setAutoCancel(true).build()
            try { manager.notify(4000 + name.hashCode().and(0x0fff), notification) } catch (_: SecurityException) { }
        }
        if (event.optBoolean("play")) {
            val service = Intent(context, AdhanPlaybackService::class.java)
                .putExtra("name", name).putExtra("at", event.optLong("at", System.currentTimeMillis()))
                .putExtra("volume", event.optDouble("volume", 0.8).toFloat())
            try {
                if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(service) else context.startService(service)
            } catch (_: Exception) { }
        }
    }
}
