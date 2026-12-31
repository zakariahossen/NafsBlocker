package com.nafsblocker.ui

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

private val Colors = darkColorScheme(
    primary = Color(0xFF4FD1A5), onPrimary = Color(0xFF00382A),
    primaryContainer = Color(0xFF0F4A3A), onPrimaryContainer = Color(0xFFC4F5E3),
    secondary = Color(0xFF5EC4C0), secondaryContainer = Color(0xFF17403E),
    background = Color(0xFF0B1413), surface = Color(0xFF0B1413),
    surfaceContainer = Color(0xFF122120), surfaceContainerHighest = Color(0xFF1B2F2D)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        setContent { MaterialTheme(colorScheme = Colors) { AppNav() } }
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
        Triple("delay", "Time delay", Icons.Default.DateRange)
    )
    Scaffold(bottomBar = {
        NavigationBar {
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
                    label = { Text(label) }
                )
            }
        }
    }) { pad ->
        NavHost(nav, startDestination = "dashboard", modifier = Modifier.padding(pad)) {
            composable("dashboard") { DashboardScreen(vm) }
            composable("blocklist") { BlockListScreen(vm) }
            composable("delay") { TimeDelayScreen(vm) }
        }
    }
}
