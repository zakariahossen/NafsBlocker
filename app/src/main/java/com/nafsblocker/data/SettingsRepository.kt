package com.nafsblocker.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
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
    val safeModeBoot: Boolean = false
)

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

    val settings = context.dataStore.data.map { p ->
        Settings(Feature.entries.filter { p[prefKey(it)] == true }.toSet(), p[onboarding] == true, p[safeMode] == true)
    }

    suspend fun set(f: Feature, on: Boolean) { context.dataStore.edit { it[prefKey(f)] = on } }
    suspend fun setSafeModeBoot(on: Boolean) { context.dataStore.edit { it[safeMode] = on } }
    suspend fun completeOnboarding() { context.dataStore.edit { it[onboarding] = true } }
}
