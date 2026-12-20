package com.nibras.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder

class DhikrPlaybackService : Service() {
    private var player: MediaPlayer? = null
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") {
            stopSelf()
            return START_NOT_STICKY
        }
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(NotificationChannel("nibras_dhikr_audio", "صوت الأذكار", NotificationManager.IMPORTANCE_LOW))
        }
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "nibras_dhikr_audio") else Notification.Builder(this)
        val stop = PendingIntent.getService(this, 2, Intent(this, DhikrPlaybackService::class.java).setAction("STOP"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        startForeground(6002, builder.setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("الباقيات الصالحات").setContentText(intent?.getStringExtra("title") ?: "تذكير بالأذكار")
            .setOngoing(true).addAction(android.R.drawable.ic_media_pause, "إيقاف الصوت", stop).build())
        player?.release()
        if (AdhanPlaybackService.active) { stopSelf(); return START_NOT_STICKY }
        player = MediaPlayer.create(this, R.raw.balqiyat)
        player?.setOnCompletionListener { stopSelf() }
        player?.setOnErrorListener { _, _, _ -> stopSelf(); true }
        if (player == null) stopSelf() else player?.start()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        player?.release()
        player = null
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE) else stopForeground(true)
        super.onDestroy()
    }
}
