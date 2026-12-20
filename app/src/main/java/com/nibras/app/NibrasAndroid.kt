package com.nibras.app

import android.Manifest
import android.app.AlarmManager
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.webkit.JavascriptInterface

class NibrasAndroid(private val activity: Activity) {
    @JavascriptInterface fun getVersionName(): String =
        try { activity.packageManager.getPackageInfo(activity.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }

    @JavascriptInterface fun requestNotificationPermission() {
        activity.runOnUiThread {
            if (Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 71)
            } else {
                val web = (activity as MainActivity)
                web.notifyPermissionResult(true)
            }
        }
    }

    @JavascriptInterface fun requestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT < 31) return
        val alarms = activity.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (!alarms.canScheduleExactAlarms()) activity.runOnUiThread {
            try {
                activity.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + activity.packageName)))
            } catch (_: Exception) { }
        }
    }

    @JavascriptInterface fun openExternalUrl(url: String) {
        val uri = Uri.parse(url)
        if (uri.scheme != "https" || uri.host != "github.com") return
        activity.runOnUiThread {
            try { activity.startActivity(Intent(Intent.ACTION_VIEW, uri)) } catch (_: Exception) { }
        }
    }

    @JavascriptInterface fun shareApp(message: String, url: String) {
        activity.runOnUiThread {
            val share = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message + "\n" + url)
            activity.startActivity(Intent.createChooser(share, "مشاركة نبراس"))
        }
    }
}

class NibrasBridge(private val context: Context) {
    @JavascriptInterface fun isDhikrAudioEnabled(): Boolean =
        context.getSharedPreferences("nibras_dhikr_audio", Context.MODE_PRIVATE).getBoolean("enabled", true)
    @JavascriptInterface fun setDhikrAudioEnabled(enabled: Boolean) {
        context.getSharedPreferences("nibras_dhikr_audio", Context.MODE_PRIVATE).edit().putBoolean("enabled", enabled).apply()
        if (!enabled) context.stopService(Intent(context, DhikrPlaybackService::class.java))
    }
    @JavascriptInterface fun syncSettings(json: String) {
        PrayerAlarmScheduler.update(context.applicationContext, json)
    }
}
