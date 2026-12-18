package com.nibras.app

import android.app.Activity
import android.content.Intent
import android.webkit.JavascriptInterface
import androidx.core.content.FileProvider
import java.io.File

class ShareApkBridge(private val activity: Activity) {
    @JavascriptInterface
    fun shareApk(message: String) {
        activity.runOnUiThread {
            try {
                val source = File(activity.applicationInfo.publicSourceDir)
                val apkDir = File(activity.cacheDir, "shared_apk")
                if (!apkDir.exists()) apkDir.mkdirs()
                val target = File(apkDir, "نبراس.apk")
                source.copyTo(target, overwrite = true)

                val uri = FileProvider.getUriForFile(
                    activity,
                    "${activity.packageName}.fileprovider",
                    target
                )
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "application/vnd.android.package-archive"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "تطبيق نبراس")
                    putExtra(Intent.EXTRA_TEXT, message)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                activity.startActivity(Intent.createChooser(share, "شارك تطبيق نبراس"))
            } catch (_: Exception) {
                activity.startActivity(Intent(Intent.ACTION_VIEW).apply {
                    data = android.net.Uri.parse("https://github.com/omar11-source/-/releases")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
        }
    }
}
