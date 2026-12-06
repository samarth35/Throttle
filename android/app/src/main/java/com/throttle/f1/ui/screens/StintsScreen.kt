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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.throttle.f1.data.model.LiveSnapshot
import com.throttle.f1.ui.components.DriverAvatarBadge
import com.throttle.f1.ui.components.LiquidGlassCard
import com.throttle.f1.ui.components.RimChip
import com.throttle.f1.ui.theme.parseHexColor

private fun stintColor(compound: String): Color = when (compound.uppercase()) {
    "SOFT" -> Color(0xFFEF4444)
    "MEDIUM" -> Color(0xFFF59E0B)
    "HARD" -> Color(0xFFE2E8F0)
    "INTERMEDIATE" -> Color(0xFF10B981)
    "WET" -> Color(0xFF38BDF8)
    else -> Color(0xFF64748B)
}

@Composable
fun StintsScreen(
    snapshot: LiveSnapshot?,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val stints = snapshot?.stints ?: emptyList()
    val pitTimes = snapshot?.pitLaneTimes ?: emptyList()
    val totalLaps = (snapshot?.session?.totalLaps ?: 58).coerceAtLeast(1)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text(
                text = "Tyre Strategy & Pit Stops",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        if (pitTimes.isNotEmpty()) {
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Recent Pit Lane Stops",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        pitTimes.take(6).forEach { pit ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${pit.tla.ifBlank { "#${pit.racingNumber}" }} • Lap ${pit.lap ?: "--"}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${pit.duration}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                    }
                }
            }
        }

        items(stints, key = { it.racingNumber }) { driver ->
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
                                size = 28.dp,
                            )
                            Text(
                                text = "P${driver.position} ${driver.tla} • ${driver.teamName}",
                                style = MaterialTheme.typography.titleMedium,
                                color = parseHexColor(driver.teamColour),
                            )
                        }
                        RimChip {
                            Text(
                                text = "${driver.stints.size} stint(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        driver.stints.forEach { st ->
                            val frac = (st.totalLaps.coerceAtLeast(1).toFloat() / totalLaps.toFloat()).coerceIn(0.05f, 1f)
                            Box(
                                modifier = Modifier
                                    .weight(frac)
                                    .height(14.dp)
                                    .background(stintColor(st.compound))
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        driver.stints.forEach { st ->
                            Text(
                                text = "${st.compound.take(1)}:${st.totalLaps}L",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
