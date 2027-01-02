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

    private suspend fun hoursFor(featureKey: String) =
        TimeDelayRules.hours(featureKey, repo.settings.first().delayHours)

    suspend fun requestDisable(featureKey: String) = requestDisable(featureKey, hoursFor(featureKey))

    /** Brings countdowns and the tamper flag up to date before they are read or changed. */
    private suspend fun syncClock() = ClockIntegrityManager.check(context)

    /** Whether the thing this wait guards is switched on right now. */
    private suspend fun isEnforced(key: String): Boolean = when {
        key == TimeDelayRules.BLOCK_LIST_KEY -> db.blockedItems().observeAll().first().isNotEmpty()
        key.startsWith(FOCUS_PREFIX) ->
            key.removePrefix(FOCUS_PREFIX).toLongOrNull()?.let { db.focusModes().find(it)?.enabled } == true
        key.startsWith(LIMIT_PREFIX) -> db.timeLimits().find(key.removePrefix(LIMIT_PREFIX)) != null
        else -> repo.settings.first().enabled.any { it.key == key }
    }

    /**
     * Longer waits apply at once. A shorter wait on something that is on must
     * first sit through the current wait.
     */
    suspend fun setDelayHours(key: String, hours: Int) {
        val rule = TimeDelayRules.ruleFor(key)
        if (rule.fixed) return
        syncClock()
        val target = rule.clamp(hours)
        val current = hoursFor(key)
        val changeKey = TimeDelayRules.CHANGE_PREFIX + key

        if (target >= current || !isEnforced(key)) {
            repo.setDelayHours(key, target)
            repo.setPendingDelayHours(key, null)
            cancelRequest(changeKey)
            if (target > current) extendRequests(key, target)
            return
        }
        // Asking for the same value again keeps the running timer.
        if (repo.pendingDelayHours(key) == target && db.timeDelays().find(changeKey) != null) return
        repo.setPendingDelayHours(key, target)
        cancelRequest(changeKey)
        requestDisable(changeKey, current)
    }

    private suspend fun requestDisable(featureKey: String, hours: Int) {
        // Time that passed before this request must not count towards it.
        syncClock()
        val now = System.currentTimeMillis()
        db.timeDelays().insert(TimeDelayRequest(featureKey, now, now + hours * TimeDelayRules.HOUR_MS))
    }

    /** Requests already running are lengthened too, so one cannot be started ahead of time. */
    private suspend fun extendRequests(key: String, hours: Int) {
        db.timeDelays().observeAll().first()
            .filter { TimeDelayRules.settingKey(it.featureKey) == key }
            .forEach { db.timeDelays().lengthen(it.featureKey, hours * TimeDelayRules.HOUR_MS) }
    }

    /** Drops the stored wait of a deleted schedule or limit. */
    private suspend fun forgetDelay(key: String) {
        repo.clearDelay(key)
        cancelRequest(TimeDelayRules.CHANGE_PREFIX + key)
    }

    suspend fun addSchedule(schedule: FocusModeSchedule, delayHours: Int?) {
        val id = db.focusModes().addIfRoom(schedule) ?: return
        if (delayHours != null) setDelayHours(FOCUS_PREFIX + id, delayHours)
    }

    suspend fun cancelRequest(featureKey: String) = db.timeDelays().delete(featureKey)

    /** The only path that disables a protection or deletes a rule. */
    suspend fun confirm(featureKey: String) {
        if (featureKey.startsWith(LIMIT_PREFIX)) return // applied by changeLimit
        syncClock()
        if (!isUnlocked(db.timeDelays().find(featureKey))) return
        if (featureKey.startsWith(TimeDelayRules.CHANGE_PREFIX)) {
            val key = featureKey.removePrefix(TimeDelayRules.CHANGE_PREFIX)
            repo.pendingDelayHours(key)?.let { repo.setDelayHours(key, TimeDelayRules.ruleFor(key).clamp(it)) }
            repo.setPendingDelayHours(key, null)
        } else if (featureKey.startsWith(FOCUS_DELETE_PREFIX)) {
            featureKey.removePrefix(FOCUS_DELETE_PREFIX).toLongOrNull()?.let {
                db.focusModes().delete(it)
                cancelRequest(FOCUS_PREFIX + it)
                forgetDelay(FOCUS_PREFIX + it)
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
        syncClock()
        val dao = db.timeLimits()
        val old = dao.find(pkg)
        val key = LIMIT_PREFIX + pkg
        val looser = old != null && (minutes == null || minutes > old.dailyLimitMinutes)
        if (looser && !isUnlocked(db.timeDelays().find(key))) return requestDisable(key)
        if (minutes == null) {
            dao.delete(pkg)
            forgetDelay(key)
        } else dao.save(AppTimeLimit(pkg, minutes))
        if (looser) cancelRequest(key)
    }

    /** Edits that block less on an enabled schedule have to wait. */
    suspend fun saveSchedule(schedule: FocusModeSchedule) {
        syncClock()
        val dao = db.focusModes()
        if (schedule.id == 0L) return addSchedule(schedule, null)
        val old = dao.find(schedule.id) ?: return
        val key = FOCUS_PREFIX + schedule.id
        val looser = old.enabled && loosens(old, schedule)
        if (looser && !isUnlocked(db.timeDelays().find(key))) return requestDisable(key)
        dao.update(schedule)
        if (looser || !old.enabled) cancelRequest(key)
    }

    companion object {
        const val LIMIT_PREFIX = "time_limit_"
        const val DELETE_PREFIX = "delete_item_"
        fun isUnlocked(request: TimeDelayRequest?) =
            request != null && request.remainingMs <= 0 && !ClockIntegrityManager.tampered
    }
}
