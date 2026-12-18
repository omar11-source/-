package com.nibras.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import java.util.Calendar

object ReminderScheduler {
    private fun pending(context: Context, id: Int, title: String, body: String, playAthkar: Boolean = false, playAdhan: Boolean = false, prayerName: String = "", fajr: Boolean = false): PendingIntent {
        val i = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("title", title); putExtra("body", body); putExtra("id", id)
            putExtra("playAthkar", playAthkar)
            putExtra("playAdhan", playAdhan)
            putExtra("prayerName", prayerName)
            putExtra("fajr", fajr)
        }
        return PendingIntent.getBroadcast(context, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    private fun setDaily(context: Context, id: Int, hour: Int, minute: Int, title: String, body: String, playAthkar: Boolean = false, playAdhan: Boolean = false, prayerName: String = "", fajr: Boolean = false) {
        val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1) }
        set(context, cal.timeInMillis, 24 * 60 * 60 * 1000L, id, title, body, playAthkar, playAdhan, prayerName, fajr)
    }
    private fun set(context: Context, at: Long, interval: Long, id: Int, title: String, body: String, playAthkar: Boolean = false, playAdhan: Boolean = false, prayerName: String = "", fajr: Boolean = false) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pending(context, id, title, body, playAthkar, playAdhan, prayerName, fajr)
        try {
            if (Build.VERSION.SDK_INT >= 31) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                }
            } else if (Build.VERSION.SDK_INT >= 23) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
        // Repeating reminders are re-armed by the receiver after delivery to tolerate Doze.
    }
    fun scheduleAll(context: Context) {
        setDaily(context, 1001, 7, 0, "أذكار الصباح", "حان وقت أذكار الصباح")
        setDaily(context, 1002, 17, 0, "أذكار المساء", "حان وقت أذكار المساء")
        listOf(3001 to 8, 3002 to 11, 3003 to 14, 3004 to 17, 3005 to 20, 3006 to 22).forEach { (id, hour) ->
            setDaily(context, id, hour, 0, "الباقيات الصالحات", "تشغيل ذكر صوتي", true)
        }
        val prefs = context.getSharedPreferences("nibras_prayer_config", Context.MODE_PRIVATE)
        val json = prefs.getString("times", null)
        val enabledJson = prefs.getString("enabled", null)
        if (json != null) {
            try {
                val a = JSONArray(json)
                val names = listOf("الفجر", "الظهر", "العصر", "المغرب", "العشاء")
                val indexes = listOf(1, 3, 4, 5, 6)
                val enabled = enabledJson?.let { JSONArray(it) }
                for (i in indexes.indices) {
                    if (enabled != null && i < enabled.length() && !enabled.optBoolean(i, true)) continue
                    val parts = a.optString(indexes[i]).split(":")
                    if (parts.size != 2) continue
                    setDaily(context, 2001 + i, parts[0].toInt(), parts[1].toInt(),
                        "حان وقت صلاة ${names[i]}", "حان الآن وقت الأذان", false, true, names[i], names[i] == "الفجر")
                }
            } catch (_: Exception) { }
        }
        val fri = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); while (get(Calendar.DAY_OF_WEEK) != Calendar.FRIDAY || timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1) }
        set(context, fri.timeInMillis, 7 * 24 * 60 * 60 * 1000L, 1004, "تذكير الجمعة", "لا تنسَ سورة الكهف وسنن يوم الجمعة")
    }
    fun schedulePrayerTimes(context: Context, json: String, enabledJson: String = "[]") {
        try {
            val a = JSONArray(json)
            context.getSharedPreferences("nibras_prayer_config", Context.MODE_PRIVATE).edit()
                .putString("times", json).putString("enabled", enabledJson).apply()
            scheduleAll(context)
        } catch (_: Exception) { }
    }
}
