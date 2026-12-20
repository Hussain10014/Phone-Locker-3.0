package com.phone.locker.ui

import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.phone.locker.PhoneLockerApp
import com.phone.locker.R
import com.phone.locker.ScheduleHelper
import com.phone.locker.services.AppMonitorService

/**
 * Settings page for Daily Schedule Lock, Strict Mode, and Light/Dark/System theme.
 * Schedule settings and Strict Mode are locked while a daily schedule window is active.
 */
class SettingsActivity : AppCompatActivity() {

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }

    private lateinit var scheduleToggle: Switch
    private lateinit var btnStart: MaterialButton
    private lateinit var btnEnd: MaterialButton
    private lateinit var scheduleStatusText: TextView
    private lateinit var strictToggle: Switch

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        scheduleToggle = findViewById(R.id.toggleDailySchedule)
        btnStart = findViewById(R.id.btnScheduleStart)
        btnEnd = findViewById(R.id.btnScheduleEnd)
        scheduleStatusText = findViewById(R.id.scheduleStatusText)
        strictToggle = findViewById(R.id.toggleStrict)
        val themeText = findViewById<TextView>(R.id.themeText)

        scheduleToggle.setOnCheckedChangeListener { _, isChecked ->
            if (ScheduleHelper.isScheduleActiveNow(this) && !isChecked) {
                scheduleToggle.isChecked = true
                Toast.makeText(this, "Cannot disable schedule during active lock window.", Toast.LENGTH_SHORT).show()
                return@setOnCheckedChangeListener
            }
            prefs.edit().putBoolean(ScheduleHelper.KEY_ENABLED, isChecked).apply()
            if (isChecked) {
                ContextCompat.startForegroundService(this, Intent(this, AppMonitorService::class.java))
            }
            updateScheduleUI()
        }

        btnStart.setOnClickListener {
            if (ScheduleHelper.isScheduleActiveNow(this)) {
                Toast.makeText(this, "Schedule is active — times are locked until it ends.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val currentH = ScheduleHelper.getStartHour(this)
            val currentM = ScheduleHelper.getStartMinute(this)
            TimePickerDialog(this, { _, hour, minute ->
                prefs.edit()
                    .putInt(ScheduleHelper.KEY_START_HOUR, hour)
                    .putInt(ScheduleHelper.KEY_START_MINUTE, minute)
                    .apply()
                updateScheduleUI()
            }, currentH, currentM, false).show()
        }

        btnEnd.setOnClickListener {
            if (ScheduleHelper.isScheduleActiveNow(this)) {
                Toast.makeText(this, "Schedule is active — times are locked until it ends.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val currentH = ScheduleHelper.getEndHour(this)
            val currentM = ScheduleHelper.getEndMinute(this)
            TimePickerDialog(this, { _, hour, minute ->
                prefs.edit()
                    .putInt(ScheduleHelper.KEY_END_HOUR, hour)
                    .putInt(ScheduleHelper.KEY_END_MINUTE, minute)
                    .apply()
                updateScheduleUI()
            }, currentH, currentM, false).show()
        }

        strictToggle.isChecked = prefs.getBoolean("strict_mode", false)
        strictToggle.setOnCheckedChangeListener { _, isChecked ->
            if (ScheduleHelper.isAnyLockActive(this) && !isChecked) {
                strictToggle.isChecked = true
                Toast.makeText(this, "Cannot turn off Strict Mode while a lock is active.", Toast.LENGTH_SHORT).show()
                return@setOnCheckedChangeListener
            }
            prefs.edit().putBoolean("strict_mode", isChecked).apply()
        }

        val currentTheme = prefs.getInt("theme_index", PhoneLockerApp.THEME_SYSTEM)
        themeText.text = getThemeLabel(currentTheme)

        themeText.setOnClickListener {
            val current = prefs.getInt("theme_index", PhoneLockerApp.THEME_SYSTEM)
            val next = (current + 1) % 3
            prefs.edit().putInt("theme_index", next).apply()
            themeText.text = getThemeLabel(next)
            PhoneLockerApp.applyTheme(next)
        }

        updateScheduleUI()
    }

    override fun onResume() {
        super.onResume()
        updateScheduleUI()
    }

    private fun updateScheduleUI() {
        val enabled = ScheduleHelper.isEnabled(this)
        val activeNow = ScheduleHelper.isScheduleActiveNow(this)
        val startStr = ScheduleHelper.formatTime(
            ScheduleHelper.getStartHour(this),
            ScheduleHelper.getStartMinute(this)
        )
        val endStr = ScheduleHelper.formatTime(
            ScheduleHelper.getEndHour(this),
            ScheduleHelper.getEndMinute(this)
        )

        scheduleToggle.setOnCheckedChangeListener(null)
        scheduleToggle.isChecked = enabled
        scheduleToggle.isEnabled = !activeNow
        scheduleToggle.setOnCheckedChangeListener { _, isChecked ->
            if (ScheduleHelper.isScheduleActiveNow(this) && !isChecked) {
                scheduleToggle.isChecked = true
                Toast.makeText(this, "Cannot disable schedule during active lock window.", Toast.LENGTH_SHORT).show()
                return@setOnCheckedChangeListener
            }
            prefs.edit().putBoolean(ScheduleHelper.KEY_ENABLED, isChecked).apply()
            if (isChecked) {
                ContextCompat.startForegroundService(this, Intent(this, AppMonitorService::class.java))
            }
            updateScheduleUI()
        }

        btnStart.text = "From: $startStr"
        btnEnd.text = "Until: $endStr"
        btnStart.alpha = if (activeNow) 0.5f else 1.0f
        btnEnd.alpha = if (activeNow) 0.5f else 1.0f

        scheduleStatusText.text = when {
            activeNow -> "ACTIVE NOW — Locked until $endStr (editing disabled)"
            enabled -> "Scheduled daily: $startStr – $endStr"
            else -> "Off — tap the switch above to enable daily bedtime lock"
        }
    }

    private fun getThemeLabel(themeIndex: Int): String {
        return when (themeIndex) {
            PhoneLockerApp.THEME_LIGHT -> "Light mode (tap to change)"
            PhoneLockerApp.THEME_DARK -> "Dark mode (tap to change)"
            else -> "System default (tap to change)"
        }
    }
}
