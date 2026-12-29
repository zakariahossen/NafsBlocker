package com.nafsblocker.ui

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

@Composable
fun BlockListScreen(vm: MainViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    val type = BlockType.entries[tab]
    val titles = listOf("Apps", "Websites", "Keywords")
    val hints = listOf("Package name, e.g. com.example.app", "Domain, e.g. example.com", "Keyword")
    val flow = remember(type) { vm.items(type) }
    val items by flow.collectAsStateWithLifecycle(emptyList())

    Box(Modifier.fillMaxSize()) {
        Column {
            TabRow(selectedTabIndex = tab) {
                titles.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
            }
            if (items.isEmpty()) Text("Nothing here yet. Tap + to add one.", Modifier.padding(24.dp))
            LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                items(items, key = { it.id }) { item ->
                    ListItem(
                        headlineContent = { Text(item.value) },
                        trailingContent = {
                            IconButton(onClick = { vm.delete(item) }) { Icon(Icons.Default.Delete, "Delete ${item.value}") }
                        }
                    )
                }
            }
        }
        FloatingActionButton(onClick = { text = ""; adding = true }, Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
            Icon(Icons.Default.Add, "Add")
        }
    }
    if (adding) AlertDialog(
        onDismissRequest = { adding = false },
        title = { Text("Add to ${titles[tab]}") },
        text = { OutlinedTextField(text, { text = it }, label = { Text(hints[tab]) }, singleLine = true) },
        confirmButton = {
            TextButton(onClick = { vm.add(type, text); adding = false }, enabled = text.isNotBlank()) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } }
    )
}
