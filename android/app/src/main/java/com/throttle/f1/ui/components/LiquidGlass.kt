package com.throttle.f1.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.throttle.f1.ui.theme.LocalUiPrefs
import com.throttle.f1.ui.theme.cardCornerRadius

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val prefs = LocalUiPrefs.current
    val isLight = prefs.bgTheme == "manga_morning" || (prefs.bgTheme == "custom" && prefs.lightInkMode)
    val radius = cardCornerRadius(prefs.cornerStyle)
    val shape = RoundedCornerShape(radius)
    val defaultPad = if (prefs.uiDensity == "compact") 12.dp else 16.dp
    val pad = contentPadding ?: defaultPad

    val bgModifier = if (prefs.lowLagMode) {
        val solid = if (isLight) Color(0xF0F4FAFF) else Color(0xEB0C101A)
        Modifier.background(solid, shape)
    } else {
        val alpha = prefs.glassOpacity.coerceIn(0.14f, 0.85f)
        val brush = if (isLight) {
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = (alpha + 0.34f).coerceAtMost(0.92f)),
                    Color(0xFFF0F7FF).copy(alpha = (alpha + 0.18f).coerceAtMost(0.82f)),
                )
            )
        } else {
            Brush.linearGradient(
                listOf(
                    Color(0xFF161C2E).copy(alpha = (alpha + 0.22f).coerceAtMost(0.92f)),
                    Color(0xFF0A0E18).copy(alpha = (alpha + 0.12f).coerceAtMost(0.86f)),
                )
            )
        }
        Modifier.background(brush, shape)
    }

    val borderColor = if (prefs.lowLagMode) {
        if (isLight) Color(0x220F172A) else Color(0x1FFFFFFF)
    } else {
        val rim = (prefs.glassRim * 0.85f).coerceIn(0.10f, 0.55f)
        if (isLight) Color.White.copy(alpha = (rim + 0.3f).coerceAtMost(0.85f))
        else Color.White.copy(alpha = rim)
    }

    val clickableMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Box(
        modifier = modifier
            .clip(shape)
            .then(bgModifier)
            .border(1.dp, borderColor, shape)
            .then(clickableMod)
            .padding(pad),
        content = content,
    )
}

@Composable
fun RimChip(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accentColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val prefs = LocalUiPrefs.current
    val isLight = prefs.bgTheme == "manga_morning" || (prefs.bgTheme == "custom" && prefs.lightInkMode)
    val bg = when {
        selected && accentColor != null -> accentColor.copy(alpha = 0.24f)
        prefs.lowLagMode && isLight -> Color(0xFFE9F1FA)
        prefs.lowLagMode -> Color(0xFF161C2C)
        isLight -> Color.White.copy(alpha = 0.68f)
        else -> Color.White.copy(alpha = 0.10f)
    }
    val border = when {
        selected && accentColor != null -> accentColor.copy(alpha = 0.75f)
        isLight -> Color(0x280F172A)
        else -> Color.White.copy(alpha = 0.22f)
    }

    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(CircleShape)
            .background(bg, CircleShape)
            .border(1.dp, border, CircleShape)
            .then(clickMod)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        content = content,
    )
}
