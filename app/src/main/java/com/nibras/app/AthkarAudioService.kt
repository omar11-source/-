package com.nibras.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import android.os.IBinder
import android.graphics.BitmapFactory

class AthkarAudioService : Service() {
    private var player: MediaPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                "nibras_athkar_audio",
                "تشغيل الأذكار",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, "nibras_athkar_audio")
        } else {
            Notification.Builder(this)
        }.setSmallIcon(R.mipmap.ic_launcher)
            .setLargeIcon(BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher))
            .setContentTitle("الباقيات الصالحات")
            .setContentText("تشغيل الذكر الصوتي")
            .setContentIntent(openApp)
            .setOngoing(true)
            .build()
        startForeground(3006, notification)

        player?.release()
        val createdPlayer = MediaPlayer.create(this, R.raw.baqiyat_alsalihats)
        if (createdPlayer == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        player = createdPlayer.apply {
            setOnCompletionListener {
                stopSelf()
            }
            setOnErrorListener { _, _, _ ->
                stopSelf()
                true
            }
            start()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}
