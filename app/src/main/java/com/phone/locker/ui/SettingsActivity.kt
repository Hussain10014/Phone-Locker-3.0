package com.phone.locker.ui

import android.content.Context
import android.os.Bundle
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.phone.locker.PhoneLockerApp
import com.phone.locker.R

/**
 * Settings page for preferences like Strict Mode and Light/Dark/System theme.
 */
class SettingsActivity : AppCompatActivity() {

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val strictToggle = findViewById<Switch>(R.id.toggleStrict)
        val themeText = findViewById<TextView>(R.id.themeText)

        strictToggle.isChecked = prefs.getBoolean("strict_mode", false)
        strictToggle.setOnCheckedChangeListener { _, isChecked ->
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
    }

    private fun getThemeLabel(themeIndex: Int): String {
        return when (themeIndex) {
            PhoneLockerApp.THEME_LIGHT -> "Light mode (tap to change)"
            PhoneLockerApp.THEME_DARK -> "Dark mode (tap to change)"
            else -> "System default (tap to change)"
        }
    }
}
