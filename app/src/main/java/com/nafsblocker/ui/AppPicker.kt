package com.nafsblocker.ui

import com.nafsblocker.ui.theme.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nafsblocker.data.BlockType
import com.nafsblocker.data.BlockedItem

@Composable
fun AppPicker(vm: MainViewModel, blocked: List<BlockedItem>, onUnblock: (Long) -> Unit, onPick: ((String) -> Unit)? = null, selected: Set<String> = emptySet(), pickLabel: String = "Set limit", onClose: () -> Unit) {
    val apps by vm.apps.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.loadApps() }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (onPick == null) "Choose apps to block" else "Choose an app", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onClose) { Text("Done") }
                }
                OutlinedTextField(query, { query = it }, label = { Text("Search apps") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
                val list = apps
                if (list == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
                else if (list.isEmpty()) Text("Could not load any apps.", Modifier.padding(16.dp))
                else LazyColumn {
                    val shown = list.filter {
                        it.appName.contains(query, true) || it.packageName.contains(query, true)
                    }
                    items(shown, key = { it.packageName }) { app ->
                        val rule = blocked.find { it.value == app.packageName.lowercase() }
                        val icon = remember(app.packageName) { app.icon?.toBitmap(96, 96)?.asImageBitmap() }
                        PillItem(
                            leadingContent = {
                                if (icon != null) Image(icon, null, Modifier.size(40.dp)) else Spacer(Modifier.size(40.dp))
                            },
                            headlineContent = { Text(app.appName) },
                            supportingContent = { Text(app.packageName) },
                            trailingContent = {
                                if (onPick != null) TextButton(onClick = { onPick(app.packageName) }) { Text(if (app.packageName in selected) "✓ Allowed" else pickLabel) }
                                else Switch(checked = rule != null, onCheckedChange = { on ->
                                    if (on) vm.add(BlockType.APP, app.packageName) else rule?.let { onUnblock(it.id) }
                                })
                            }
                        )
                    }
                }
            }
        }
    }
}
