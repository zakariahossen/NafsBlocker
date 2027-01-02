package com.nafsblocker.service

import com.nafsblocker.permissions.AccessibilityRestoreHelper
import com.nafsblocker.permissions.OwnerMode
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nafsblocker.data.ClockIntegrityManager
import com.nafsblocker.data.SettingsRepository
import kotlinx.coroutines.flow.first

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val safe = context.packageManager.isSafeMode
        val app = context.applicationContext
        async {
            AccessibilityRestoreHelper.tryRestoreAccessibilityService(app)
            OwnerMode.apply(app)
            ClockIntegrityManager.check(app)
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
