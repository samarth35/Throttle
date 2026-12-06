package com.throttle.f1.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.throttle.f1.data.prefs.UserUiPreferences

val LocalUiPrefs = staticCompositionLocalOf { UserUiPreferences() }

fun parseHexColor(hex: String, fallback: Color = Color(0xFFE10600)): Color {
    return try {
        val cleaned = hex.trim().removePrefix("#")
        val value = when (cleaned.length) {
            6 -> 0xFF000000L or cleaned.toLong(16)
            8 -> cleaned.toLong(16)
            else -> return fallback
        }
        Color(value)
    } catch (_: Exception) {
        fallback
    }
}

fun cardCornerRadius(cornerStyle: String): Dp = when (cornerStyle) {
    "sharp" -> 8.dp
    "pill" -> 28.dp
    else -> 20.dp
}

@Composable
fun ThrottleTheme(
    prefs: UserUiPreferences,
    content: @Composable () -> Unit,
) {
    val accent = parseHexColor(prefs.accentColor)
    val isLight = prefs.bgTheme == "manga_morning" || (prefs.bgTheme == "custom" && prefs.lightInkMode)
    val scale = prefs.fontScale.coerceIn(0.85f, 1.2f)

    val colorScheme = if (isLight) {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            secondary = Color(0xFF0369A1),
            background = Color(0xFFDBEEFF),
            surface = Color(0xFFF4FAFF),
            onBackground = Color(0xFF0F172A),
            onSurface = Color(0xFF0F172A),
        )
    } else {
        darkColorScheme(
            primary = accent,
            onPrimary = Color.White,
            secondary = Color(0xFF22D3EE),
            background = Color(0xFF05070C),
            surface = Color(0xFF0C101A),
            onBackground = Color(0xFFF4F7FB),
            onSurface = Color(0xFFF4F7FB),
        )
    }

    val radius = cardCornerRadius(prefs.cornerStyle)
    val shapes = Shapes(
        small = RoundedCornerShape((radius.value * 0.55f).dp),
        medium = RoundedCornerShape(radius),
        large = RoundedCornerShape((radius.value * 1.25f).dp),
    )

    val typography = Typography(
        headlineMedium = TextStyle(
            fontWeight = FontWeight.Bold,
            fontSize = (22f * scale).sp,
            lineHeight = (28f * scale).sp,
        ),
        titleMedium = TextStyle(
            fontWeight = FontWeight.Bold,
            fontSize = (16f * scale).sp,
            lineHeight = (22f * scale).sp,
        ),
        bodyMedium = TextStyle(
            fontWeight = FontWeight.Normal,
            fontSize = (13f * scale).sp,
            lineHeight = (18f * scale).sp,
        ),
        labelSmall = TextStyle(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            fontSize = (11f * scale).sp,
        ),
    )

    CompositionLocalProvider(LocalUiPrefs provides prefs) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = shapes,
            typography = typography,
            content = content,
        )
    }
}
