package com.phone.locker

import android.content.Context
import java.util.Calendar
import java.util.Locale

/**
 * Single source of truth for the recurring Daily Schedule (e.g. 9:00 PM -> 5:00 AM).
 * Handles both overnight ranges (start > end) and same-day ranges (start < end).
 */
object ScheduleHelper {

    private const val PREFS_NAME = "phone_locker_prefs"
    const val KEY_ENABLED = "schedule_enabled"
    const val KEY_START_HOUR = "schedule_start_hour"
    const val KEY_START_MINUTE = "schedule_start_minute"
    const val KEY_END_HOUR = "schedule_end_hour"
    const val KEY_END_MINUTE = "schedule_end_minute"

    fun isEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ENABLED, false)
    }

    fun getStartHour(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_START_HOUR, 21)

    fun getStartMinute(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_START_MINUTE, 0)

    fun getEndHour(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_END_HOUR, 5)

    fun getEndMinute(context: Context): Int =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getInt(KEY_END_MINUTE, 0)

    fun isScheduleActiveNow(context: Context): Boolean {
        if (!isEnabled(context)) return false
        val cal = Calendar.getInstance()
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val startMinutes = getStartHour(context) * 60 + getStartMinute(context)
        val endMinutes = getEndHour(context) * 60 + getEndMinute(context)

        if (startMinutes == endMinutes) return false

        return if (startMinutes > endMinutes) {
            // Overnight range, e.g. 21:00 (1260) -> 05:00 (300)
            nowMinutes >= startMinutes || nowMinutes < endMinutes
        } else {
            // Same-day range, e.g. 14:00 (840) -> 18:00 (1080)
            nowMinutes >= startMinutes && nowMinutes < endMinutes
        }
    }

    fun getScheduleEndTimeMs(context: Context): Long {
        val now = Calendar.getInstance()
        val end = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, getEndHour(context))
            set(Calendar.MINUTE, getEndMinute(context))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (end.timeInMillis <= now.timeInMillis) {
            end.add(Calendar.DAY_OF_YEAR, 1)
        }
        return end.timeInMillis
    }

    fun isFocusSessionActiveNow(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val sessionId = prefs.getString("active_session_id", null) ?: return false
        val end = prefs.getLong("session_end_$sessionId", 0L)
        return end == Long.MAX_VALUE || System.currentTimeMillis() < end
    }

    fun isAnyLockActive(context: Context): Boolean {
        return isFocusSessionActiveNow(context) || isScheduleActiveNow(context)
    }

    fun formatTime(hour24: Int, minute: Int): String {
        val amPm = if (hour24 >= 12) "PM" else "AM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.getDefault(), "%d:%02d %s", hour12, minute, amPm)
    }
}
