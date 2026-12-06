package com.throttle.f1.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.throttle.f1.data.model.CarPosition
import com.throttle.f1.data.model.TelemetrySample
import com.throttle.f1.ui.theme.LocalUiPrefs
import com.throttle.f1.ui.theme.isLightAppearance
import com.throttle.f1.ui.theme.parseHexColor
import kotlin.math.max

@Composable
fun CircuitMapCanvas(
    trackPoints: List<List<Double>>,
    positions: List<CarPosition>,
    selectedDrivers: List<String>,
    followedDriver: String? = null,
    telemetryMap: Map<String, List<TelemetrySample>> = emptyMap(),
    showLabels: Boolean = true,
    onFollowDriver: ((String?) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val prefs = LocalUiPrefs.current
    val isLight = isLightAppearance(prefs)
    val textMeasurer = rememberTextMeasurer()

    // Maintain short comet motion trails per car
    val trails = remember { mutableStateMapOf<String, List<Pair<Double, Double>>>() }
    LaunchedEffect(positions) {
        for (car in positions) {
            val prev = trails[car.racingNumber].orEmpty()
            val last = prev.lastOrNull()
            if (last == null || last.first != car.x || last.second != car.y) {
                trails[car.racingNumber] = (prev + (car.x to car.y)).takeLast(14)
            }
        }
    }

    val followedCar = positions.firstOrNull { it.racingNumber == followedDriver }
    val zoomTarget = if (followedCar != null) 2.25f else 1.0f
    val zoom by animateFloatAsState(
        targetValue = zoomTarget,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "cam_zoom",
    )

    val focusXTarget = followedCar?.x?.toFloat() ?: 0f
    val focusYTarget = followedCar?.y?.toFloat() ?: 0f
    val focusX by animateFloatAsState(
        targetValue = focusXTarget,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "cam_fx",
    )
    val focusY by animateFloatAsState(
        targetValue = focusYTarget,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "cam_fy",
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(if (followedCar != null) 270.dp else 235.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (isLight) Color(0xFFE9EEF7) else Color(0xFF07090F)),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pts = trackPoints.filter { it.size >= 2 }
                val allX = mutableListOf<Double>()
                val allY = mutableListOf<Double>()
                pts.forEach {
                    allX.add(it[0])
                    allY.add(it[1])
                }
                positions.forEach {
                    allX.add(it.x)
                    allY.add(it.y)
                }
                if (allX.isEmpty()) return@Canvas

                val minX = allX.min()
                val maxX = allX.max()
                val minY = allY.min()
                val maxY = allY.max()
                val spanX = max(maxX - minX, 1e-6)
                val spanY = max(maxY - minY, 1e-6)
                val pad = 32f
                val drawW = max(60f, size.width - pad * 2f)
                val drawH = max(60f, size.height - pad * 2f)
                val baseScale = minOf(drawW / spanX.toFloat(), drawH / spanY.toFloat())
                val ox = pad + (drawW - spanX.toFloat() * baseScale) / 2f
                val oy = pad + (drawH - spanY.toFloat() * baseScale) / 2f

                fun basePx(x: Double, y: Double): Offset = Offset(
                    ox + ((x - minX).toFloat() * baseScale),
                    oy + ((y - minY).toFloat() * baseScale),
                )

                val centerScreen = Offset(size.width / 2f, size.height / 2f)
                val camTargetPx = if (followedCar != null) basePx(focusX.toDouble(), focusY.toDouble()) else centerScreen

                fun toPx(x: Double, y: Double): Offset {
                    val p = basePx(x, y)
                    return Offset(
                        centerScreen.x + (p.x - camTargetPx.x) * zoom,
                        centerScreen.y + (p.y - camTargetPx.y) * zoom,
                    )
                }

                if (pts.size > 5) {
                    val n = pts.size
                    val s1End = (n * 0.33).toInt()
                    val s2End = (n * 0.67).toInt()

                    val fullPath = Path()
                    pts.forEachIndexed { idx, p ->
                        val o = toPx(p[0], p[1])
                        if (idx == 0) fullPath.moveTo(o.x, o.y) else fullPath.lineTo(o.x, o.y)
                    }
                    drawPath(
                        path = fullPath,
                        color = if (isLight) Color(0xFF0A0D14).copy(alpha = 0.14f) else Color.White.copy(alpha = 0.15f),
                        style = Stroke(width = 11f * zoom.coerceAtMost(1.5f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )

                    fun drawSector(start: Int, end: Int, color: Color) {
                        val p = Path()
                        for (i in start..minOf(end, n - 1)) {
                            val o = toPx(pts[i][0], pts[i][1])
                            if (i == start) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y)
                        }
                        drawPath(
                            path = p,
                            color = color,
                            style = Stroke(width = 3.2f * zoom.coerceAtMost(1.4f), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }

                    drawSector(0, s1End, Color(0xFF22D3EE))
                    drawSector(s1End, s2End, Color(0xFFEC4899))
                    drawSector(s2End, n - 1, Color(0xFFF59E0B))

                    // Start / Finish Pin
                    val sf = toPx(pts[0][0], pts[0][1])
                    drawCircle(color = Color(0xFFFF3B30), radius = 6f, center = sf)
                }

                // Draw car comet trails for followed / selected cars
                for (car in positions) {
                    val isFollowed = car.racingNumber == followedDriver
                    val isSelected = selectedDrivers.contains(car.racingNumber)
                    if (isFollowed || isSelected) {
                        val ptsList = trails[car.racingNumber].orEmpty()
                        if (ptsList.size >= 2) {
                            val teamCol = parseHexColor(car.teamColour)
                            for (i in 1 until ptsList.size) {
                                val alpha = (i.toFloat() / ptsList.size) * (if (isFollowed) 0.9f else 0.45f)
                                val p1 = toPx(ptsList[i - 1].first, ptsList[i - 1].second)
                                val p2 = toPx(ptsList[i].first, ptsList[i].second)
                                drawLine(
                                    color = teamCol.copy(alpha = alpha),
                                    start = p1,
                                    end = p2,
                                    strokeWidth = if (isFollowed) 5.5f else 3.5f,
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                    }
                }

                val sortedCars = positions.sortedByDescending { it.position }
                for (car in sortedCars) {
                    val pos = toPx(car.x, car.y)
                    val color = parseHexColor(car.teamColour)
                    val isFollowed = car.racingNumber == followedDriver
                    val selected = selectedDrivers.contains(car.racingNumber) || isFollowed

                    if (isFollowed) {
                        drawCircle(
                            color = color.copy(alpha = 0.24f),
                            radius = 24f,
                            center = pos,
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 18f,
                            center = pos,
                            style = Stroke(width = 2.5f),
                        )
                    } else if (selected) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.22f),
                            radius = 15f,
                            center = pos,
                        )
                    }

                    val r = when {
                        isFollowed -> 11f
                        selected -> 8.5f
                        else -> 6.5f
                    }
                    drawCircle(color = color, radius = r, center = pos)
                    drawCircle(
                        color = if (isLight) Color.White else Color(0xFF07090F),
                        radius = r,
                        center = pos,
                        style = Stroke(width = 2f),
                    )

                    if (showLabels || selected || car.position <= 3) {
                        val labelColor = if (isFollowed) {
                            Color.Yellow
                        } else if (isLight) {
                            Color(0xFF0A0D14)
                        } else {
                            Color.White
                        }
                        val measured = textMeasurer.measure(
                            text = car.tla,
                            style = TextStyle(
                                color = labelColor,
                                fontSize = if (isFollowed) 11.sp else 9.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        drawText(
                            textLayoutResult = measured,
                            topLeft = Offset(pos.x + r + 4f, pos.y - 7f),
                        )
                    }
                }
            }

            // Floating HUD overlay when following a car
            if (followedCar != null) {
                val sample = telemetryMap[followedCar.racingNumber]?.lastOrNull()
                val speed = sample?.speed ?: followedCar.speed
                val gear = sample?.gear ?: 0
                val drsOpen = (sample?.drs ?: 0) >= 10
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xD90A0D14))
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = null,
                        tint = parseHexColor(followedCar.teamColour),
                        modifier = Modifier.height(16.dp),
                    )
                    Text(
                        text = "FOLLOW P${followedCar.position} ${followedCar.tla} • $speed km/h • G$gear" + if (drsOpen) " • DRS" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }

            if (onFollowDriver != null && followedCar != null) {
                RimChip(
                    selected = true,
                    accentColor = MaterialTheme.colorScheme.primary,
                    onClick = { onFollowDriver(null) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CenterFocusStrong,
                        contentDescription = "Full Track",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.height(14.dp),
                    )
                    Text(
                        text = " Full Track",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        // Quick-Follow Car Chips
        if (onFollowDriver != null && positions.isNotEmpty()) {
            val quickCars = remember(positions, selectedDrivers) {
                val top = positions.sortedBy { it.position }.take(8)
                val sel = positions.filter { selectedDrivers.contains(it.racingNumber) }
                (sel + top).distinctBy { it.racingNumber }.take(10)
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    RimChip(
                        selected = followedDriver == null,
                        accentColor = MaterialTheme.colorScheme.primary,
                        onClick = { onFollowDriver(null) },
                    ) {
                        Text("Full Track", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                items(quickCars, key = { it.racingNumber }) { car ->
                    val active = followedDriver == car.racingNumber
                    RimChip(
                        selected = active,
                        accentColor = parseHexColor(car.teamColour),
                        onClick = { onFollowDriver(if (active) null else car.racingNumber) },
                    ) {
                        Text(
                            text = "P${car.position} ${car.tla}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}
