package com.throttle.f1.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.throttle.f1.data.model.CircuitMeta
import com.throttle.f1.data.model.LeaderboardEntry
import com.throttle.f1.data.model.LiveSnapshot
import com.throttle.f1.data.model.TelemetrySample
import com.throttle.f1.ui.components.CircuitMapCanvas
import com.throttle.f1.ui.components.DriverAvatarBadge
import com.throttle.f1.ui.components.LiquidGlassCard
import com.throttle.f1.ui.components.RimChip
import com.throttle.f1.ui.components.TeamLogoBadge
import com.throttle.f1.ui.theme.parseHexColor
import kotlin.math.abs

private fun compoundBadgeColor(compound: String): Color = when (compound.uppercase()) {
    "SOFT" -> Color(0xFFEF4444)
    "MEDIUM" -> Color(0xFFF59E0B)
    "HARD" -> Color(0xFFE2E8F0)
    "INTERMEDIATE" -> Color(0xFF10B981)
    "WET" -> Color(0xFF38BDF8)
    else -> Color(0xFF94A3B8)
}

private fun parseGapSeconds(interval: String): Double? {
    val cleaned = interval.trim().removePrefix("+").removeSuffix("s").trim()
    return cleaned.toDoubleOrNull()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PitWallScreen(
    snapshot: LiveSnapshot?,
    circuits: Map<String, CircuitMeta>,
    selectedDrivers: List<String>,
    playingRadioUrl: String?,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onToggleDriver: (String) -> Unit,
    onComparePair: (List<String>) -> Unit,
    onSelectCircuit: (String) -> Unit,
    onSetMode: (String) -> Unit,
    onToggleRadio: (String?) -> Unit,
) {
    var showMapTags by remember { mutableStateOf(true) }
    var showInterval by remember { mutableStateOf(false) }
    var showSpeedTraps by remember { mutableStateOf(false) }
    var feedTab by remember { mutableStateOf("rc") } // "rc" | "radio"

    val trackPts = snapshot?.trackPoints?.takeIf { it.size > 5 }
        ?: circuits[snapshot?.circuitId ?: "yas_marina"]?.points
        ?: emptyList()

    val circuitList = remember(circuits) {
        circuits.values.sortedBy { it.name }
    }

    val battles = remember(snapshot?.leaderboard) {
        val board = snapshot?.leaderboard ?: emptyList()
        buildList {
            for (i in 1 until board.size) {
                val ahead = board[i - 1]
                val behind = board[i]
                val gap = parseGapSeconds(behind.interval)
                if (gap != null && gap > 0.0 && gap <= 1.2) {
                    add(Triple(ahead, behind, gap))
                }
            }
        }.take(4)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Quick Mode & Circuit Selector Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("auto" to "Auto", "signalr" to "SignalR", "openf1" to "OpenF1", "simulator" to "Simulator")) { (m, label) ->
                        RimChip(
                            selected = snapshot?.mode == m,
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = { onSetMode(m) },
                        ) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
                if (circuitList.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(circuitList, key = { it.id }) { c ->
                            RimChip(
                                selected = snapshot?.circuitId == c.id,
                                accentColor = MaterialTheme.colorScheme.secondary,
                                onClick = { onSelectCircuit(c.id) },
                            ) {
                                Text(c.name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }

        // Weather & Track Conditions Strip
        snapshot?.weather?.let { w ->
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        WeatherBadge("TRACK", "${w.trackTemp ?: "--"}°C")
                        WeatherBadge("AIR", "${w.airTemp ?: "--"}°C")
                        WeatherBadge("HUM", "${w.humidity ?: "--"}%")
                        WeatherBadge("WIND", "${w.windSpeed ?: "--"} m/s")
                        WeatherBadge("RAIN", if ((w.rainfall ?: 0.0) > 0) "WET" else "DRY")
                    }
                }
            }
        }

        // Session Bests & Expandable Speed Traps
        snapshot?.sessionBests?.let { bests ->
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("Session Bests", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text(
                                    text = "Ideal Lap: ${bests.idealLap.ifBlank { "--:--.---" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFD946EF),
                                )
                            }
                            RimChip(
                                selected = showSpeedTraps,
                                accentColor = MaterialTheme.colorScheme.secondary,
                                onClick = { showSpeedTraps = !showSpeedTraps },
                            ) {
                                Text(if (showSpeedTraps) "Hide Traps" else "Speed Traps", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            bests.sectors.forEach { sb ->
                                LiquidGlassCard(
                                    modifier = Modifier.weight(1f),
                                    contentPadding = 8.dp,
                                ) {
                                    Column {
                                        Text("S${sb.sector}", style = MaterialTheme.typography.labelSmall, color = Color(0xFFD946EF))
                                        Text(sb.best?.tla ?: "--", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                        Text(sb.best?.value ?: "--", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f))
                                    }
                                }
                            }
                        }

                        if (showSpeedTraps && bests.speedTraps.isNotEmpty()) {
                            bests.speedTraps.entries.take(3).forEach { (trap, list) ->
                                if (list.isNotEmpty()) {
                                    Text(
                                        text = "$trap: " + list.take(3).joinToString(" • ") { "${it.tla} ${it.speed} km/h" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Circuit Track Map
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

        // Dual-Driver Live Telemetry Trace Charts (Speed / Throttle / Brake)
        if (selectedDrivers.isNotEmpty() && snapshot != null) {
            item {
                TelemetryCompareCard(
                    snapshot = snapshot,
                    selectedDrivers = selectedDrivers,
                )
            }
        }

        // Live Battle Radar (<= 1.2s DRS gap)
        if (battles.isNotEmpty()) {
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "DRS Battle Radar (< 1.2s gap)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        battles.forEach { (ahead, behind, gap) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "P${ahead.position} ${ahead.tla} vs P${behind.position} ${behind.tla} (+${String.format("%.3f", gap)}s)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                RimChip(
                                    selected = selectedDrivers.containsAll(listOf(ahead.racingNumber, behind.racingNumber)),
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    onClick = { onComparePair(listOf(ahead.racingNumber, behind.racingNumber)) },
                                ) {
                                    Text("Compare", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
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
                    text = "Timing Tower",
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
                selected = selectedDrivers.contains(row.racingNumber),
                showInterval = showInterval,
                onClick = { onToggleDriver(row.racingNumber) },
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
                            Text("No race control messages yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                        } else {
                            rc.take(8).forEach { msg ->
                                Text(
                                    text = "• ${msg.message}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.84f),
                                )
                            }
                        }
                    } else {
                        val radios = snapshot?.teamRadio ?: emptyList()
                        if (radios.isEmpty()) {
                            Text("No team radio clips captured in this session.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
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
                                            teamColour = r.teamColour ?: "#E10600",
                                            size = 28.dp,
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
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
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
private fun TelemetryCompareCard(
    snapshot: LiveSnapshot,
    selectedDrivers: List<String>,
) {
    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Live Telemetry Trace",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Driver stat headers
            selectedDrivers.forEach { num ->
                val driver = snapshot.leaderboard.firstOrNull { it.racingNumber == num }
                val latest = snapshot.telemetry[num]?.lastOrNull()
                val speed = latest?.speed ?: driver?.speed ?: 0
                val gear = latest?.gear ?: 0
                val rpm = latest?.rpm ?: 0
                val teamColor = parseHexColor(driver?.teamColour ?: "#E10600")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(teamColor)
                        )
                        Text(
                            text = "#$num ${driver?.tla ?: ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = "$speed km/h • G$gear • $rpm RPM • ${if ((latest?.drs ?: 0) >= 10) "DRS" else "--"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = teamColor,
                    )
                }
            }

            // Speed Trace Canvas
            TelemetrySparkChart(
                label = "SPEED (km/h)",
                series = selectedDrivers.mapNotNull { num ->
                    val samples = snapshot.telemetry[num] ?: return@mapNotNull null
                    val col = parseHexColor(snapshot.leaderboard.firstOrNull { it.racingNumber == num }?.teamColour ?: "#E10600")
                    col to samples.map { it.speed.toFloat() }
                },
                maxValue = 360f,
            )

            // Throttle & Brake Trace Canvas
            TelemetrySparkChart(
                label = "THROTTLE (solid) / BRAKE (red)",
                series = buildList {
                    selectedDrivers.firstOrNull()?.let { num ->
                        val samples = snapshot.telemetry[num] ?: emptyList()
                        add(Color(0xFF10B981) to samples.map { it.throttle.toFloat() })
                        add(Color(0xFFEF4444) to samples.map { it.brake.toFloat() })
                    }
                },
                maxValue = 100f,
            )
        }
    }
}

@Composable
private fun TelemetrySparkChart(
    label: String,
    series: List<Pair<Color, List<Float>>>,
    maxValue: Float,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black.copy(alpha = 0.28f))
                .padding(6.dp),
        ) {
            for (g in 1..2) {
                val gy = size.height * (g / 3f)
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(0f, gy),
                    end = Offset(size.width, gy),
                    strokeWidth = 1f,
                )
            }
            series.forEach { (color, values) ->
                if (values.size >= 2) {
                    val path = Path()
                    val stepX = size.width / (values.size - 1).coerceAtLeast(1)
                    values.forEachIndexed { idx, v ->
                        val x = idx * stepX
                        val norm = (v / maxValue).coerceIn(0f, 1f)
                        val y = size.height - (norm * size.height)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(width = 3f, cap = StrokeCap.Round),
                    )
                }
            }
        }
    }
}

@Composable
private fun TimingRowCard(
    entry: LeaderboardEntry,
    selected: Boolean,
    showInterval: Boolean,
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = "P${entry.position}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.width(28.dp),
                )
                DriverAvatarBadge(
                    headshotUrl = entry.headshotUrl,
                    tla = entry.tla,
                    teamColour = entry.teamColour,
                    size = 30.dp,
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
                        TeamLogoBadge(logoUrl = entry.teamLogo, teamColour = entry.teamColour, size = 14.dp)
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
                                else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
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

@Composable
private fun WeatherBadge(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f))
        Text(value, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}
