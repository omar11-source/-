package com.nibras.app

import android.Manifest
import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.JavascriptInterface
import android.content.pm.PackageManager
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var web: WebView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ReminderScheduler.scheduleAll(this)
        AnalyticsLogger.recordAppLaunch(this)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 71)
        }
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = true
        web.settings.allowContentAccess = true
        web.webChromeClient = WebChromeClient()
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                // Read the existing page's calculated prayer times without editing its HTML source.
                view.evaluateJavascript("(function(){try{if(typeof prayerDisplay==='function' && window.NibrasBridge){var r=prayerDisplay();window.NibrasBridge.prayerTimes(JSON.stringify(r));}}catch(e){}})();", null)
            }
        }
        web.addJavascriptInterface(PrayerBridge(this), "NibrasBridge")
        setContentView(web)
        web.loadUrl("file:///android_asset/www/index.html")
    }
    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}

class PrayerBridge(private val activity: Activity) {
    @JavascriptInterface fun prayerTimes(json: String) {
        // Prayer-time calculation remains the calculation already embedded in the supplied HTML.
        ReminderScheduler.schedulePrayerTimes(activity, json)
    }
}
