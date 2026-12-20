package com.phone.locker.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.phone.locker.R

/**
 * Shows all installed apps with uniform icons and checkboxes.
 * Checked apps are blocked during focus sessions.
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_app_select)

        val listView = findViewById<ListView>(R.id.appList)
        val apps = loadInstalledApps()
        val blocked = (prefs.getStringSet("blocked_apps", emptySet()) ?: emptySet()).toMutableSet()

        val adapter = object : ArrayAdapter<AppEntry>(this, 0, apps) {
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
                return view
            }
        }

        listView.adapter = adapter

        listView.setOnItemClickListener { _, view, position, _ ->
            val entry = adapter.getItem(position) ?: return@setOnItemClickListener
            val checkBox = view.findViewById<CheckBox>(R.id.appCheckBox)
            if (entry.packageName in blocked) {
                blocked.remove(entry.packageName)
                checkBox.isChecked = false
            } else {
                blocked.add(entry.packageName)
                checkBox.isChecked = true
            }
            prefs.edit().putStringSet("blocked_apps", blocked.toSet()).apply()
        }
    }

    private fun loadInstalledApps(): List<AppEntry> {
        val pm = packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        return apps
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 && it.packageName != packageName }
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
