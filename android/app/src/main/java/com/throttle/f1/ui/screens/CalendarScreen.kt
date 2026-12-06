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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import com.throttle.f1.data.model.CalendarRace
import com.throttle.f1.data.model.RoundResultsResponse
import com.throttle.f1.ui.components.LiquidGlassCard
import com.throttle.f1.ui.components.NationalityBadge
import com.throttle.f1.ui.components.RimChip

@Composable
fun CalendarScreen(
    races: List<CalendarRace>,
    roundResults: Map<Int, RoundResultsResponse>,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onExpandRound: (Int, Int) -> Unit,
) {
    var expandedRound by remember { mutableStateOf<Int?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                text = "2026 Calendar (${races.size} Rounds)",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        items(races, key = { it.round }) { race ->
            val isExpanded = expandedRound == race.round
            val results = roundResults[race.round]

            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val next = if (isExpanded) null else race.round
                    expandedRound = next
                    if (next != null && race.status == "completed") {
                        onExpandRound(race.season, race.round)
                    }
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "R${race.round} • ${race.raceName}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            NationalityBadge(
                                nationality = race.country.ifBlank { race.locality },
                                label = "${race.circuitName} • ${race.country}",
                            )
                            Text(
                                text = "${race.date}${if (race.hasSprint) " • Sprint Weekend" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        RimChip(
                            selected = race.status == "live",
                            accentColor = if (race.status == "live") Color(0xFF10B981) else MaterialTheme.colorScheme.primary,
                        ) {
                            Text(
                                text = race.status.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    if (isExpanded) {
                        if (race.sessions.isNotEmpty()) {
                            Text(
                                text = "Weekend Schedule:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            race.sessions.forEach { s ->
                                Text(
                                    text = "• ${s.name}: ${formatLocalSessionTime(s.datetime)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }

                        if (results != null && results.race.isNotEmpty()) {
                            Text(
                                text = "Top 5 Finishers:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            results.race.take(5).forEach { r ->
                                Text(
                                    text = "P${r.position} ${r.code} (${r.teamName}) — ${r.time} (+${r.points.toInt()} pts)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
