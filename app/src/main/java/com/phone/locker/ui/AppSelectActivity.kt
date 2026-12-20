package com.phone.locker.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.phone.locker.R

/**
 * Shows all installed apps with uniform icons, Select All toggle, and checkboxes.
 * Checked apps are blocked during focus sessions.
 * Changes are locked while a focus session is active.
 */
class AppSelectActivity : AppCompatActivity() {

    private data class AppEntry(
        val label: String,
        val packageName: String,
        val icon: Drawable?
    )

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }

    private lateinit var lockedBanner: TextView
    private lateinit var selectAllCheckBox: CheckBox
    private lateinit var apps: List<AppEntry>
    private lateinit var blocked: MutableSet<String>
    private var adapter: ArrayAdapter<AppEntry>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_select)

        lockedBanner = findViewById(R.id.lockedBannerText)
        selectAllCheckBox = findViewById(R.id.selectAllCheckBox)
        val selectAllRow = findViewById<LinearLayout>(R.id.selectAllRow)
        val listView = findViewById<ListView>(R.id.appList)

        apps = loadInstalledApps()
        blocked = (prefs.getStringSet("blocked_apps", emptySet()) ?: emptySet()).toMutableSet()

        adapter = object : ArrayAdapter<AppEntry>(this, 0, apps) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = convertView ?: LayoutInflater.from(context)
                    .inflate(R.layout.item_app_row, parent, false)
                val entry = getItem(position) ?: return view

                val iconView = view.findViewById<ImageView>(R.id.appIcon)
                val labelView = view.findViewById<TextView>(R.id.appLabel)
                val checkBox = view.findViewById<CheckBox>(R.id.appCheckBox)

                if (entry.icon != null) {
                    iconView.setImageDrawable(entry.icon)
                } else {
                    iconView.setImageResource(R.mipmap.ic_launcher)
                }
                labelView.text = entry.label
                checkBox.isChecked = entry.packageName in blocked
                checkBox.alpha = if (isSessionActive()) 0.45f else 1.0f
                return view
            }
        }

        listView.adapter = adapter

        selectAllRow.setOnClickListener {
            if (isSessionActive()) {
                Toast.makeText(
                    this,
                    "Focus session is active — end the session to change blocked apps.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val allSelected = apps.isNotEmpty() && apps.all { it.packageName in blocked }
            if (allSelected) {
                apps.forEach { blocked.remove(it.packageName) }
            } else {
                apps.forEach { blocked.add(it.packageName) }
            }
            prefs.edit().putStringSet("blocked_apps", blocked.toSet()).apply()
            updateSelectAllState()
            adapter?.notifyDataSetChanged()
        }

        listView.setOnItemClickListener { _, view, position, _ ->
            if (isSessionActive()) {
                Toast.makeText(
                    this,
                    "Focus session is active — end the session to change blocked apps.",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnItemClickListener
            }

            val entry = adapter?.getItem(position) ?: return@setOnItemClickListener
            val checkBox = view.findViewById<CheckBox>(R.id.appCheckBox)
            if (entry.packageName in blocked) {
                blocked.remove(entry.packageName)
                checkBox.isChecked = false
            } else {
                blocked.add(entry.packageName)
                checkBox.isChecked = true
            }
            prefs.edit().putStringSet("blocked_apps", blocked.toSet()).apply()
            updateSelectAllState()
        }

        updateLockState()
        updateSelectAllState()
    }

    override fun onResume() {
        super.onResume()
        updateLockState()
        updateSelectAllState()
        adapter?.notifyDataSetChanged()
    }

    private fun updateLockState() {
        val active = isSessionActive()
        lockedBanner.visibility = if (active) View.VISIBLE else View.GONE
        selectAllCheckBox.alpha = if (active) 0.45f else 1.0f
    }

    private fun updateSelectAllState() {
        selectAllCheckBox.isChecked = apps.isNotEmpty() && apps.all { it.packageName in blocked }
    }

    private fun isSessionActive(): Boolean {
        val sessionId = prefs.getString("active_session_id", null) ?: return false
        val end = prefs.getLong("session_end_$sessionId", 0L)
        return end == Long.MAX_VALUE || System.currentTimeMillis() < end
    }

    private fun loadInstalledApps(): List<AppEntry> {
        val pm = packageManager
        val launchIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
        }
        val launcherPackages = pm.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()

        return pm.queryIntentActivities(launchIntent, 0)
            .mapNotNull { it.activityInfo?.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != packageName && it.packageName !in launcherPackages }
            .map {
                AppEntry(
                    label = it.loadLabel(pm).toString(),
                    packageName = it.packageName,
                    icon = try { it.loadIcon(pm) } catch (e: Exception) { null }
                )
            }
            .sortedBy { it.label.lowercase() }
    }
}
