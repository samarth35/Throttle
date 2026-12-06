package com.throttle.f1.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.throttle.f1.R
import com.throttle.f1.data.prefs.UserUiPreferences

val LocalUiPrefs = staticCompositionLocalOf { UserUiPreferences() }

fun parseHexColor(hex: String, fallback: Color = Color(0xFFFF3B30)): Color {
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

fun toHexColor(color: Color): String {
    val r = (color.red * 255f).toInt().coerceIn(0, 255)
    val g = (color.green * 255f).toInt().coerceIn(0, 255)
    val b = (color.blue * 255f).toInt().coerceIn(0, 255)
    return String.format("#%02X%02X%02X", r, g, b)
}

fun cardCornerRadius(cornerStyle: String): Dp = when (cornerStyle) {
    "sharp" -> 10.dp
    "pill" -> 28.dp
    else -> 22.dp
}

@OptIn(ExperimentalTextApi::class)
private fun variableFamily(resId: Int): FontFamily = FontFamily(
    Font(resId, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
    Font(resId, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
    Font(resId, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
    Font(resId, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    Font(resId, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
)

fun resolveFontFamily(key: String): FontFamily = when (key.lowercase()) {
    "jakarta" -> variableFamily(R.font.plus_jakarta_regular)
    "space" -> variableFamily(R.font.space_grotesk_regular)
    "mono" -> variableFamily(R.font.jetbrains_mono_regular)
    "system" -> FontFamily.SansSerif
    else -> variableFamily(R.font.inter_regular)
}

fun isLightAppearance(prefs: UserUiPreferences): Boolean =
    prefs.bgTheme == "white" || (prefs.bgTheme == "custom" && prefs.lightInkMode)

@Composable
fun ThrottleTheme(
    prefs: UserUiPreferences,
    content: @Composable () -> Unit,
) {
    val accent = parseHexColor(prefs.accentColor)
    val onAccent = if (accent.luminance() > 0.56f) Color.Black else Color.White
    val isLight = isLightAppearance(prefs)
    val scale = prefs.fontScale.coerceIn(0.85f, 1.2f)
    val fontFamily = remember(prefs.fontFamily) { resolveFontFamily(prefs.fontFamily) }
    val monoFamily = remember { resolveFontFamily("mono") }

    val colorScheme = if (isLight) {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            secondary = Color(0xFF0284C7),
            background = Color.White,
            onBackground = Color(0xFF0A0D14),
            surface = Color(0xFFF5F6FA),
            onSurface = Color(0xFF0A0D14),
            surfaceVariant = Color(0xFFEAECEF),
            onSurfaceVariant = Color(0xFF525B6B),
            outline = Color(0xFFD4D8E2),
        )
    } else {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            secondary = Color(0xFF38BDF8),
            background = Color.Black,
            onBackground = Color.White,
            surface = Color(0xFF101218),
            onSurface = Color.White,
            surfaceVariant = Color(0xFF1B1F29),
            onSurfaceVariant = Color(0xFFA8B0BF),
            outline = Color(0xFF2B303D),
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = isLight
            controller.isAppearanceLightNavigationBars = isLight
        }
    }

    val radius = cardCornerRadius(prefs.cornerStyle)
    val shapes = Shapes(
        small = RoundedCornerShape((radius.value * 0.55f).dp),
        medium = RoundedCornerShape(radius),
        large = RoundedCornerShape((radius.value * 1.25f).dp),
    )

    val typography = Typography(
        displayLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = (32f * scale).sp,
            lineHeight = (36f * scale).sp,
            letterSpacing = (-0.5).sp,
        ),
        headlineLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = (26f * scale).sp,
            lineHeight = (31f * scale).sp,
            letterSpacing = (-0.4).sp,
        ),
        headlineMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (21f * scale).sp,
            lineHeight = (26f * scale).sp,
            letterSpacing = (-0.25).sp,
        ),
        titleLarge = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (18f * scale).sp,
            lineHeight = (23f * scale).sp,
            letterSpacing = (-0.2).sp,
        ),
        titleMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (15.5f * scale).sp,
            lineHeight = (20f * scale).sp,
            letterSpacing = 0.05.sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (13.5f * scale).sp,
            lineHeight = (19f * scale).sp,
            letterSpacing = 0.1.sp,
        ),
        labelSmall = TextStyle(
            fontFamily = monoFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (11f * scale).sp,
            lineHeight = (14f * scale).sp,
            letterSpacing = 0.25.sp,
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
