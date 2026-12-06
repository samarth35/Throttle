package com.throttle.f1.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.throttle.f1.ui.theme.parseHexColor

@Composable
fun DriverAvatarBadge(
    headshotUrl: String?,
    tla: String,
    teamColour: String,
    size: Dp = 32.dp,
    modifier: Modifier = Modifier,
) {
    val accent = parseHexColor(teamColour)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.22f))
            .border(1.dp, accent.copy(alpha = 0.65f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = tla.take(3),
            color = Color.White,
            fontSize = (size.value * 0.30f).sp,
            fontWeight = FontWeight.Bold,
        )
        if (!headshotUrl.isNullOrBlank()) {
            AsyncImage(
                model = headshotUrl,
                contentDescription = tla,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size).clip(CircleShape),
            )
        }
    }
}

@Composable
fun TeamLogoBadge(
    logoUrl: String?,
    teamColour: String,
    size: Dp = 18.dp,
    modifier: Modifier = Modifier,
) {
    val accent = parseHexColor(teamColour)
    if (!logoUrl.isNullOrBlank()) {
        AsyncImage(
            model = logoUrl,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(size),
        )
    } else {
        Box(
            modifier = modifier
                .size(size * 0.6f)
                .clip(CircleShape)
                .background(accent)
        )
    }
}
