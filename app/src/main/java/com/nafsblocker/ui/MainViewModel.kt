package com.nafsblocker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nafsblocker.data.*
import com.nafsblocker.service.KeepAliveService
import com.nafsblocker.service.ProtectionWatchdogWorker
import com.nafsblocker.service.XiaomiPowerGuard
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    private val repo = SettingsRepository(app)

    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val requests = db.timeDelays().observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val items = BlockType.entries.associateWith { db.blockedItems().observe(it) }
    fun items(type: BlockType) = items.getValue(type)

    private val _apps = MutableStateFlow<List<AppInfo>?>(null)
    val apps = _apps.asStateFlow()

    fun loadApps() = viewModelScope.launch { _apps.value = InstalledAppHelper.load(getApplication()) }

    val onboarded = repo.settings.map<Settings, Boolean?> { it.onboardingCompleted }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    fun completeOnboarding() = viewModelScope.launch {
        repo.completeOnboarding()
        KeepAliveService.start(getApplication())
    }
    fun lockControlCenter() = viewModelScope.launch {
        XiaomiPowerGuard.allowControlCenterEditUntilMs = 0L
        repo.confirmControlCenterLock()
    }
    fun clearSafeMode() = viewModelScope.launch { repo.setSafeModeBoot(false) }

    private val delays = TimeDelayManager(app)
    val allItems = db.blockedItems().observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun enable(f: Feature) = viewModelScope.launch { delays.cancelRequest(f.key); repo.set(f, true) }
    fun requestDisable(key: String) = viewModelScope.launch { delays.requestDisable(key) }
    fun confirm(key: String) = viewModelScope.launch { delays.confirm(key) }

    fun add(type: BlockType, value: String) = viewModelScope.launch {
        val clean = value.trim().lowercase()
        if (clean.isNotEmpty()) db.blockedItems().insert(BlockedItem(type = type, value = clean))
    }

    fun cancel(key: String) = viewModelScope.launch { delays.cancelRequest(key) }

    val limits = db.timeLimits().getAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun changeLimit(pkg: String, minutes: Int?) = viewModelScope.launch { delays.changeLimit(pkg, minutes) }
    fun setDelayHours(key: String, hours: Int) = viewModelScope.launch { delays.setDelayHours(key, hours) }
    fun setUse24HourClock(on: Boolean) = viewModelScope.launch { repo.setUse24HourClock(on) }

    /** The wait is stored first, so a new limit starts with it. Null arguments are left alone. */
    fun saveLimit(pkg: String, minutes: Int?, delayHours: Int?) = viewModelScope.launch {
        if (delayHours != null) delays.setDelayHours(TimeDelayManager.LIMIT_PREFIX + pkg, delayHours)
        if (minutes != null) delays.changeLimit(pkg, minutes)
    }

    val schedules = db.focusModes().getAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun saveSchedule(s: FocusModeSchedule, delayHours: Int? = null) = viewModelScope.launch {
        if (s.id == 0L) return@launch delays.addSchedule(s, delayHours)
        if (delayHours != null) delays.setDelayHours(FOCUS_PREFIX + s.id, delayHours)
        delays.saveSchedule(s)
    }

    // Declared last so every property above is initialised.
    init {
        ProtectionWatchdogWorker.schedule(app)
        // Moves visible countdowns once a second.
        viewModelScope.launch {
            ClockIntegrityManager.check(app)
            while (true) {
                delay(1000)
                if (requests.value.isNotEmpty() || ClockIntegrityManager.tampered) ClockIntegrityManager.check(app)
            }
        }
        viewModelScope.launch {
            combine(repo.settings, allItems, limits, schedules) { s, items, l, f ->
                s.onboardingCompleted && (s.enabled.isNotEmpty() || items.isNotEmpty() || l.isNotEmpty() || f.isNotEmpty())
            }.distinctUntilChanged().collect { if (it) KeepAliveService.start(app) }
        }
    }
}
