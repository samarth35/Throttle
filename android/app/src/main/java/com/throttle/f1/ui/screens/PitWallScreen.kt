package com.throttle.f1.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.throttle.f1.data.model.CircuitMeta
import com.throttle.f1.data.model.LeaderboardEntry
import com.throttle.f1.data.model.LiveSnapshot
import com.throttle.f1.ui.components.CircuitMapCanvas
import com.throttle.f1.ui.components.LiquidGlassCard
import com.throttle.f1.ui.components.RimChip
import com.throttle.f1.ui.theme.parseHexColor

private fun compoundBadgeColor(compound: String): Color = when (compound.uppercase()) {
    "SOFT" -> Color(0xFFEF4444)
    "MEDIUM" -> Color(0xFFF59E0B)
    "HARD" -> Color(0xFFE2E8F0)
    "INTERMEDIATE" -> Color(0xFF10B981)
    "WET" -> Color(0xFF38BDF8)
    else -> Color(0xFF94A3B8)
}

@Composable
fun PitWallScreen(
    snapshot: LiveSnapshot?,
    circuits: Map<String, CircuitMeta>,
    selectedDrivers: List<String>,
    onToggleDriver: (String) -> Unit,
) {
    var showMapTags by remember { mutableStateOf(true) }
    val trackPts = snapshot?.trackPoints?.takeIf { it.size > 5 }
        ?: circuits[snapshot?.circuitId ?: "yas_marina"]?.points
        ?: emptyList()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = snapshot?.session?.circuit?.ifBlank { snapshot.session.meetingName }
                                    ?: "Yas Marina Circuit",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${snapshot?.session?.sessionName ?: "Session"} • Lap ${snapshot?.session?.currentLap ?: 0}/${snapshot?.session?.totalLaps ?: 58}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            )
                        }
                        RimChip(
                            selected = showMapTags,
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = { showMapTags = !showMapTags },
                        ) {
                            Text(
                                text = if (showMapTags) "Tags ON" else "Tags OFF",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    CircuitMapCanvas(
                        trackPoints = trackPts,
                        positions = snapshot?.positions ?: emptyList(),
                        selectedDrivers = selectedDrivers,
                        showLabels = showMapTags,
                    )
                }
            }
        }

        // Telemetry Comparison Panel
        if (selectedDrivers.isNotEmpty() && snapshot != null) {
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Live Car Telemetry",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        selectedDrivers.forEach { num ->
                            val driver = snapshot.leaderboard.firstOrNull { it.racingNumber == num }
                            val latest = snapshot.telemetry[num]?.lastOrNull()
                            val speed = latest?.speed ?: driver?.speed ?: 0
                            val throttle = (latest?.throttle ?: 0).coerceIn(0, 100)
                            val brake = (latest?.brake ?: 0).coerceIn(0, 100)
                            val gear = latest?.gear ?: 0
                            val rpm = latest?.rpm ?: 0
                            val teamColor = parseHexColor(driver?.teamColour ?: "#E10600")

                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "#$num ${driver?.tla ?: ""} • $speed km/h • G$gear • $rpm RPM",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = teamColor,
                                    )
                                    Text(
                                        text = if ((latest?.drs ?: 0) >= 10) "DRS OPEN" else "DRS CLOSED",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if ((latest?.drs ?: 0) >= 10) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { throttle / 100f },
                                    modifier = Modifier.fillMaxWidth().height(6.dp),
                                    color = Color(0xFF10B981),
                                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                                )
                                LinearProgressIndicator(
                                    progress = { brake / 100f },
                                    modifier = Modifier.fillMaxWidth().height(6.dp),
                                    color = Color(0xFFEF4444),
                                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Timing Tower
        item {
            Text(
                text = "Timing Tower (tap driver for telemetry)",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        items(snapshot?.leaderboard ?: emptyList(), key = { it.racingNumber }) { row ->
            TimingRowCard(
                entry = row,
                selected = selectedDrivers.contains(row.racingNumber),
                onClick = { onToggleDriver(row.racingNumber) },
            )
        }

        // Race Control
        val rc = snapshot?.raceControl ?: emptyList()
        if (rc.isNotEmpty()) {
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Race Control",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        rc.take(6).forEach { msg ->
                            Text(
                                text = "• ${msg.message}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun TimingRowCard(
    entry: LeaderboardEntry,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val teamCol = parseHexColor(entry.teamColour)
    val tyreCol = compoundBadgeColor(entry.compound)

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = 12.dp,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "P${entry.position}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.width(30.dp),
                )
                Box(
                    modifier = Modifier
                        .size(4.dp, 26.dp)
                        .clip(CircleShape)
                        .background(teamCol)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "${entry.tla} #${entry.racingNumber}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = entry.teamName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (entry.position == 1) "LEADER" else entry.gapToLeader.ifBlank { entry.interval },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = entry.lastLap.ifBlank { entry.bestLap.ifBlank { "--:--.---" } },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (entry.isFastestLap) Color(0xFFD946EF) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                )
            }

            RimChip(accentColor = tyreCol, selected = true) {
                Text(
                    text = "${entry.compound.take(1)} ${entry.tyreAge}L",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
