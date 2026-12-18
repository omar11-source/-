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

class AdhanAudioService : Service() {
    private var player: MediaPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.getStringExtra("action") == "STOP") {
            stopSelf()
            return START_NOT_STICKY
        }
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel("nibras_adhan_audio", "تشغيل الأذان", NotificationManager.IMPORTANCE_LOW)
            )
        }
        val openApp = PendingIntent.getActivity(
            this, 100, Intent(this, AdhanActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, "nibras_adhan_audio")
        } else {
            Notification.Builder(this)
        }.setSmallIcon(R.mipmap.ic_launcher)
            .setLargeIcon(BitmapFactory.decodeResource(resources, R.mipmap.ic_launcher))
            .setContentTitle("الأذان")
            .setContentText("جاري تشغيل الأذان")
            .setContentIntent(openApp)
            .setOngoing(true)
            .build()
        startForeground(2006, notification)

        player?.release()
        val fajr = intent?.getBooleanExtra("fajr", false) ?: false
        val createdPlayer = MediaPlayer.create(this, if (fajr) R.raw.adhan_fajr else R.raw.adhan_std)
        if (createdPlayer == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        player = createdPlayer.apply {
            setOnCompletionListener { stopSelf() }
            setOnErrorListener { _, _, _ -> stopSelf(); true }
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
