package com.nibras.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import java.util.Calendar

object ReminderScheduler {
    private fun pending(context: Context, id: Int, title: String, body: String, speech: String): PendingIntent {
        val i = Intent(context, ReminderReceiver::class.java).apply {
            putExtra("title", title); putExtra("body", body); putExtra("speech", speech); putExtra("id", id)
        }
        return PendingIntent.getBroadcast(context, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    private fun setDaily(context: Context, id: Int, hour: Int, minute: Int, title: String, body: String, speech: String) {
        val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1) }
        set(context, cal.timeInMillis, 24 * 60 * 60 * 1000L, id, title, body, speech)
    }
    private fun set(context: Context, at: Long, interval: Long, id: Int, title: String, body: String, speech: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pending(context, id, title, body, speech)
        if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) else am.set(AlarmManager.RTC_WAKEUP, at, pi)
        // Repeating reminders are re-armed by the receiver after delivery to tolerate Doze.
    }
    fun scheduleAll(context: Context) {
        setDaily(context, 1001, 7, 0, "أذكار الصباح", "حان وقت أذكار الصباح", "أذكار الصباح")
        setDaily(context, 1002, 17, 0, "أذكار المساء", "حان وقت أذكار المساء", "أذكار المساء")
        // Remove the bedtime alarm introduced in the previous release.
        val oldSleep = PendingIntent.getBroadcast(context, 1005, Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        if (oldSleep != null) {
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(oldSleep)
            oldSleep.cancel()
        }
        val now = Calendar.getInstance()
        val next = Calendar.getInstance().apply { set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); val h = ((now.get(Calendar.HOUR_OF_DAY) / 3) + 1) * 3; if (h >= 24) { add(Calendar.DAY_OF_YEAR, 1); set(Calendar.HOUR_OF_DAY, h % 24) } else set(Calendar.HOUR_OF_DAY, h) }
        set(context, next.timeInMillis, 3 * 60 * 60 * 1000L, 1003, "ذكر الله", "سبحان الله، الحمد لله، أستغفر الله العظيم وأتوب إليه، اللهم صل وسلم على سيدنا محمد", "سبحان الله. الحمد لله. أستغفر الله العظيم وأتوب إليه. اللهم صل وسلم على سيدنا محمد")
        val fri = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 9); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); while (get(Calendar.DAY_OF_WEEK) != Calendar.FRIDAY || timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1) }
        set(context, fri.timeInMillis, 7 * 24 * 60 * 60 * 1000L, 1004, "تذكير الجمعة", "لا تنسَ سورة الكهف وسنن يوم الجمعة", "تذكير: قراءة سورة الكهف، والإكثار من الصلاة والسلام على النبي يوم الجمعة")
    }
    fun schedulePrayerTimes(context: Context, json: String) {
        try {
            val a = JSONArray(json)
            // Existing page returns [date, fajr, sunrise, dhuhr, asr, maghrib, isha].
            val names = listOf("الفجر", "الظهر", "العصر", "المغرب", "العشاء")
            val indexes = listOf(1, 3, 4, 5, 6)
            val now = Calendar.getInstance()
            for (i in indexes.indices) {
                val raw = a.optString(indexes[i]); val parts = raw.split(":"); if (parts.size != 2) continue
                val c = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, parts[0].toInt()); set(Calendar.MINUTE, parts[1].toInt()); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                if (c.timeInMillis <= now.timeInMillis) continue
                set(context, c.timeInMillis, 0, 2000 + i, "حان وقت صلاة ${names[i]}", "حان الآن وقت صلاة ${names[i]}", "حان الآن وقت صلاة ${names[i]}")
            }
        } catch (_: Exception) { }
    }
}
