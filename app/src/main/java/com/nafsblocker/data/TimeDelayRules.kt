package com.nafsblocker.data

/** Allowed wait for each kind of protection, in hours. */
enum class DelayRule(val minHours: Int, val maxHours: Int, val presets: List<Int>) {
    CORE(72, 720, listOf(72, 120, 168, 336, 504, 720)),
    NEW_APPS(24, 24, listOf(24)),
    DNS(24, 720, listOf(24, 72, 168, 336, 720)),
    BLOCK_ITEM(24, 720, listOf(24, 72, 168, 336, 720)),
    FOCUS(6, 24, listOf(6, 8, 12, 18, 24)),
    TIME_LIMIT(24, 72, listOf(24, 36, 48, 72));

    /** Every rule defaults to its shortest wait. */
    val defaultHours get() = minHours
    val fixed get() = minHours == maxHours
    fun clamp(hours: Int) = hours.coerceIn(minHours, maxHours)
}

object TimeDelayRules {
    const val HOUR_MS = 60 * 60 * 1000L
    const val BLOCK_LIST_KEY = "delete_item"
    /** Request key for "make this wait shorter". */
    const val CHANGE_PREFIX = "delay_change_"

    /** The key a duration is stored under. All block list rules share one. */
    fun settingKey(featureKey: String): String = when {
        featureKey.startsWith(TimeDelayManager.DELETE_PREFIX) -> BLOCK_LIST_KEY
        featureKey.startsWith(FOCUS_DELETE_PREFIX) -> FOCUS_PREFIX + featureKey.removePrefix(FOCUS_DELETE_PREFIX)
        else -> featureKey
    }

    fun ruleFor(featureKey: String): DelayRule {
        val key = settingKey(featureKey)
        return when {
            key == BLOCK_LIST_KEY -> DelayRule.BLOCK_ITEM
            key.startsWith(FOCUS_PREFIX) -> DelayRule.FOCUS
            key.startsWith(TimeDelayManager.LIMIT_PREFIX) -> DelayRule.TIME_LIMIT
            key == Feature.NEW_APPS.key -> DelayRule.NEW_APPS
            key == Feature.DNS.key -> DelayRule.DNS
            else -> DelayRule.CORE
        }
    }

    fun hours(featureKey: String, stored: Map<String, Int>): Int {
        val rule = ruleFor(featureKey)
        return rule.clamp(stored[settingKey(featureKey)] ?: rule.defaultHours)
    }

    fun label(hours: Int) = if (hours >= 48 && hours % 24 == 0) "${hours / 24} days" else "$hours hours"
}
