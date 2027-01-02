package com.nafsblocker.ui

import androidx.compose.foundation.text.selection.SelectionContainer
import com.nafsblocker.permissions.AccessibilityRestoreHelper
import com.nafsblocker.permissions.OwnerMode
import com.nafsblocker.service.XiaomiPowerGuard
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nafsblocker.permissions.PermissionsHelper

fun isSideloaded(context: Context): Boolean = try {
    val pm = context.packageManager
    val installer = if (Build.VERSION.SDK_INT >= 30)
        pm.getInstallSourceInfo(context.packageName).installingPackageName
    else @Suppress("DEPRECATION") pm.getInstallerPackageName(context.packageName)
    installer != "com.android.vending"
} catch (e: Exception) {
    true
}

@Composable
fun RestrictedSettingsCard(accessibilityGranted: Boolean) {
    val context = LocalContext.current
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || accessibilityGranted || !isSideloaded(context)) return
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Accessibility toggle greyed out? Go to App Info -> three dots -> Allow restricted settings, then come back and enable Accessibility.")
            Button(onClick = { PermissionsHelper.openAppInfo(context) }) { Text("Open App Info") }
        }
    }
}

@Composable
fun DeviceSurvivalCard(uninstallProtectionOn: Boolean, controlCenterLocked: Boolean, onLockControlCenter: () -> Unit) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(false) }
    val steps = when (Build.MANUFACTURER.lowercase()) {
        "xiaomi", "redmi", "poco" -> "1. App info: turn on Autostart.\n2. Battery saver: choose No restrictions.\n3. Open Recents, long-press Nafs Blocker and tap the lock."
        "samsung" -> "1. App info > Battery: choose Unrestricted.\n2. Battery settings > Background usage limits: remove Nafs Blocker from Sleeping apps and Deep sleeping apps."
        "oneplus", "oppo", "realme" -> "1. App info > Battery: choose Don't optimize, or allow background activity.\n2. Open Recents, open the app's menu and tap Lock."
        else -> "Set the app's battery use to Unrestricted."
    }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
            TextButton(onClick = { open = !open }) { Text("Device Survival Setup " + if (open) "▲" else "▼") }
            if (open) {
                Text(steps)
                Text("Menu names vary by software version. If Uninstall protection is on, App info stays locked.",
                    style = MaterialTheme.typography.bodySmall)
                Button(onClick = { PermissionsHelper.openAppInfo(context) }) { Text("Open App Info") }
                if (XiaomiPowerGuard.isXiaomi()) {
                    HideBatterySaverSteps(uninstallProtectionOn, controlCenterLocked, onLockControlCenter)
                    val restore = AccessibilityRestoreHelper.hasWriteSecureSettings(context)
                    Text("Optional, once, from a computer. Auto-restore: " + if (restore) "Enabled" else "Not granted")
                    SelectionContainer { Text("adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS") }
                    Text("Strongest (read the warnings first). Owner mode: " + if (OwnerMode.isActive(context)) "Active" else "Off")
                    SelectionContainer { Text("adb shell dpm set-device-owner ${context.packageName}/.service.NafsDeviceAdminReceiver") }
                }
            }
        }
    }
}

@Composable
private fun HideBatterySaverSteps(uninstallProtectionOn: Boolean, locked: Boolean, onLock: () -> Unit) {
    val context = LocalContext.current
    Text("Hide Ultra Battery Saver", style = MaterialTheme.typography.titleSmall)
    Text(
        "1. Swipe down from the top-right to open Control Center.\n" +
            "2. Tap the Edit (pencil) button.\n" +
            "3. Drag Ultra Battery Saver from Active toggles down to Available toggles (hidden), then tap Done.\n" +
            "4. Return to Nafs Blocker and tap \"Lock Control Center Editing\"."
    )
    if (!uninstallProtectionOn || !locked) OutlinedButton(onClick = {
        XiaomiPowerGuard.allowControlCenterEditUntilMs = SystemClock.elapsedRealtime() + 2 * 60_000L
        Toast.makeText(context, "Control Center editing allowed for 2 minutes.", Toast.LENGTH_SHORT).show()
    }) { Text("Temporarily Allow Edit (2 min)") }
    Button(onClick = {
        onLock()
        Toast.makeText(context, "Setup saved.", Toast.LENGTH_SHORT).show()
    }) { Text("Lock Control Center Editing") }
    Text(
        when {
            !uninstallProtectionOn -> "The lock works only while Uninstall protection is on. Turn it on after this."
            locked -> "Control Center editing is locked."
            else -> "Editing is blocked now, except during the 2 minutes you allow."
        },
        style = MaterialTheme.typography.bodySmall
    )
}
