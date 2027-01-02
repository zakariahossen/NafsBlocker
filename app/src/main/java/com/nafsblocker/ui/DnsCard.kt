package com.nafsblocker.ui

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import com.nafsblocker.ui.theme.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.nafsblocker.permissions.PrivateDns

@Composable
fun DnsCard(enabled: Boolean, pending: Boolean, waitTime: @Composable () -> Unit, onToggle: (Boolean) -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var active by remember { mutableStateOf(PrivateDns.isActive(context)) }
    LifecycleResumeEffect(Unit) {
        active = PrivateDns.isActive(context)
        onPauseOrDispose { }
    }
    NafsCard {
            CardHeader(Icons.Default.Info, "DNS Protection") {
                Text(if (active) "● Active" else "● Not set", color = if (active) DotOk else Muted)
            }
            OutlinedCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(PrivateDns.HOST, Modifier.weight(1f))
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(PrivateDns.HOST))
                        Toast.makeText(context, "Copied!", Toast.LENGTH_SHORT).show()
                    }) { Text("Copy") }
                }
            }
            Text("1. Tap Open Private DNS Settings.\n2. Go to Private DNS (usually under Network & internet or More connection settings).\n3. Select Private DNS provider hostname.\n4. Paste ${PrivateDns.HOST} and tap Save.")
            Button(onClick = { PrivateDns.openSettings(context) }) { Text("Open Private DNS Settings") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Protect DNS Settings")
                    Text(if (pending) "Disable requested. Tap the switch for status." else "Optional. Set the DNS first.",
                        style = MaterialTheme.typography.bodySmall)
                    waitTime()
                }
                Switch(checked = enabled, onCheckedChange = onToggle)
            }
        }
}
