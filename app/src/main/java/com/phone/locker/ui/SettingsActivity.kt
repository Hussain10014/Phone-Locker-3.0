package com.phone.locker.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.phone.locker.R
import com.phone.locker.services.ShortsBlockerAccessibilityService

/**
 * Settings page for preferences like themes, strict mode toggle,
 * YouTube Shorts / Instagram Reels blocking, and the optional AccessibilityService.
 */
class SettingsActivity : AppCompatActivity() {

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }

    private lateinit var accessibilityStatusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        accessibilityStatusText = findViewById(R.id.accessibilityStatusText)
        val enableAccessibilityBtn = findViewById<Button>(R.id.btnEnableAccessibility)
        val strictToggle = findViewById<Switch>(R.id.toggleStrict)
        val youtubeReelsToggle = findViewById<Switch>(R.id.toggleYouTubeShorts)
        val instagramReelsToggle = findViewById<Switch>(R.id.toggleInstagramReels)
        val themeText = findViewById<TextView>(R.id.themeText)

        enableAccessibilityBtn.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        // Load current settings
        strictToggle.isChecked = prefs.getBoolean("strict_mode", false)
        youtubeReelsToggle.isChecked = prefs.getBoolean("block_youtube_shorts", true)
        instagramReelsToggle.isChecked = prefs.getBoolean("block_instagram_reels", true)

        strictToggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("strict_mode", isChecked).apply()
        }

        youtubeReelsToggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("block_youtube_shorts", isChecked).apply()
        }

        instagramReelsToggle.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("block_instagram_reels", isChecked).apply()
        }

        themeText.setOnClickListener {
            // Cycle through themes
            val current = prefs.getInt("theme_index", 0)
            val next = (current + 1) % 3 // light, dark, oled
            prefs.edit().putInt("theme_index", next).apply()
            recreate()
        }

        updateAccessibilityStatus()
    }

    override fun onResume() {
        super.onResume()
        updateAccessibilityStatus()
    }

    private fun updateAccessibilityStatus() {
        val enabled = isShortsBlockerEnabled()
        accessibilityStatusText.text = if (enabled) {
            "Status: Enabled (Shorts & Reels blocking is active)"
        } else {
            "Status: Not enabled — enable \"Phone Locker Shorts & Reels Blocker\" to block Shorts/Reels. On Android 13+, allow restricted settings in App Info first if needed."
        }
    }

    private fun isShortsBlockerEnabled(): Boolean {
        val expected = ComponentName(this, ShortsBlockerAccessibilityService::class.java).flattenToString()
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
    }
}
