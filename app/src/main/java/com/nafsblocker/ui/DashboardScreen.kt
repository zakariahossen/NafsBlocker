package com.nafsblocker.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nafsblocker.data.Feature
import com.nafsblocker.permissions.AppPermission
import com.nafsblocker.permissions.PermissionsHelper
import com.nafsblocker.ui.theme.*
import java.text.DateFormat
import java.util.Date

@Composable
fun DashboardScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val requests by vm.requests.collectAsStateWithLifecycle()
    val recent by vm.recentBlocks.collectAsStateWithLifecycle()
    var gate by remember { mutableStateOf<Feature?>(null) }
    var granted by remember { mutableStateOf(AppPermission.entries.filter { it.isGranted(context) }.toSet()) }
    LifecycleResumeEffect(Unit) {
        granted = AppPermission.entries.filter { it.isGranted(context) }.toSet()
        onPauseOrDispose { }
    }
    val core = Feature.entries.take(4)
    val shortForm = setOf(Feature.FB_REELS, Feature.IG_REELS, Feature.YT_SHORTS, Feature.TG_SEARCH)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (settings.onboardingCompleted && (AppPermission.ACCESSIBILITY !in granted || settings.safeModeBoot)) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Protection Paused: Accessibility Service was disabled (or device booted in Safe Mode). Re-enable to restore blocking.")
                    Button(onClick = {
                        vm.clearSafeMode()
                        PermissionsHelper.open(context, AppPermission.ACCESSIBILITY)
                    }) { Text("Restore Protection") }
                }
            }
        }
        item { RestrictedSettingsCard(AppPermission.ACCESSIBILITY in granted) }
        item {
            NafsCard {
                Text("Nafs Blocker", style = MaterialTheme.typography.headlineSmall)
                Text("${granted.size} of ${AppPermission.entries.size} permissions · ${settings.enabled.count { it in core }} of 4 protections on", color = Muted)
            }
        }
        item {
            NafsCard {
                CardHeader(Icons.Default.CheckCircle, "Permissions") {
                    TextButton(onClick = {
                        val missing = AppPermission.entries.firstOrNull { it !in granted }
                        if (missing != null) PermissionsHelper.open(context, missing) else PermissionsHelper.openAppInfo(context)
                    }) { Text("Open settings") }
                }
                AppPermission.entries.forEach { p ->
                    val ok = p in granted
                    PillItem(
                        headlineContent = { Text(p.title) },
                        modifier = Modifier.clickable { PermissionsHelper.open(context, p) },
                        trailingContent = {
                            Text(if (ok) "● Granted" else "● Required", color = if (ok) DotOk else DotPending,
                                style = MaterialTheme.typography.labelMedium)
                        }
                    )
                }
                DeviceSurvivalCard()
            }
        }
        item {
            NafsCard {
                CardHeader(Icons.Default.Lock, "Protections")
                core.forEach { f ->
                    val pending = requests.any { it.featureKey == f.key }
                    PillItem(
                        headlineContent = { Text(f.title) },
                        supportingContent = if (pending) { { Text("Disable requested. Tap the switch for status.") } } else null,
                        trailingContent = {
                            Switch(checked = f in settings.enabled, onCheckedChange = { on ->
                                if (!on) gate = f
                                else if (f == Feature.UNINSTALL && !AppPermission.DEVICE_ADMIN.isGranted(context))
                                    PermissionsHelper.open(context, AppPermission.DEVICE_ADMIN)
                                else vm.enable(f)
                            })
                        }
                    )
                }
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("Recent blocks", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
                    if (recent.isNotEmpty()) TextButton(onClick = { vm.clearLog() }) { Text("Clear log") }
                }
                if (recent.isEmpty()) Text("Nothing has been blocked yet.", color = Muted)
                recent.forEach { b ->
                    val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(b.timestamp))
                    PillItem(
                        headlineContent = { Text(b.matchedValue) },
                        supportingContent = { Text("${b.type} · ${b.source} · $time") }
                    )
                }
            }
        }
        item {
            NafsCard {
                CardHeader(Icons.Default.PlayArrow, "Short Videos & Search")
                Feature.entries.filter { it in shortForm }.forEach { f ->
                    val pending = requests.any { it.featureKey == f.key }
                    PillItem(
                        headlineContent = { Text(f.title) },
                        supportingContent = if (pending) { { Text("Disable requested. Tap the switch for status.") } } else null,
                        trailingContent = {
                            Switch(checked = f in settings.enabled, onCheckedChange = { on ->
                                if (on) vm.enable(f) else gate = f
                            })
                        }
                    )
                }
            }
        }
        item {
            DnsCard(Feature.DNS in settings.enabled, requests.any { it.featureKey == Feature.DNS.key }) { on ->
                if (on) vm.enable(Feature.DNS) else gate = Feature.DNS
            }
        }
    }
    gate?.let { GateDialog(vm, it.key, "Turn off ${it.title}") { gate = null } }
}
