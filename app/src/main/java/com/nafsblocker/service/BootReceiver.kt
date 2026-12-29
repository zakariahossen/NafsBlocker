package com.nafsblocker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nafsblocker.data.SettingsRepository

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val safe = context.packageManager.isSafeMode
        val app = context.applicationContext
        async { SettingsRepository(app).setSafeModeBoot(safe) }
    }
}
