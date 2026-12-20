package com.phone.locker.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import com.phone.locker.R
import com.phone.locker.services.AppMonitorService

/**
 * Focus session setup: choose mode (Timer / Stopwatch / Pomodoro),
 * duration, strict mode, then start blocking.
 */
class FocusTimerActivity : AppCompatActivity() {

    companion object {
        private const val DEFAULT_FOCUS_MS = 25 * 60 * 1000L
    }

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }
    private val handler = Handler(Looper.getMainLooper())
    private var endTime = 0L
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
        val durationInput = findViewById<EditText>(R.id.durationInput)
        val strictSwitch = findViewById<SwitchCompat>(R.id.strictSwitch)
        val startButton = findViewById<Button>(R.id.btnStartSession)
        val endSessionButton = findViewById<Button>(R.id.btnEndSession)

        // Hide input in stopwatch mode
        modeGroup.setOnCheckedChangeListener { _, checkedId ->
            if (checkedId == R.id.rbStopwatch) {
                durationInput.isEnabled = false
            } else {
                durationInput.isEnabled = true
            }
        }

        startButton.setOnClickListener {
            val mode = when (modeGroup.checkedRadioButtonId) {
                R.id.rbPomodoro -> "pomodoro"
                R.id.rbStopwatch -> "stopwatch"
                else -> "timer"
            }

            val minutes = durationInput.text.toString().toLongOrNull() ?: 25
            val focusMs = when (mode) {
                "pomodoro" -> (minutes * 60 * 1000L).coerceAtLeast(60_000L)
                "stopwatch" -> 0L // unbounded; session ends manually
                else -> (minutes * 60 * 1000L).coerceAtLeast(60_000L)
            }

            val sessionId = System.currentTimeMillis().toString()
            val end = if (focusMs > 0) System.currentTimeMillis() + focusMs else Long.MAX_VALUE

            prefs.edit()
                .putString("active_session_id", sessionId)
                .putLong("session_start_$sessionId", System.currentTimeMillis())
                .putLong("session_end_$sessionId", end)
                .putBoolean("session_strict_$sessionId", strictSwitch.isChecked)
                .putString("session_mode_$sessionId", mode)
                .putBoolean("strict_mode", strictSwitch.isChecked)
                .apply()

            ContextCompat.startForegroundService(this, Intent(this, AppMonitorService::class.java))
            endTime = end
            startTicking()

            startSessionUI()
        }

        endSessionButton.setOnClickListener {
            val sessionId = prefs.getString("active_session_id", null)
            val isStrict = if (sessionId != null) {
                prefs.getBoolean("session_strict_$sessionId", false)
            } else {
                false
            }
            val mode = if (sessionId != null) prefs.getString("session_mode_$sessionId", "timer") else "timer"
            if (isStrict && mode != "stopwatch" && endTime > System.currentTimeMillis()) {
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
            endTime = prefs.getLong("session_end_$sessionId", 0L)
            startTicking()
            startSessionUI()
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
        if (endTime == 0L) {
            clock.text = "00:00"
            return
        }
        val remaining = (endTime - System.currentTimeMillis()).coerceAtLeast(0L) / 1000
        val h = remaining / 3600
        val m = (remaining % 3600) / 60
        val s = remaining % 60
        clock.text = String.format("%02d:%02d:%02d", h, m, s)
        if (remaining <= 0 && endTime != Long.MAX_VALUE) {
            endSession()
        }
    }

    private fun startSessionUI() {
        findViewById<RadioGroup>(R.id.modeGroup).visibility = android.view.View.GONE
        findViewById<EditText>(R.id.durationInput).visibility = android.view.View.GONE
        findViewById<SwitchCompat>(R.id.strictSwitch).visibility = android.view.View.GONE
        findViewById<Button>(R.id.btnStartSession).visibility = android.view.View.GONE
        findViewById<TextView>(R.id.sessionClock).visibility = android.view.View.VISIBLE
        findViewById<Button>(R.id.btnEndSession).visibility = android.view.View.VISIBLE
    }

    private fun endSession() {
        val sessionId = prefs.getString("active_session_id", null)
        if (sessionId != null) {
            prefs.edit()
                .remove("active_session_id")
                .remove("session_end_$sessionId")
                .remove("session_start_$sessionId")
                .remove("session_strict_$sessionId")
                .remove("session_mode_$sessionId")
                .putBoolean("strict_mode", false)
                .apply()
        }
        stopService(Intent(this, AppMonitorService::class.java))
        handler.removeCallbacks(tickRunnable)
        Toast.makeText(this, R.string.session_ended, Toast.LENGTH_SHORT).show()
        finish()
    }

    @Suppress("DEPRECATION")
    private fun toast(msg: Int) {
        android.widget.Toast.makeText(this, msg, android.widget.Toast.LENGTH_SHORT).show()
    }
}
