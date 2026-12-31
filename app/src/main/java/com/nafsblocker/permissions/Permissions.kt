package com.nafsblocker.permissions

import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import com.nafsblocker.service.NafsDeviceAdminReceiver
import com.nafsblocker.service.BlockerAccessibilityService

enum class AppPermission(val title: String) {
    ACCESSIBILITY("Accessibility Service"),
    OVERLAY("Display over other apps"),
    DEVICE_ADMIN("Device admin"),
    USAGE("Usage access"),
    BATTERY("Battery optimization off"),
    NOTIFICATIONS("Notifications");

    fun isGranted(c: Context): Boolean = when (this) {
        ACCESSIBILITY -> Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').any {
                ComponentName.unflattenFromString(it) == ComponentName(c, BlockerAccessibilityService::class.java)
            }
        OVERLAY -> Settings.canDrawOverlays(c)
        DEVICE_ADMIN -> c.getSystemService(DevicePolicyManager::class.java)
            .isAdminActive(ComponentName(c, NafsDeviceAdminReceiver::class.java))
        NOTIFICATIONS -> c.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()
        BATTERY -> PermissionsHelper.isIgnoringBatteryOptimizations(c)
        USAGE -> {
            val ops = c.getSystemService(AppOpsManager::class.java)
            val mode = if (Build.VERSION.SDK_INT >= 29)
                ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
            else @Suppress("DEPRECATION")
                ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName)
            mode == AppOpsManager.MODE_ALLOWED
        }
    }

    fun intent(c: Context): Intent = when (this) {
        ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}"))
        DEVICE_ADMIN -> Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(c, NafsDeviceAdminReceiver::class.java))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Stops Nafs Blocker from being uninstalled while protection is on.")
        NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
        BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}"))
        USAGE -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
    }
}
