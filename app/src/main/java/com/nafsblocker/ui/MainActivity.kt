package com.nafsblocker.ui

import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.nafsblocker.permissions.AccessibilityRestoreHelper
import com.nafsblocker.permissions.OwnerMode
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import com.nafsblocker.ui.theme.*
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.*

class MainActivity : ComponentActivity() {
    override fun onResume() {
        super.onResume()
        AccessibilityRestoreHelper.tryRestoreAccessibilityService(this)
        lifecycleScope.launch { OwnerMode.apply(applicationContext) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContent {
            NafsTheme {
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFEAF7F2), Canvas)))) { AppNav() }
            }
        }
    }
}

@Composable
private fun AppNav(vm: MainViewModel = viewModel()) {
    val done by vm.onboarded.collectAsStateWithLifecycle()
    if (done == null) return
    if (done == false) {
        OnboardingScreen(vm)
        return
    }
    val nav = rememberNavController()
    val current = nav.currentBackStackEntryAsState().value?.destination?.route
    val tabs = listOf(
        Triple("dashboard", "Dashboard", Icons.Default.Home),
        Triple("blocklist", "Block list", Icons.Default.Lock),
        Triple("time", "Time Limit", Icons.Default.PlayArrow),
        Triple("delay", "Time delay", Icons.Default.DateRange)
    )
    Scaffold(containerColor = Color.Transparent, bottomBar = {
        Column {
        HorizontalDivider(color = Color(0xFFDCEBE5))
        NavigationBar(containerColor = Color.White) {
            tabs.forEach { (route, label, icon) ->
                NavigationBarItem(
                    selected = current == route,
                    onClick = {
                        nav.navigate(route) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = { Icon(icon, contentDescription = null) },
                    label = { Text(label, maxLines = 1, fontWeight = if (current == route) FontWeight.Bold else FontWeight.Normal) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Emerald, selectedTextColor = Emerald, indicatorColor = Mint,
                        unselectedIconColor = Muted, unselectedTextColor = Muted
                    )
                )
            }
        }
        }
    }) { pad ->
        NavHost(nav, startDestination = "dashboard", modifier = Modifier.padding(pad)) {
            composable("dashboard") { DashboardScreen(vm) }
            composable("blocklist") { BlockListScreen(vm) }
            composable("time") { TimeManagerScreen(vm) }
            composable("delay") { TimeDelayScreen(vm) }
        }
    }
}
