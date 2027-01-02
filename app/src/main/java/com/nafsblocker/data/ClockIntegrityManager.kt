package com.nafsblocker.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.TimeZone

// A separate file, so frequent clock writes do not make the settings flow emit.
private val Context.clockStore by preferencesDataStore("clock")

object ClockIntegrityManager {
    private val epoch = longPreferencesKey("lastObservedEpochMs")
    private val elapsed = longPreferencesKey("lastObservedElapsedMs")
    private val zone = stringPreferencesKey("zoneId")
    private val anchorBoot = intPreferencesKey("anchorBoot")
    private val checkElapsed = longPreferencesKey("checkElapsedMs")
    private val checkBoot = intPreferencesKey("checkBoot")
    private val tamper = booleanPreferencesKey("clockTamperDetected")
    private val cause = stringPreferencesKey("clockTamperCause")
    private val hold = longPreferencesKey("clockJumpHoldLeftMs")

    private val mutex = Mutex()
    private val current = MutableStateFlow(ClockState())
    val state = current.asStateFlow()

    /** True while anything is protected or waiting. Refreshed by [check]. */
    @Volatile var locksActive = false
        private set

    val tampered get() = current.value.clockTamperDetected

    suspend fun check(context: Context): Unit = mutex.withLock {
        val app = context.applicationContext
        val db = AppDatabase.get(app)
        locksActive = SettingsRepository(app).settings.first().enabled.isNotEmpty() ||
            db.timeDelays().observeAll().first().isNotEmpty() ||
            db.focusModes().getAll().first().any { it.enabled } ||
            db.blockedItems().observeAll().first().isNotEmpty() ||
            db.timeLimits().getAll().first().isNotEmpty()

        val p = app.clockStore.data.first()
        val old = ClockState(
            p[epoch] ?: 0, p[elapsed] ?: 0, p[zone].orEmpty(), p[anchorBoot] ?: 0,
            p[checkElapsed] ?: 0, p[checkBoot] ?: 0,
            ClockCause.entries.find { it.name == p[cause] } ?: ClockCause.NONE, p[hold] ?: 0
        )
        // Read the clocks inside the lock, so checks cannot run out of order.
        val result = ClockLogic.recordAndValidateClock(
            old, System.currentTimeMillis(), SystemClock.elapsedRealtime(),
            Settings.Global.getInt(app.contentResolver, Settings.Global.BOOT_COUNT, 0),
            TimeZone.getDefault().id, locksActive
        )
        val s = result.state
        // Saved before crediting: a crash in between loses time instead of counting it twice.
        app.clockStore.edit {
            it[epoch] = s.lastObservedEpochMs
            it[elapsed] = s.lastObservedElapsedMs
            it[zone] = s.zoneId
            it[anchorBoot] = s.anchorBoot
            it[checkElapsed] = s.checkElapsedMs
            it[checkBoot] = s.checkBoot
            it[tamper] = s.clockTamperDetected
            it[cause] = s.cause.name
            it[hold] = s.holdLeftMs
        }
        current.value = s
        if (result.creditMs > 0) db.timeDelays().advance(result.creditMs)
    }

    /**
     * With a changed clock, a schedule stays on if it is on at the shown time or at
     * the real time. After a reboot the real time is unknown, so enabled ones stay on.
     */
    fun isFocusActive(schedule: FocusModeSchedule): Boolean {
        val s = current.value
        val shown = schedule.isActive(System.currentTimeMillis())
        if (!s.clockTamperDetected || shown) return shown
        val real = s.trustedNow(SystemClock.elapsedRealtime()) ?: return schedule.enabled
        return schedule.isActive(real, TimeZone.getTimeZone(s.zoneId))
    }
}
