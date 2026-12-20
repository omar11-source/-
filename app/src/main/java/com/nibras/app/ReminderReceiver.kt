package com.nibras.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.speech.tts.TextToSpeech
import java.util.Locale

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra("title") ?: "نبراس"
        val body = intent.getStringExtra("body") ?: "تذكير بذكر الله"
        val speech = intent.getStringExtra("speech") ?: body
        val id = intent.getIntExtra("id", 999)
        if (id == 1005) { ReminderScheduler.scheduleAll(context); return }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel("nibras_reminders", "تذكيرات نبراس", NotificationManager.IMPORTANCE_HIGH))
        val builder = if (Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(context, "nibras_reminders") else android.app.Notification.Builder(context)
        val notification = builder.setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(body).setAutoCancel(true).build()
        try { manager.notify(id, notification) } catch (_: SecurityException) { }
        if (id == 1003) {
            val enabled = context.getSharedPreferences("nibras_dhikr_audio", Context.MODE_PRIVATE).getBoolean("enabled", true)
            if (enabled && !AdhanPlaybackService.active) {
                val audio = Intent(context, DhikrPlaybackService::class.java).putExtra("title", title)
                try {
                    if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(audio) else context.startService(audio)
                } catch (_: Exception) { }
            }
            ReminderScheduler.scheduleAll(context)
            return
        }
        // Text-to-speech is requested at reminder time; Android/device policies may limit background playback.
        lateinit var tts: TextToSpeech
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts.language = Locale("ar")
                tts.speak(speech, TextToSpeech.QUEUE_FLUSH, null, "nibras-$id")
            }
        }
        ReminderScheduler.scheduleAll(context)
    }
}
