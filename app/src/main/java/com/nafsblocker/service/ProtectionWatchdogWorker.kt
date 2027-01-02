package com.nafsblocker.service

import com.nafsblocker.permissions.AccessibilityRestoreHelper
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.*
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationCompat
import androidx.work.*
import com.nafsblocker.R
import com.nafsblocker.data.ClockIntegrityManager
import com.nafsblocker.data.SettingsRepository
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class ProtectionWatchdogWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        AccessibilityRestoreHelper.tryRestoreAccessibilityService(applicationContext)
        ClockIntegrityManager.check(applicationContext)
        check(applicationContext)
        return Result.success()
    }

    companion object {
        const val ALERT_ID = 2

        suspend fun check(context: Context) {
            if (!SettingsRepository(context.applicationContext).settings.first().onboardingCompleted) return
            val manager = context.getSystemService(AccessibilityManager::class.java)
            val enabled = manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).any {
                val info = it.resolveInfo.serviceInfo
                info.packageName == context.packageName && info.name == BlockerAccessibilityService::class.java.name
            }
            val notifications = context.getSystemService(NotificationManager::class.java)
            if (enabled) return notifications.cancel(ALERT_ID)

            notifications.createNotificationChannel(
                NotificationChannel("nafs_alerts", "Protection alerts", NotificationManager.IMPORTANCE_HIGH)
            )
            val open = PendingIntent.getActivity(
                context, 1, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), PendingIntent.FLAG_IMMUTABLE
            )
            val text = "Accessibility Service was turned off by your phone. Tap to re-enable."
            notifications.notify(ALERT_ID, NotificationCompat.Builder(context, "nafs_alerts")
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle("Protection paused")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(open)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true)
                .build())
        }

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "protection_watchdog", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<ProtectionWatchdogWorker>(15, TimeUnit.MINUTES).build()
            )
        }
    }
}
