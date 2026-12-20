package com.phone.locker

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

class PhoneLockerApp : Application() {

    companion object {
        const val THEME_LIGHT = 0
        const val THEME_DARK = 1
        const val THEME_SYSTEM = 2

        fun applyTheme(themeIndex: Int) {
            val mode = when (themeIndex) {
                THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
                THEME_SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                else -> AppCompatDelegate.MODE_NIGHT_NO
            }
            AppCompatDelegate.setDefaultNightMode(mode)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val prefs = getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
        applyTheme(prefs.getInt("theme_index", THEME_SYSTEM))
    }
}
