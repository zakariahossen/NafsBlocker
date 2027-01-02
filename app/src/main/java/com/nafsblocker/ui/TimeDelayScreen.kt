package com.nafsblocker.ui

import com.nafsblocker.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nafsblocker.data.Feature
import com.nafsblocker.data.FOCUS_PREFIX
import com.nafsblocker.data.FOCUS_DELETE_PREFIX
import com.nafsblocker.data.TimeDelayManager
import com.nafsblocker.data.TimeDelayRules

@Composable
fun TimeDelayScreen(vm: MainViewModel) {
    val requests by vm.requests.collectAsStateWithLifecycle()
    val items by vm.allItems.collectAsStateWithLifecycle()
    val now by rememberNow()
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Pending requests", style = MaterialTheme.typography.headlineSmall) }
        item { ClockWarning("Clock change detected. TimeDelay countdowns are paused/locked until device time returns to normal.") }
        if (requests.isEmpty()) item { Text("No pending requests. Your protections stay as they are.") }
        items(requests, key = { it.featureKey }) { r ->
            val changed = r.featureKey.removePrefix(TimeDelayRules.CHANGE_PREFIX)
            val title = if (changed != r.featureKey) "Shorten wait time: " + waitName(changed)
                else Feature.entries.find { it.key == r.featureKey }?.let { "Turn off ${it.title}" }
                ?: if (r.featureKey.startsWith(FOCUS_DELETE_PREFIX)) "Delete Focus Mode schedule"
                else if (r.featureKey.startsWith(FOCUS_PREFIX)) "Turn off or loosen Focus Mode"
                else if (r.featureKey.startsWith(TimeDelayManager.LIMIT_PREFIX))
                    "Change limit: " + r.featureKey.removePrefix(TimeDelayManager.LIMIT_PREFIX) + " (finish in Time Limit)"
                else "Delete " + (items.find { TimeDelayManager.DELETE_PREFIX + it.id == r.featureKey }?.value ?: "rule")
            NafsCard {
                Column {
                    Text(title)
                    Text(clock(r.remainingMs), style = MaterialTheme.typography.displaySmall)
                    if (TimeDelayManager.isUnlocked(r) && !r.featureKey.startsWith(TimeDelayManager.LIMIT_PREFIX)) Button(onClick = { vm.confirm(r.featureKey) }) { Text("Confirm Action") }
                    OutlinedButton(onClick = { vm.cancel(r.featureKey) }) { Text("Cancel Request") }
                }
            }
        }
        item { DeveloperCard() }
    }
}

private fun waitName(key: String) = Feature.entries.find { it.key == key }?.title
    ?: if (key == TimeDelayRules.BLOCK_LIST_KEY) "Block list"
    else if (key.startsWith(FOCUS_PREFIX)) "Focus Mode schedule"
    else "Time limit for " + key.removePrefix(TimeDelayManager.LIMIT_PREFIX)
