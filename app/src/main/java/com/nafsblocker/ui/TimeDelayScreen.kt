package com.nafsblocker.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nafsblocker.data.Feature
import kotlinx.coroutines.delay

@Composable
fun TimeDelayScreen(vm: MainViewModel) {
    val requests by vm.requests.collectAsStateWithLifecycle()
    val now by produceState(System.currentTimeMillis()) {
        while (true) { value = System.currentTimeMillis(); delay(1000) }
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Pending disable requests", style = MaterialTheme.typography.headlineSmall) }
        if (requests.isEmpty()) item { Text("No pending requests. Your protections stay as they are.") }
        items(requests, key = { it.featureKey }) { r ->
            val s = ((r.unlocksAt - now) / 1000).coerceAtLeast(0)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(Feature.entries.find { it.key == r.featureKey }?.title ?: r.featureKey)
                    Text("%02d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60), style = MaterialTheme.typography.displaySmall)
                    OutlinedButton(onClick = { vm.cancel(r.featureKey) }) { Text("Cancel request") }
                }
            }
        }
    }
}
