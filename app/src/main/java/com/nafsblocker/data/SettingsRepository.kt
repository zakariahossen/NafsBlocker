package com.nafsblocker.data

import android.content.Context
import android.text.format.DateFormat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")

enum class Feature(val key: String, val title: String) {
    ADULT_FILTER("adult_filter", "Adult content filter"),
    UNINSTALL("uninstall_protection", "Uninstall protection"),
    BROWSERS("block_unsupported_browsers", "Block unsupported browsers"),
    NEW_APPS("block_new_apps", "Block newly installed apps"),
    DNS("dns_setting_protection", "Protect DNS Settings"),
    FB_REELS("block_fb_reels", "Block Facebook Reels"),
    IG_REELS("block_ig_reels", "Block Instagram Reels"),
    YT_SHORTS("block_yt_shorts", "Block YouTube Shorts"),
    TG_SEARCH("block_tg_search", "Block Telegram Search")
}

data class Settings(
    val enabled: Set<Feature> = emptySet(),
    val onboardingCompleted: Boolean = false,
    val safeModeBoot: Boolean = false,
    val controlCenterLocked: Boolean = false,
    /** Chosen waits in hours, by TimeDelayRules setting key. */
    val delayHours: Map<String, Int> = emptyMap(),
    val use24HourClock: Boolean = false
)

private const val DELAY = "delayHours_"
private const val PENDING = "delayPending_"

class SettingsRepository(private val context: Context) {
    private val names = mapOf(
        Feature.ADULT_FILTER to "adultFilterEnabled",
        Feature.UNINSTALL to "uninstallProtectionEnabled",
        Feature.BROWSERS to "blockUnsupportedBrowsers",
        Feature.NEW_APPS to "blockNewApps",
        Feature.DNS to "dnsSettingProtectionEnabled",
        Feature.FB_REELS to "blockFacebookReels",
        Feature.IG_REELS to "blockInstagramReels",
        Feature.YT_SHORTS to "blockYouTubeShorts",
        Feature.TG_SEARCH to "blockTelegramSearch"
    )
    private fun prefKey(f: Feature) = booleanPreferencesKey(names.getValue(f))
    private val onboarding = booleanPreferencesKey("onboardingCompleted")

    private val safeMode = booleanPreferencesKey("safeModeBoot")
    private val controlCenterLock = booleanPreferencesKey("controlCenterLocked")

    private val clock24 = booleanPreferencesKey("use24HourClock")
    private fun delayKey(key: String) = intPreferencesKey(DELAY + key)
    private fun pendingKey(key: String) = intPreferencesKey(PENDING + key)

    val settings = context.dataStore.data.map { p ->
        Settings(Feature.entries.filter { p[prefKey(it)] == true }.toSet(), p[onboarding] == true, p[safeMode] == true,
            p[controlCenterLock] == true,
            p.asMap().entries.filter { it.key.name.startsWith(DELAY) }
                .associate { it.key.name.removePrefix(DELAY) to it.value as Int },
            p[clock24] ?: DateFormat.is24HourFormat(context))
    }

    suspend fun setDelayHours(key: String, hours: Int) { context.dataStore.edit { it[delayKey(key)] = hours } }
    suspend fun pendingDelayHours(key: String): Int? = context.dataStore.data.first()[pendingKey(key)]
    suspend fun setPendingDelayHours(key: String, hours: Int?) {
        context.dataStore.edit { if (hours == null) it.remove(pendingKey(key)) else it[pendingKey(key)] = hours }
    }
    suspend fun clearDelay(key: String) {
        context.dataStore.edit { it.remove(delayKey(key)); it.remove(pendingKey(key)) }
    }
    suspend fun setUse24HourClock(on: Boolean) { context.dataStore.edit { it[clock24] = on } }
    suspend fun set(f: Feature, on: Boolean) { context.dataStore.edit { it[prefKey(f)] = on } }
    suspend fun setSafeModeBoot(on: Boolean) { context.dataStore.edit { it[safeMode] = on } }
    suspend fun confirmControlCenterLock() { context.dataStore.edit { it[controlCenterLock] = true } }
    suspend fun completeOnboarding() { context.dataStore.edit { it[onboarding] = true } }
}
