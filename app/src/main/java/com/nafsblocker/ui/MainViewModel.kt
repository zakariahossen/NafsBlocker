package com.nafsblocker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nafsblocker.data.*
import com.nafsblocker.service.KeepAliveService
import com.nafsblocker.service.ProtectionWatchdogWorker
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    private val repo = SettingsRepository(app)

    val settings = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val requests = db.timeDelays().observeAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val items = BlockType.entries.associateWith { db.blockedItems().observe(it) }
    fun items(type: BlockType) = items.getValue(type)

    val recentBlocks = db.blockLog().observeRecent().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val _apps = MutableStateFlow<List<AppInfo>?>(null)
    val apps = _apps.asStateFlow()

    fun loadApps() = viewModelScope.launch { _apps.value = InstalledAppHelper.load(getApplication()) }
    fun clearLog() = viewModelScope.launch { db.blockLog().clear() }

    val onboarded = repo.settings.map<Settings, Boolean?> { it.onboardingCompleted }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    fun completeOnboarding() = viewModelScope.launch {
        repo.completeOnboarding()
        KeepAliveService.start(getApplication())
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

    val schedules = db.focusModes().getAll().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun saveSchedule(s: FocusModeSchedule) = viewModelScope.launch { delays.saveSchedule(s) }

    // Declared last so every property above is initialised.
    init {
        ProtectionWatchdogWorker.schedule(app)
        viewModelScope.launch {
            combine(repo.settings, allItems, limits, schedules) { s, items, l, f ->
                s.onboardingCompleted && (s.enabled.isNotEmpty() || items.isNotEmpty() || l.isNotEmpty() || f.isNotEmpty())
            }.distinctUntilChanged().collect { if (it) KeepAliveService.start(app) }
        }
    }
}
