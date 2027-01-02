package com.nafsblocker.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.accessibility.AccessibilityEvent

/** All Xiaomi-specific names live here. They are unverified across HyperOS versions. */
object XiaomiPowerGuard {
    private const val SUPER = "com.miui.superpower"
    private const val SYSTEM_UI = "com.android.systemui"
    private val settingsLike = setOf("com.android.settings", "com.miui.securitycenter", "com.miui.powerkeeper")
    private val classNames = listOf("SuperPower", "ExtremePower", "UltraBattery")
    private val words = listOf("ultra battery", "super power", "extreme power", "superpower")

    fun isXiaomi() = Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")

    fun matches(context: Context, event: AccessibilityEvent): Boolean {
        if (!isXiaomi()) return false
        val pkg = event.packageName?.toString() ?: return false
        if (pkg != SUPER && pkg != SYSTEM_UI && pkg !in settingsLike) return false
        // If the saver's launcher is already Home, blocking it would trap the person there.
        val home = context.packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY
        )?.activityInfo?.packageName
        if (home == SUPER) return false

        return when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_CLICKED -> {
                val source = event.source
                val seen = (event.text + listOf(
                    event.contentDescription, source?.text, source?.contentDescription, source?.viewIdResourceName
                )).filterNotNull().joinToString(" ")
                words.any { seen.contains(it, ignoreCase = true) }
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                val name = event.className?.toString().orEmpty()
                // powerkeeper as a whole is not matched: it hosts the "No restrictions" screen.
                pkg == SUPER || classNames.any { name.contains(it, ignoreCase = true) } ||
                    (pkg == SYSTEM_UI && name.contains("PowerKeeper", ignoreCase = true))
            }
            else -> false
        }
    }
}
