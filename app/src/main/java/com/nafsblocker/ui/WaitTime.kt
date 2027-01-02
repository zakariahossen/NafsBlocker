package com.nafsblocker.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nafsblocker.data.TimeDelayManager
import com.nafsblocker.data.TimeDelayRules
import com.nafsblocker.ui.theme.*

/** Small "Wait: 3 days" pill that opens the picker. */
@Composable
fun WaitTimePill(vm: MainViewModel, key: String, enforced: Boolean) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val rule = TimeDelayRules.ruleFor(key)
    var open by remember { mutableStateOf(false) }
    var chosen by remember { mutableStateOf<Int?>(null) }

    if (rule.fixed) {
        Surface(color = Mint, shape = MaterialTheme.shapes.large) {
            Text("Fixed: ${rule.minHours}h", Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                color = Emerald, style = MaterialTheme.typography.labelMedium)
        }
        return
    }
    AssistChip(
        onClick = { chosen = null; open = true },
        label = { Text("Wait: ${TimeDelayRules.label(TimeDelayRules.hours(key, settings.delayHours))}") }
    )
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Wait time") },
        text = { Column { WaitTimeSection(vm, key, enforced, chosen) { chosen = it } } },
        confirmButton = {
            TextButton(enabled = chosen != null, onClick = {
                chosen?.let { vm.setDelayHours(key, it) }
                open = false
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text("Close") } }
    )
}

/** Preset chips. Nothing is stored here: the caller saves [chosen]. */
@Composable
fun WaitTimeSection(vm: MainViewModel, key: String, enforced: Boolean, chosen: Int?, onChoose: (Int) -> Unit) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val requests by vm.requests.collectAsStateWithLifecycle()
    val now by rememberNow()
    val current = TimeDelayRules.hours(key, settings.delayHours)
    val changeKey = TimeDelayRules.CHANGE_PREFIX + key
    val change = requests.find { it.featureKey == changeKey }

    Text("Wait time", style = MaterialTheme.typography.titleSmall)
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
        TimeDelayRules.ruleFor(key).presets.forEach { hours ->
            FilterChip(
                selected = (chosen ?: current) == hours,
                onClick = { onChoose(hours) },
                label = { Text(TimeDelayRules.label(hours)) }
            )
        }
    }
    if (enforced) Text(
        "A longer wait starts at once. Making it shorter again takes the full current wait.",
        style = MaterialTheme.typography.bodySmall, color = Muted
    )
    if (change != null) {
        val ready = now > 0 && TimeDelayManager.isUnlocked(change)
        Text(
            if (ready) "You can now apply the shorter wait."
            else "Shorter wait requested: ${clock(change.remainingMs)} remaining",
            style = MaterialTheme.typography.bodySmall
        )
        Row {
            if (ready) TextButton(onClick = { vm.confirm(changeKey) }) { Text("Apply") }
            TextButton(onClick = { vm.cancel(changeKey) }) { Text("Cancel Request") }
        }
    }
}
