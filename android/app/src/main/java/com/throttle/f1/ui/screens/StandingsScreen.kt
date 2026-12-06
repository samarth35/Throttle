package com.throttle.f1.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.throttle.f1.data.model.DriverProfile
import com.throttle.f1.data.model.GridDriver
import com.throttle.f1.data.model.PredictorStatus
import com.throttle.f1.data.model.StandingsResponse
import com.throttle.f1.ui.components.DriverAvatarBadge
import com.throttle.f1.ui.components.LiquidGlassCard
import com.throttle.f1.ui.components.RimChip
import com.throttle.f1.ui.components.TeamLogoBadge
import com.throttle.f1.ui.theme.parseHexColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StandingsScreen(
    standings: StandingsResponse?,
    gridDrivers: List<GridDriver>,
    predictorStatus: PredictorStatus?,
    selectedProfile: DriverProfile?,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onSelectDriverId: (String) -> Unit,
    onDismissProfile: () -> Unit,
) {
    var mode by remember { mutableStateOf("drivers") }

    if (selectedProfile != null) {
        ModalBottomSheet(onDismissRequest = onDismissProfile) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DriverAvatarBadge(
                        headshotUrl = selectedProfile.driver.headshotUrl,
                        tla = selectedProfile.driver.tla,
                        teamColour = selectedProfile.driver.teamColour,
                        size = 56.dp,
                    )
                    Column {
                        Text(
                            text = "${selectedProfile.driver.flag} ${selectedProfile.driver.firstName} ${selectedProfile.driver.lastName} (#${selectedProfile.driver.number})",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "${selectedProfile.driver.team} • ${selectedProfile.driver.nationality}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Career Wins: ${selectedProfile.career.raceWins}", style = MaterialTheme.typography.labelSmall)
                    Text("Poles: ${selectedProfile.career.poles}", style = MaterialTheme.typography.labelSmall)
                    Text("Titles: ${selectedProfile.career.championships}", style = MaterialTheme.typography.labelSmall)
                }
                Text(
                    text = "${selectedProfile.season.year} Season: P${selectedProfile.season.position ?: "--"} • ${selectedProfile.season.points.toInt()} pts • ${selectedProfile.season.wins} wins",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${standings?.season ?: 2026} Championship & Grid",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RimChip(
                        selected = mode == "drivers",
                        accentColor = MaterialTheme.colorScheme.primary,
                        onClick = { mode = "drivers" },
                    ) {
                        Text("Drivers", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                    RimChip(
                        selected = mode == "constructors",
                        accentColor = MaterialTheme.colorScheme.primary,
                        onClick = { mode = "constructors" },
                    ) {
                        Text("Teams", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                    RimChip(
                        selected = mode == "grid",
                        accentColor = MaterialTheme.colorScheme.secondary,
                        onClick = { mode = "grid" },
                    ) {
                        Text("Grid & AI", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }

        when (mode) {
            "drivers" -> {
                items(standings?.drivers ?: emptyList(), key = { it.driverId }) { d ->
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = 12.dp,
                        onClick = { onSelectDriverId(d.driverId) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "P${d.position}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.width(30.dp),
                                )
                                DriverAvatarBadge(
                                    headshotUrl = d.headshotUrl,
                                    tla = d.code,
                                    teamColour = d.teamColour,
                                    size = 34.dp,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "${d.fullName} (${d.code})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        TeamLogoBadge(logoUrl = d.teamLogo, teamColour = d.teamColour, size = 14.dp)
                                        Text(
                                            text = "${d.teamName} • ${d.wins} wins",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "${d.points.toInt()} pts",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
            "constructors" -> {
                items(standings?.constructors ?: emptyList(), key = { it.constructorId }) { c ->
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "P${c.position}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.width(32.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(4.dp, 24.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(c.teamColour))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                TeamLogoBadge(logoUrl = c.teamLogo, teamColour = c.teamColour, size = 24.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = c.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${c.nationality} • ${c.wins} wins",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                    )
                                }
                            }
                            Text(
                                text = "${c.points.toInt()} pts",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
            else -> {
                if (predictorStatus != null) {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Pit-Wall AI Predictor & Telemetry Store",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Captured sessions: ${predictorStatus.capturedSessions} • Telemetry rows: ${predictorStatus.rows["car_telemetry"] ?: 0}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                                predictorStatus.plannedModels.forEach { m ->
                                    Text(
                                        text = "• ${m.name} (${m.status}): ${m.description}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                    )
                                }
                            }
                        }
                    }
                }
                items(gridDrivers, key = { "${it.number}_${it.tla}" }) { driver ->
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = 12.dp,
                        onClick = { onSelectDriverId(driver.ergastId) },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                DriverAvatarBadge(
                                    headshotUrl = driver.headshotUrl,
                                    tla = driver.tla,
                                    teamColour = driver.teamColour,
                                    size = 34.dp,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "${driver.flag} ${driver.firstName} ${driver.lastName} (#${driver.number})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${driver.team} • ${driver.championships}x WDC",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                                    )
                                }
                            }
                            Text(
                                text = driver.tla,
                                style = MaterialTheme.typography.titleMedium,
                                color = parseHexColor(driver.teamColour),
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
