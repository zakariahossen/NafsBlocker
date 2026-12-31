package com.nafsblocker.data

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import com.nafsblocker.service.NafsDeviceAdminReceiver
import com.nafsblocker.service.KeepAliveService
import kotlinx.coroutines.flow.first

class TimeDelayManager(private val context: Context) {
    private val db = AppDatabase.get(context)
    private val repo = SettingsRepository(context.applicationContext)

    suspend fun requestDisable(featureKey: String) {
        val now = System.currentTimeMillis()
        db.timeDelays().insert(TimeDelayRequest(featureKey, now, now + DELAY_DURATION_MS))
    }

    suspend fun cancelRequest(featureKey: String) = db.timeDelays().delete(featureKey)

    /** The only path that disables a protection or deletes a rule. */
    suspend fun confirm(featureKey: String) {
        if (!isUnlocked(db.timeDelays().find(featureKey))) return
        if (featureKey.startsWith(DELETE_PREFIX)) {
            featureKey.removePrefix(DELETE_PREFIX).toLongOrNull()?.let { db.blockedItems().deleteById(it) }
        } else Feature.entries.find { it.key == featureKey }?.let {
            if (it == Feature.UNINSTALL) {
                val admin = ComponentName(context, NafsDeviceAdminReceiver::class.java)
                val dpm = context.getSystemService(DevicePolicyManager::class.java)
                if (dpm.isAdminActive(admin)) dpm.removeActiveAdmin(admin)
            }
            repo.set(it, false)
        }
        cancelRequest(featureKey)
        if (repo.settings.first().enabled.isEmpty() && db.blockedItems().observeAll().first().isEmpty()) {
            KeepAliveService.stop(context)
        }
    }

    companion object {
        const val DELAY_DURATION_MS = 24 * 60 * 60 * 1000L
        const val DELETE_PREFIX = "delete_item_"
        fun isUnlocked(request: TimeDelayRequest?) =
            request != null && System.currentTimeMillis() >= request.unlocksAt
    }
}
