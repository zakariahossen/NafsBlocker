package com.nafsblocker.ui

import androidx.compose.material.icons.filled.Lock
import com.nafsblocker.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nafsblocker.data.Feature
import com.nafsblocker.permissions.AppPermission
import com.nafsblocker.permissions.PermissionsHelper

@Composable
fun OnboardingScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableIntStateOf(0) }
    var granted by remember { mutableStateOf(emptySet<AppPermission>()) }
    LifecycleResumeEffect(Unit) {
        granted = AppPermission.entries.filter { it.isGranted(context) }.toSet()
        onPauseOrDispose { }
    }
    val titles = listOf("Welcome", "Core permissions", "Accountability")

    @Composable
    fun row(title: String, done: Boolean, onClick: () -> Unit) = PillItem(
        headlineContent = { Text(title) },
        trailingContent = {
            if (done) Text("✓", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.headlineSmall)
            else TextButton(onClick = onClick) { Text("Turn on") }
        }
    )

    Scaffold(containerColor = androidx.compose.ui.graphics.Color.Transparent) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(24.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                IconBadge(androidx.compose.material.icons.Icons.Default.Lock)
                Text("Step ${step + 1} of 3", color = MaterialTheme.colorScheme.primary)
                Text(titles[step], style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(16.dp))
                NafsCard { when (step) {
                    0 -> Text("Nafs Blocker works entirely on this phone. It has no servers and no internet permission.")
                    1 -> {
                        Text("Blocking needs these. If Android says \"Restricted setting\", open App info, tap ⋮ and allow restricted settings.")
                        RestrictedSettingsCard(AppPermission.ACCESSIBILITY in granted)
                        listOf(AppPermission.ACCESSIBILITY, AppPermission.OVERLAY, AppPermission.BATTERY, AppPermission.NOTIFICATIONS).forEach { p ->
                            row(p.title, p in granted) { PermissionsHelper.open(context, p) }
                        }
                    }
                    else -> {
                        Text("Optional. Turning these off later means waiting: 3 days by default, or 24 hours for new-app blocking.")
                        row(Feature.UNINSTALL.title, Feature.UNINSTALL in settings.enabled) {
                            if (AppPermission.DEVICE_ADMIN in granted) vm.enable(Feature.UNINSTALL)
                            else PermissionsHelper.open(context, AppPermission.DEVICE_ADMIN)
                        }
                        listOf(Feature.BROWSERS, Feature.NEW_APPS).forEach { f ->
                            row(f.title, f in settings.enabled) { vm.enable(f) }
                        }
                    }
                }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { step-- }, enabled = step > 0) { Text("Back") }
                Button(onClick = { if (step < 2) step++ else vm.completeOnboarding() }) {
                    Text(if (step < 2) "Next" else "Finish")
                }
            }
        }
    }
}
