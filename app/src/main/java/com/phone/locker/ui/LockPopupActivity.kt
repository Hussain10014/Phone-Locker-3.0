package com.phone.locker.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.phone.locker.R
import com.phone.locker.services.AppMonitorService

class LockPopupActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "blocked_package"
        const val EXTRA_SESSION_END_TIME = "session_end_time"
    }

    private lateinit var blockedPackage: String
    private lateinit var appLabel: String
    private var sessionStartTime: Long = 0L
    private var sessionEndTime: Long = 0L
    private var isStrictMode: Boolean = false

    private lateinit var titleText: TextView
    private lateinit var messageText: TextView
    private lateinit var timerText: TextView
    private lateinit var subTimerText: TextView
    private lateinit var modeBadge: TextView
    private lateinit var timerProgress: CircularProgressIndicator
    private lateinit var blockedAppIcon: ImageView
    private lateinit var unblockButton: Button

    private val handler = Handler(Looper.getMainLooper())
    private val tickRunnable = object : Runnable {
        override fun run() {
            updateCountdown()
            if (sessionEndTime != Long.MAX_VALUE && sessionEndTime > System.currentTimeMillis()) {
                handler.postDelayed(this, 500)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        blockedPackage = intent.getStringExtra(AppMonitorService.EXTRA_PACKAGE)
            ?: intent.getStringExtra(EXTRA_BLOCKED_PACKAGE)
            ?: run {
                finish()
                return
            }
        sessionEndTime = intent.getLongExtra(
            AppMonitorService.EXTRA_SESSION_END_TIME,
            intent.getLongExtra(EXTRA_SESSION_END_TIME, System.currentTimeMillis())
        )

        val prefs = getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
        val sessionId = prefs.getString("active_session_id", null)
        sessionStartTime = if (sessionId != null) {
            prefs.getLong("session_start_$sessionId", System.currentTimeMillis())
        } else {
            System.currentTimeMillis()
        }
        isStrictMode = if (sessionId != null) {
            prefs.getBoolean("session_strict_$sessionId", false)
        } else {
            prefs.getBoolean("strict_mode", false)
        }

        appLabel = try {
            packageManager.getApplicationInfo(blockedPackage, 0).loadLabel(packageManager).toString()
        } catch (e: Exception) {
            blockedPackage
        }

        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            or View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        )

        setContentView(R.layout.activity_lock_popup)
        setupViews()
    }

    private fun setupViews() {
        modeBadge = findViewById(R.id.modeBadge)
        blockedAppIcon = findViewById(R.id.blockedAppIcon)
        titleText = findViewById(R.id.titleText)
        messageText = findViewById(R.id.messageText)
        timerText = findViewById(R.id.timerText)
        subTimerText = findViewById(R.id.subTimerText)
        timerProgress = findViewById(R.id.timerProgress)
        unblockButton = findViewById(R.id.unblockButton)
        val backButton = findViewById<ImageButton>(R.id.backButton)

        modeBadge.text = if (isStrictMode) "STRICT MODE" else "FOCUS SESSION"
        titleText.text = "$appLabel is locked"

        try {
            val icon = packageManager.getApplicationIcon(blockedPackage)
            blockedAppIcon.setImageDrawable(icon)
        } catch (e: Exception) {
            blockedAppIcon.setImageResource(R.mipmap.ic_launcher)
        }

        updateCountdown()

        unblockButton.setOnClickListener {
            if (sessionEndTime > System.currentTimeMillis() || sessionEndTime == Long.MAX_VALUE) {
                goHome()
            } else {
                finish()
            }
        }

        backButton.setOnClickListener {
            if (isStrictMode && (sessionEndTime > System.currentTimeMillis() || sessionEndTime == Long.MAX_VALUE)) {
                Toast.makeText(this, "Locked in Strict Mode until session ends", Toast.LENGTH_SHORT).show()
                goHome()
            } else {
                goHome()
            }
        }
    }

    private fun updateCountdown() {
        if (sessionEndTime == Long.MAX_VALUE) {
            messageText.text = "End your stopwatch session in Phone Locker 3.0 to unlock $appLabel."
            timerText.text = "ACTIVE"
            subTimerText.text = "Open-ended session"
            timerProgress.progress = 1000
            unblockButton.text = "Back to Home"
            return
        }

        val now = System.currentTimeMillis()
        val remainingMs = sessionEndTime - now
        if (remainingMs > 0) {
            val totalSeconds = remainingMs / 1000
            val hours = totalSeconds / 3600
            val minutes = (totalSeconds % 3600) / 60
            val seconds = totalSeconds % 60

            val totalDurationMs = (sessionEndTime - sessionStartTime).coerceAtLeast(1L)
            val progress = ((remainingMs.toDouble() / totalDurationMs.toDouble()) * 1000.0)
                .toInt().coerceIn(0, 1000)
            timerProgress.progress = progress

            timerText.text = if (hours > 0) {
                String.format("%02d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format("%02d:%02d", minutes, seconds)
            }
            messageText.text = "Stay focused — $appLabel unlocks when the timer hits zero."
            subTimerText.text = if (isStrictMode) "Strict Mode active" else "You've got this"
            unblockButton.text = "Back to Home"
        } else {
            timerProgress.progress = 0
            timerText.text = "00:00"
            messageText.text = "Session complete! You can now use $appLabel."
            subTimerText.text = "Unlocked"
            unblockButton.text = "Continue to $appLabel"
        }
    }

    private fun goHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    override fun onBackPressed() {
        if (isStrictMode && (sessionEndTime > System.currentTimeMillis() || sessionEndTime == Long.MAX_VALUE)) {
            Toast.makeText(this, "Back button disabled in Strict Mode", Toast.LENGTH_SHORT).show()
            return
        }
        goHome()
    }

    override fun onResume() {
        super.onResume()
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        handler.removeCallbacks(tickRunnable)
        handler.post(tickRunnable)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tickRunnable)
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
