package com.nibras.app

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject

class PrayerAlarmActivity : Activity() {
    private lateinit var web: WebView
    private var screenInjected = false
    private val reminderId by lazy { intent.getIntExtra("id", -1) }
    private val prayerName by lazy { intent.getStringExtra("prayerName") ?: "الصلاة" }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        web = WebView(this)
        web.setBackgroundColor(Color.rgb(5, 37, 32))
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.mediaPlaybackRequiresUserGesture = false
        web.addJavascriptInterface(PrayerAlarmBridge(this), "PrayerAlarmBridge")
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (screenInjected) return
                screenInjected = true
                showPrayerAlarm(view)
            }
        }
        setContentView(web)
        web.loadUrl("https://appassets.androidplatform.net/assets/www/index.html?prayerAlarm=1")
    }

    private fun showPrayerAlarm(view: WebView) {
        val quotedPrayer = JSONObject.quote(prayerName)
        val audioType = if (prayerName == "الفجر") "fajr" else "std"
        val script = """
            (function() {
              if (!window.nbAdhan) return;
              var style = document.createElement('style');
              style.textContent = '#prayerAlarmScreen{position:fixed;inset:0;z-index:2147483647;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:22px;padding:32px;box-sizing:border-box;background:linear-gradient(155deg,#062a24,#0c5848);color:#fff;text-align:center;font-family:system-ui,sans-serif}#prayerAlarmScreen .moon{font-size:64px;color:#e5c76b}#prayerAlarmScreen h1{margin:0;font-size:27px;font-weight:600}#prayerAlarmScreen .name{font-size:48px;font-weight:700;color:#e5c76b}#prayerAlarmScreen .hint{font-size:17px;opacity:.85}#prayerAlarmScreen button{margin-top:24px;padding:16px 34px;border:1px solid #e5c76b;border-radius:999px;background:#e5c76b;color:#082c25;font-size:18px;font-weight:700}';
              document.head.appendChild(style);
              var screen = document.createElement('main');
              screen.id = 'prayerAlarmScreen';
              screen.dir = 'rtl';
              screen.innerHTML = '<div class=\"moon\">☾</div><h1>حان وقت الصلاة</h1><div class=\"name\"></div><div class=\"hint\">يُشغّل الأذان الآن</div><button type=\"button\">إيقاف الأذان</button>';
              document.body.appendChild(screen);
              screen.querySelector('.name').textContent = $quotedPrayer;
              screen.querySelector('button').addEventListener('click', function() {
                window.nbAdhan.stop();
                window.PrayerAlarmBridge.dismiss();
              });
              window.nbAdhan.play('$audioType', 'أذان صلاة ' + $quotedPrayer);
            })();
        """.trimIndent()
        view.evaluateJavascript(script, null)
    }

    private fun dismissAlarm() {
        if (reminderId >= 0) {
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(reminderId)
        }
        if (::web.isInitialized) web.evaluateJavascript("window.nbAdhan && window.nbAdhan.stop()", null)
        finish()
    }

    override fun onBackPressed() {
        dismissAlarm()
    }

    override fun onDestroy() {
        if (::web.isInitialized) {
            web.stopLoading()
            web.removeJavascriptInterface("PrayerAlarmBridge")
            web.destroy()
        }
        super.onDestroy()
    }

    private class PrayerAlarmBridge(private val activity: PrayerAlarmActivity) {
        @JavascriptInterface
        fun dismiss() {
            activity.runOnUiThread { activity.dismissAlarm() }
        }
    }
}
