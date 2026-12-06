package com.throttle.f1.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.throttle.f1.ui.theme.parseHexColor
import com.throttle.f1.ui.theme.toHexColor
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

@Composable
fun ColorWheelPicker(
    currentHex: String,
    onColorSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val initialColor = remember(currentHex) { parseHexColor(currentHex) }
    val initialHsv = remember(initialColor) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(initialColor.toArgb(), it) }
    }

    var hue by remember(currentHex) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(currentHex) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(currentHex) { mutableFloatStateOf(initialHsv[2].coerceAtLeast(0.25f)) }
    var hexDraft by remember(currentHex) { mutableStateOf(currentHex.uppercase()) }

    fun emitColor(h: Float, s: Float, v: Float) {
        val c = Color.hsv(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0.15f, 1f))
        val hex = toHexColor(c)
        hexDraft = hex
        onColorSelected(hex)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val hueSpectrum = remember {
            listOf(
                Color.Red,
                Color.Yellow,
                Color.Green,
                Color.Cyan,
                Color.Blue,
                Color.Magenta,
                Color.Red,
            )
        }

        Canvas(
            modifier = Modifier
                .size(196.dp)
                .pointerInput(value) {
                    detectTapGestures { offset ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val radius = min(cx, cy)
                        val dx = offset.x - cx
                        val dy = offset.y - cy
                        val dist = hypot(dx, dy)
                        val newSat = (dist / radius).coerceIn(0f, 1f)
                        val deg = ((atan2(dy, dx) * 180f / PI.toFloat()) + 360f) % 360f
                        hue = deg
                        saturation = newSat
                        emitColor(hue, saturation, value)
                    }
                }
                .pointerInput(value) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val radius = min(cx, cy)
                        val dx = change.position.x - cx
                        val dy = change.position.y - cy
                        val dist = hypot(dx, dy)
                        val newSat = (dist / radius).coerceIn(0f, 1f)
                        val deg = ((atan2(dy, dx) * 180f / PI.toFloat()) + 360f) % 360f
                        hue = deg
                        saturation = newSat
                        emitColor(hue, saturation, value)
                    }
                }
        ) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)

            drawCircle(
                brush = Brush.sweepGradient(hueSpectrum, center),
                radius = radius,
                center = center,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
            if (value < 1f) {
                drawCircle(
                    color = Color.Black.copy(alpha = (1f - value).coerceIn(0f, 0.78f)),
                    radius = radius,
                    center = center,
                )
            }

            // Thumb indicator
            val rad = hue * PI.toFloat() / 180f
            val tx = center.x + cos(rad) * saturation * radius
            val ty = center.y + sin(rad) * saturation * radius
            drawCircle(
                color = Color.White,
                radius = 10.dp.toPx(),
                center = Offset(tx, ty),
            )
            drawCircle(
                color = Color.hsv(hue, saturation, value),
                radius = 7.dp.toPx(),
                center = Offset(tx, ty),
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Brightness: ${(value * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = value,
                onValueChange = {
                    value = it
                    emitColor(hue, saturation, value)
                },
                valueRange = 0.25f..1f,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.hsv(hue, saturation, value))
                    .border(1.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f), CircleShape)
            )
            OutlinedTextField(
                value = hexDraft,
                onValueChange = { hexDraft = it.take(7) },
                label = { Text("Hex (#RRGGBB)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = {
                    val normalized = if (hexDraft.startsWith("#")) hexDraft else "#$hexDraft"
                    val parsed = parseHexColor(normalized, Color.Transparent)
                    if (parsed != Color.Transparent) {
                        onColorSelected(toHexColor(parsed))
                    }
                },
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text("Apply")
            }
        }
    }
}
