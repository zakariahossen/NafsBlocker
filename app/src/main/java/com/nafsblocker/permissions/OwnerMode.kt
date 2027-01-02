package com.nafsblocker.permissions

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import com.nafsblocker.data.Feature
import com.nafsblocker.data.SettingsRepository
import com.nafsblocker.service.NafsDeviceAdminReceiver

/** Optional Device Owner mode: Android then refuses to force-stop this package. */
object OwnerMode {
    private fun dpm(c: Context) = c.getSystemService(DevicePolicyManager::class.java)
    private fun admin(c: Context) = ComponentName(c, NafsDeviceAdminReceiver::class.java)

    fun isActive(c: Context) = dpm(c).isDeviceOwnerApp(c.packageName)

    suspend fun apply(c: Context) {
        if (Build.VERSION.SDK_INT < 30 || !isActive(c)) return
        runCatching { dpm(c).setUserControlDisabledPackages(admin(c), listOf(c.packageName)) }
        // Keeps the 24-hour release path visible.
        SettingsRepository(c.applicationContext).set(Feature.UNINSTALL, true)
    }

    @Suppress("DEPRECATION")
    fun release(c: Context) {
        if (!isActive(c)) return
        if (Build.VERSION.SDK_INT >= 30) dpm(c).setUserControlDisabledPackages(admin(c), emptyList())
        dpm(c).clearDeviceOwnerApp(c.packageName)
    }
}
