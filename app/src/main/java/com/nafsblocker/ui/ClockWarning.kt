package com.nafsblocker.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nafsblocker.data.ClockIntegrityManager
import com.nafsblocker.ui.theme.*

/** Shows nothing while the clock is fine. */
@Composable
fun ClockWarning(message: String) {
    val clockState by ClockIntegrityManager.state.collectAsStateWithLifecycle()
    if (!clockState.clockTamperDetected) return
    Surface(
        Modifier.fillMaxWidth(), RoundedCornerShape(15.dp), Mint, Ink,
        border = BorderStroke(1.dp, DotPending)
    ) {
        Column(Modifier.padding(14.dp), Arrangement.spacedBy(4.dp)) {
            Text(message, style = MaterialTheme.typography.titleSmall)
            Text(
                "Turn on automatic date, time and time zone. If the new time is correct, " +
                    "this clears after 24 hours of the phone being on.",
                style = MaterialTheme.typography.bodySmall, color = Muted
            )
        }
    }
}
