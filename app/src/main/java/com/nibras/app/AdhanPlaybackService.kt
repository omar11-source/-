package com.nibras.app

import android.app.Notification
import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder

class AdhanPlaybackService : Service() {
    companion object {
        @Volatile var active = false
        @Volatile var muted = false
        @Volatile var prayerName = ""
        @Volatile var startedAt = 0L
        @Volatile var playbackStartedAt = 0L
        @Volatile var durationMs = 0
    }

    private var player: MediaPlayer? = null
    private var volume = 0.8f
    private fun appIsVisible(): Boolean {
        val state = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(state)
        return state.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND ||
            state.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
    }
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "STOP" -> { stopSelf(); return START_NOT_STICKY }
            "MUTE" -> {
                muted = !muted
                val level = if (muted) 0f else volume
                player?.setVolume(level, level)
                return START_NOT_STICKY
            }
        }
        val name = intent?.getStringExtra("name") ?: "الصلاة"
        prayerName = name
        startedAt = intent?.getLongExtra("at", System.currentTimeMillis()) ?: System.currentTimeMillis()
        volume = (intent?.getFloatExtra("volume", 0.8f) ?: 0.8f).coerceIn(0f, 1f)
        muted = false
        stopService(Intent(this, DhikrPlaybackService::class.java))
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(
                "nibras_adhan_screen", "الأذان", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
            })
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "nibras_adhan_screen") else Notification.Builder(this)
        val open = PendingIntent.getActivity(this, 3, Intent(this, AdhanScreenActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, AdhanPlaybackService::class.java).setAction("STOP"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        builder.setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("أذان " + name).setContentIntent(open).setOngoing(true)
            .setCategory(Notification.CATEGORY_ALARM)
            .setPriority(Notification.PRIORITY_MAX)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_pause, "إيقاف الأذان", stop)
        if (Build.VERSION.SDK_INT < 34 || manager.canUseFullScreenIntent()) builder.setFullScreenIntent(open, true)
        startForeground(6001, builder.build())
        player?.release()
        player = MediaPlayer.create(this, if (name == "الفجر") R.raw.adhan_fajr else R.raw.adhan_normal)
        player?.setVolume(volume, volume)
        player?.setOnCompletionListener { stopSelf() }
        player?.setOnErrorListener { _, _, _ -> stopSelf(); true }
        if (player == null) stopSelf() else {
            active = true
            playbackStartedAt = System.currentTimeMillis()
            durationMs = player?.duration ?: 0
            player?.start()
            if (appIsVisible()) {
                try {
                    startActivity(Intent(this, AdhanScreenActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
                } catch (_: Exception) { }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        active = false
        muted = false
        durationMs = 0
        player?.release()
        player = null
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else stopForeground(true)
        super.onDestroy()
    }
}
