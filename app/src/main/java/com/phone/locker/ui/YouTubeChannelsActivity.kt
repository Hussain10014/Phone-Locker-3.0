package com.phone.locker.ui

import android.content.Context
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.phone.locker.R

/**
 * YouTube Study Mode: Whitelist only specific YouTube channels.
 * All other YouTube content (including Shorts) is blocked during focus sessions.
 * Users enter channel IDs they want to allow.
 */
class YouTubeChannelsActivity : AppCompatActivity() {

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_youtube_channels)

        val listView = findViewById<ListView>(R.id.channelList)
        val addInput = findViewById<EditText>(R.id.channelInput)
        val addButton = findViewById<Button>(R.id.btnAddChannel)

        val whitelisted = getWhitelistedChannels()
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, whitelisted)
        listView.adapter = adapter

        addButton.setOnClickListener {
            val channel = addInput.text.toString().trim()
            if (channel.isEmpty()) {
                Toast.makeText(this, "Enter a YouTube channel name", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (!whitelisted.contains(channel)) {
                whitelisted.add(channel)
                saveWhitelistedChannels(whitelisted)
                addInput.setText("")
                adapter.notifyDataSetChanged()
            }
        }

        // Long press to remove
        listView.setOnItemLongClickListener { _, _, position, _ ->
            val chan = adapter.getItem(position) ?: return@setOnItemLongClickListener false
            whitelisted.remove(chan)
            saveWhitelistedChannels(whitelisted)
            adapter.notifyDataSetChanged()
            Toast.makeText(this, "Removed: $chan", Toast.LENGTH_SHORT).show()
            true
        }
    }

    private fun getWhitelistedChannels(): MutableList<String> {
        val set = prefs.getStringSet("youtube_whitelist", emptySet()) ?: emptySet()
        return set.toMutableList()
    }

    private fun saveWhitelistedChannels(list: Collection<String>) {
        prefs.edit().putStringSet("youtube_whitelist", list.toSet()).apply()
    }
}