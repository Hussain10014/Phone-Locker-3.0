package com.phone.locker.ui

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.phone.locker.R
import java.util.Calendar

/**
 * Screen time statistics matched closely to Android Digital Wellbeing:
 * queries exact UsageEvents from local midnight (00:00) to now,
 * and excludes home launchers and System UI.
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
    }

    override fun onResume() {
        super.onResume()
        loadStats()
    }

    private fun loadStats() {
        val now = System.currentTimeMillis()
        val startOfDay = getStartOfTodayMs()
        val excludedPackages = getExcludedPackages()

        val usageByPackage = queryExactTodayUsage(startOfDay, now, excludedPackages)
        val sortedApps = usageByPackage.entries
            .filter { it.value >= 1000L }
            .sortedByDescending { it.value }
            .take(TOP_N)

        val totalScreenTimeMs = usageByPackage.values.sum()
        val totalBlockedTime = prefs.getLong("total_blocked_time", 0L)
        val totalFocusTime = prefs.getLong("total_focus_time", 0L)

        val sb = StringBuilder()
        sb.append("Today (since 12:00 AM):\n\n")
        sb.append("Screen time: ${formatDuration(totalScreenTimeMs)}\n")
        sb.append("Blocked time: ${formatDuration(totalBlockedTime)}\n")
        sb.append("Focus time: ${formatDuration(totalFocusTime)}\n\n")
        sb.append("Top apps:\n")
        if (sortedApps.isEmpty()) {
            sb.append("  No app usage recorded yet today.\n")
        } else {
            sortedApps.take(6).forEach { (pkg, durationMs) ->
                val label = try {
                    packageManager.getApplicationInfo(pkg, 0)
                        .loadLabel(packageManager).toString()
                } catch (e: Exception) {
                    pkg
                }
                sb.append("  • $label: ${formatDuration(durationMs)}\n")
            }
        }

        findViewById<TextView>(R.id.statsSummary).text = sb.toString()
    }

    private fun queryExactTodayUsage(
        startTime: Long,
        endTime: Long,
        excludedPackages: Set<String>
    ): Map<String, Long> {
        val totals = mutableMapOf<String, Long>()
        val activeSince = mutableMapOf<String, Long>()

        val events = try {
            usageStatsManager.queryEvents(startTime, endTime)
        } catch (e: Exception) {
            return emptyMap()
        }

        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val ts = event.timeStamp

            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    activeSince[pkg] = ts
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val start = activeSince.remove(pkg)
                    if (start != null && ts > start && pkg !in excludedPackages) {
                        totals[pkg] = (totals[pkg] ?: 0L) + (ts - start)
                    }
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN -> {
                    // Close out any active app sessions when the screen turns off / locks
                    activeSince.forEach { (openPkg, start) ->
                        if (ts > start && openPkg !in excludedPackages) {
                            totals[openPkg] = (totals[openPkg] ?: 0L) + (ts - start)
                        }
                    }
                    activeSince.clear()
                }
            }
        }

        // Count currently open app up to now
        activeSince.forEach { (openPkg, start) ->
            if (endTime > start && openPkg !in excludedPackages) {
                totals[openPkg] = (totals[openPkg] ?: 0L) + (endTime - start)
            }
        }

        return totals
    }

    private fun getStartOfTodayMs(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun getExcludedPackages(): Set<String> {
        val excluded = mutableSetOf(
            "android",
            "com.android.systemui"
        )
        // Exclude all home launchers just like Digital Wellbeing does
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launchers = packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        launchers.forEach { info ->
            info.activityInfo?.packageName?.let { excluded.add(it) }
        }
        return excluded
    }

    private fun formatDuration(ms: Long): String {
        if (ms <= 0) return "0s"
        val totalSeconds = ms / 1000
        val s = totalSeconds % 60
        val m = (totalSeconds / 60) % 60
        val h = totalSeconds / 3600
        return when {
            h > 0 -> "${h}h ${m}m ${s}s"
            m > 0 -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }
}
