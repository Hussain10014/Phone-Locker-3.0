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
 * - Allows YouTube while blocking YouTube Shorts (/shorts) — including SPA navigation
 * - Also blocks Instagram Reels (/reel, /reels) if instagram.com is whitelisted
 * - Locks adding/removing sites while a focus session is active
 */
class StudyBrowserActivity : AppCompatActivity() {

    companion object {
        private const val KEY_STUDY_SITES = "study_browser_sites"
        private const val HOME_URL = "https://www.google.com"
        private val DEFAULT_SITES = setOf(
            "google.com",
            "youtube.com",
            "youtu.be",
            "wikipedia.org",
            "khanacademy.org",
            "ncert.nic.in",
            "docs.google.com",
            "scholar.google.com"
        )

        private const val YOUTUBE_HIDE_SHORTS_JS = """
            (function() {
                if (window.__plShortsBlocker) return;
                window.__plShortsBlocker = true;
                var style = document.createElement('style');
                style.textContent = [
                    'ytm-reel-shelf-renderer',
                    'ytm-shorts-lockup-view-model',
                    'ytm-shorts-lockup-view-model-v2',
                    'ytm-pivot-bar-item-renderer:has(a[href^="/shorts"])',
                    'ytm-pivot-bar-item-renderer .pivot-shorts',
                    'a[href^="/shorts"]'
                ].join(',') + ' { display: none !important; }';
                (document.head || document.documentElement).appendChild(style);
            })();
        """
    }

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }

    private lateinit var webView: WebView
    private lateinit var urlInput: EditText
    private lateinit var progressBar: ProgressBar
    private var lastShortsToastMs = 0L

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
                if (isBlockedShortOrReel(url)) {
                    showBlockedShortToast(url)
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

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                if (url.isNullOrEmpty()) return
                // Catches SPA navigation (e.g. tapping a YouTube Short without a full page reload)
                if (isBlockedShortOrReel(url)) {
                    showBlockedShortToast(url)
                    view?.stopLoading()
                    if (view?.canGoBack() == true) {
                        view.goBack()
                    } else {
                        view?.loadUrl(if (isYouTubeHost(url)) "https://m.youtube.com" else HOME_URL)
                    }
                    return
                }
                urlInput.setText(url)
                if (isYouTubeHost(url)) {
                    view?.evaluateJavascript(YOUTUBE_HIDE_SHORTS_JS, null)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (!url.isNullOrEmpty()) {
                    urlInput.setText(url)
                    if (isYouTubeHost(url)) {
                        view?.evaluateJavascript(YOUTUBE_HIDE_SHORTS_JS, null)
                    }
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
        if (isBlockedShortOrReel(url)) {
            showBlockedShortToast(url)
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

    private fun isYouTubeHost(url: String): Boolean {
        val host = Uri.parse(url).host?.lowercase() ?: return false
        return host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be"
    }

    private fun isBlockedShortOrReel(url: String): Boolean {
        val uri = Uri.parse(url)
        val host = uri.host?.lowercase() ?: return false
        val path = uri.path?.lowercase() ?: ""

        // YouTube Shorts: /shorts or /shorts/<id>
        if ((host == "youtube.com" || host.endsWith(".youtube.com")) &&
            (path == "/shorts" || path.startsWith("/shorts/"))
        ) {
            return true
        }

        // Instagram Reels: /reels, /reels/<id>, /reel/<id>
        if ((host == "instagram.com" || host.endsWith(".instagram.com")) &&
            (path == "/reels" || path.startsWith("/reels/") || path == "/reel" || path.startsWith("/reel/"))
        ) {
            return true
        }

        return false
    }

    private fun showBlockedShortToast(url: String) {
        val now = System.currentTimeMillis()
        if (now - lastShortsToastMs < 1200L) return
        lastShortsToastMs = now
        val label = if (url.contains("instagram", ignoreCase = true)) "Instagram Reels" else "YouTube Shorts"
        Toast.makeText(this, "$label are blocked in Study Browser.", Toast.LENGTH_SHORT).show()
    }

    private fun isAllowedUrl(url: String): Boolean {
        if (isBlockedShortOrReel(url)) return false
        val host = Uri.parse(url).host?.lowercase() ?: return false
        return getAllowedSites().any { domain ->
            host == domain || host.endsWith(".$domain")
        }
    }

    private fun getAllowedSites(): Set<String> {
        val saved = prefs.getStringSet(KEY_STUDY_SITES, null)
        val merged = if (saved.isNullOrEmpty()) DEFAULT_SITES.toMutableSet() else saved.toMutableSet()
        merged.add("google.com")
        merged.add("youtube.com")
        merged.add("youtu.be")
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
                if (selected == "google.com" || selected == "youtube.com" || selected == "youtu.be") {
                    Toast.makeText(this, "$selected is always allowed (Shorts stay blocked).", Toast.LENGTH_SHORT).show()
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
            hint = "e.g. physicswallah.live or instagram.com"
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
