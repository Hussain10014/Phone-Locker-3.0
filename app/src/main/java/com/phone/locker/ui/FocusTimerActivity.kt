package com.phone.locker.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.google.android.material.textfield.TextInputLayout
import com.phone.locker.R
import com.phone.locker.services.AppMonitorService

/**
 * Focus session setup & active view:
 * - Timer: single countdown; blocks selected apps until timer ends.
 * - Pomodoro: repeating Focus -> Break cycles (apps are unblocked during breaks).
 * - Stopwatch: open-ended elapsed timer until stopped manually.
 */
class FocusTimerActivity : AppCompatActivity() {

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }
    private val handler = Handler(Looper.getMainLooper())
    private var sessionStartTime = 0L
    private var endTime = 0L
    private var currentMode = "timer"
    private var isBreakPhase = false
    private var pomodoroRound = 1

    private val tickRunnable = object : Runnable {
        override fun run() {
            updateClock()
            handler.postDelayed(this, 250)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_focus_timer)

        val modeGroup = findViewById<RadioGroup>(R.id.modeGroup)
        val modeDescriptionText = findViewById<TextView>(R.id.modeDescriptionText)
        val durationLayout = findViewById<TextInputLayout>(R.id.durationLayout)
        val breakDurationLayout = findViewById<TextInputLayout>(R.id.breakDurationLayout)
        val durationInput = findViewById<EditText>(R.id.durationInput)
        val breakDurationInput = findViewById<EditText>(R.id.breakDurationInput)
        val strictSwitch = findViewById<SwitchCompat>(R.id.strictSwitch)
        val startButton = findViewById<Button>(R.id.btnStartSession)
        val endSessionButton = findViewById<Button>(R.id.btnEndSession)

        modeGroup.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.rbPomodoro -> {
                    durationLayout.visibility = View.VISIBLE
                    durationInput.isEnabled = true
                    breakDurationLayout.visibility = View.VISIBLE
                    modeDescriptionText.text =
                        "Pomodoro cycles between Focus (apps blocked) and Break (apps unlocked automatically)."
                }
                R.id.rbStopwatch -> {
                    durationLayout.visibility = View.GONE
                    breakDurationLayout.visibility = View.GONE
                    modeDescriptionText.text =
                        "Stopwatch counts up with no time limit — apps stay blocked until you tap End Session."
                }
                else -> {
                    durationLayout.visibility = View.VISIBLE
                    durationInput.isEnabled = true
                    breakDurationLayout.visibility = View.GONE
                    modeDescriptionText.text =
                        "Single countdown timer — blocks selected apps until time runs out."
                }
            }
        }

        startButton.setOnClickListener {
            val mode = when (modeGroup.checkedRadioButtonId) {
                R.id.rbPomodoro -> "pomodoro"
                R.id.rbStopwatch -> "stopwatch"
                else -> "timer"
            }

            val focusMinutes = (durationInput.text.toString().toLongOrNull() ?: 25L).coerceAtLeast(1L)
            val breakMinutes = (breakDurationInput.text.toString().toLongOrNull() ?: 5L).coerceAtLeast(1L)
            val now = System.currentTimeMillis()
            val focusMs = focusMinutes * 60 * 1000L
            val end = if (mode == "stopwatch") Long.MAX_VALUE else now + focusMs
            val sessionId = now.toString()

            currentMode = mode
            sessionStartTime = now
            endTime = end
            isBreakPhase = false
            pomodoroRound = 1

            prefs.edit()
                .putString("active_session_id", sessionId)
                .putLong("session_start_$sessionId", now)
                .putLong("session_end_$sessionId", end)
                .putBoolean("session_strict_$sessionId", strictSwitch.isChecked)
                .putString("session_mode_$sessionId", mode)
                .putLong("pomodoro_focus_ms_$sessionId", focusMs)
                .putLong("pomodoro_break_ms_$sessionId", breakMinutes * 60 * 1000L)
                .putBoolean("pomodoro_is_break_$sessionId", false)
                .putInt("pomodoro_round_$sessionId", 1)
                .putBoolean("strict_mode", strictSwitch.isChecked)
                .apply()

            ContextCompat.startForegroundService(this, Intent(this, AppMonitorService::class.java))
            startSessionUI()
            startTicking()
        }

        endSessionButton.setOnClickListener {
            val sessionId = prefs.getString("active_session_id", null)
            val isStrict = if (sessionId != null) {
                prefs.getBoolean("session_strict_$sessionId", false)
            } else {
                false
            }
            if (isStrict && currentMode != "stopwatch" && !isBreakPhase && endTime > System.currentTimeMillis()) {
                Toast.makeText(this, "Strict mode is active until the timer finishes", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            endSession()
        }
    }

    override fun onResume() {
        super.onResume()
        val sessionId = prefs.getString("active_session_id", null)
        if (sessionId != null) {
            currentMode = prefs.getString("session_mode_$sessionId", "timer") ?: "timer"
            sessionStartTime = prefs.getLong("session_start_$sessionId", System.currentTimeMillis())
            endTime = prefs.getLong("session_end_$sessionId", 0L)
            isBreakPhase = prefs.getBoolean("pomodoro_is_break_$sessionId", false)
            pomodoroRound = prefs.getInt("pomodoro_round_$sessionId", 1)
            startSessionUI()
            startTicking()
        }
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tickRunnable)
    }

    private fun startTicking() {
        handler.removeCallbacks(tickRunnable)
        handler.post(tickRunnable)
    }

    private fun updateClock() {
        val clock = findViewById<TextView>(R.id.sessionClock)
        val badge = findViewById<TextView>(R.id.phaseBadgeText)
        val now = System.currentTimeMillis()

        when (currentMode) {
            "stopwatch" -> {
                badge.text = "STOPWATCH • Blocking Active"
                val elapsed = (now - sessionStartTime).coerceAtLeast(0L) / 1000
                clock.text = formatHms(elapsed)
            }
            "pomodoro" -> {
                badge.text = if (isBreakPhase) {
                    "BREAK • Round $pomodoroRound (Apps Unlocked)"
                } else {
                    "FOCUS • Round $pomodoroRound (Apps Blocked)"
                }
                val remaining = (endTime - now).coerceAtLeast(0L) / 1000
                clock.text = formatHms(remaining)
                if (now >= endTime) {
                    advancePomodoroPhase()
                }
            }
            else -> {
                badge.text = "TIMER • Blocking Active"
                val remaining = (endTime - now).coerceAtLeast(0L) / 1000
                clock.text = formatHms(remaining)
                if (now >= endTime) {
                    endSession()
                }
            }
        }
    }

    private fun advancePomodoroPhase() {
        val sessionId = prefs.getString("active_session_id", null) ?: return
        val now = System.currentTimeMillis()
        val focusMs = prefs.getLong("pomodoro_focus_ms_$sessionId", 25 * 60 * 1000L)
        val breakMs = prefs.getLong("pomodoro_break_ms_$sessionId", 5 * 60 * 1000L)

        if (!isBreakPhase) {
            // Completed a focus round -> record focus time and start break
            addFocusTime(focusMs)
            isBreakPhase = true
            endTime = now + breakMs
            Toast.makeText(this, "Focus round complete! Time for a break.", Toast.LENGTH_LONG).show()
        } else {
            // Completed break -> start next focus round
            isBreakPhase = false
            pomodoroRound += 1
            endTime = now + focusMs
            Toast.makeText(this, "Break over! Starting Focus Round $pomodoroRound.", Toast.LENGTH_LONG).show()
        }

        prefs.edit()
            .putLong("session_end_$sessionId", endTime)
            .putBoolean("pomodoro_is_break_$sessionId", isBreakPhase)
            .putInt("pomodoro_round_$sessionId", pomodoroRound)
            .apply()
    }

    private fun startSessionUI() {
        findViewById<RadioGroup>(R.id.modeGroup).visibility = View.GONE
        findViewById<TextView>(R.id.modeDescriptionText).visibility = View.GONE
        findViewById<TextInputLayout>(R.id.durationLayout).visibility = View.GONE
        findViewById<TextInputLayout>(R.id.breakDurationLayout).visibility = View.GONE
        findViewById<SwitchCompat>(R.id.strictSwitch).visibility = View.GONE
        findViewById<Button>(R.id.btnStartSession).visibility = View.GONE
        findViewById<TextView>(R.id.phaseBadgeText).visibility = View.VISIBLE
        findViewById<TextView>(R.id.sessionClock).visibility = View.VISIBLE
        findViewById<Button>(R.id.btnEndSession).visibility = View.VISIBLE
    }

    private fun endSession() {
        val sessionId = prefs.getString("active_session_id", null)
        if (sessionId != null) {
            val mode = prefs.getString("session_mode_$sessionId", "timer")
            val started = prefs.getLong("session_start_$sessionId", System.currentTimeMillis())
            if (mode != "pomodoro" || !isBreakPhase) {
                val elapsedMs = (System.currentTimeMillis() - started).coerceAtLeast(0L)
                if (elapsedMs > 0L) addFocusTime(elapsedMs)
            }

            prefs.edit()
                .remove("active_session_id")
                .remove("session_end_$sessionId")
                .remove("session_start_$sessionId")
                .remove("session_strict_$sessionId")
                .remove("session_mode_$sessionId")
                .remove("pomodoro_focus_ms_$sessionId")
                .remove("pomodoro_break_ms_$sessionId")
                .remove("pomodoro_is_break_$sessionId")
                .remove("pomodoro_round_$sessionId")
                .putBoolean("strict_mode", false)
                .apply()
        }
        stopService(Intent(this, AppMonitorService::class.java))
        handler.removeCallbacks(tickRunnable)
        Toast.makeText(this, R.string.session_ended, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun addFocusTime(deltaMs: Long) {
        val prev = prefs.getLong("total_focus_time", 0L)
        prefs.edit().putLong("total_focus_time", prev + deltaMs).apply()
    }

    private fun formatHms(totalSeconds: Long): String {
        val h = totalSeconds / 3600
        val m = (totalSeconds % 3600) / 60
        val s = totalSeconds % 60
        return String.format("%02d:%02d:%02d", h, m, s)
    }
}
