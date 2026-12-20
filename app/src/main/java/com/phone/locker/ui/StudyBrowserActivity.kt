package com.phone.locker.ui

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.phone.locker.R
import java.net.URLEncoder

/**
 * Play-Protect-safe built-in Study Browser.
 * - Always opens to https://www.google.com
 * - Home button returns straight to the app home screen
 * - Permanently bans youtube.com / youtu.be
 * - Locks adding/removing sites while a focus session is active
 */
class StudyBrowserActivity : AppCompatActivity() {

    companion object {
        private const val KEY_STUDY_SITES = "study_browser_sites"
        private const val HOME_URL = "https://www.google.com"
        private val DEFAULT_SITES = setOf(
            "google.com",
            "wikipedia.org",
            "khanacademy.org",
            "ncert.nic.in",
            "docs.google.com",
            "scholar.google.com"
        )
        private val BANNED_DOMAINS = setOf(
            "youtube.com",
            "youtu.be",
            "youtube-nocookie.com"
        )
    }

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }

    private lateinit var webView: WebView
    private lateinit var urlInput: EditText
    private lateinit var progressBar: ProgressBar

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_study_browser)

        webView = findViewById(R.id.studyWebView)
        urlInput = findViewById(R.id.urlInput)
        progressBar = findViewById(R.id.browserProgress)
        val homeBtn = findViewById<ImageButton>(R.id.btnBrowserHome)
        val backBtn = findViewById<ImageButton>(R.id.btnBrowserBack)
        val manageSitesBtn = findViewById<MaterialButton>(R.id.btnManageSites)

        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.builtInZoomControls = true
        webView.settings.displayZoomControls = false

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (newProgress in 1..99) {
                    progressBar.visibility = View.VISIBLE
                    progressBar.progress = newProgress
                } else {
                    progressBar.visibility = View.GONE
                }
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url?.toString() ?: return false
                if (isBannedUrl(url)) {
                    Toast.makeText(
                        this@StudyBrowserActivity,
                        "YouTube is permanently blocked in Study Browser.",
                        Toast.LENGTH_SHORT
                    ).show()
                    return true
                }
                return if (isAllowedUrl(url)) {
                    false
                } else {
                    Toast.makeText(
                        this@StudyBrowserActivity,
                        "Blocked: only whitelisted study sites are allowed.",
                        Toast.LENGTH_SHORT
                    ).show()
                    true
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (!url.isNullOrEmpty()) {
                    urlInput.setText(url)
                }
            }
        }

        urlInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                navigateTo(urlInput.text.toString().trim())
                true
            } else {
                false
            }
        }

        homeBtn.setOnClickListener {
            finish()
        }

        backBtn.setOnClickListener {
            if (webView.canGoBack()) {
                webView.goBack()
            } else {
                finish()
            }
        }

        manageSitesBtn.setOnClickListener {
            showManageSitesDialog()
        }

        // Always open google.com as the first page
        webView.loadUrl(HOME_URL)
    }

    private fun navigateTo(input: String) {
        if (input.isEmpty()) return
        val url = when {
            input.startsWith("http://") || input.startsWith("https://") -> input
            input.contains(".") && !input.contains(" ") -> "https://$input"
            else -> {
                val encoded = URLEncoder.encode(input, "UTF-8")
                "https://www.google.com/search?q=$encoded"
            }
        }
        if (isBannedUrl(url)) {
            Toast.makeText(
                this,
                "YouTube is permanently blocked in Study Browser.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        if (isAllowedUrl(url)) {
            webView.loadUrl(url)
        } else {
            Toast.makeText(
                this,
                "Blocked: only whitelisted study sites are allowed.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun isBannedUrl(url: String): Boolean {
        val host = Uri.parse(url).host?.lowercase() ?: return false
        return BANNED_DOMAINS.any { banned ->
            host == banned || host.endsWith(".$banned")
        }
    }

    private fun isAllowedUrl(url: String): Boolean {
        if (isBannedUrl(url)) return false
        val host = Uri.parse(url).host?.lowercase() ?: return false
        return getAllowedSites().any { domain ->
            host == domain || host.endsWith(".$domain")
        }
    }

    private fun getAllowedSites(): Set<String> {
        val saved = prefs.getStringSet(KEY_STUDY_SITES, null)
        val merged = if (saved.isNullOrEmpty()) DEFAULT_SITES.toMutableSet() else saved.toMutableSet()
        // Always include google.com and never allow banned domains
        merged.add("google.com")
        merged.removeAll { site -> BANNED_DOMAINS.any { b -> site == b || site.endsWith(".$b") } }
        return merged
    }

    private fun saveAllowedSites(sites: Set<String>) {
        prefs.edit().putStringSet(KEY_STUDY_SITES, sites).apply()
    }

    private fun isSessionActive(): Boolean {
        val sessionId = prefs.getString("active_session_id", null) ?: return false
        val end = prefs.getLong("session_end_$sessionId", 0L)
        return end == Long.MAX_VALUE || System.currentTimeMillis() < end
    }

    private fun showManageSitesDialog() {
        val sites = getAllowedSites().sorted().toMutableList()
        val display = sites.toTypedArray()
        val locked = isSessionActive()

        val builder = AlertDialog.Builder(this)
            .setTitle(if (locked) "Allowed Sites (Locked during Focus)" else "Allowed Study Sites")
            .setItems(display) { _, which ->
                if (locked) {
                    Toast.makeText(this, "Cannot edit sites while a focus session is active.", Toast.LENGTH_SHORT).show()
                    return@setItems
                }
                val selected = sites[which]
                if (selected == "google.com") {
                    Toast.makeText(this, "google.com is always allowed.", Toast.LENGTH_SHORT).show()
                    return@setItems
                }
                if (sites.size <= 1) {
                    Toast.makeText(this, "Keep at least one study site.", Toast.LENGTH_SHORT).show()
                    return@setItems
                }
                AlertDialog.Builder(this)
                    .setTitle("Remove \"$selected\"?")
                    .setPositiveButton("Remove") { _, _ ->
                        sites.remove(selected)
                        saveAllowedSites(sites.toSet())
                        Toast.makeText(this, "Removed $selected", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
            .setNegativeButton("Close", null)

        if (!locked) {
            builder.setPositiveButton("Add Site") { _, _ -> showAddSiteDialog() }
        }

        builder.show()
    }

    private fun showAddSiteDialog() {
        if (isSessionActive()) {
            Toast.makeText(this, "Cannot add sites while a focus session is active.", Toast.LENGTH_SHORT).show()
            return
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val input = EditText(this).apply {
            hint = "e.g. physicswallah.live or geeksforgeeks.org"
            isSingleLine = true
        }
        container.addView(input)

        AlertDialog.Builder(this)
            .setTitle("Add Study Site")
            .setView(container)
            .setPositiveButton("Add") { _, _ ->
                val raw = input.text.toString().trim().lowercase()
                val normalized = raw
                    .removePrefix("https://")
                    .removePrefix("http://")
                    .removePrefix("www.")
                    .substringBefore("/")
                if (normalized.isEmpty() || !normalized.contains(".")) {
                    Toast.makeText(this, "Enter a valid domain (e.g. wikipedia.org)", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (BANNED_DOMAINS.any { b -> normalized == b || normalized.endsWith(".$b") }) {
                    Toast.makeText(this, "youtube.com is permanently blocked in Study Browser.", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val updated = getAllowedSites().toMutableSet().apply { add(normalized) }
                saveAllowedSites(updated)
                Toast.makeText(this, "Added $normalized", Toast.LENGTH_SHORT).show()
                webView.loadUrl("https://$normalized")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
