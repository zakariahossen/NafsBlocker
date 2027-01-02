package com.nafsblocker.data

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import com.nafsblocker.service.NafsDeviceAdminReceiver
import com.nafsblocker.service.KeepAliveService
import com.nafsblocker.permissions.OwnerMode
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
        if (featureKey.startsWith(LIMIT_PREFIX)) return // applied by changeLimit
        if (!isUnlocked(db.timeDelays().find(featureKey))) return
        if (featureKey.startsWith(FOCUS_DELETE_PREFIX)) {
            featureKey.removePrefix(FOCUS_DELETE_PREFIX).toLongOrNull()?.let {
                db.focusModes().delete(it)
                cancelRequest(FOCUS_PREFIX + it)
            }
        } else if (featureKey.startsWith(FOCUS_PREFIX)) {
            featureKey.removePrefix(FOCUS_PREFIX).toLongOrNull()?.let { id ->
                db.focusModes().find(id)?.let { db.focusModes().update(it.copy(enabled = false)) }
            }
        } else if (featureKey.startsWith(DELETE_PREFIX)) {
            featureKey.removePrefix(DELETE_PREFIX).toLongOrNull()?.let { db.blockedItems().deleteById(it) }
        } else Feature.entries.find { it.key == featureKey }?.let {
            if (it == Feature.UNINSTALL) {
                OwnerMode.release(context)
                val admin = ComponentName(context, NafsDeviceAdminReceiver::class.java)
                val dpm = context.getSystemService(DevicePolicyManager::class.java)
                if (dpm.isAdminActive(admin)) dpm.removeActiveAdmin(admin)
            }
            repo.set(it, false)
        }
        cancelRequest(featureKey)
        if (repo.settings.first().enabled.isEmpty() && db.blockedItems().observeAll().first().isEmpty() &&
            db.timeLimits().getAll().first().isEmpty() &&
            db.focusModes().getAll().first().isEmpty()) {
            KeepAliveService.stop(context)
        }
    }

    /** null minutes deletes. Stricter changes are instant; looser ones need the wait. */
    suspend fun changeLimit(pkg: String, minutes: Int?) {
        val dao = db.timeLimits()
        val old = dao.find(pkg)
        val key = LIMIT_PREFIX + pkg
        val looser = old != null && (minutes == null || minutes > old.dailyLimitMinutes)
        if (looser && !isUnlocked(db.timeDelays().find(key))) return requestDisable(key)
        if (minutes == null) dao.delete(pkg) else dao.save(AppTimeLimit(pkg, minutes))
        if (looser) cancelRequest(key)
    }

    /** Edits that block less on an enabled schedule wait 24 hours. */
    suspend fun saveSchedule(schedule: FocusModeSchedule) {
        val dao = db.focusModes()
        if (schedule.id == 0L) return dao.addIfRoom(schedule)
        val old = dao.find(schedule.id) ?: return
        val key = FOCUS_PREFIX + schedule.id
        val looser = old.enabled && loosens(old, schedule)
        if (looser && !isUnlocked(db.timeDelays().find(key))) return requestDisable(key)
        dao.update(schedule)
        if (looser || !old.enabled) cancelRequest(key)
    }

    companion object {
        const val LIMIT_PREFIX = "time_limit_"
        const val DELAY_DURATION_MS = 24 * 60 * 60 * 1000L
        const val DELETE_PREFIX = "delete_item_"
        fun isUnlocked(request: TimeDelayRequest?) =
            request != null && System.currentTimeMillis() >= request.unlocksAt
    }
}
