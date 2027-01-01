package com.nafsblocker.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nafsblocker.data.TimeDelayManager
import kotlinx.coroutines.delay

@Composable
fun rememberNow(): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) { delay(1000L); value = System.currentTimeMillis() }
}

fun clock(ms: Long): String {
    val s = (ms.coerceAtLeast(0) + 999) / 1000
    return "%02d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60)
}

@Composable
fun GateDialog(vm: MainViewModel, key: String, title: String, onConfirm: () -> Unit = { vm.confirm(key) }, onClose: () -> Unit) {
    val requests by vm.requests.collectAsStateWithLifecycle()
    val now by rememberNow()
    val request = requests.find { it.featureKey == key }
    val unlocked = now >= 0 && TimeDelayManager.isUnlocked(request)
    val minutes = (((request?.unlocksAt ?: now) - now).coerceAtLeast(0) + 59_999) / 60_000

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Text(when {
                request == null -> "This needs a 24-hour wait. Protection stays on until the wait ends and you confirm."
                unlocked -> "The 24-hour wait is over. You can confirm now."
                else -> "${minutes / 60}h ${minutes % 60}m remaining"
            })
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    request == null -> vm.requestDisable(key)
                    unlocked -> { onConfirm(); onClose() }
                    else -> onClose()
                }
            }) { Text(if (request == null) "Start 24-hour wait" else if (unlocked) "Confirm Disable / Delete" else "Close") }
        },
        dismissButton = {
            TextButton(onClick = { if (request != null) vm.cancel(key); onClose() }) {
                Text(if (request == null) "Keep protected" else "Cancel Request")
            }
        }
    )
}
