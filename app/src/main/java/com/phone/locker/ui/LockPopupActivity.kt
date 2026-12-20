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
import android.widget.TextView
import android.widget.Toast
import com.phone.locker.R
import com.phone.locker.services.AppMonitorService

class LockPopupActivity : Activity() {

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "blocked_package"
        const val EXTRA_SESSION_END_TIME = "session_end_time"
    }

    private lateinit var blockedPackage: String
    private lateinit var appLabel: String
    private var sessionEndTime: Long = 0

    private lateinit var messageText: TextView
    private lateinit var timerText: TextView

    private val handler = Handler(Looper.getMainLooper())
    private val tickRunnable = object : Runnable {
        override fun run() {
            updateCountdown()
            if (sessionEndTime != Long.MAX_VALUE && sessionEndTime > System.currentTimeMillis()) {
                handler.postDelayed(this, 1000)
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
        val titleText = findViewById<TextView>(R.id.titleText)
        messageText = findViewById(R.id.messageText)
        timerText = findViewById(R.id.timerText)
        val unblockButton = findViewById<Button>(R.id.unblockButton)
        val backButton = findViewById<ImageButton>(R.id.backButton)

        titleText.text = "Focus Time!"
        updateCountdown()

        unblockButton.setOnClickListener {
            if (sessionEndTime > System.currentTimeMillis()) {
                Toast.makeText(this, "Wait until session ends for Strict Mode", Toast.LENGTH_SHORT).show()
            } else {
                finish()
            }
        }

        backButton.setOnClickListener {
            goHome()
        }
    }

    private fun updateCountdown() {
        if (sessionEndTime == Long.MAX_VALUE) {
            messageText.text = "You've locked $appLabel during your focus session.\n\nEnd the session in Phone Locker to unlock it."
            timerText.text = "ACTIVE"
            return
        }

        val remainingMs = sessionEndTime - System.currentTimeMillis()
        if (remainingMs > 0) {
            val totalSeconds = remainingMs / 1000
            val hours = totalSeconds / 3600
            val minutes = (totalSeconds % 3600) / 60
            val seconds = totalSeconds % 60
            messageText.text = "You've locked $appLabel during your study session.\n\n${hours} hrs ${minutes} mins ${seconds} secs remaining until you can use it again."
            timerText.text = if (hours > 0) {
                String.format("%02d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format("%02d:%02d", minutes, seconds)
            }
        } else {
            messageText.text = "Session ended! You can now use $appLabel."
            timerText.text = "00:00"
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
        val prefs = getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
        val isStrictMode = prefs.getBoolean("strict_mode", false)

        if (isStrictMode) {
            Toast.makeText(this, "Back button disabled in Strict Mode", Toast.LENGTH_SHORT).show()
            return
        }
        super.onBackPressed()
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
