package com.phone.locker.ui

import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.phone.locker.R

/**
 * Screen time statistics: shows how much time was spent on each app
 * today and during blocked sessions.
 */
class StatisticsActivity : AppCompatActivity() {

    companion object {
        private const val TOP_N = 10
    }

    private lateinit var usageStatsManager: UsageStatsManager
    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_statistics)

        usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        loadStats()
    }

    private fun loadStats() {
        val endTime = System.currentTimeMillis()
        val startTime = endTime - 24 * 60 * 60 * 1000L // last 24h

        val stats: List<UsageStats> = try {
            usageStatsManager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startTime, endTime)
        } catch (e: Exception) {
            return
        }

        val todayStats = stats.filter { it.totalTimeInForeground > 1000 }
            .sortedByDescending { it.totalTimeInForeground }
            .take(TOP_N)

        val summaryText = findViewById<TextView>(R.id.statsSummary)
        val totalBlockedTime = prefs.getLong("total_blocked_time", 0L)
        val totalFocusTime = prefs.getLong("total_focus_time", 0L)

        val sb = StringBuilder()
        sb.append("Today you spent:\n\n")
        sb.append("Screen time: ${formatDuration(getTotalForegroundTime(todayStats))}\n")
        sb.append("Blocked time: ${formatDuration(totalBlockedTime)}\n")
        sb.append("Focus time: ${formatDuration(totalFocusTime)}\n\n")
        sb.append("Top apps:\n")
        todayStats.take(5).forEach { stat ->
            val label = try {
                packageManager.getApplicationInfo(stat.packageName, 0)
                    .loadLabel(packageManager).toString()
            } catch (e: Exception) {
                stat.packageName
            }
            sb.append("  • $label: ${formatDuration(stat.totalTimeInForeground)}\n")
        }

        summaryText.text = sb.toString()
    }

    private fun getTotalForegroundTime(stats: List<UsageStats>): Long {
        return stats.sumOf { it.totalTimeInForeground }
    }

    private fun formatDuration(ms: Long): String {
        if (ms <= 0) return "0s"
        val s = (ms / 1000) % 60
        val m = (ms / 1000 / 60) % 60
        val h = ms / 1000 / 60 / 60
        return when {
            h > 0 -> "${h}h ${m}m ${s}s"
            m > 0 -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }
}