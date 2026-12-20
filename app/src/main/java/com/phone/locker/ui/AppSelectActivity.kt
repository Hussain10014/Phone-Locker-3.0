package com.phone.locker.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CheckedTextView
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.phone.locker.R

/**
 * Shows all installed apps with checkboxes. Checked apps are blocked during
 * focus sessions. Includes the YouTube Study Mode whitelist integration.
 */
class AppSelectActivity : AppCompatActivity() {

    private data class AppEntry(
        val label: String,
        val packageName: String,
        val icon: android.graphics.drawable.Drawable?
    )

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_select)

        val listView = findViewById<ListView>(R.id.appList)
        val apps = loadInstalledApps()
        val blocked = prefs.getStringSet("blocked_apps", emptySet()) ?: emptySet()

        val adapter = object : ArrayAdapter<AppEntry>(this, 0, apps) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = convertView ?: LayoutInflater.from(context)
                    .inflate(R.layout.item_app_row, parent, false)
                val entry = getItem(position) ?: return view
                val text = view.findViewById<CheckedTextView>(R.id.appCheckText)
                text.text = entry.label
                text.setCompoundDrawablesWithIntrinsicBounds(entry.icon, null, null, null)
                text.isChecked = entry.packageName in blocked
                return view
            }
        }

        listView.adapter = adapter

        listView.setOnItemClickListener { _, view, position, _ ->
            val entry = adapter.getItem(position) ?: return@setOnItemClickListener
            val checked = view.findViewById<CheckedTextView>(R.id.appCheckText)
            val newSet = prefs.getStringSet("blocked_apps", emptySet())?.toMutableSet() ?: mutableSetOf()
            if (checked.isChecked) {
                newSet.remove(entry.packageName)
            } else {
                newSet.add(entry.packageName)
            }
            checked.isChecked = !checked.isChecked
            prefs.edit().putStringSet("blocked_apps", newSet).apply()
        }
    }

    private fun loadInstalledApps(): List<AppEntry> {
        val pm = packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        return apps
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 } // only user apps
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
