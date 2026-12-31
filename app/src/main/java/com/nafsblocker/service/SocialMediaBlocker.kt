package com.nafsblocker.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.nafsblocker.data.Feature

/** All app-specific IDs and labels live here. These change with app updates. */
object SocialMediaBlocker {
    private const val YT = "com.google.android.youtube"
    private const val IG = "com.instagram.android"
    private val FB = setOf("com.facebook.katana", "com.facebook.lite")
    private val TG = setOf("org.telegram.messenger", "org.telegram.messenger.web")
    private val ytIds = listOf("reel_player_page_container", "reel_recycler", "shorts_player")
    private val igIds = listOf("clips_viewer_view_pager", "clips_video_container")

    fun detect(root: AccessibilityNodeInfo, pkg: String, on: Set<Feature>): String? {
        fun hasId(ids: List<String>) = ids.any { id ->
            root.findAccessibilityNodeInfosByViewId("$pkg:id/$id").any { it.isVisibleToUser }
        }
        fun nodes(label: String) = root.findAccessibilityNodeInfosByText(label).filter { it.isVisibleToUser }
        fun labels(n: AccessibilityNodeInfo) = listOfNotNull(n.text?.toString(), n.contentDescription?.toString())
        fun selectedTab(label: String) = nodes(label).any { n ->
            (n.isSelected || n.parent?.isSelected == true) &&
                labels(n).any { it.equals(label, true) || it.startsWith("$label,", true) }
        }

        return when {
            pkg == YT && Feature.YT_SHORTS in on && (hasId(ytIds) || selectedTab("Shorts")) -> "YouTube Shorts Blocked"
            pkg == IG && Feature.IG_REELS in on &&
                (hasId(igIds) || selectedTab("Reels") ||
                    root.findAccessibilityNodeInfosByViewId("$pkg:id/clips_tab").any { it.isSelected }) ->
                "Instagram Reels Blocked"
            pkg in FB && Feature.FB_REELS in on && (selectedTab("Reels") || fullScreenReel(root, ::nodes, ::labels)) ->
                "Facebook Reels Blocked"
            pkg in TG && Feature.TG_SEARCH in on && searchFocused(root) -> "Telegram Search Blocked"
            else -> null
        }
    }

    // A "Reels" heading at the top plus the player controls. A feed shelf does not match.
    private fun fullScreenReel(
        root: AccessibilityNodeInfo,
        nodes: (String) -> List<AccessibilityNodeInfo>,
        labels: (AccessibilityNodeInfo) -> List<String>
    ): Boolean {
        val screen = Rect().also { root.getBoundsInScreen(it) }
        val heading = nodes("Reel").any { n ->
            val r = Rect().also { n.getBoundsInScreen(it) }
            !n.isClickable && r.top < screen.top + screen.height() * 0.15 &&
                labels(n).any { it.equals("Reel", true) || it.equals("Reels", true) }
        }
        return heading && listOf("Like", "Comment", "Share").all { nodes(it).isNotEmpty() }
    }

    private fun searchFocused(root: AccessibilityNodeInfo): Boolean {
        val node = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        return node.className?.contains("EditText") == true &&
            listOf(node.text, node.hintText, node.contentDescription).any { it?.contains("Search", true) == true }
    }
}
