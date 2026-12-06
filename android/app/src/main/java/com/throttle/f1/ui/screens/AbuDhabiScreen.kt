package com.throttle.f1.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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

@Composable
fun AbuDhabiScreen(
    dossier: AbuDhabiDossier?,
    snapshot: LiveSnapshot?,
    onLaunchPitWall: () -> Unit,
    onToggleRecording: (Boolean) -> Unit,
) {
    val activeDossier = dossier ?: AbuDhabiDossier()
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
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

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onLaunchPitWall,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Open Pit Wall", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Yas Marina Circuit Telemetry Preview",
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
                        StatPill("PIT LOSS", "${activeDossier.dossier.pitLossSec}s")
                    }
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

        item { Spacer(modifier = Modifier.height(16.dp)) }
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
