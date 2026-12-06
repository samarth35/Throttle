package com.throttle.f1.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.throttle.f1.data.model.WeatherData
import com.throttle.f1.ui.theme.LocalUiPrefs

@Composable
fun AnimatedWeatherCard(
    weather: WeatherData?,
    twilight: Boolean = true,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val prefs = LocalUiPrefs.current
    val isWet = (weather?.rainfall ?: 0.0) > 0.0
    val animate = !prefs.lowLagMode && prefs.bgMotion

    val transition = rememberInfiniteTransition(label = "weather_anim")
    val sunAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sun_rot",
    )
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "rain_wind_phase",
    )

    val heroColor = when {
        isWet -> Color(0xFF38BDF8)
        twilight -> Color(0xFFF59E0B)
        else -> Color(0xFFFACC15)
    }

    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = if (compact) 12.dp else 16.dp,
        accentTint = heroColor,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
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
                        modifier = Modifier.size(if (compact) 34.dp else 44.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (animate && isWet) {
                            Canvas(modifier = Modifier.matchParentSize()) {
                                for (i in 0..3) {
                                    val x = size.width * (0.2f + i * 0.2f)
                                    val yStart = ((phase + i * 0.28f) % 1f) * size.height
                                    drawLine(
                                        color = Color(0xFF38BDF8),
                                        start = Offset(x, yStart),
                                        end = Offset(x - 4f, (yStart + 10f).coerceAtMost(size.height)),
                                        strokeWidth = 2.2f,
                                        cap = StrokeCap.Round,
                                    )
                                }
                            }
                        }
                        Icon(
                            imageVector = if (isWet) Icons.Rounded.WaterDrop else Icons.Rounded.WbSunny,
                            contentDescription = if (isWet) "Wet Track" else "Clear Track",
                            tint = heroColor,
                            modifier = Modifier
                                .size(if (compact) 24.dp else 30.dp)
                                .graphicsLayer {
                                    if (animate && !isWet) rotationZ = sunAngle
                                },
                        )
                    }

                    Column {
                        Text(
                            text = if (isWet) "Wet Track Conditions" else if (twilight) "Twilight Clear Track" else "Clear Dry Track",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Track ${weather?.trackTemp?.let { "${it}°C" } ?: "--"} • Air ${weather?.airTemp?.let { "${it}°C" } ?: "--"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                RimChip(selected = true, accentColor = heroColor) {
                    Text(
                        text = if (isWet) "WET" else "DRY",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Animated wind + condition flow strip
            if (!compact) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                ) {
                    val offset = if (animate) phase * 48f else 0f
                    var x = -48f + offset
                    while (x < size.width) {
                        drawLine(
                            color = heroColor.copy(alpha = 0.28f),
                            start = Offset(x, size.height / 2f),
                            end = Offset(x + 26f, size.height / 2f),
                            strokeWidth = 2.5f,
                            cap = StrokeCap.Round,
                        )
                        x += 48f
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                WeatherMetricPill(
                    icon = Icons.Rounded.DeviceThermostat,
                    label = "TRACK",
                    value = weather?.trackTemp?.let { "${it}°C" } ?: "--",
                    tint = Color(0xFFFF6B35),
                )
                WeatherMetricPill(
                    icon = Icons.Rounded.WbSunny,
                    label = "AIR",
                    value = weather?.airTemp?.let { "${it}°C" } ?: "--",
                    tint = Color(0xFFF59E0B),
                )
                WeatherMetricPill(
                    icon = Icons.Rounded.Opacity,
                    label = "HUMID",
                    value = weather?.humidity?.let { "${it.toInt()}%" } ?: "--",
                    tint = Color(0xFF38BDF8),
                )
                WeatherMetricPill(
                    icon = Icons.Rounded.Air,
                    label = "WIND",
                    value = weather?.windSpeed?.let { "${it}m/s" } ?: "--",
                    tint = Color(0xFF34D399),
                )
            }
        }
    }
}

@Composable
private fun WeatherMetricPill(
    icon: ImageVector,
    label: String,
    value: String,
    tint: Color,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
