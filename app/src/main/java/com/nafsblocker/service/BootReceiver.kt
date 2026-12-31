package com.nafsblocker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nafsblocker.data.SettingsRepository
import kotlinx.coroutines.flow.first

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val safe = context.packageManager.isSafeMode
        val app = context.applicationContext
        async {
            val repo = SettingsRepository(app)
            repo.setSafeModeBoot(safe)
            if (repo.settings.first().onboardingCompleted) {
                KeepAliveService.start(app)
                ProtectionWatchdogWorker.schedule(app)
                ProtectionWatchdogWorker.check(app)
            }
        }
    }
}
