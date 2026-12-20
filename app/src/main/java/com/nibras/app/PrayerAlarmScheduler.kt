package com.nibras.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

object PrayerAlarmScheduler {
    private const val PREFS = "nibras_prayer_alarms"
    private const val EVENTS = "events"
    private fun pending(context: Context, event: JSONObject, flags: Int): PendingIntent? {
        val at = event.optLong("at")
        val intent = Intent(context, PrayerAlarmReceiver::class.java).putExtra("event", event.toString())
        return PendingIntent.getBroadcast(context, (at / 60000L).toInt(), intent, flags or PendingIntent.FLAG_IMMUTABLE)
    }
    private fun cancel(context: Context, events: JSONArray) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (i in 0 until events.length()) {
            val event = events.optJSONObject(i) ?: continue
            val pi = pending(context, event, PendingIntent.FLAG_NO_CREATE) ?: continue
            manager.cancel(pi)
            pi.cancel()
        }
        // Remove prayer alarms created by older builds.
        for (id in 2000..2004) {
            val pi = PendingIntent.getBroadcast(context, id, Intent(context, ReminderReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE) ?: continue
            manager.cancel(pi)
            pi.cancel()
        }
    }
    private fun schedule(context: Context, events: JSONArray) {
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (i in 0 until events.length()) {
            val event = events.optJSONObject(i) ?: continue
            val at = event.optLong("at")
            if (at <= System.currentTimeMillis() || (!event.optBoolean("play") && !event.optBoolean("notify"))) continue
            val pi = pending(context, event, PendingIntent.FLAG_UPDATE_CURRENT) ?: continue
            try {
                if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
                    if (Build.VERSION.SDK_INT >= 23) manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                    else manager.setExact(AlarmManager.RTC_WAKEUP, at, pi)
                } else {
                    manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                }
            } catch (_: SecurityException) {
                if (Build.VERSION.SDK_INT >= 23) manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }
    }
    @Synchronized fun update(context: Context, json: String) {
        val next = try { JSONObject(json).getJSONArray(EVENTS) } catch (_: Exception) { return }
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val old = prefs.getString(EVENTS, "[]") ?: "[]"
        if (old == next.toString()) return
        val previous = try { JSONArray(old) } catch (_: Exception) { JSONArray() }
        cancel(context, previous)
        prefs.edit().putString(EVENTS, next.toString()).apply()
        schedule(context, next)
    }
    @Synchronized fun restore(context: Context) {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(EVENTS, "[]") ?: "[]"
        val events = try { JSONArray(saved) } catch (_: Exception) { JSONArray() }
        schedule(context, events)
    }
}
