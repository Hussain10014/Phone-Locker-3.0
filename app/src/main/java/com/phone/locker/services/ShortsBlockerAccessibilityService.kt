package com.phone.locker.services

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

/**
 * Optional AccessibilityService that detects and exits YouTube Shorts
 * and Instagram Reels when the corresponding toggles are enabled in Settings.
 *
 * Scoped strictly to com.google.android.youtube and com.instagram.android.
 */
class ShortsBlockerAccessibilityService : AccessibilityService() {

    companion object {
        private const val PKG_YOUTUBE = "com.google.android.youtube"
        private const val PKG_INSTAGRAM = "com.instagram.android"
        private const val BLOCK_COOLDOWN_MS = 900L

        private val YOUTUBE_SHORTS_IDS = listOf(
            "com.google.android.youtube:id/reel_recycler",
            "com.google.android.youtube:id/reel_player_page_container",
            "com.google.android.youtube:id/reel_progress_bar",
            "com.google.android.youtube:id/reel_watch_fragment_root",
            "com.google.android.youtube:id/shorts_player_view"
        )

        private val INSTAGRAM_REELS_IDS = listOf(
            "com.instagram.android:id/clips_viewer_view_pager",
            "com.instagram.android:id/clips_viewer_container",
            "com.instagram.android:id/clips_video_container"
        )
    }

    private val prefs by lazy {
        getSharedPreferences("phone_locker_prefs", Context.MODE_PRIVATE)
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastBlockTime = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        val now = System.currentTimeMillis()
        if (now - lastBlockTime < BLOCK_COOLDOWN_MS) return

        val root = rootInActiveWindow ?: return

        when (pkg) {
            PKG_YOUTUBE -> {
                if (prefs.getBoolean("block_youtube_shorts", true) && hasVisibleViewId(root, YOUTUBE_SHORTS_IDS)) {
                    blockAndGoBack("YouTube Shorts blocked", now)
                }
            }
            PKG_INSTAGRAM -> {
                if (prefs.getBoolean("block_instagram_reels", true) && hasVisibleViewId(root, INSTAGRAM_REELS_IDS)) {
                    blockAndGoBack("Instagram Reels blocked", now)
                }
            }
        }
    }

    private fun hasVisibleViewId(root: AccessibilityNodeInfo, viewIds: List<String>): Boolean {
        for (viewId in viewIds) {
            val matches = try {
                root.findAccessibilityNodeInfosByViewId(viewId)
            } catch (e: Exception) {
                emptyList()
            }
            if (!matches.isNullOrEmpty() && matches.any { it.isVisibleToUser }) {
                return true
            }
        }
        return false
    }

    private fun blockAndGoBack(message: String, timestamp: Long) {
        lastBlockTime = timestamp
        performGlobalAction(GLOBAL_ACTION_BACK)
        mainHandler.post {
            Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onInterrupt() {
        // No-op
    }
}
