package com.nafsblocker.permissions

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.os.PowerManager
import android.os.SystemClock

object PermissionsHelper {
    @Volatile var allowSettingsUntilMs = 0L

    fun isIgnoringBatteryOptimizations(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    /** The 60-second grace applies only when something is actually missing. */
    fun open(context: Context, permission: AppPermission) {
        if (!permission.isGranted(context)) allowSettingsUntilMs = SystemClock.elapsedRealtime() + 60_000
        runCatching { context.startActivity(permission.intent(context)) }
    }

    fun openAppInfo(context: Context) {
        if (!AppPermission.ACCESSIBILITY.isGranted(context)) allowSettingsUntilMs = SystemClock.elapsedRealtime() + 60_000
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        runCatching { context.startActivity(intent) }
    }
}
