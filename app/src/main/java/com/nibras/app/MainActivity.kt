package com.nibras.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.webkit.WebViewAssetLoader

class MainActivity : Activity() {
    private lateinit var web: WebView
    private var geoCallback: GeolocationPermissions.Callback? = null
    private var geoOrigin: String? = null

    override fun onStart() {
        super.onStart()
        isInForeground = true
    }

    override fun onStop() {
        isInForeground = false
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ReminderScheduler.scheduleAll(this)
        AnalyticsLogger.recordAppLaunch(this)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 71)
        }

        // يحمّل ملفات assets من عنوان https بدل file:// حتى يسمح المتصفح بتحديد الموقع
        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = true
        web.settings.allowContentAccess = true
        web.settings.setGeolocationEnabled(true)

        web.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(
                origin: String?, callback: GeolocationPermissions.Callback?
            ) {
                if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                    checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    callback?.invoke(origin, true, false)
                } else {
                    geoCallback = callback
                    geoOrigin = origin
                    requestPermissions(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        ), 1001
                    )
                }
            }
        }

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }

            override fun onPageFinished(view: WebView, url: String) {
                // Read the existing page's calculated prayer times without editing its HTML source.
                view.evaluateJavascript("(function(){try{if(typeof prayerDisplay==='function' && window.NibrasBridge){var r=prayerDisplay();window.NibrasBridge.prayerTimes(JSON.stringify(r));}}catch(e){}})();", null)
            }
        }
        web.addJavascriptInterface(PrayerBridge(this), "NibrasBridge")
        setContentView(web)
        web.loadUrl("https://appassets.androidplatform.net/assets/www/index.html")
    }

    override fun onResume() {
        super.onResume()
        promptForFullScreenAlarmAccess()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 71) {
            promptForFullScreenAlarmAccess()
        } else if (requestCode == 1001) {
            val granted = grantResults.isNotEmpty() && grantResults.any { it == PackageManager.PERMISSION_GRANTED }
            geoCallback?.invoke(geoOrigin, granted, false)
            geoCallback = null
            geoOrigin = null
        }
    }

    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }

    private fun promptForFullScreenAlarmAccess() {
        if (Build.VERSION.SDK_INT < 34) return
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val notifications = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (notifications.canUseFullScreenIntent()) return
        val preferences = getSharedPreferences("reminder_settings", MODE_PRIVATE)
        if (preferences.getBoolean("full_screen_prompt_shown", false)) return
        preferences.edit().putBoolean("full_screen_prompt_shown", true).apply()
        AlertDialog.Builder(this)
            .setTitle("تفعيل شاشة الأذان")
            .setMessage("لإظهار شاشة الأذان عند انطفاء الشاشة، اسمح لنبراس باستخدام إشعارات ملء الشاشة.")
            .setPositiveButton("فتح الإعدادات") { _, _ ->
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:$packageName")
                    )
                )
            }
            .setNegativeButton("ليس الآن", null)
            .show()
    }

    companion object {
        @Volatile
        var isInForeground = false
            private set
    }
}

class PrayerBridge(private val activity: Activity) {
    @JavascriptInterface fun prayerTimes(json: String) {
        // Prayer-time calculation remains the calculation already embedded in the supplied HTML.
        ReminderScheduler.schedulePrayerTimes(activity, json)
    }
}
