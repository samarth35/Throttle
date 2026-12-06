package com.throttle.f1.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
import com.throttle.f1.ui.theme.parseHexColor
import kotlin.math.max

@Composable
fun CircuitMapCanvas(
    trackPoints: List<List<Double>>,
    positions: List<CarPosition>,
    selectedDrivers: List<String>,
    showLabels: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(230.dp)
    ) {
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
        val scale = minOf(drawW / spanX.toFloat(), drawH / spanY.toFloat())
        val ox = pad + (drawW - spanX.toFloat() * scale) / 2f
        val oy = pad + (drawH - spanY.toFloat() * scale) / 2f

        fun toPx(x: Double, y: Double): Offset = Offset(
            ox + ((x - minX).toFloat() * scale),
            oy + ((y - minY).toFloat() * scale),
        )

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
                color = Color.White.copy(alpha = 0.14f),
                style = Stroke(width = 12f, cap = StrokeCap.Round, join = StrokeJoin.Round),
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
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }

            drawSector(0, s1End, Color(0xFF22D3EE))
            drawSector(s1End, s2End, Color(0xFFEC4899))
            drawSector(s2End, n - 1, Color(0xFFF59E0B))
        }

        val sortedCars = positions.sortedByDescending { it.position }
        for (car in sortedCars) {
            val pos = toPx(car.x, car.y)
            val color = parseHexColor(car.teamColour)
            val selected = selectedDrivers.contains(car.racingNumber)

            if (selected) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.2f),
                    radius = 16f,
                    center = pos,
                )
                drawCircle(
                    color = Color.White,
                    radius = 16f,
                    center = pos,
                    style = Stroke(width = 2.5f),
                )
            }

            drawCircle(
                color = color,
                radius = if (selected) 9f else 7f,
                center = pos,
            )
            drawCircle(
                color = Color(0xFF05070C),
                radius = if (selected) 9f else 7f,
                center = pos,
                style = Stroke(width = 2f),
            )

            if (showLabels || selected || car.position <= 3) {
                val measured = textMeasurer.measure(
                    text = car.tla,
                    style = TextStyle(
                        color = if (selected) Color.Yellow else Color.White,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                drawText(
                    textLayoutResult = measured,
                    topLeft = Offset(pos.x + 11f, pos.y - 8f),
                )
            }
        }
    }
}
