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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.throttle.f1.data.model.AbuDhabiDossier
import com.throttle.f1.data.model.CalendarRace
import com.throttle.f1.data.model.GridDriver
import com.throttle.f1.data.model.LiveSnapshot
import com.throttle.f1.data.model.StandingsResponse
import com.throttle.f1.ui.components.AnimatedWeatherCard
import com.throttle.f1.ui.components.DriverAvatarBadge
import com.throttle.f1.ui.components.LiquidGlassCard
import com.throttle.f1.ui.components.NationalityBadge
import com.throttle.f1.ui.components.RimChip
import com.throttle.f1.ui.components.TeamLogoBadge
import com.throttle.f1.ui.theme.parseHexColor
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val LOCAL_TIME_FMT = DateTimeFormatter.ofPattern("EEE dd MMM • hh:mm a z", Locale.getDefault())

fun formatLocalSessionTime(isoUtc: String): String = runCatching {
    Instant.parse(isoUtc)
        .atZone(ZoneId.systemDefault())
        .format(LOCAL_TIME_FMT)
}.getOrElse {
    isoUtc.replace("T", " ").removeSuffix("Z") + " UTC"
}

@Composable
fun HomeScreen(
    calendar: List<CalendarRace>,
    standings: StandingsResponse?,
    gridDrivers: List<GridDriver>,
    dossier: AbuDhabiDossier?,
    snapshot: LiveSnapshot?,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onLaunchPitWall: () -> Unit,
    onNavigateTab: (Int) -> Unit,
    onOpenDriverProfile: (String) -> Unit,
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
        }
    }

    // Dynamically pick the current/next Grand Prix across any season from Calendar + Live Snapshot
    val featuredRace = remember(calendar) {
        calendar.firstOrNull { it.status == "live" }
            ?: calendar.firstOrNull { it.status == "upcoming" }
            ?: calendar.lastOrNull()
    }

    val gpTitle = featuredRace?.raceName
        ?: snapshot?.session?.meetingName?.takeIf { it.isNotBlank() }
        ?: dossier?.eventName
        ?: "Formula 1 Grand Prix"
    val gpCircuit = featuredRace?.circuitName
        ?: snapshot?.session?.circuit?.takeIf { it.isNotBlank() }
        ?: dossier?.circuitName
        ?: "Grand Prix Circuit"
    val gpCountry = featuredRace?.country
        ?: snapshot?.session?.country?.takeIf { it.isNotBlank() }
        ?: dossier?.location?.substringAfter(",")?.trim()
        ?: "F1"
    val gpRound = featuredRace?.round ?: dossier?.round ?: 1
    val gpSeason = featuredRace?.season ?: standings?.season ?: dossier?.season ?: 2026
    val gpDates = featuredRace?.date?.takeIf { it.isNotBlank() } ?: dossier?.dates ?: "Season Calendar"

    val nextSessionUtc = remember(featuredRace, dossier, nowMs) {
        val calUpcoming = featuredRace?.sessions
            ?.firstOrNull { s ->
                runCatching { Instant.parse(s.datetime).toEpochMilli() > nowMs }.getOrDefault(false)
            }?.datetime
        calUpcoming ?: featuredRace?.datetime?.takeIf { it.isNotBlank() } ?: dossier?.nextSession?.utc
    }

    val targetUtcMs = remember(nextSessionUtc) {
        nextSessionUtc?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
    }
    val countdownParts = remember(nowMs, targetUtcMs) {
        val diff = ((targetUtcMs ?: nowMs) - nowMs).coerceAtLeast(0L) / 1000L
        listOf(
            "DAYS" to String.format("%02d", diff / 86400),
            "HRS" to String.format("%02d", (diff % 86400) / 3600),
            "MIN" to String.format("%02d", (diff % 3600) / 60),
            "SEC" to String.format("%02d", diff % 60),
        )
    }

    // World Champion Spotlight (Kimi Antonelli - 2026 World Champion)
    val championDriver = remember(gridDrivers) {
        gridDrivers.firstOrNull { it.ergastId == "antonelli" }
            ?: gridDrivers.firstOrNull { it.tla == "ANT" }
    }
    val championStanding = remember(standings) {
        standings?.drivers?.firstOrNull { it.driverId == "antonelli" || it.code == "ANT" }
    }

    val podium = (snapshot?.leaderboard ?: emptyList()).take(3)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Dynamic Editorial Grand Prix Hero Card
        item {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentTint = MaterialTheme.colorScheme.primary,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NationalityBadge(
                            nationality = gpCountry,
                            label = "ROUND $gpRound • $gpSeason",
                        )
                        RimChip(
                            selected = snapshot?.isLive == true,
                            accentColor = Color(0xFF10B981),
                        ) {
                            Text(
                                text = if (snapshot?.isLive == true) "LIVE SESSION" else (featuredRace?.status?.uppercase() ?: "GRAND PRIX"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = gpTitle,
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "$gpCircuit • $gpDates",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        countdownParts.forEach { (unit, value) ->
                            LiquidGlassCard(
                                modifier = Modifier.weight(1f),
                                contentPadding = 10.dp,
                            ) {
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
                                        text = unit,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = onLaunchPitWall,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Enter Live Pit Wall", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 2026 World Champion Spotlight: Kimi Antonelli
        item {
            val champColor = parseHexColor(championDriver?.teamColour ?: "#27F4D2")
            val champHeadshot = championDriver?.headshotUrl ?: championStanding?.headshotUrl
            val champLogo = championDriver?.teamLogo ?: championStanding?.teamLogo
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                accentTint = champColor,
                onClick = {
                    onOpenDriverProfile(championDriver?.ergastId ?: "antonelli")
                },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DriverAvatarBadge(
                        headshotUrl = champHeadshot,
                        tla = "ANT",
                        teamColour = "#27F4D2",
                        size = 58.dp,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            RimChip(selected = true, accentColor = Color(0xFFF59E0B)) {
                                Text(
                                    text = "🏆 2026 WORLD CHAMPION",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        Text(
                            text = "Kimi Antonelli #12",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            TeamLogoBadge(logoUrl = champLogo, teamColour = "#27F4D2", size = 16.dp)
                            NationalityBadge(nationality = "IT", label = "Mercedes")
                        }
                    }
                }
            }
        }

        // Animated Weather Hero Card
        item {
            AnimatedWeatherCard(
                weather = snapshot?.weather,
                twilight = featuredRace?.time?.startsWith("13") == true || featuredRace?.time?.startsWith("14") == true,
            )
        }

        // Live Top 3 Podium Editorial Cards
        if (podium.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "On-Track Leaders",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(podium, key = { it.racingNumber }) { entry ->
                            val col = parseHexColor(entry.teamColour)
                            LiquidGlassCard(
                                modifier = Modifier.width(172.dp),
                                contentPadding = 12.dp,
                                accentTint = col,
                                onClick = onLaunchPitWall,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "P${entry.position}",
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = col,
                                        )
                                        TeamLogoBadge(logoUrl = entry.teamLogo, teamColour = entry.teamColour, size = 20.dp)
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        DriverAvatarBadge(
                                            headshotUrl = entry.headshotUrl,
                                            tla = entry.tla,
                                            teamColour = entry.teamColour,
                                            size = 48.dp,
                                        )
                                        Column {
                                            Text(
                                                text = entry.tla,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = if (entry.position == 1) "LEADER" else entry.gapToLeader.ifBlank { entry.interval },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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

        // Interactive 2x2 Command Center
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Command Center",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExploreTile(
                        title = "Insights Lab",
                        subtitle = "Lap & cornering duels",
                        icon = Icons.Rounded.Insights,
                        accent = Color(0xFF22D3EE),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(2) },
                    )
                    ExploreTile(
                        title = "Track Radar",
                        subtitle = "Follow any car live",
                        icon = Icons.Rounded.MyLocation,
                        accent = Color(0xFFFF3B30),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(1) },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ExploreTile(
                        title = "Standings",
                        subtitle = "Drivers & teams",
                        icon = Icons.Rounded.EmojiEvents,
                        accent = Color(0xFFF59E0B),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(3) },
                    )
                    ExploreTile(
                        title = "Season Calendar",
                        subtitle = "All Grands Prix & results",
                        icon = Icons.Rounded.CalendarMonth,
                        accent = Color(0xFF10B981),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(4) },
                    )
                }
            }
        }

        // Dynamic Weekend Session Timeline
        val sessionItems = featuredRace?.sessions ?: emptyList()
        if (sessionItems.isNotEmpty()) {
            item {
                Text(
                    text = "Weekend Sessions",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 2.dp),
                )
            }
            items(sessionItems) { s ->
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Text(
                                text = s.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            text = formatLocalSessionTime(s.datetime),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun ExploreTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    LiquidGlassCard(
        modifier = modifier,
        contentPadding = 14.dp,
        accentTint = accent,
        onClick = onClick,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accent,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
