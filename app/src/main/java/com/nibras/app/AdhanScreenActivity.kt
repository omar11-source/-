package com.nibras.app

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import org.json.JSONObject

class AdhanScreenActivity : Activity() {
    private lateinit var screen: WebView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_FULLSCREEN)
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
        screen = WebView(this)
        screen.settings.javaScriptEnabled = true
        screen.setBackgroundColor(0xff102f29.toInt())
        screen.addJavascriptInterface(Controls(), "NibrasAdhan")
        setContentView(screen)
        screen.loadUrl("file:///android_asset/www/adhan-screen.html")
    }

    inner class Controls {
        @JavascriptInterface fun state(): String = JSONObject()
            .put("active", AdhanPlaybackService.active)
            .put("name", AdhanPlaybackService.prayerName)
            .put("at", AdhanPlaybackService.startedAt)
            .put("playbackStartedAt", AdhanPlaybackService.playbackStartedAt)
            .put("durationMs", AdhanPlaybackService.durationMs)
            .put("muted", AdhanPlaybackService.muted).toString()

        @JavascriptInterface fun toggleMute() {
            runOnUiThread {
                startService(Intent(this@AdhanScreenActivity, AdhanPlaybackService::class.java).setAction("MUTE"))
            }
        }

        @JavascriptInterface fun stop() {
            runOnUiThread {
                stopService(Intent(this@AdhanScreenActivity, AdhanPlaybackService::class.java))
                finish()
            }
        }
    }

    override fun onDestroy() {
        if (::screen.isInitialized) {
            screen.removeJavascriptInterface("NibrasAdhan")
            screen.destroy()
        }
        super.onDestroy()
    }
}
