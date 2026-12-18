package com.nibras.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AdhanActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
            WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )
        setContentView(R.layout.activity_adhan)

        val prayerName = intent.getStringExtra("prayerName") ?: "الصلاة"
        findViewById<TextView>(R.id.adhanPrayerName).text = "حان وقت صلاة $prayerName"
        findViewById<TextView>(R.id.adhanTitle).text = if (prayerName == "الفجر") "أذان الفجر" else "الأذان"
        findViewById<TextView>(R.id.adhanTime).text =
            "الساعة " + SimpleDateFormat("hh:mm a", Locale("ar")).format(Date())
        findViewById<Button>(R.id.adhanStop).setOnClickListener {
            stopService(Intent(this, AdhanAudioService::class.java))
            finish()
        }
    }
}
