package com.phone.locker.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.phone.locker.R
import com.phone.locker.ScheduleHelper
import com.phone.locker.ui.LockPopupActivity

/**
 * Foreground service that watches the foreground app using UsageStatsManager.
 * Enforces both manual focus sessions (Timer / Pomodoro / Stopwatch)
 * and the recurring Daily Schedule (e.g. 9:00 PM - 5:00 AM).
 */
class AppMonitorService : Service() {

    companion object {
        const val EXTRA_PACKAGE = "extra_package"
        const val EXTRA_SESSION_END_TIME = "extra_session_end_time"
        private const val CHANNEL_ID = "app_monitor_channel"
        private const val NOTIFICATION_ID = 1001
    }

    private lateinit var usageStatsManager: UsageStatsManager
    private lateinit var handler: Handler
    private var lastPackageName: String? = null
    private var isMonitoring = false

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        handler = Handler(Looper.getMainLooper())
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification())
        isMonitoring = true
        handler.removeCallbacks(monitorRunnable)
        handler.post(monitorRunnable)
        return START_STICKY
    }

    override fun onDestroy() {
        isMonitoring = false
        handler.removeCallbacks(monitorRunnable)
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply { description = getString(R.string.notification_channel_desc) }

        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(channel)
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.monitoring_active))
            .setSmallIcon(R.drawable.ic_monitor)
            .setOngoing(true)
            .build()
    }

    private val monitorRunnable = object : Runnable {
        override fun run() {
            if (!isMonitoring) return
            checkCurrentApp()
            handler.postDelayed(this, 1000)
        }
    }

    private fun checkCurrentApp() {
        val now = System.currentTimeMillis()
        var blockEndTime: Long? = null

        // 1. Check active manual focus session (Timer / Pomodoro / Stopwatch)
        val sessionId = prefs.getString("active_session_id", null)
        if (sessionId != null) {
            val sessionEnd = prefs.getLong("session_end_$sessionId", 0L)
            val mode = prefs.getString("session_mode_$sessionId", "timer") ?: "timer"

            if (mode == "pomodoro") {
                val isBreak = prefs.getBoolean("pomodoro_is_break_$sessionId", false)
                if (now >= sessionEnd) {
                    val focusMs = prefs.getLong("pomodoro_focus_ms_$sessionId", 25 * 60 * 1000L)
                    val breakMs = prefs.getLong("pomodoro_break_ms_$sessionId", 5 * 60 * 1000L)
                    val round = prefs.getInt("pomodoro_round_$sessionId", 1)
                    if (!isBreak) {
                        val prev = prefs.getLong("total_focus_time", 0L)
                        prefs.edit()
                            .putLong("total_focus_time", prev + focusMs)
                            .putBoolean("pomodoro_is_break_$sessionId", true)
                            .putLong("session_end_$sessionId", now + breakMs)
                            .apply()
                    } else {
                        val nextEnd = now + focusMs
                        prefs.edit()
                            .putBoolean("pomodoro_is_break_$sessionId", false)
                            .putInt("pomodoro_round_$sessionId", round + 1)
                            .putLong("session_end_$sessionId", nextEnd)
                            .apply()
                        blockEndTime = nextEnd
                    }
                } else if (!isBreak) {
                    blockEndTime = sessionEnd
                }
            } else if (now >= sessionEnd) {
                val started = prefs.getLong("session_start_$sessionId", now)
                val prev = prefs.getLong("total_focus_time", 0L)
                prefs.edit()
                    .putLong("total_focus_time", prev + (now - started).coerceAtLeast(0L))
                    .remove("active_session_id")
                    .remove("session_end_$sessionId")
                    .remove("session_start_$sessionId")
                    .remove("session_strict_$sessionId")
                    .remove("session_mode_$sessionId")
                    .apply()
            } else {
                blockEndTime = sessionEnd
            }
        }

        // 2. Also enforce recurring Daily Schedule (e.g. 9:00 PM - 5:00 AM)
        if (ScheduleHelper.isScheduleActiveNow(this)) {
            val scheduleEnd = ScheduleHelper.getScheduleEndTimeMs(this)
            blockEndTime = when (blockEndTime) {
                null -> scheduleEnd
                Long.MAX_VALUE -> Long.MAX_VALUE
                else -> maxOf(blockEndTime, scheduleEnd)
            }
        }

        // Nothing active right now
        val effectiveEnd = blockEndTime ?: return

        val start = now - 10_000
        val stats: List<UsageStats> = try {
            usageStatsManager.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY, start, now
            )
        } catch (e: Exception) {
            return
        }

        if (stats.isEmpty()) return
        val current = stats.maxByOrNull { it.lastTimeUsed }?.packageName ?: return

        if (current == packageName) {
            lastPackageName = null
            return
        }
        if (current == lastPackageName) return
        if (current.startsWith("android.")) return

        lastPackageName = current
        maybeBlock(current, effectiveEnd)
    }

    private fun maybeBlock(pkg: String, endTimeMs: Long) {
        val blocked = prefs.getStringSet("blocked_apps", emptySet()) ?: emptySet()
        if (pkg !in blocked) return

        val intent = Intent(this, LockPopupActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
            putExtra(EXTRA_PACKAGE, pkg)
            putExtra(EXTRA_SESSION_END_TIME, endTimeMs)
        }
        try {
            startActivity(intent)
        } catch (e: Exception) {
            // Ignore - the blocked app may have been closed already
        }
    }
}
