package com.nafsblocker.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nafsblocker.data.TimeDelayManager
import com.nafsblocker.data.TimeDelayRules
import kotlinx.coroutines.delay

@Composable
fun rememberNow(): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) { delay(1000L); value = System.currentTimeMillis() }
}

fun clock(ms: Long): String {
    val s = (ms.coerceAtLeast(0) + 999) / 1000
    val time = "%02d:%02d:%02d".format(s % 86_400 / 3600, s % 3600 / 60, s % 60)
    return if (s >= 86_400) "${s / 86_400}d $time" else time
}

@Composable
fun GateDialog(vm: MainViewModel, key: String, title: String, onConfirm: () -> Unit = { vm.confirm(key) }, onClose: () -> Unit) {
    val requests by vm.requests.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val wait = TimeDelayRules.label(TimeDelayRules.hours(key, settings.delayHours))
    val now by rememberNow()
    val request = requests.find { it.featureKey == key }
    val unlocked = now >= 0 && TimeDelayManager.isUnlocked(request)

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Text(when {
                request == null -> "You will need to wait $wait. Protection stays on until the wait ends and you confirm."
                unlocked -> "The wait is over. You can confirm now."
                else -> "${clock(request.remainingMs)} remaining"
            })
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    request == null -> vm.requestDisable(key)
                    unlocked -> { onConfirm(); onClose() }
                    else -> onClose()
                }
            }) { Text(if (request == null) "Start $wait wait" else if (unlocked) "Confirm Disable / Delete" else "Close") }
        },
        dismissButton = {
            TextButton(onClick = { if (request != null) vm.cancel(key); onClose() }) {
                Text(if (request == null) "Keep protected" else "Cancel Request")
            }
        }
    )
}
