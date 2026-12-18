package com.nibras.app

import android.content.Context
import android.os.Build
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.concurrent.thread

/** Minimal, privacy-conscious usage counters. No name, email, phone, location, or ad ID is collected. */
object AnalyticsLogger {
    private const val PREFS = "nibras_analytics"
    private const val INSTALL_ID = "install_id"
    private const val FIRST_OPEN_SENT = "first_open_sent"

    fun recordAppLaunch(context: Context) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var installId = prefs.getString(INSTALL_ID, null)
        if (installId.isNullOrBlank()) {
            installId = UUID.randomUUID().toString()
            prefs.edit().putString(INSTALL_ID, installId).apply()
        }
        val stableId = installId!!
        if (!prefs.getBoolean(FIRST_OPEN_SENT, false)) {
            send("first_open", stableId, appContext) {
                prefs.edit().putBoolean(FIRST_OPEN_SENT, true).apply()
            }
        }
        send("app_open", stableId, appContext, null)
    }

    private fun send(event: String, installId: String, context: Context, onSuccess: (() -> Unit)?) {
        val endpoint = AnalyticsConfig.GOOGLE_SHEETS_WEB_APP_URL
        if (!endpoint.startsWith("https://script.google.com/")) return
        val appVersion = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.2"
        } catch (_: Exception) {
            "1.2"
        }
        val payload = JSONObject().apply {
            put("event", event)
            put("install_id", installId)
            put("app_version", appVersion)
            put("platform", "Android")
            put("sdk", Build.VERSION.SDK_INT)
        }.toString()
        thread(name = "nibras-analytics", isDaemon = true) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 10000
                    readTimeout = 10000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = connection.responseCode
                if (code in 200..299) {
                    (connection.inputStream ?: connection.errorStream)?.close()
                    onSuccess?.invoke()
                }
            } catch (_: Exception) {
                // Analytics must never interrupt app startup or the user's offline experience.
            } finally {
                connection?.disconnect()
            }
        }
    }
}
