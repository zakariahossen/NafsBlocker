package com.nafsblocker.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import com.nafsblocker.ui.theme.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nafsblocker.data.BlockType
import com.nafsblocker.data.TimeDelayManager
import com.nafsblocker.data.TimeDelayRules

@Composable
fun BlockListScreen(vm: MainViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    val type = BlockType.entries[tab]
    val titles = listOf("Apps", "Websites", "Keywords")
    val hints = listOf("", "Domain, e.g. example.com", "Keyword")
    val flow = remember(type) { vm.items(type) }
    val items by flow.collectAsStateWithLifecycle(emptyList())

    var gate by remember { mutableStateOf<Long?>(null) }
    val apps by vm.apps.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadApps() }
    val names = apps.orEmpty().associate { it.packageName.lowercase() to it.appName }

    Box(Modifier.fillMaxSize()) {
        Column {
            TabRow(selectedTabIndex = tab, containerColor = Color.White,
                modifier = Modifier.padding(16.dp).clip(RoundedCornerShape(16.dp))) {
                titles.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
            }
            val allItems by vm.allItems.collectAsStateWithLifecycle()
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Wait to delete a rule", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                WaitTimePill(vm, TimeDelayRules.BLOCK_LIST_KEY, allItems.isNotEmpty())
            }
            if (items.isEmpty()) Text("Nothing here yet. Tap + to add one.", Modifier.padding(24.dp))
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp)) {
                items(items, key = { it.id }) { item ->
                    PillItem(
                        headlineContent = { Text(names[item.value] ?: item.value) },
                        supportingContent = if (item.value in names) { { Text(item.value) } } else null,
                        trailingContent = {
                            IconButton(onClick = { gate = item.id }) { Icon(Icons.Default.Delete, "Delete ${item.value}") }
                        }
                    )
                }
            }
        }
        FloatingActionButton(onClick = { text = ""; adding = true }, Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
            Icon(Icons.Default.Add, "Add")
        }
    }
    if (adding && type == BlockType.APP) AppPicker(vm, items, { gate = it }) { adding = false }
    else if (adding) AlertDialog(
        onDismissRequest = { adding = false },
        title = { Text("Add to ${titles[tab]}") },
        text = { OutlinedTextField(text, { text = it }, label = { Text(hints[tab]) }, singleLine = true) },
        confirmButton = {
            TextButton(onClick = { vm.add(type, text); adding = false }, enabled = text.isNotBlank()) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } }
    )
    gate?.let { id -> GateDialog(vm, TimeDelayManager.DELETE_PREFIX + id, "Delete this rule") { gate = null } }
}
