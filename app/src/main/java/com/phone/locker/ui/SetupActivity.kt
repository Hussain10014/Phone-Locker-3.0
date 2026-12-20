package com.phone.locker.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import com.phone.locker.R

class SetupActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)

        val btnEnableApps = findViewById<Button>(R.id.btnEnableApps)
        val btnEnableUsage = findViewById<Button>(R.id.btnEnableUsage)
        val btnContinue = findViewById<Button>(R.id.btnContinue)

        btnEnableApps.setOnClickListener {
            if (Settings.canDrawOverlays(this)) {
                android.widget.Toast.makeText(this, "Overlay permission already granted", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            }
        }

        btnEnableUsage.setOnClickListener {
            val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            startActivity(intent)
        }

        btnContinue.setOnClickListener {
            val prefs = getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
            prefs.edit()
                .putBoolean("setup_complete", true)
                .apply()
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }
    }
}
