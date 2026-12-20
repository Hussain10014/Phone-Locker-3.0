package com.phone.locker.ui

import android.Manifest
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.phone.locker.R
import com.phone.locker.ScheduleHelper
import com.phone.locker.services.AppMonitorService

/**
 * Main dashboard. Hosts every feature and handles the permissions flow.
 * The whole app needs exactly two user-grantable settings:
 *  1. Usage access (Settings.ACTION_USAGE_ACCESS_SETTINGS)
 *  2. Battery optimization exemption (keeps the monitor alive)
 * Both are normal user-grantable settings - nothing Play Protect flags.
 */
class MainActivity : AppCompatActivity() {

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // First run -> setup flow
        if (prefs.getBoolean("first_run", true)) {
            prefs.edit().putBoolean("first_run", false).apply()
            startActivity(Intent(this, SetupActivity::class.java))
        }

        // Wire up buttons
        findViewById<Button>(R.id.btnStartFocus).setOnClickListener {
            startActivity(Intent(this, FocusTimerActivity::class.java))
        }
        findViewById<Button>(R.id.btnManageApps).setOnClickListener {
            startActivity(Intent(this, AppSelectActivity::class.java))
        }
        findViewById<Button>(R.id.btnStatistics).setOnClickListener {
            startActivity(Intent(this, StatisticsActivity::class.java))
        }
        findViewById<Button>(R.id.btnStudyBrowser).setOnClickListener {
            startActivity(Intent(this, StudyBrowserActivity::class.java))
        }
        findViewById<Button>(R.id.btnGroups).setOnClickListener {
            startActivity(Intent(this, FocusGroupsActivity::class.java))
        }
        findViewById<Button>(R.id.btnSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        // Monitor switch
        val monitorSwitch = findViewById<SwitchCompat>(R.id.switchMonitor)
        monitorSwitch.isChecked = ScheduleHelper.isAnyLockActive(this) || ScheduleHelper.isEnabled(this)
        monitorSwitch.setOnCheckedChangeListener { _, isChecked ->
            if (isChecked) {
                if (!startMonitorService()) {
                    monitorSwitch.isChecked = false
                }
            } else {
                if (ScheduleHelper.isScheduleActiveNow(this)) {
                    monitorSwitch.isChecked = true
                    Toast.makeText(this, "Cannot turn off monitoring during daily schedule lock.", Toast.LENGTH_SHORT).show()
                } else {
                    stopMonitorService()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateStatusText()
    }

    private fun updateStatusText() {
        val status = findViewById<TextView>(R.id.statusText)
        val sessionId = prefs.getString("active_session_id", null)
        if (sessionId != null) {
            val end = prefs.getLong("session_end_$sessionId", 0L)
            val remaining = (end - System.currentTimeMillis()).coerceAtLeast(0L) / 1000
            val h = remaining / 3600
            val m = (remaining % 3600) / 60
            val s = remaining % 60
            status.text = getString(R.string.session_active, String.format("%02d:%02d:%02d", h, m, s))
        } else if (ScheduleHelper.isScheduleActiveNow(this)) {
            val endStr = ScheduleHelper.formatTime(
                ScheduleHelper.getEndHour(this),
                ScheduleHelper.getEndMinute(this)
            )
            status.text = "Daily schedule active — unlocks at $endStr"
            if (hasUsageAccess()) {
                ContextCompat.startForegroundService(this, Intent(this, AppMonitorService::class.java))
            }
        } else if (ScheduleHelper.isEnabled(this)) {
            val startStr = ScheduleHelper.formatTime(
                ScheduleHelper.getStartHour(this),
                ScheduleHelper.getStartMinute(this)
            )
            val endStr = ScheduleHelper.formatTime(
                ScheduleHelper.getEndHour(this),
                ScheduleHelper.getEndMinute(this)
            )
            status.text = "Daily schedule set: $startStr – $endStr"
        } else {
            status.text = getString(R.string.no_active_session)
        }
    }

    private fun startMonitorService(): Boolean {
        if (!hasUsageAccess()) {
            Toast.makeText(this, R.string.usage_access_required, Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
        }
        ContextCompat.startForegroundService(this, Intent(this, AppMonitorService::class.java))
        return true
    }

    private fun stopMonitorService() {
        stopService(Intent(this, AppMonitorService::class.java))
    }

    private fun hasUsageAccess(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val end = System.currentTimeMillis()
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, end - 1000, end)
            return !stats.isNullOrEmpty()
        }
        return false
    }
}
