package com.nafsblocker.permissions

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings

object PrivateDns {
    const val HOST = "family.cloudflare-dns.com"

    /** Separate from the permission grace, so it never unlocks the uninstall guard. */
    @Volatile var allowUntilMs = 0L

    fun isActive(context: Context): Boolean = try {
        val resolver = context.contentResolver
        Settings.Global.getString(resolver, "private_dns_mode") == "hostname" &&
            Settings.Global.getString(resolver, "private_dns_specifier")?.trim()?.trimEnd('.').equals(HOST, true)
    } catch (e: Exception) {
        false
    }

    fun openSettings(context: Context) {
        allowUntilMs = SystemClock.elapsedRealtime() + 60_000
        runCatching { context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
            .recoverCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }
}
