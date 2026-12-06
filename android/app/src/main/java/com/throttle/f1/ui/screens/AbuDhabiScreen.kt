package com.throttle.f1.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.throttle.f1.data.model.AbuDhabiDossier
import com.throttle.f1.data.model.LiveSnapshot
import com.throttle.f1.ui.components.CircuitMapCanvas
import com.throttle.f1.ui.components.LiquidGlassCard
import com.throttle.f1.ui.components.RimChip
import kotlinx.coroutines.delay
import java.time.Instant

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AbuDhabiScreen(
    dossier: AbuDhabiDossier?,
    snapshot: LiveSnapshot?,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onLaunchPitWall: () -> Unit,
    onToggleRecording: (Boolean) -> Unit,
) {
    val activeDossier = dossier ?: AbuDhabiDossier()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
        }
    }

    val targetUtcMs = remember(activeDossier.nextSession.utc) {
        runCatching { Instant.parse(activeDossier.nextSession.utc).toEpochMilli() }.getOrNull()
    }
    val countdownLabel = remember(nowMs, targetUtcMs) {
        if (targetUtcMs == null) return@remember "--:--:--"
        val diffSec = ((targetUtcMs - nowMs) / 1000L).coerceAtLeast(0L)
        if (diffSec == 0L) "SESSION ACTIVE / COMPLETED"
        else {
            val d = diffSec / 86400
            val h = (diffSec % 86400) / 3600
            val m = (diffSec % 3600) / 60
            val s = diffSec % 60
            if (d > 0) "${d}d ${h}h ${m}m ${s}s" else String.format("%02dh %02dm %02ds", h, m, s)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RimChip {
                            Text(
                                text = "ROUND ${activeDossier.round} • ${activeDossier.dates}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        RimChip(
                            selected = snapshot?.recording == true,
                            accentColor = Color(0xFFEF4444),
                            onClick = { onToggleRecording(!(snapshot?.recording ?: false)) },
                        ) {
                            Text(
                                text = if (snapshot?.recording == true) "REC ON" else "REC OFF",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (snapshot?.recording == true) Color(0xFFF87171) else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    Text(
                        text = activeDossier.eventName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${activeDossier.circuitName} • ${activeDossier.location}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                    )

                    // Live Countdown Banner
                    LiquidGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = 12.dp,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "NEXT: ${activeDossier.nextSession.name.ifBlank { "Abu Dhabi GP" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                                Text(
                                    text = activeDossier.nextSession.istLabel.ifBlank { "Yas Marina" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                )
                            }
                            Text(
                                text = countdownLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    Button(
                        onClick = onLaunchPitWall,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Launch Live Pit Wall", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Yas Marina Telemetry & Circuit Specs",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    CircuitMapCanvas(
                        trackPoints = snapshot?.trackPoints?.takeIf { it.size > 5 } ?: activeDossier.points,
                        positions = snapshot?.positions ?: emptyList(),
                        selectedDrivers = snapshot?.selectedDrivers ?: emptyList(),
                        showLabels = false,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        StatPill("LENGTH", "${activeDossier.dossier.lengthKm} km")
                        StatPill("LAPS", "${activeDossier.dossier.laps}")
                        StatPill("TURNS", "${activeDossier.dossier.turns}")
                        StatPill("DRS", "${activeDossier.dossier.drsZones} zones")
                    }
                    if (activeDossier.dossier.compounds.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            activeDossier.dossier.compounds.forEach { comp ->
                                RimChip {
                                    Text(comp, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            RimChip {
                                Text("Pit Loss ${activeDossier.dossier.pitLossSec}s", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                    if (activeDossier.dossier.twilightNote.isNotBlank()) {
                        Text(
                            text = activeDossier.dossier.twilightNote,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        )
                    }
                    Text(
                        text = "SignalR packets: ${activeDossier.readiness.signalrEvents} • Archived sessions: ${activeDossier.readiness.capturedSessions}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        }

        items(activeDossier.sessions) { session ->
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${session.code} • ${session.name}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${session.istLabel} | ${session.gstLabel}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                        )
                    }
                    RimChip(
                        selected = session.status == "live",
                        accentColor = if (session.status == "live") Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                    ) {
                        Text(
                            text = session.status.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun StatPill(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
