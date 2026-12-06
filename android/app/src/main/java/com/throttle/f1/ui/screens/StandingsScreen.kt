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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.throttle.f1.data.model.DriverProfile
import com.throttle.f1.data.model.GridDriver
import com.throttle.f1.data.model.PredictorStatus
import com.throttle.f1.data.model.StandingsResponse
import com.throttle.f1.ui.components.DriverAvatarBadge
import com.throttle.f1.ui.components.LiquidGlassCard
import com.throttle.f1.ui.components.NationalityBadge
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
        val teamColor = parseHexColor(selectedProfile.driver.teamColour)
        ModalBottomSheet(
            onDismissRequest = onDismissProfile,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Full-Size Editorial Hero Card inside Bottom Sheet
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    accentTint = teamColor,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        DriverAvatarBadge(
                            headshotUrl = selectedProfile.driver.headshotUrl,
                            tla = selectedProfile.driver.tla,
                            teamColour = selectedProfile.driver.teamColour,
                            size = 86.dp,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "#${selectedProfile.driver.number}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = teamColor,
                                )
                                TeamLogoBadge(
                                    logoUrl = selectedProfile.driver.teamLogo,
                                    teamColour = selectedProfile.driver.teamColour,
                                    size = 24.dp,
                                )
                            }
                            Text(
                                text = "${selectedProfile.driver.firstName} ${selectedProfile.driver.lastName}",
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = selectedProfile.driver.team,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            NationalityBadge(
                                nationality = selectedProfile.driver.nationality.ifBlank { selectedProfile.driver.flag },
                            )
                        }
                    }
                }

                // Career Stat Tiles
                Text(
                    text = "Career Record",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ProfileStatBox("WINS", "${selectedProfile.career.raceWins}", Modifier.weight(1f))
                    ProfileStatBox("POLES", "${selectedProfile.career.poles}", Modifier.weight(1f))
                    ProfileStatBox("TITLES", "${selectedProfile.career.championships}", Modifier.weight(1f))
                }

                // Current Season Stat Tiles
                Text(
                    text = "${selectedProfile.season.year} Season",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ProfileStatBox("STANDINGS", "P${selectedProfile.season.position ?: "--"}", Modifier.weight(1f))
                    ProfileStatBox("POINTS", "${selectedProfile.season.points.toInt()}", Modifier.weight(1f))
                    ProfileStatBox("WINS", "${selectedProfile.season.wins}", Modifier.weight(1f))
                }

                selectedProfile.driver.dateOfBirth?.let { dob ->
                    Text(
                        text = "Date of Birth: $dob",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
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
                    text = "${standings?.season ?: 2026} Championship",
                    style = MaterialTheme.typography.headlineLarge,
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
                                    size = 38.dp,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = "${d.fullName} (${d.code})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        TeamLogoBadge(logoUrl = d.teamLogo, teamColour = d.teamColour, size = 16.dp)
                                        NationalityBadge(nationality = d.nationality, label = d.teamName)
                                    }
                                }
                            }
                            Text(
                                text = "${d.points.toInt()} pts",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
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
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "P${c.position}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.width(32.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .size(4.dp, 28.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(c.teamColour))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                TeamLogoBadge(logoUrl = c.teamLogo, teamColour = c.teamColour, size = 26.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = c.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    NationalityBadge(nationality = c.nationality, label = "${c.wins} wins")
                                }
                            }
                            Text(
                                text = "${c.points.toInt()} pts",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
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
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                DriverAvatarBadge(
                                    headshotUrl = driver.headshotUrl,
                                    tla = driver.tla,
                                    teamColour = driver.teamColour,
                                    size = 38.dp,
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = "${driver.firstName} ${driver.lastName} (#${driver.number})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        TeamLogoBadge(logoUrl = driver.teamLogo, teamColour = driver.teamColour, size = 15.dp)
                                        NationalityBadge(nationality = driver.flag, label = "${driver.team} • ${driver.championships}x WDC")
                                    }
                                }
                            }
                            Text(
                                text = driver.tla,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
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

@Composable
private fun ProfileStatBox(label: String, value: String, modifier: Modifier = Modifier) {
    LiquidGlassCard(modifier = modifier, contentPadding = 12.dp) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
