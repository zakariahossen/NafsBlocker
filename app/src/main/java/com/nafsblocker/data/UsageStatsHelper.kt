package com.nafsblocker.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import java.util.Calendar

object UsageStatsHelper {
    fun startOfDayMs(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Sums foreground sessions from events, so yesterday's time is never counted. */
    fun getTodayUsageMinutes(context: Context, packageName: String): Int = runCatching {
        val start = startOfDayMs()
        val now = System.currentTimeMillis()
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(start, now)
        val event = UsageEvents.Event()
        val open = mutableSetOf<String>()
        var since = 0L
        var total = 0L
        var seen = false
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.packageName != packageName) continue
            val name = event.className.orEmpty()
            when (event.eventType) {
                1 -> { if (open.isEmpty()) since = event.timeStamp; open.add(name); seen = true } // resumed
                2, 23 -> { // paused, stopped
                    if (open.remove(name)) { if (open.isEmpty()) total += event.timeStamp - since }
                    else if (!seen) { total += event.timeStamp - start; seen = true }
                }
            }
        }
        if (open.isNotEmpty()) total += now - since
        (total / 60_000).toInt()
    }.getOrDefault(0)
}
