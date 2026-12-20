package com.phone.locker.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.phone.locker.R

/**
 * Focus Groups: Create named groups, copy/share invite codes, join by code,
 * view your joined groups with local focus stats, and leave groups.
 * Stored locally for now; plug in Firebase later for live multi-device leaderboards.
 */
class FocusGroupsActivity : AppCompatActivity() {

    companion object {
        private const val KEY_GROUPS = "focus_groups"
        private const val KEY_MEMBERSHIP = "group_membership"
    }

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }

    private lateinit var groupsHeader: TextView
    private lateinit var emptyGroupsText: TextView
    private lateinit var groupsContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_groups)

        val groupNameInput = findViewById<EditText>(R.id.groupNameInput)
        val joinInput = findViewById<EditText>(R.id.joinCodeInput)
        val createButton = findViewById<Button>(R.id.btnCreateGroup)
        val joinButton = findViewById<Button>(R.id.btnJoinGroup)

        groupsHeader = findViewById(R.id.yourGroupsHeader)
        emptyGroupsText = findViewById(R.id.emptyGroupsText)
        groupsContainer = findViewById(R.id.groupsContainer)

        createButton.setOnClickListener {
            val rawName = groupNameInput.text.toString().trim()
            val name = if (rawName.isNotEmpty()) rawName else "Study Group"
            val code = generateGroupCode()
            saveGroup(code, name)
            saveMembership(code, name)
            copyToClipboard(code, showToast = false)
            groupNameInput.setText("")
            renderGroups()

            AlertDialog.Builder(this)
                .setTitle("Group Created!")
                .setMessage("\"$name\" is ready.\n\nInvite Code: $code\n(Copied to clipboard)")
                .setPositiveButton("Share") { _, _ -> shareCode(name, code) }
                .setNegativeButton("Done", null)
                .show()
        }

        joinButton.setOnClickListener {
            val code = joinInput.text.toString().trim().uppercase()
            if (code.isEmpty()) {
                Toast.makeText(this, "Enter a group code", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!groupExists(code)) {
                Toast.makeText(this, "Group \"$code\" not found on this device", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val membership = prefs.getStringSet(KEY_MEMBERSHIP, emptySet()) ?: emptySet()
            if (code in membership) {
                Toast.makeText(this, "You are already in $code", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val groupName = getGroupName(code) ?: "Group"
            saveMembership(code, groupName)
            joinInput.setText("")
            renderGroups()
            Toast.makeText(this, "Joined \"$groupName\" ($code)", Toast.LENGTH_SHORT).show()
        }

        renderGroups()
    }

    override fun onResume() {
        super.onResume()
        renderGroups()
    }

    private fun renderGroups() {
        groupsContainer.removeAllViews()
        val membership = (prefs.getStringSet(KEY_MEMBERSHIP, emptySet()) ?: emptySet()).sorted()
        val totalFocusMs = prefs.getLong("total_focus_time", 0L)
        val focusLabel = "Your focus time: ${formatDuration(totalFocusMs)} • 1 member (local)"

        groupsHeader.text = "Your Groups (${membership.size})"
        emptyGroupsText.visibility = if (membership.isEmpty()) View.VISIBLE else View.GONE

        val inflater = LayoutInflater.from(this)
        membership.forEach { code ->
            val name = prefs.getString("group_name_$code", null) ?: getGroupName(code) ?: "Study Group"
            val card = inflater.inflate(R.layout.item_group_row, groupsContainer, false)

            card.findViewById<TextView>(R.id.groupNameText).text = name
            card.findViewById<TextView>(R.id.groupCodeBadge).text = code
            card.findViewById<TextView>(R.id.groupFocusText).text = focusLabel

            card.findViewById<MaterialButton>(R.id.btnCopyCode).setOnClickListener {
                copyToClipboard(code, showToast = true)
            }
            card.findViewById<MaterialButton>(R.id.btnShareCode).setOnClickListener {
                shareCode(name, code)
            }
            card.findViewById<MaterialButton>(R.id.btnLeaveGroup).setOnClickListener {
                confirmLeaveGroup(code, name)
            }

            groupsContainer.addView(card)
        }
    }

    private fun confirmLeaveGroup(code: String, name: String) {
        AlertDialog.Builder(this)
            .setTitle("Leave Group?")
            .setMessage("Remove \"$name\" ($code) from your groups?")
            .setPositiveButton("Leave") { _, _ ->
                val membership = prefs.getStringSet(KEY_MEMBERSHIP, emptySet())?.toMutableSet() ?: mutableSetOf()
                membership.remove(code)
                prefs.edit().putStringSet(KEY_MEMBERSHIP, membership).apply()
                renderGroups()
                Toast.makeText(this, "Left \"$name\"", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun copyToClipboard(code: String, showToast: Boolean) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Focus Group Code", code))
        if (showToast) {
            Toast.makeText(this, "Copied code: $code", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareCode(name: String, code: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "Join my focus group \"$name\" on Phone Locker!\nInvite code: $code"
            )
        }
        startActivity(Intent.createChooser(shareIntent, "Share Group Invite"))
    }

    private fun generateGroupCode(): String {
        val existing = prefs.getStringSet(KEY_GROUPS, emptySet()) ?: emptySet()
        var code: String
        do {
            code = (1..6).map { ('A'..'Z').random() }.joinToString("")
        } while (existing.any { it.startsWith("$code:") })
        return code
    }

    private fun groupExists(code: String): Boolean {
        val groups = prefs.getStringSet(KEY_GROUPS, emptySet()) ?: emptySet()
        return groups.any { it.startsWith("$code:") }
    }

    private fun getGroupName(code: String): String? {
        val groups = prefs.getStringSet(KEY_GROUPS, emptySet()) ?: emptySet()
        return groups.find { it.startsWith("$code:") }?.substringAfter(":")
    }

    private fun saveGroup(code: String, name: String) {
        val groups = prefs.getStringSet(KEY_GROUPS, emptySet())?.toMutableSet() ?: mutableSetOf()
        groups.removeAll { it.startsWith("$code:") }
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

    private fun formatDuration(ms: Long): String {
        if (ms <= 0) return "0m"
        val totalMinutes = ms / 1000 / 60
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }
}
