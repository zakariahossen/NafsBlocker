package com.nafsblocker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nafsblocker.data.*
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

    init {
        // Applies matured disable requests while the app is running, and on next launch.
        viewModelScope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                db.timeDelays().observeAll().first().filter { it.unlocksAt <= now }.forEach { r ->
                    Feature.entries.find { it.key == r.featureKey }?.let { repo.set(it, false) }
                    db.timeDelays().delete(r.featureKey)
                }
                delay(1000)
            }
        }
    }

    /** Enabling is instant; disabling starts a 24-hour wait. */
    fun toggle(f: Feature, on: Boolean) = viewModelScope.launch {
        if (on) { db.timeDelays().delete(f.key); repo.set(f, true) }
        else db.timeDelays().insert(TimeDelayRequest(f.key))
    }

    fun add(type: BlockType, value: String) = viewModelScope.launch {
        val clean = value.trim().lowercase()
        if (clean.isNotEmpty()) db.blockedItems().insert(BlockedItem(type = type, value = clean))
    }

    fun delete(item: BlockedItem) = viewModelScope.launch { db.blockedItems().delete(item) }
    fun cancel(key: String) = viewModelScope.launch { db.timeDelays().delete(key) }
}
