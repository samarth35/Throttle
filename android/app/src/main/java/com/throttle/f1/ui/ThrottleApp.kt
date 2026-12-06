package com.throttle.f1.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.throttle.f1.MainViewModel
import com.throttle.f1.ui.backdrop.backdrops.layerBackdrop
import com.throttle.f1.ui.backdrop.backdrops.rememberLayerBackdrop
import com.throttle.f1.ui.components.CustomBackdrop
import com.throttle.f1.ui.components.DockTabItem
import com.throttle.f1.ui.components.FloatingDockScrollConnection
import com.throttle.f1.ui.components.FloatingGlassDock
import com.throttle.f1.ui.components.LiquidGlassCard
import com.throttle.f1.ui.components.LocalAppBackdrop
import com.throttle.f1.ui.components.RimChip
import com.throttle.f1.ui.components.TopFadeBlur
import com.throttle.f1.ui.components.liquidGlass
import com.throttle.f1.ui.screens.HomeScreen
import com.throttle.f1.ui.screens.CalendarScreen
import com.throttle.f1.ui.screens.InsightsScreen
import com.throttle.f1.ui.screens.PitWallScreen
import com.throttle.f1.ui.screens.SettingsScreen
import com.throttle.f1.ui.screens.StandingsScreen
import com.throttle.f1.ui.theme.ThrottleTheme
import com.throttle.f1.updater.UpdateState
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

private val DOCK_TABS = listOf(
    DockTabItem("home", "Home", Icons.Rounded.Flag),
    DockTabItem("pitwall", "Pit Wall", Icons.Rounded.Speed),
    DockTabItem("insights", "Insights", Icons.Rounded.Insights),
    DockTabItem("standings", "Standings", Icons.Rounded.Groups),
    DockTabItem("calendar", "Calendar", Icons.Rounded.CalendarMonth),
)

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
    val predictorStatus by vm.predictorStatus.collectAsState()
    val roundResults by vm.roundResults.collectAsState()
    val selectedDriverProfile by vm.selectedDriverProfile.collectAsState()
    val playingRadioUrl by vm.playingRadioUrl.collectAsState()
    val updateState by vm.updateState.collectAsState()
    val syncMessage by vm.syncMessage.collectAsState()

    var selectedTabIdx by remember { mutableStateOf(0) }
    var studioOpen by remember { mutableStateOf(false) }

    val appBackdrop = rememberLayerBackdrop()
    val hazeState = remember { HazeState() }
    val dockScrollConnection = remember { FloatingDockScrollConnection() }

    ThrottleTheme(prefs = prefs) {
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val listContentPadding = PaddingValues(
            top = statusBarTop + 74.dp,
            bottom = navBarBottom + 148.dp,
        )

        CompositionLocalProvider(LocalAppBackdrop provides appBackdrop) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(dockScrollConnection),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(appBackdrop)
                        .hazeSource(state = hazeState),
                ) {
                    CustomBackdrop(prefs = prefs)

                    when {
                        studioOpen -> SettingsScreen(
                            prefs = prefs,
                            updateState = updateState,
                            syncMessage = syncMessage,
                            exportedToken = vm.prefsRepo.exportSyncToken(prefs),
                            contentPadding = listContentPadding,
                            onUpdatePrefs = { vm.updatePreferences(it) },
                            onResetPrefs = { vm.resetPreferences() },
                            onImportSyncInput = { vm.importSyncInput(it) },
                            onCheckUpdates = { vm.checkForUpdates() },
                            onDownloadInstallUpdate = { vm.downloadAndInstallUpdate() },
                            onInstallDownloadedApk = { vm.installReadyApk() },
                        )
                        selectedTabIdx == 0 -> HomeScreen(
                            calendar = calendar,
                            standings = standings,
                            gridDrivers = gridDrivers,
                            dossier = dossier,
                            snapshot = snapshot,
                            contentPadding = listContentPadding,
                            onLaunchPitWall = {
                                studioOpen = false
                                selectedTabIdx = 1
                            },
                            onNavigateTab = { idx ->
                                studioOpen = false
                                selectedTabIdx = idx.coerceIn(0, DOCK_TABS.lastIndex)
                            },
                            onOpenDriverProfile = { driverId ->
                                studioOpen = false
                                selectedTabIdx = 3
                                vm.openDriverProfile(driverId)
                            },
                        )
                        selectedTabIdx == 1 -> PitWallScreen(
                            snapshot = snapshot,
                            circuits = circuits,
                            selectedDrivers = selectedDrivers,
                            playingRadioUrl = playingRadioUrl,
                            contentPadding = listContentPadding,
                            onToggleDriver = { vm.toggleDriverTelemetry(it) },
                            onToggleRadio = { vm.toggleRadioPlayback(it) },
                        )
                        selectedTabIdx == 2 -> InsightsScreen(
                            snapshot = snapshot,
                            selectedDrivers = selectedDrivers,
                            contentPadding = listContentPadding,
                            onComparePair = { vm.selectTelemetryPair(it) },
                        )
                        selectedTabIdx == 3 -> StandingsScreen(
                            standings = standings,
                            gridDrivers = gridDrivers,
                            predictorStatus = predictorStatus,
                            selectedProfile = selectedDriverProfile,
                            contentPadding = listContentPadding,
                            onSelectDriverId = { vm.openDriverProfile(it) },
                            onDismissProfile = { vm.dismissDriverProfile() },
                        )
                        else -> CalendarScreen(
                            races = calendar,
                            roundResults = roundResults,
                            contentPadding = listContentPadding,
                            onExpandRound = { year, round -> vm.loadRoundResults(year, round) },
                        )
                    }
                }

                // Progressive TopFadeBlur + Floating Header Pill
                TopFadeBlur(
                    hazeState = hazeState,
                    pageColor = MaterialTheme.colorScheme.background,
                    modifier = Modifier.align(Alignment.TopCenter),
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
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
                        Box(
                            modifier = Modifier
                                .liquidGlass(CircleShape)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "THROTTLE",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (snapshot?.isLive == true) "LIVE" else wsState.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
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
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = "Low Lag",
                                tint = if (prefs.lowLagMode) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (prefs.lowLagMode) "Low Lag" else "Fast",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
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
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                                Button(onClick = { vm.downloadAndInstallUpdate() }) {
                                    Text("Update Now")
                                }
                            }
                        }
                    }
                }

                // BitChord-Style Collapsible Floating Liquid Glass Dock
                FloatingGlassDock(
                    tabs = DOCK_TABS,
                    selectedIndex = selectedTabIdx,
                    studioActive = studioOpen,
                    snapshot = snapshot,
                    scrollConnection = dockScrollConnection,
                    onSelectTab = { idx ->
                        studioOpen = false
                        selectedTabIdx = idx
                    },
                    onToggleStudio = {
                        studioOpen = !studioOpen
                    },
                    onQuickPitWall = {
                        studioOpen = false
                        selectedTabIdx = 1
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}
