package com.nafsblocker.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nafsblocker.data.Feature
import com.nafsblocker.permissions.AppPermission
import com.nafsblocker.permissions.PermissionsHelper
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
    val missing = AppPermission.entries.size - granted.size

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (settings.onboardingCompleted && (AppPermission.ACCESSIBILITY !in granted || settings.safeModeBoot)) item {
            Card(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Protection Paused: Accessibility Service was disabled (or device booted in Safe Mode). Re-enable to restore blocking.")
                    Button(onClick = {
                        vm.clearSafeMode()
                        PermissionsHelper.open(context, AppPermission.ACCESSIBILITY)
                    }) { Text("Restore Protection") }
                }
            }
        }
        item {
            Card(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(if (missing == 0) "Setup complete" else "Setup needed", style = MaterialTheme.typography.headlineSmall)
                    Text("${granted.size} of ${AppPermission.entries.size} permissions granted, ${settings.enabled.size} of 4 protections on")
                    Text(if (AppPermission.ACCESSIBILITY in granted && AppPermission.OVERLAY in granted) "Blocking service is ready."
                        else "Blocking needs the accessibility service and display over other apps.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { RestrictedSettingsCard(AppPermission.ACCESSIBILITY in granted) }
        item { Text("Permissions", style = MaterialTheme.typography.titleMedium) }
        items(AppPermission.entries) { p ->
            val ok = p in granted
            ListItem(
                headlineContent = { Text(p.title) },
                supportingContent = { Text(if (ok) "● Granted" else "○ Not granted",
                    color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) },
                trailingContent = { TextButton(onClick = { PermissionsHelper.open(context, p) }) {
                    Text(if (p == AppPermission.BATTERY) "Disable Battery Optimization" else "Open settings")
                } }
            )
        }
        item { DeviceSurvivalCard() }
        item { Text("Protections", style = MaterialTheme.typography.titleMedium) }
        items(Feature.entries) { f ->
            val pending = requests.any { it.featureKey == f.key }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(f.title)
                    if (pending) Text("Disable requested. Tap the switch for status.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = f in settings.enabled, onCheckedChange = { on ->
                    if (!on) gate = f
                    else if (f == Feature.UNINSTALL && !AppPermission.DEVICE_ADMIN.isGranted(context))
                        PermissionsHelper.open(context, AppPermission.DEVICE_ADMIN)
                    else vm.enable(f)
                })
            }
        }
        item { Text("Recent blocks", style = MaterialTheme.typography.titleMedium) }
        if (recent.isEmpty()) item { Text("Nothing has been blocked yet.") }
        else item { TextButton(onClick = { vm.clearLog() }) { Text("Clear log") } }
        items(recent, key = { it.id }) { b ->
            val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(b.timestamp))
            ListItem(
                headlineContent = { Text(b.matchedValue) },
                supportingContent = { Text("${b.type} · ${b.source} · $time") }
            )
        }
    }
    gate?.let { GateDialog(vm, it.key, "Turn off ${it.title}") { gate = null } }
}
