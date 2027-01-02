package com.nafsblocker.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.nafsblocker.data.Feature
import com.nafsblocker.data.TimeDelayManager
import com.nafsblocker.data.TimeDelayRequest

/** All Xiaomi-specific names live here. They are unverified across MIUI / HyperOS versions. */
object XiaomiPowerGuard {
    enum class Target { BATTERY_SAVER, CONTROL_CENTER_EDIT }

    /** Set by the setup card while the person removes the tile. Uses elapsedRealtime. */
    @Volatile var allowControlCenterEditUntilMs = 0L

    private const val SUPER = "com.miui.superpower"
    private const val SYSTEM_UI = "com.android.systemui"
    private const val SETTINGS = "com.android.settings"
    private val saverPackages = setOf(
        SUPER, "com.miui.powerkeeper", "com.miui.securityadd", "com.miui.securitycenter"
    )
    // "SuperPower" also covers SuperPowerSettings and SuperPowerLauncherActivity.
    private val saverClasses = listOf("SuperPower", "ExtremePower", "UltraBattery")
    private val saverLabels = listOf("Ultra battery saver", "Extreme battery saver")
    private val tileWords = listOf("ultra battery", "super power", "extreme battery", "extreme power", "superpower")
    private val editClasses = listOf("QSCustomizer", "EditPanel", "TileEdit", "ControlCenterEdit", "QsEdit")
    private val editLabels = listOf("Available toggles", "Active toggles", "Drag to add")
    private val editWords = setOf("edit", "qsedit", "customize", "customise")
    private val wordBreak = Regex("[^\\p{L}]+|(?<=\\p{Ll})(?=\\p{Lu})")

    fun isXiaomi() = Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")

    /** Armed while uninstall protection is on and its wait has not finished. */
    fun isArmed(enabled: Set<Feature>, uninstallRequest: TimeDelayRequest?) =
        Feature.UNINSTALL in enabled && !TimeDelayManager.isUnlocked(uninstallRequest)

    fun detect(service: AccessibilityService, event: AccessibilityEvent): Target? {
        if (!isXiaomi()) return null
        return when (val pkg = event.packageName?.toString()) {
            SYSTEM_UI -> detectSystemUi(service, event)
            SETTINGS -> detectSaverScreen(service, event, pkg)
            in saverPackages -> detectSaverScreen(service, event, pkg!!)
            else -> null
        }
    }

    private fun isWindowEvent(event: AccessibilityEvent) =
        event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED

    private fun classContains(event: AccessibilityEvent, names: List<String>): Boolean {
        val name = event.className?.toString().orEmpty()
        return names.any { name.contains(it, ignoreCase = true) }
    }

    // If the saver's launcher is already Home, blocking it would trap the person there.
    private fun saverIsHome(service: AccessibilityService) = service.packageManager.resolveActivity(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY
    )?.activityInfo?.packageName == SUPER

    private fun detectSaverScreen(service: AccessibilityService, event: AccessibilityEvent, pkg: String): Target? {
        val found = when {
            isWindowEvent(event) -> classContains(event, saverClasses) ||
                // Settings is matched by class name only, as before.
                (pkg != SETTINGS && showsAny(service, pkg, saverLabels))
            event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED -> clickedSaver(event, event.source)
            else -> false
        }
        return if (found && !saverIsHome(service)) Target.BATTERY_SAVER else null
    }

    private fun detectSystemUi(service: AccessibilityService, event: AccessibilityEvent): Target? {
        // Tapping or dragging the tile is part of the setup, so the grace window covers it too.
        if (SystemClock.elapsedRealtime() < allowControlCenterEditUntilMs) return null
        if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val source = event.source
            return when {
                clickedSaver(event, source) && !saverIsHome(service) -> Target.BATTERY_SAVER
                clickedEdit(event, source) && isShadeOpen(service) -> Target.CONTROL_CENTER_EDIT
                else -> null
            }
        }
        if (!isWindowEvent(event)) return null
        return when {
            classContains(event, editClasses) -> Target.CONTROL_CENTER_EDIT
            classContains(event, saverClasses + "PowerKeeper") && !saverIsHome(service) -> Target.BATTERY_SAVER
            isEditPanelVisible(service) -> Target.CONTROL_CENTER_EDIT
            else -> null
        }
    }

    private fun clickedSaver(event: AccessibilityEvent, source: AccessibilityNodeInfo?): Boolean {
        val seen = (event.text + listOf(
            event.contentDescription, source?.text, source?.contentDescription, source?.viewIdResourceName
        )).filterNotNull().joinToString(" ")
        return tileWords.any { seen.contains(it, ignoreCase = true) }
    }

    /** Whole words only, so "credit" does not count as "edit". */
    private fun clickedEdit(event: AccessibilityEvent, source: AccessibilityNodeInfo?): Boolean {
        val seen = listOfNotNull(
            event.contentDescription, source?.contentDescription,
            source?.viewIdResourceName?.substringAfter('/')
        ).joinToString(" ")
        // System UI also draws the screenshot and clipboard popups, which have Edit buttons.
        if (listOf("screenshot", "clipboard").any { seen.contains(it, ignoreCase = true) }) return false
        return seen.split(wordBreak).any { it.lowercase() in editWords }
    }

    private fun isShadeOpen(service: AccessibilityService): Boolean {
        val root = service.rootInActiveWindow ?: return false
        if (root.packageName?.toString() != SYSTEM_UI) return false
        val bounds = Rect().also { root.getBoundsInScreen(it) }
        return bounds.height() >= service.resources.displayMetrics.heightPixels / 2
    }

    private fun visibleLabels(root: AccessibilityNodeInfo, query: String): List<String> =
        root.findAccessibilityNodeInfosByText(query).filter { it.isVisibleToUser }
            .flatMap { listOfNotNull(it.text?.toString(), it.contentDescription?.toString()) }

    private fun showsAny(service: AccessibilityService, pkg: String, queries: List<String>): Boolean {
        val root = service.rootInActiveWindow ?: return false
        if (root.packageName?.toString() != pkg) return false
        return queries.any { q -> visibleLabels(root, q).any { it.contains(q, ignoreCase = true) } }
    }

    /** Two edit headings, or one heading plus a Reset button. One phrase alone could be a notification. */
    private fun isEditPanelVisible(service: AccessibilityService): Boolean {
        val root = service.rootInActiveWindow ?: return false
        if (root.packageName?.toString() != SYSTEM_UI) return false
        val headings = editLabels.count { q ->
            visibleLabels(root, q).any { it.trim().startsWith(q, ignoreCase = true) }
        }
        return headings >= 2 ||
            (headings == 1 && visibleLabels(root, "Reset").any { it.trim().equals("Reset", ignoreCase = true) })
    }
}
