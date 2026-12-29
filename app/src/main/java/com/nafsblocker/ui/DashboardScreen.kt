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

@Composable
fun DashboardScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val requests by vm.requests.collectAsStateWithLifecycle()
    var granted by remember { mutableStateOf(emptySet<AppPermission>()) }
    LifecycleResumeEffect(Unit) {
        granted = AppPermission.entries.filter { it.isGranted(context) }.toSet()
        onPauseOrDispose { }
    }
    val missing = AppPermission.entries.size - granted.size

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Card(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text(if (missing == 0) "Setup complete" else "Setup needed", style = MaterialTheme.typography.headlineSmall)
                    Text("${granted.size} of 4 permissions granted, ${settings.enabled.size} of 4 protections on")
                    Text(if (AppPermission.ACCESSIBILITY in granted && AppPermission.OVERLAY in granted) "Blocking service is ready."
                        else "Blocking needs the accessibility service and display over other apps.", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { Text("Permissions", style = MaterialTheme.typography.titleMedium) }
        items(AppPermission.entries) { p ->
            val ok = p in granted
            ListItem(
                headlineContent = { Text(p.title) },
                supportingContent = { Text(if (ok) "● Granted" else "○ Not granted",
                    color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error) },
                trailingContent = { TextButton(onClick = { context.startActivity(p.intent(context)) }) { Text("Open settings") } }
            )
        }
        item { Text("Protections", style = MaterialTheme.typography.titleMedium) }
        items(Feature.entries) { f ->
            val pending = requests.any { it.featureKey == f.key }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(f.title)
                    if (pending) Text("Turns off after the 24-hour wait", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = f in settings.enabled, onCheckedChange = { vm.toggle(f, it) })
            }
        }
    }
}
