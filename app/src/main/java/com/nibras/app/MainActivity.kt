package com.nibras.app

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.GeolocationPermissions
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader

class MainActivity : Activity() {
    private lateinit var web: WebView
    private var geoCallback: GeolocationPermissions.Callback? = null
    private var geoOrigin: String? = null
    private var pageReady = false
    private var waitingCode = 0
    private var pendingLocation = false
    private val setupPrefs by lazy { getSharedPreferences("nibras_first_setup", Context.MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        waitingCode = savedInstanceState?.getInt("waiting_code", 0) ?: 0
        pendingLocation = savedInstanceState?.getBoolean("pending_location", false) ?: false
        ReminderScheduler.scheduleAll(this)
        AnalyticsLogger.recordAppLaunch(this)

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
                if (hasLocation()) {
                    callback?.invoke(origin, true, false)
                } else {
                    geoCallback = callback
                    geoOrigin = origin
                    requestPermissions(locationPermissions(), 1001)
                }
            }
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                assetLoader.shouldInterceptRequest(request.url)

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                if (url.startsWith("https://appassets.androidplatform.net/assets/www/index.html")) {
                    pageReady = true
                    if (pendingLocation) refreshLocation()
                    advanceSetup()
                }
            }
        }
        web.addJavascriptInterface(NibrasBridge(this), "NibrasBridge")
        web.addJavascriptInterface(NibrasAndroid(this), "NibrasAndroid")
        setContentView(web)
        web.loadUrl("https://appassets.androidplatform.net/assets/www/index.html")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("waiting_code", waitingCode.coerceAtLeast(0))
        outState.putBoolean("pending_location", pendingLocation)
    }

    private fun stage(value: Int) {
        setupPrefs.edit().putInt("stage", value).apply()
    }

    private fun hasLocation(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun locationPermissions() = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION
    )

    private fun notificationsAllowed(): Boolean =
        Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun refreshLocation() {
        pendingLocation = !pageReady
        if (pageReady && ::web.isInitialized) {
            web.evaluateJavascript("window.nibrasRefreshLocation && window.nibrasRefreshLocation()", null)
        }
    }

    private fun advanceSetup() {
        if (!pageReady || waitingCode != 0 || isFinishing || isDestroyed) return
        while (true) {
            when (setupPrefs.getInt("stage", 0)) {
                0 -> {
                    waitingCode = -1
                    AlertDialog.Builder(this)
                        .setTitle("إعداد إشعارات نبراس")
                        .setMessage("لتلقي إشعارات الصلاة والأذكار وعرض واجهة الأذان الكاملة عند القفل، سيطلب أندرويد السماح بالإشعارات وملء الشاشة وضبط التنبيهات الدقيقة عند الحاجة. يمكنك تغييرها لاحقًا.")
                        .setPositiveButton("متابعة") { _, _ ->
                            waitingCode = 0
                            stage(1)
                            advanceSetup()
                        }
                        .setNegativeButton("لاحقًا") { _, _ ->
                            waitingCode = 0
                            stage(4)
                            advanceSetup()
                        }
                        .setOnCancelListener {
                            waitingCode = 0
                            stage(4)
                            advanceSetup()
                        }.show()
                    return
                }
                1 -> {
                    stage(2)
                    if (Build.VERSION.SDK_INT >= 33 && !notificationsAllowed()) {
                        waitingCode = 701
                        requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 701)
                        return
                    }
                    notifyPermissionResult(notificationsAllowed())
                }
                2 -> {
                    stage(3)
                    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    if (Build.VERSION.SDK_INT >= 34 && notificationsAllowed() && !manager.canUseFullScreenIntent()) {
                        if (openSetupSettings(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                Uri.parse("package:" + packageName)), 702)) return
                    }
                }
                3 -> {
                    stage(4)
                    val alarms = getSystemService(Context.ALARM_SERVICE) as AlarmManager
                    if (Build.VERSION.SDK_INT >= 31 && notificationsAllowed() && !alarms.canScheduleExactAlarms()) {
                        if (openSetupSettings(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:" + packageName)), 703)) return
                    }
                }
                4 -> {
                    if (hasLocation()) {
                        stage(6)
                        refreshLocation()
                        return
                    }
                    waitingCode = -1
                    AlertDialog.Builder(this)
                        .setTitle("تحديد الموقع")
                        .setMessage("اسمح بالموقع لتحديث مواقيت الصلاة تلقائيًا حسب مكانك الحالي.")
                        .setPositiveButton("تحديد موقعي") { _, _ ->
                            waitingCode = 0
                            stage(5)
                            advanceSetup()
                        }
                        .setNegativeButton("لاحقًا") { _, _ -> waitingCode = 0; stage(6) }
                        .setOnCancelListener { waitingCode = 0; stage(6) }
                        .show()
                    return
                }
                5 -> {
                    stage(6)
                    if (hasLocation()) {
                        refreshLocation()
                    } else {
                        waitingCode = 704
                        requestPermissions(locationPermissions(), 704)
                    }
                    return
                }
                else -> return
            }
        }
    }

    private fun openSetupSettings(intent: Intent, code: Int): Boolean {
        return try {
            waitingCode = code
            startActivityForResult(intent, code)
            true
        } catch (_: Exception) {
            waitingCode = 0
            false
        }
    }

    fun notifyPermissionResult(granted: Boolean) {
        if (::web.isInitialized) web.evaluateJavascript(
            "window.onNibrasNotificationPermission && window.onNibrasNotificationPermission($granted)", null)
    }

    override fun onResume() {
        super.onResume()
        PrayerAlarmScheduler.restore(this)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 702 || requestCode == 703) {
            waitingCode = 0
            advanceSetup()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 71) {
            notifyPermissionResult(notificationsAllowed())
            if (notificationsAllowed()) NibrasAndroid(this).requestExactAlarmPermission()
        }
        if (requestCode == 701) {
            waitingCode = 0
            notifyPermissionResult(notificationsAllowed())
            advanceSetup()
        }
        if (requestCode == 704) {
            waitingCode = 0
            if (hasLocation()) refreshLocation()
            advanceSetup()
        }
        if (requestCode == 1001) {
            geoCallback?.invoke(geoOrigin, hasLocation(), false)
            geoCallback = null
            geoOrigin = null
        }
    }

    override fun onBackPressed() {
        if (::web.isInitialized && web.canGoBack()) web.goBack() else super.onBackPressed()
    }
}
