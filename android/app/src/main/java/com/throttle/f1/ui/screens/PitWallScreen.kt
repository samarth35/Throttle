package com.throttle.f1.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.throttle.f1.data.model.CircuitMeta
import com.throttle.f1.data.model.LeaderboardEntry
import com.throttle.f1.data.model.LiveSnapshot
import com.throttle.f1.ui.components.AnimatedWeatherCard
import com.throttle.f1.ui.components.CircuitMapCanvas
import com.throttle.f1.ui.components.DriverAvatarBadge
import com.throttle.f1.ui.components.LiquidGlassCard
import com.throttle.f1.ui.components.RimChip
import com.throttle.f1.ui.components.TeamLogoBadge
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
    playingRadioUrl: String?,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onToggleDriver: (String) -> Unit,
    onToggleRadio: (String?) -> Unit,
) {
    var showMapTags by remember { mutableStateOf(true) }
    var showInterval by remember { mutableStateOf(false) }
    var followedDriver by remember { mutableStateOf<String?>(null) }
    var feedTab by remember { mutableStateOf("rc") }

    val trackPts = snapshot?.trackPoints?.takeIf { it.size > 5 }
        ?: circuits[snapshot?.circuitId ?: "yas_marina"]?.points
        ?: emptyList()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Animated Track Weather Strip
        item {
            AnimatedWeatherCard(
                weather = snapshot?.weather,
                compact = true,
            )
        }

        // Special Car-Following Circuit Map
        item {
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
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        followedDriver = followedDriver,
                        telemetryMap = snapshot?.telemetry ?: emptyMap(),
                        showLabels = showMapTags,
                        onFollowDriver = { num -> followedDriver = num },
                    )
                }
            }
        }

        // Timing Tower Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Live Timing (tap to follow car)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                RimChip(
                    selected = showInterval,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    onClick = { showInterval = !showInterval },
                ) {
                    Text(if (showInterval) "Interval" else "Gap to P1", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        items(snapshot?.leaderboard ?: emptyList(), key = { it.racingNumber }) { row ->
            TimingRowCard(
                entry = row,
                isFollowed = followedDriver == row.racingNumber,
                isSelected = selectedDrivers.contains(row.racingNumber),
                showInterval = showInterval,
                onClick = {
                    followedDriver = if (followedDriver == row.racingNumber) null else row.racingNumber
                    onToggleDriver(row.racingNumber)
                },
            )
        }

        // Race Control & Playable Team Radio Feed
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (feedTab == "rc") "Race Control" else "Team Radio",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RimChip(
                                selected = feedTab == "rc",
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = { feedTab = "rc" },
                            ) {
                                Text("Stewards", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                            RimChip(
                                selected = feedTab == "radio",
                                accentColor = MaterialTheme.colorScheme.secondary,
                                onClick = { feedTab = "radio" },
                            ) {
                                Text("Radio (${snapshot?.teamRadio?.size ?: 0})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    if (feedTab == "rc") {
                        val rc = snapshot?.raceControl ?: emptyList()
                        if (rc.isEmpty()) {
                            Text("No race control messages yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            rc.take(8).forEach { msg ->
                                Text(
                                    text = "• ${msg.message}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    } else {
                        val radios = snapshot?.teamRadio ?: emptyList()
                        if (radios.isEmpty()) {
                            Text("No team radio clips captured yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            radios.take(8).forEach { r ->
                                val isPlaying = !r.audioUrl.isNullOrBlank() && playingRadioUrl == r.audioUrl
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        DriverAvatarBadge(
                                            headshotUrl = r.headshotUrl,
                                            tla = r.tla ?: r.racingNumber,
                                            teamColour = r.teamColour ?: "#FF3B30",
                                            size = 30.dp,
                                        )
                                        Column {
                                            Text(
                                                text = "${r.tla ?: "#${r.racingNumber}"} • ${r.teamName ?: "Team Radio"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = r.transcript ?: "Pit-wall audio clip",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    if (!r.audioUrl.isNullOrBlank()) {
                                        IconButton(onClick = { onToggleRadio(r.audioUrl) }) {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                                contentDescription = if (isPlaying) "Stop" else "Play",
                                                tint = if (isPlaying) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun TimingRowCard(
    entry: LeaderboardEntry,
    isFollowed: Boolean,
    isSelected: Boolean,
    showInterval: Boolean,
    onClick: () -> Unit,
) {
    val teamCol = parseHexColor(entry.teamColour)
    val tyreCol = compoundBadgeColor(entry.compound)

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = 12.dp,
        accentTint = if (isFollowed) teamCol else null,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = "P${entry.position}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isFollowed || isSelected) teamCol else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.width(28.dp),
                )
                DriverAvatarBadge(
                    headshotUrl = entry.headshotUrl,
                    tla = entry.tla,
                    teamColour = entry.teamColour,
                    size = 32.dp,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = entry.tla,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        TeamLogoBadge(logoUrl = entry.teamLogo, teamColour = entry.teamColour, size = 15.dp)
                        if (entry.inPit) {
                            Text("PIT", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF59E0B))
                        } else if (entry.drs >= 10) {
                            Text("DRS", style = MaterialTheme.typography.labelSmall, color = Color(0xFF10B981))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        entry.sectors.take(3).forEach { sec ->
                            val col = when {
                                sec.overallFastest -> Color(0xFFD946EF)
                                sec.personalFastest -> Color(0xFF10B981)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Text(
                                text = sec.value.ifBlank { "--" },
                                style = MaterialTheme.typography.labelSmall,
                                color = col,
                            )
                        }
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.padding(end = 8.dp),
            ) {
                Text(
                    text = if (entry.position == 1) "LEADER"
                    else if (showInterval) entry.interval.ifBlank { "--" }
                    else entry.gapToLeader.ifBlank { entry.interval.ifBlank { "--" } },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = entry.lastLap.ifBlank { entry.bestLap.ifBlank { "--:--.---" } },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (entry.isFastestLap) Color(0xFFD946EF) else MaterialTheme.colorScheme.onSurfaceVariant,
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
