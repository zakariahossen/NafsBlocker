package com.nafsblocker.ui

import com.nafsblocker.ui.theme.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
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

private val featureCards = listOf(
    Feature.FB_REELS to "Keeps Facebook working, blocks only Reels",
    Feature.IG_REELS to "Keeps Instagram working, blocks only Reels",
    Feature.YT_SHORTS to "Keeps YouTube working, blocks only Shorts",
    Feature.TG_SEARCH to "Blocks Telegram's search screen"
)

private fun duration(m: Int) = if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"

@Composable
fun TimeManagerScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val limits by vm.limits.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    var gate by remember { mutableStateOf<Feature?>(null) }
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
        item { Text("Short videos and search", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium) }
        items(featureCards) { (f, note) ->
            NafsCard {
                PillItem(
                    headlineContent = { Text(f.title) },
                    supportingContent = { Text(note) },
                    trailingContent = {
                        Switch(checked = f in settings.enabled, onCheckedChange = { if (it) vm.enable(f) else gate = f })
                    }
                )
            }
        }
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
                }
            }
        }
    }

    gate?.let { GateDialog(vm, it.key, "Turn off ${it.title}") { gate = null } }
    if (picking) AppPicker(vm, emptyList(), {}, onPick = { editing = it; picking = false }) { picking = false }
    editing?.let { pkg -> LimitDialog(vm, pkg, limits.find { it.packageName == pkg }) { editing = null } }
}

@Composable
private fun LimitDialog(vm: MainViewModel, pkg: String, current: AppTimeLimit?, onClose: () -> Unit) {
    var minutes by remember(pkg) { mutableIntStateOf(current?.dailyLimitMinutes ?: 30) }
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
            Column {
                stepper("${minutes / 60} hours", 60)
                stepper("${minutes % 60} minutes", 5)
                if (current != null) Text(when {
                    unlocked -> "The wait is over. You can raise or delete this limit."
                    request != null -> "Locked: ${clock(request.unlocksAt - now)} remaining"
                    else -> "Lowering is instant. Raising or deleting takes 24 hours."
                })
                if (request != null) TextButton(onClick = { vm.cancel(key) }) { Text("Cancel Request") }
                if (current != null) TextButton(
                    enabled = request == null || unlocked,
                    onClick = { vm.changeLimit(pkg, null); if (unlocked) onClose() }
                ) { Text(if (unlocked) "Delete limit" else "Request delete (24h)") }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !looser || request == null || unlocked,
                onClick = { vm.changeLimit(pkg, minutes); if (!looser || unlocked) onClose() }
            ) { Text(if (looser && !unlocked) "Start 24-hour wait" else "Save") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Close") } }
    )
}
