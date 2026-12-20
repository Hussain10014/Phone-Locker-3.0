package com.phone.locker.ui

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.phone.locker.R
import java.util.Calendar

/**
 * Screen time dashboard matched closely to Android Digital Wellbeing:
 * queries exact UsageEvents from local midnight (00:00) to now,
 * tracks per-activity state so multi-activity apps are not dropped,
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

        findViewById<TextView>(R.id.totalScreenTimeText).text = formatDuration(totalScreenTimeMs)
        findViewById<TextView>(R.id.focusTimeValueText).text = formatDuration(totalFocusTime)
        findViewById<TextView>(R.id.blockedTimeValueText).text = formatDuration(totalBlockedTime)

        val container = findViewById<LinearLayout>(R.id.topAppsContainer)
        val emptyText = findViewById<TextView>(R.id.emptyStatsText)
        container.removeAllViews()

        if (sortedApps.isEmpty()) {
            emptyText.visibility = View.VISIBLE
            return
        }

        emptyText.visibility = View.GONE
        val maxDuration = sortedApps.first().value.coerceAtLeast(1L)
        val inflater = LayoutInflater.from(this)

        sortedApps.forEach { (pkg, durationMs) ->
            val row = inflater.inflate(R.layout.item_stat_app_row, container, false)
            val iconView = row.findViewById<ImageView>(R.id.statAppIcon)
            val nameView = row.findViewById<TextView>(R.id.statAppName)
            val durationView = row.findViewById<TextView>(R.id.statAppDuration)
            val progressBar = row.findViewById<ProgressBar>(R.id.statAppBar)

            val label = try {
                packageManager.getApplicationInfo(pkg, 0)
                    .loadLabel(packageManager).toString()
            } catch (e: Exception) {
                pkg
            }

            try {
                iconView.setImageDrawable(packageManager.getApplicationIcon(pkg))
            } catch (e: Exception) {
                iconView.setImageResource(R.mipmap.ic_launcher)
            }

            nameView.text = label
            durationView.text = formatDuration(durationMs)
            progressBar.progress = ((durationMs.toDouble() / maxDuration.toDouble()) * 100.0)
                .toInt().coerceIn(2, 100)

            container.addView(row)
        }
    }

    private fun queryExactTodayUsage(
        startTime: Long,
        endTime: Long,
        excludedPackages: Set<String>
    ): Map<String, Long> {
        val totals = mutableMapOf<String, Long>()
        val openActivities = mutableMapOf<String, MutableSet<String>>()
        val pkgSessionStart = mutableMapOf<String, Long>()

        val events = try {
            usageStatsManager.queryEvents(startTime, endTime)
        } catch (e: Exception) {
            return emptyMap()
        }

        fun closePackageSession(pkg: String, ts: Long) {
            val start = pkgSessionStart.remove(pkg) ?: return
            if (ts > start && pkg !in excludedPackages) {
                totals[pkg] = (totals[pkg] ?: 0L) + (ts - start)
            }
        }

        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val cls = event.className ?: ""
            val ts = event.timeStamp

            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    val set = openActivities.getOrPut(pkg) { mutableSetOf() }
                    val wasClosed = set.isEmpty()
                    set.add(cls)
                    if (wasClosed) {
                        pkgSessionStart[pkg] = ts
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    val set = openActivities[pkg]
                    if (set != null) {
                        set.remove(cls)
                        if (set.isEmpty()) {
                            closePackageSession(pkg, ts)
                            openActivities.remove(pkg)
                        }
                    } else if (pkgSessionStart.containsKey(pkg)) {
                        closePackageSession(pkg, ts)
                    }
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN -> {
                    pkgSessionStart.keys.toList().forEach { openPkg ->
                        closePackageSession(openPkg, ts)
                    }
                    openActivities.clear()
                }
            }
        }

        pkgSessionStart.keys.toList().forEach { openPkg ->
            closePackageSession(openPkg, endTime)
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
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val launchers = packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        launchers.forEach { info ->
            info.activityInfo?.packageName?.let { excluded.add(it) }
        }
        return excluded
    }

    private fun formatDuration(ms: Long): String {
        if (ms <= 0) return "0m"
        val totalSeconds = ms / 1000
        val s = totalSeconds % 60
        val m = (totalSeconds / 60) % 60
        val h = totalSeconds / 3600
        return when {
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }
}
