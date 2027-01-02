package com.nafsblocker.ui

import com.nafsblocker.ui.theme.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nafsblocker.data.*
import com.nafsblocker.permissions.AppPermission
import com.nafsblocker.permissions.PermissionsHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun duration(m: Int) = if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"

@Composable
fun TimeManagerScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val limits by vm.limits.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<String?>(null) }
    var usageAllowed by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        usageAllowed = AppPermission.USAGE.isGranted(context)
        refresh++
        vm.loadApps()
        onPauseOrDispose { }
    }
    val usage by produceState(emptyMap<String, Int>(), limits, refresh) {
        value = withContext(Dispatchers.IO) {
            limits.associate { it.packageName to UsageStatsHelper.getTodayUsageMinutes(context, it.packageName) }
        }
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Time Limit", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineSmall) }
        item { FocusModeSection(vm) }
        item { Text("Daily app time limits", style = MaterialTheme.typography.titleMedium) }
        if (!usageAllowed) item {
            NafsCard {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Limits need Usage Access.")
                    Button(onClick = { PermissionsHelper.open(context, AppPermission.USAGE) }) { Text("Grant Usage Access") }
                }
            }
        }
        item { Button(onClick = { picking = true }) { Text("Add App Limit") } }
        items(limits, key = { it.packageName }) { limit ->
            val app = apps?.find { it.packageName == limit.packageName }
            val used = usage[limit.packageName] ?: 0
            NafsCard {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val icon = remember(app) { app?.icon?.toBitmap(96, 96)?.asImageBitmap() }
                    if (icon != null) Image(icon, null, Modifier.size(40.dp))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(app?.appName ?: limit.packageName)
                        LinearProgressIndicator(
                            progress = { (used.toFloat() / limit.dailyLimitMinutes).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("${duration(used)} / ${duration(limit.dailyLimitMinutes)} used today")
                    }
                    TextButton(onClick = { editing = limit.packageName }) { Text("Edit") }
                    IconButton(onClick = { deleting = limit.packageName }) {
                        Icon(Icons.Default.Delete, "Delete limit", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    deleting?.let { pkg ->
        GateDialog(vm, TimeDelayManager.LIMIT_PREFIX + pkg, "Delete this limit", { vm.changeLimit(pkg, null) }) {
            deleting = null
        }
    }
    if (picking) AppPicker(vm, emptyList(), {}, onPick = { editing = it; picking = false }) { picking = false }
    editing?.let { pkg -> LimitDialog(vm, pkg, limits.find { it.packageName == pkg }) { editing = null } }
}

@Composable
private fun LimitDialog(vm: MainViewModel, pkg: String, current: AppTimeLimit?, onClose: () -> Unit) {
    var minutes by remember(pkg) { mutableIntStateOf(current?.dailyLimitMinutes ?: 30) }
    var delayHours by remember(pkg) { mutableStateOf<Int?>(null) }
    val requests by vm.requests.collectAsStateWithLifecycle()
    val now by rememberNow()
    val key = TimeDelayManager.LIMIT_PREFIX + pkg
    val request = requests.find { it.featureKey == key }
    val unlocked = now > 0 && TimeDelayManager.isUnlocked(request)
    val looser = current != null && minutes > current.dailyLimitMinutes

    @Composable
    fun stepper(label: String, step: Int) = Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { minutes = (minutes - step).coerceAtLeast(5) }) { Text("−") }
        Text(label)
        TextButton(onClick = { minutes = (minutes + step).coerceAtMost(23 * 60 + 55) }) { Text("+") }
    }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Daily limit") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                stepper("${minutes / 60} hours", 60)
                stepper("${minutes % 60} minutes", 5)
                if (current != null) Text(when {
                    unlocked -> "The wait is over. You can change this limit."
                    request != null -> "Locked: ${clock(request.remainingMs)} remaining"
                    else -> "Lowering is instant. Raising has to wait."
                })
                if (request != null) TextButton(onClick = { vm.cancel(key) }) { Text("Cancel Request") }
                WaitTimeSection(vm, key, current != null, delayHours) { delayHours = it }
            }
        },
        confirmButton = {
            // While a raise is still waiting, Save can store the wait time but not the new minutes.
            val waiting = looser && request != null && !unlocked
            TextButton(
                enabled = !waiting || delayHours != null,
                onClick = {
                    val changed = current == null || minutes != current.dailyLimitMinutes
                    vm.saveLimit(pkg, minutes.takeIf { changed && !waiting }, delayHours)
                    if (!looser || unlocked || waiting) onClose() else delayHours = null
                }
            ) { Text(if (looser && request == null) "Start wait" else "Save") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}
