package com.throttle.f1.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.throttle.f1.MainViewModel
import com.throttle.f1.ui.components.CustomBackdrop
import com.throttle.f1.ui.components.LiquidGlassCard
import com.throttle.f1.ui.components.RimChip
import com.throttle.f1.ui.screens.AbuDhabiScreen
import com.throttle.f1.ui.screens.CalendarScreen
import com.throttle.f1.ui.screens.GridScreen
import com.throttle.f1.ui.screens.PitWallScreen
import com.throttle.f1.ui.screens.SettingsScreen
import com.throttle.f1.ui.screens.StandingsScreen
import com.throttle.f1.ui.screens.StintsScreen
import com.throttle.f1.ui.theme.ThrottleTheme
import com.throttle.f1.updater.UpdateState

private enum class NavTab(val label: String, val icon: ImageVector) {
    AbuDhabi("Abu Dhabi", Icons.Default.Flag),
    PitWall("Pit Wall", Icons.Default.Speed),
    Stints("Stints", Icons.Default.Layers),
    Standings("Standings", Icons.Default.Groups),
    Calendar("Calendar", Icons.Default.CalendarMonth),
    Settings("Studio", Icons.Default.Tune),
}

@Composable
fun ThrottleApp(vm: MainViewModel) {
    val prefs by vm.preferences.collectAsState()
    val snapshot by vm.snapshot.collectAsState()
    val wsState by vm.wsState.collectAsState()
    val selectedDrivers by vm.selectedDrivers.collectAsState()
    val dossier by vm.dossier.collectAsState()
    val circuits by vm.circuits.collectAsState()
    val standings by vm.standings.collectAsState()
    val calendar by vm.calendar.collectAsState()
    val gridDrivers by vm.gridDrivers.collectAsState()
    val updateState by vm.updateState.collectAsState()
    val syncMessage by vm.syncMessage.collectAsState()

    var activeTab by remember { mutableStateOf(NavTab.AbuDhabi) }
    var showGridInStandings by remember { mutableStateOf(false) }

    ThrottleTheme(prefs = prefs) {
        Box(modifier = Modifier.fillMaxSize()) {
            CustomBackdrop(prefs = prefs)

            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "THROTTLE",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${snapshot?.source ?: "sim"} • $wsState",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (activeTab == NavTab.Standings) {
                                    RimChip(
                                        selected = showGridInStandings,
                                        accentColor = MaterialTheme.colorScheme.primary,
                                        onClick = { showGridInStandings = !showGridInStandings },
                                    ) {
                                        Text(
                                            text = if (showGridInStandings) "Standings" else "Grid",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                                RimChip(
                                    selected = prefs.lowLagMode,
                                    accentColor = Color(0xFF10B981),
                                    onClick = {
                                        vm.updatePreferences {
                                            val next = !it.lowLagMode
                                            it.copy(
                                                lowLagMode = next,
                                                bgMotion = if (next) false else it.bgMotion,
                                            )
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Bolt,
                                        contentDescription = "Low Lag",
                                        tint = if (prefs.lowLagMode) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (prefs.lowLagMode) "Low Lag" else "Fast",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }

                        if (updateState is UpdateState.Available) {
                            val avail = updateState as UpdateState.Available
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 10.dp) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Update v${avail.info.versionName} ready",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF22D3EE),
                                    )
                                    Button(onClick = { vm.downloadAndInstallUpdate() }) {
                                        Text("Update Now")
                                    }
                                }
                            }
                        }
                    }
                },
                bottomBar = {
                    NavigationBar(
                        containerColor = if (prefs.lowLagMode) Color(0xF20C101A) else Color(0xCC0A0E18),
                    ) {
                        NavTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1) },
                            )
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    when (activeTab) {
                        NavTab.AbuDhabi -> AbuDhabiScreen(
                            dossier = dossier,
                            snapshot = snapshot,
                            onLaunchPitWall = { activeTab = NavTab.PitWall },
                            onToggleRecording = { vm.toggleRecording(it) },
                        )
                        NavTab.PitWall -> PitWallScreen(
                            snapshot = snapshot,
                            circuits = circuits,
                            selectedDrivers = selectedDrivers,
                            onToggleDriver = { vm.toggleDriverTelemetry(it) },
                        )
                        NavTab.Stints -> StintsScreen(snapshot = snapshot)
                        NavTab.Standings -> if (showGridInStandings) {
                            GridScreen(drivers = gridDrivers)
                        } else {
                            StandingsScreen(standings = standings)
                        }
                        NavTab.Calendar -> CalendarScreen(races = calendar)
                        NavTab.Settings -> SettingsScreen(
                            prefs = prefs,
                            updateState = updateState,
                            syncMessage = syncMessage,
                            exportedToken = vm.prefsRepo.exportSyncToken(prefs),
                            onUpdatePrefs = { vm.updatePreferences(it) },
                            onResetPrefs = { vm.resetPreferences() },
                            onImportSyncInput = { vm.importSyncInput(it) },
                            onCheckUpdates = { vm.checkForUpdates() },
                            onDownloadInstallUpdate = { vm.downloadAndInstallUpdate() },
                            onInstallDownloadedApk = { vm.installReadyApk() },
                            onSetLiveMode = { vm.setLiveMode(it) },
                        )
                    }
                }
            }
        }
    }
}
