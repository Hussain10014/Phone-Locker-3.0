package com.phone.locker.ui

import android.content.Context
import android.os.Bundle
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.phone.locker.R

/**
 * Settings page for preferences like themes, strict mode toggle,
 * YouTube blocks, etc.
 */
class SettingsActivity : AppCompatActivity() {

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val strictToggle = findViewById<Switch>(R.id.toggleStrict)
        val youtubeReelsToggle = findViewById<Switch>(R.id.toggleYouTubeShorts)
        val instagramReelsToggle = findViewById<Switch>(R.id.toggleInstagramReels)
        val themeText = findViewById<TextView>(R.id.themeText)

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
    }
}