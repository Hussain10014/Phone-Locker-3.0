package com.phone.locker.ui

import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.phone.locker.R

/**
 * Focus Groups: Join groups and compete on focus hours.
 * Simple local implementation - groups are defined by invite code locally.
 * For global leaderboards, add Firebase Realtime Database later.
 */
class FocusGroupsActivity : AppCompatActivity() {

    companion object {
        private const val KEY_GROUPS = "focus_groups"
        private const val KEY_MEMBERSHIP = "group_membership"
    }

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_groups)

        val joinInput = findViewById<EditText>(R.id.joinCodeInput)
        val createButton = findViewById<Button>(R.id.btnCreateGroup)
        val joinButton = findViewById<Button>(R.id.btnJoinGroup)

        createButton.setOnClickListener {
            val code = generateGroupCode()
            val name = "My Group"
            saveGroup(code, name)
            saveMembership(code, name)
            Toast.makeText(this, "Group code: $code", Toast.LENGTH_LONG).show()
            joinInput.setText("")
        }

        joinButton.setOnClickListener {
            val code = joinInput.text.toString().trim()
            if (code.isEmpty()) {
                Toast.makeText(this, "Enter a group code", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!groupExists(code)) {
                Toast.makeText(this, "Group not found", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val groupName = getGroupName(code) ?: "Group"
            saveMembership(code, groupName)
            Toast.makeText(this, "Joined: $groupName", Toast.LENGTH_SHORT).show()
            joinInput.setText("")
        }
    }

    private fun generateGroupCode(): String {
        return (1..6).map { ('A'..'Z').random() }.joinToString("")
    }

    private fun groupExists(code: String): Boolean {
        val groups = prefs.getStringSet(KEY_GROUPS, emptySet()) ?: emptySet()
        return groups.any { it.startsWith(code + ":") }
    }

    private fun getGroupName(code: String): String? {
        val groups = prefs.getStringSet(KEY_GROUPS, emptySet()) ?: emptySet()
        return groups.find { it.startsWith(code + ":") }?.substringAfter(":")
    }

    private fun saveGroup(code: String, name: String) {
        val groups = prefs.getStringSet(KEY_GROUPS, emptySet())?.toMutableSet() ?: mutableSetOf()
        groups.add("$code:$name")
        prefs.edit().putStringSet(KEY_GROUPS, groups).apply()
    }

    private fun saveMembership(code: String, name: String) {
        val membership = prefs.getStringSet(KEY_MEMBERSHIP, emptySet())?.toMutableSet() ?: mutableSetOf()
        membership.add(code)
        prefs.edit()
            .putStringSet(KEY_MEMBERSHIP, membership)
            .putString("group_name_$code", name)
            .apply()
    }
}