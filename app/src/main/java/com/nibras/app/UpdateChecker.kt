package com.nibras.app

import android.app.AlertDialog
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

object UpdateChecker {
    private const val REPOSITORY = "omar11-source/-"
    private const val PREFS = "nibras_updates"
    private const val IGNORED_TAG = "ignored_tag"

    data class Release(
        val tag: String,
        val name: String,
        val notes: String,
        val downloadUrl: String,
        val releaseUrl: String
    )

    fun check(context: Context) {
        thread(name = "nibras-update-check", isDaemon = true) {
            var connection: HttpURLConnection? = null
            try {
                val url = URL("https://api.github.com/repos/$REPOSITORY/releases/latest")
                connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 10000
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
                if (connection.responseCode != 200) return@thread

                val response = connection.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(response)
                val tag = json.optString("tag_name").trim()
                val releaseUrl = json.optString("html_url")
                val releaseName = json.optString("name").ifBlank { "إصدار $tag" }
                val notes = json.optString("body").trim()

                val assets = json.optJSONArray("assets")
                var downloadUrl = releaseUrl
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name").lowercase()
                        if (name.endsWith(".apk")) {
                            downloadUrl = asset.optString("browser_download_url").ifBlank { releaseUrl }
                            break
                        }
                    }
                }

                val release = Release(tag, releaseName, notes, downloadUrl, releaseUrl)
                val appContext = context.applicationContext
                if (isNewer(appContext, tag)) {
                    val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    if (prefs.getString(IGNORED_TAG, "") == tag) return@thread
                    showUpdateNotification(appContext, release)
                    (context as? android.app.Activity)?.runOnUiThread {
                        showUpdateDialog(context, release)
                    }
                }
            } catch (_: Exception) {
            } finally {
                connection?.disconnect()
            }
        }
    }

    fun schedule(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pending = PendingIntent.getBroadcast(
                context,
                4001,
                Intent(context, UpdateCheckReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                alarmManager.setInexactRepeating(
                    AlarmManager.RTC_WAKEUP,
                    System.currentTimeMillis() + 6 * 60 * 60 * 1000L,
                    AlarmManager.INTERVAL_DAY,
                    pending
                )
            } catch (_: Exception) { }
        }

    private fun showUpdateNotification(context: Context, release: Release) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                manager.createNotificationChannel(
                    NotificationChannel("nibras_updates", "تحديثات نبراس", NotificationManager.IMPORTANCE_HIGH)
                )
            }
            val openUpdate = PendingIntent.getActivity(
                context,
                4002,
                Intent(Intent.ACTION_VIEW, Uri.parse(release.downloadUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = if (android.os.Build.VERSION.SDK_INT >= 26) {
                android.app.Notification.Builder(context, "nibras_updates")
            } else {
                android.app.Notification.Builder(context)
            }.setSmallIcon(R.mipmap.ic_launcher)
            .setLargeIcon(BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher))
                .setContentTitle("تحديث نبراس متوفر")
                .setContentText("${release.tag} — اضغط لتنزيل التحديث")
                .setContentIntent(openUpdate)
                .setAutoCancel(true)
                .build()
            try { manager.notify(4003, notification) } catch (_: SecurityException) { }
        }

    private fun isNewer(context: Context, latestTag: String): Boolean {
        val currentVersion = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""
        } catch (_: Exception) {
            ""
        }

        val latest = versionNumbers(latestTag)
        val current = versionNumbers(currentVersion)
        val length = maxOf(latest.size, current.size)

        for (i in 0 until length) {
            val latestPart = latest.getOrElse(i) { 0 }
            val currentPart = current.getOrElse(i) { 0 }
            if (latestPart != currentPart) return latestPart > currentPart
        }
        if (latest.isNotEmpty() && current.isNotEmpty()) return false

        val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        val latestCode = latestTag.replace(Regex("[^0-9]"), "").toIntOrNull()
        return latestCode != null && latestCode > packageInfo.longVersionCode
    }

    private fun versionNumbers(value: String): List<Int> {
        val dotted = Regex("""(\d+(?:\.\d+)*)""").find(value)?.groupValues?.get(1)
        if (dotted != null) return dotted.split(".").mapNotNull { it.toIntOrNull() }

        val trailing = Regex("""(\d+)$""").find(value)?.groupValues?.get(1)?.toIntOrNull()
        return if (trailing != null) listOf(trailing) else emptyList()
    }

    private fun showUpdateDialog(context: Context, release: Release) {
        val message = buildString {
            append("يتوفر إصدار جديد: ")
            append(release.tag)
            if (release.notes.isNotBlank()) {
                append("\n\n")
                append(release.notes.take(500))
            }
        }

        AlertDialog.Builder(context)
            .setTitle("تحديث نبراس متوفر")
            .setMessage(message)
            .setCancelable(false)
            .setPositiveButton("تحديث الآن") { _, _ ->
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.downloadUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
            .setNegativeButton("لاحقًا") { _, _ ->
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(IGNORED_TAG, release.tag)
                    .apply()
            }
            .show()
    }
}
