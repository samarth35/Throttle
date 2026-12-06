package com.throttle.f1.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.throttle.f1.data.model.LeaderboardEntry
import com.throttle.f1.data.model.LiveSnapshot
import com.throttle.f1.data.model.TelemetrySample
import com.throttle.f1.ui.components.DriverAvatarBadge
import com.throttle.f1.ui.components.LiquidGlassCard
import com.throttle.f1.ui.components.RimChip
import com.throttle.f1.ui.components.TeamLogoBadge
import com.throttle.f1.ui.theme.parseHexColor
import kotlin.math.abs

private enum class InsightsMode(val label: String) {
    Duel("Telemetry Duel"),
    Cornering("High/Low Corners"),
    Stints("Stints & Undercut"),
    Sectors("Sectors & Traps"),
    Radar("Smart Radar"),
}

private fun parseGapSec(text: String): Double? =
    text.trim().removePrefix("+").removeSuffix("s").trim().toDoubleOrNull()

private fun parseLapTimeSec(lap: String): Double? {
    val clean = lap.trim()
    if (clean.isEmpty() || clean == "--:--.---") return null
    val parts = clean.split(":")
    return if (parts.size == 2) {
        val m = parts[0].toDoubleOrNull() ?: return null
        val s = parts[1].toDoubleOrNull() ?: return null
        m * 60.0 + s
    } else {
        clean.toDoubleOrNull()
    }
}

private fun compoundColor(compound: String): Color = when (compound.uppercase()) {
    "SOFT" -> Color(0xFFEF4444)
    "MEDIUM" -> Color(0xFFF59E0B)
    "HARD" -> Color(0xFFE2E8F0)
    "INTERMEDIATE" -> Color(0xFF10B981)
    "WET" -> Color(0xFF38BDF8)
    else -> Color(0xFF64748B)
}

@Composable
fun InsightsScreen(
    snapshot: LiveSnapshot?,
    selectedDrivers: List<String>,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onComparePair: (List<String>) -> Unit,
) {
    var mode by remember { mutableStateOf(InsightsMode.Duel) }
    val board = snapshot?.leaderboard ?: emptyList()

    val driverA = selectedDrivers.getOrNull(0) ?: board.getOrNull(0)?.racingNumber
    val driverB = selectedDrivers.getOrNull(1) ?: board.getOrNull(1)?.racingNumber ?: driverA

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Insights Lab",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(InsightsMode.entries) { m ->
                        RimChip(
                            selected = mode == m,
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = { mode = m },
                        ) {
                            Text(m.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }

        // Driver A vs Driver B Selector Bar (shown in Duel & Cornering)
        if ((mode == InsightsMode.Duel || mode == InsightsMode.Cornering) && board.isNotEmpty()) {
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (driverA == driverB) "Self-Comparison: Live vs Session Best" else "Head-to-Head Comparison",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Text("Driver A:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(board, key = { "A_${it.racingNumber}" }) { row ->
                                RimChip(
                                    selected = row.racingNumber == driverA,
                                    accentColor = parseHexColor(row.teamColour),
                                    onClick = { onComparePair(listOfNotNull(row.racingNumber, driverB)) },
                                ) {
                                    Text("P${row.position} ${row.tla}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                        Text("Driver B (pick same driver for Best vs Last Lap):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(board, key = { "B_${it.racingNumber}" }) { row ->
                                RimChip(
                                    selected = row.racingNumber == driverB,
                                    accentColor = parseHexColor(row.teamColour),
                                    onClick = { onComparePair(listOfNotNull(driverA, row.racingNumber)) },
                                ) {
                                    Text("P${row.position} ${row.tla}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
            }
        }

        when (mode) {
            InsightsMode.Duel -> {
                item {
                    TelemetryDuelSection(
                        snapshot = snapshot,
                        driverA = driverA,
                        driverB = driverB,
                    )
                }
            }
            InsightsMode.Cornering -> {
                item {
                    CorneringDnaSection(
                        snapshot = snapshot,
                        driverA = driverA,
                        driverB = driverB,
                    )
                }
            }
            InsightsMode.Stints -> {
                item {
                    UndercutProjectionCard(snapshot = snapshot)
                }
                val pitTimes = snapshot?.pitLaneTimes ?: emptyList()
                if (pitTimes.isNotEmpty()) {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Pit Lane Times", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                pitTimes.take(6).forEach { pit ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text("${pit.tla.ifBlank { "#${pit.racingNumber}" }} • Lap ${pit.lap ?: "--"}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                        Text("${pit.duration}s", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                    }
                                }
                            }
                        }
                    }
                }
                val totalLaps = (snapshot?.session?.totalLaps ?: 58).coerceAtLeast(1)
                items(snapshot?.stints ?: emptyList(), key = { it.racingNumber }) { driver ->
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    DriverAvatarBadge(
                                        headshotUrl = driver.headshotUrl,
                                        tla = driver.tla,
                                        teamColour = driver.teamColour,
                                        size = 30.dp,
                                    )
                                    Text(
                                        text = "P${driver.position} ${driver.tla} • ${driver.teamName}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                TeamLogoBadge(logoUrl = driver.teamLogo, teamColour = driver.teamColour, size = 16.dp)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                driver.stints.forEach { st ->
                                    val frac = (st.totalLaps.coerceAtLeast(1).toFloat() / totalLaps.toFloat()).coerceIn(0.05f, 1f)
                                    Box(
                                        modifier = Modifier
                                            .weight(frac)
                                            .height(14.dp)
                                            .background(compoundColor(st.compound))
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                driver.stints.forEach { st ->
                                    Text(
                                        text = "${st.compound.take(1)}:${st.totalLaps}L",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            InsightsMode.Sectors -> {
                item {
                    SectorsAndTrapsSection(snapshot = snapshot)
                }
            }
            InsightsMode.Radar -> {
                item {
                    SmartRadarSection(
                        snapshot = snapshot,
                        onOpenDuel = { pair ->
                            onComparePair(pair)
                            mode = InsightsMode.Duel
                        },
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun TelemetryDuelSection(
    snapshot: LiveSnapshot?,
    driverA: String?,
    driverB: String?,
) {
    val board = snapshot?.leaderboard ?: emptyList()
    val entryA = board.firstOrNull { it.racingNumber == driverA }
    val entryB = board.firstOrNull { it.racingNumber == driverB }
    if (snapshot == null || entryA == null || entryB == null) {
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Waiting for telemetry samples...", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }

    val sameDriver = entryA.racingNumber == entryB.racingNumber
    val samplesA = snapshot.telemetry[entryA.racingNumber].orEmpty()
    val samplesB = snapshot.telemetry[entryB.racingNumber].orEmpty()
    val colA = parseHexColor(entryA.teamColour)
    val colB = if (sameDriver) Color(0xFF22D3EE) else parseHexColor(entryB.teamColour)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Lap Delta & Pace Comparison Card
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DuelDriverHeader(entryA, if (sameDriver) "LAST LAP" else "DRIVER A", colA)
                    Text("VS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    DuelDriverHeader(entryB, if (sameDriver) "BEST LAP" else "DRIVER B", colB)
                }

                val lapSecA = parseLapTimeSec(entryA.lastLap)
                val lapSecB = if (sameDriver) parseLapTimeSec(entryA.bestLap) else parseLapTimeSec(entryB.lastLap)
                if (lapSecA != null && lapSecB != null) {
                    val delta = lapSecA - lapSecB
                    val sign = if (delta >= 0) "+" else ""
                    Text(
                        text = if (sameDriver) {
                            "Last (${entryA.lastLap}) vs Best (${entryA.bestLap}): $sign${String.format("%.3f", delta)}s"
                        } else {
                            "Lap Pace Delta: ${entryA.tla} $sign${String.format("%.3f", delta)}s vs ${entryB.tla}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = if (delta <= 0) Color(0xFF10B981) else Color(0xFFF59E0B),
                    )
                }

                // Sector-by-sector mini duel
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (sIdx in 0..2) {
                        val sA = entryA.sectors.getOrNull(sIdx)?.value?.ifBlank { "--" } ?: "--"
                        val sB = if (sameDriver) {
                            entryA.bestSectors.getOrNull(sIdx)?.ifBlank { sA } ?: sA
                        } else {
                            entryB.sectors.getOrNull(sIdx)?.value?.ifBlank { "--" } ?: "--"
                        }
                        LiquidGlassCard(modifier = Modifier.weight(1f), contentPadding = 8.dp) {
                            Column {
                                Text("S${sIdx + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                Text(sA, style = MaterialTheme.typography.labelSmall, color = colA)
                                Text(sB, style = MaterialTheme.typography.labelSmall, color = colB)
                            }
                        }
                    }
                }
            }
        }

        // Dual Telemetry Line Traces
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Live Trace Overlay", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                DualTraceCanvas(
                    title = "SPEED (km/h)",
                    seriesA = colA to samplesA.map { it.speed.toFloat() },
                    seriesB = colB to samplesB.map { it.speed.toFloat() },
                    maxY = 360f,
                )
                DualTraceCanvas(
                    title = "THROTTLE (%)",
                    seriesA = colA to samplesA.map { it.throttle.toFloat() },
                    seriesB = colB to samplesB.map { it.throttle.toFloat() },
                    maxY = 100f,
                )
                DualTraceCanvas(
                    title = "BRAKE (%)",
                    seriesA = colA to samplesA.map { it.brake.toFloat() },
                    seriesB = colB to samplesB.map { it.brake.toFloat() },
                    maxY = 100f,
                )
            }
        }
    }
}

@Composable
private fun DuelDriverHeader(entry: LeaderboardEntry, tag: String, accent: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DriverAvatarBadge(
            headshotUrl = entry.headshotUrl,
            tla = entry.tla,
            teamColour = entry.teamColour,
            size = 38.dp,
        )
        Column {
            Text(tag, style = MaterialTheme.typography.labelSmall, color = accent)
            Text(entry.tla, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Text("${entry.speed} km/h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DualTraceCanvas(
    title: String,
    seriesA: Pair<Color, List<Float>>,
    seriesB: Pair<Color, List<Float>>,
    maxY: Float,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF0A0D14))
                .padding(8.dp),
        ) {
            for (g in 1..2) {
                val y = size.height * (g / 3f)
                drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, y), Offset(size.width, y), 1f)
            }
            listOf(seriesA, seriesB).forEach { (col, values) ->
                if (values.size >= 2) {
                    val path = Path()
                    val step = size.width / (values.size - 1).coerceAtLeast(1)
                    values.forEachIndexed { idx, v ->
                        val x = idx * step
                        val y = size.height - ((v / maxY).coerceIn(0f, 1f) * size.height)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, col, style = Stroke(width = 3f, cap = StrokeCap.Round))
                }
            }
        }
    }
}

@Composable
private fun CorneringDnaSection(
    snapshot: LiveSnapshot?,
    driverA: String?,
    driverB: String?,
) {
    val board = snapshot?.leaderboard ?: emptyList()
    val entryA = board.firstOrNull { it.racingNumber == driverA }
    val entryB = board.firstOrNull { it.racingNumber == driverB }
    if (snapshot == null || entryA == null || entryB == null) return

    data class CornerProfile(
        val highSpeedAvg: Int,
        val medSpeedAvg: Int,
        val lowSpeedAvg: Int,
        val fullThrottlePct: Int,
        val heavyBrakePct: Int,
        val topSpeed: Int,
    )

    fun analyze(samples: List<TelemetrySample>, fallbackSpeed: Int): CornerProfile {
        if (samples.isEmpty()) {
            return CornerProfile(fallbackSpeed, (fallbackSpeed * 0.65).toInt(), (fallbackSpeed * 0.35).toInt(), 64, 14, fallbackSpeed)
        }
        val high = samples.filter { it.speed >= 240 }.map { it.speed }
        val med = samples.filter { it.speed in 130..239 }.map { it.speed }
        val low = samples.filter { it.speed < 130 }.map { it.speed }
        val fullT = (samples.count { it.throttle >= 95 } * 100) / samples.size
        val brk = (samples.count { it.brake >= 40 } * 100) / samples.size
        return CornerProfile(
            highSpeedAvg = if (high.isNotEmpty()) high.average().toInt() else samples.maxOf { it.speed },
            medSpeedAvg = if (med.isNotEmpty()) med.average().toInt() else samples.map { it.speed }.average().toInt(),
            lowSpeedAvg = if (low.isNotEmpty()) low.average().toInt() else samples.minOf { it.speed },
            fullThrottlePct = fullT,
            heavyBrakePct = brk,
            topSpeed = samples.maxOf { it.speed },
        )
    }

    val profA = analyze(snapshot.telemetry[entryA.racingNumber].orEmpty(), entryA.speed)
    val profB = analyze(snapshot.telemetry[entryB.racingNumber].orEmpty(), entryB.speed)
    val colA = parseHexColor(entryA.teamColour)
    val colB = if (entryA.racingNumber == entryB.racingNumber) Color(0xFF22D3EE) else parseHexColor(entryB.teamColour)

    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(
                text = "High-Speed vs Low-Speed Cornering DNA",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            CornerCompareBar("High-Speed Corners (>240 km/h)", "${profA.highSpeedAvg} km/h", "${profB.highSpeedAvg} km/h", profA.highSpeedAvg / 350f, profB.highSpeedAvg / 350f, colA, colB)
            CornerCompareBar("Medium Corners (130–240 km/h)", "${profA.medSpeedAvg} km/h", "${profB.medSpeedAvg} km/h", profA.medSpeedAvg / 260f, profB.medSpeedAvg / 260f, colA, colB)
            CornerCompareBar("Low-Speed Hairpins (<130 km/h)", "${profA.lowSpeedAvg} km/h", "${profB.lowSpeedAvg} km/h", profA.lowSpeedAvg / 140f, profB.lowSpeedAvg / 140f, colA, colB)
            CornerCompareBar("Full Throttle Commitment", "${profA.fullThrottlePct}%", "${profB.fullThrottlePct}%", profA.fullThrottlePct / 100f, profB.fullThrottlePct / 100f, colA, colB)
            CornerCompareBar("Heavy Braking Zone Share", "${profA.heavyBrakePct}%", "${profB.heavyBrakePct}%", profA.heavyBrakePct / 100f, profB.heavyBrakePct / 100f, colA, colB)

            val highDelta = profA.highSpeedAvg - profB.highSpeedAvg
            val lowDelta = profA.lowSpeedAvg - profB.lowSpeedAvg
            val insight = buildString {
                append("${entryA.tla} vs ${entryB.tla}: ")
                append(
                    if (abs(highDelta) >= 3) {
                        if (highDelta > 0) "${entryA.tla} carries +${highDelta} km/h through fast sweepers. "
                        else "${entryB.tla} carries +${-highDelta} km/h through fast sweepers. "
                    } else {
                        "Matched aero speed in fast corners. "
                    }
                )
                append(
                    if (abs(lowDelta) >= 2) {
                        if (lowDelta > 0) "${entryA.tla} has stronger apex speed (+${lowDelta} km/h) in slow hairpins."
                        else "${entryB.tla} rotates better (+${-lowDelta} km/h) in slow hairpins."
                    } else {
                        "Identical slow-corner apex traction."
                    }
                )
            }
            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 10.dp, accentTint = MaterialTheme.colorScheme.secondary) {
                Text(insight, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun CornerCompareBar(
    label: String,
    valA: String,
    valB: String,
    fracA: Float,
    fracB: Float,
    colA: Color,
    colB: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
            Text("$valA  |  $valB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LinearProgressIndicator(
            progress = { fracA.coerceIn(0.05f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            color = colA,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
        LinearProgressIndicator(
            progress = { fracB.coerceIn(0.05f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            color = colB,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

@Composable
private fun UndercutProjectionCard(snapshot: LiveSnapshot?) {
    val board = snapshot?.leaderboard ?: emptyList()
    if (board.size < 4) return
    val p1 = board[0]
    val p2 = board[1]
    val pitLoss = 21.5

    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), accentTint = Color(0xFFF59E0B)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Undercut & Pit Window Projection (~${pitLoss}s loss)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            val p2Gap = parseGapSec(p2.gapToLeader) ?: 2.0
            val rejoinGap = p2Gap + pitLoss
            val rejoinCar = board.lastOrNull { (parseGapSec(it.gapToLeader) ?: 0.0) <= rejoinGap } ?: board.last()
            Text(
                text = "If P2 ${p2.tla} boxes now from ${p2.compound} (${p2.tyreAge}L), projected rejoin is near P${rejoinCar.position} (${rejoinCar.tla}) at +${String.format("%.1f", rejoinGap)}s behind P1 ${p1.tla}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun SectorsAndTrapsSection(snapshot: LiveSnapshot?) {
    val bests = snapshot?.sessionBests
    if (bests == null) {
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Session sector benchmarks loading...", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Purple Sector Dominance", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    RimChip(selected = true, accentColor = Color(0xFFD946EF)) {
                        Text("Ideal: ${bests.idealLap}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                bests.sectors.forEach { sec ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("SECTOR ${sec.sector} • Best ${sec.best?.tla ?: "--"} (${sec.best?.value ?: "--"})", style = MaterialTheme.typography.labelSmall, color = Color(0xFFD946EF))
                        sec.top5.take(3).forEachIndexed { i, entry ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${i + 1}. ${entry.tla} (${entry.teamName})", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text("${entry.value} ${entry.delta}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        if (bests.speedTraps.isNotEmpty()) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Speed Trap Leaderboard", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    bests.speedTraps.entries.forEach { (trap, list) ->
                        if (list.isNotEmpty()) {
                            Text(trap.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                            list.take(4).forEach { st ->
                                val col = parseHexColor(st.teamColour)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(st.tla, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.width(38.dp))
                                    LinearProgressIndicator(
                                        progress = { (st.speed / 360f).coerceIn(0.1f, 1f) },
                                        modifier = Modifier.weight(1f).height(7.dp).clip(CircleShape),
                                        color = col,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    )
                                    Text("${st.speed} km/h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartRadarSection(
    snapshot: LiveSnapshot?,
    onOpenDuel: (List<String>) -> Unit,
) {
    val board = snapshot?.leaderboard ?: emptyList()
    val battles = remember(board) {
        buildList {
            for (i in 1 until board.size) {
                val ahead = board[i - 1]
                val behind = board[i]
                val gap = parseGapSec(behind.interval)
                if (gap != null && gap > 0.0 && gap <= 1.2) {
                    add(Triple(ahead, behind, gap))
                }
            }
        }
    }
    val highWear = remember(board) {
        board.filter {
            (it.compound.equals("SOFT", ignoreCase = true) && it.tyreAge >= 14) ||
                (it.compound.equals("MEDIUM", ignoreCase = true) && it.tyreAge >= 24)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), accentTint = Color(0xFF10B981)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Live DRS Battle Radar (< 1.2s)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                if (battles.isEmpty()) {
                    Text("No active DRS battles right now.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    battles.take(6).forEach { (ahead, behind, gap) ->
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
                                selected = true,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = { onOpenDuel(listOf(ahead.racingNumber, behind.racingNumber)) },
                            ) {
                                Text("Duel", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }

        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), accentTint = Color(0xFFF59E0B)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Tyre Cliff Watch", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                if (highWear.isEmpty()) {
                    Text("All stints currently inside optimal grip window.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    highWear.take(6).forEach { d ->
                        Text(
                            text = "• P${d.position} ${d.tla}: ${d.tyreAge} laps on ${d.compound}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
