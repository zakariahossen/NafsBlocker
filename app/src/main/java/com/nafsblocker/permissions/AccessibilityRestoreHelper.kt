package com.nafsblocker.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import com.nafsblocker.service.BlockerAccessibilityService

object AccessibilityRestoreHelper {
    fun hasWriteSecureSettings(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    /** Returns true only if it switched the service back on. */
    fun tryRestoreAccessibilityService(context: Context): Boolean {
        if (!hasWriteSecureSettings(context) || AppPermission.ACCESSIBILITY.isGranted(context)) return false
        return try {
            val resolver = context.contentResolver
            val key = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            val ours = "${context.packageName}/${BlockerAccessibilityService::class.java.name}"
            val current = Settings.Secure.getString(resolver, key).orEmpty()
            Settings.Secure.putString(resolver, key, if (current.isBlank()) ours else "$current:$ours")
            Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            true
        } catch (e: Exception) {
            false
        }
    }
}
