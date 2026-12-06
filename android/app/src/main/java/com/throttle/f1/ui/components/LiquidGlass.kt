package com.throttle.f1.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.throttle.f1.ui.backdrop.Backdrop
import com.throttle.f1.ui.backdrop.backdrops.LayerBackdrop
import com.throttle.f1.ui.backdrop.drawBackdrop
import com.throttle.f1.ui.backdrop.effects.blur
import com.throttle.f1.ui.backdrop.effects.colorControls
import com.throttle.f1.ui.backdrop.effects.lens
import com.throttle.f1.ui.backdrop.highlight.Highlight
import com.throttle.f1.ui.backdrop.highlight.HighlightElement
import com.throttle.f1.ui.backdrop.internal.ShapeProvider
import com.throttle.f1.ui.backdrop.shadow.Shadow
import com.throttle.f1.ui.theme.LocalUiPrefs
import com.throttle.f1.ui.theme.cardCornerRadius

/** The backdrop content (app UI + wallpaper) that Liquid Glass surfaces sample and refract from. */
val LocalAppBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** Exported glass layer so the floating tab selection pill can refract the bar's own glass + tabs. */
val LocalGlassExport = compositionLocalOf<LayerBackdrop?> { null }

fun isGlassSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= Build.VERSION_CODES.S

private const val GLASS_RESOLUTION_SCALE = 0.33f
private const val FROST_RESOLUTION_SCALE = 0.25f
private const val DEFAULT_BLUR_DP = 10f
private const val FROST_BLUR_DP = 16f
private const val LENS_HEIGHT_DP = 24f
private const val LENS_AMOUNT_DP = 24f

/**
 * BitChord-inspired real Liquid Glass surface modifier powered by Kyant0/backdrop + AGSL lens shaders.
 * - Low Lag Mode: fast solid surface + hairline border, zero blur/refraction.
 * - API 33+ (Android 13+): vibrancy colorControls + scaled blur + real AGSL optical lens refraction + specular rim + shadow.
 * - API 31-32 (Android 12): vibrancy + RenderEffect blur + specular rim + shadow.
 * - API < 31: translucent glass gradient + hairline border.
 */
@Composable
fun Modifier.liquidGlass(
    shape: CornerBasedShape,
    surfaceTint: Color? = null,
    enableLens: Boolean = true,
    useExportedBackdrop: Boolean = false,
): Modifier {
    val prefs = LocalUiPrefs.current
    val isLight = MaterialTheme.colorScheme.surface.luminance() > 0.5f

    if (prefs.lowLagMode) {
        val solid = if (isLight) Color(0xF2F4FAFF) else Color(0xEE0C101A)
        val border = if (isLight) Color(0x260F172A) else Color(0x22FFFFFF)
        return this
            .clip(shape)
            .background(solid, shape)
            .border(0.66.dp, border, shape)
    }

    val backdrop = LocalAppBackdrop.current
    if (!isGlassSupported() || backdrop == null) {
        val fallbackTint = surfaceTint ?: if (isLight) Color(0xC8FFFFFF) else Color(0xB80E1422)
        val border = if (isLight) Color.White.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.22f)
        return this
            .clip(shape)
            .background(fallbackTint, shape)
            .border(0.75.dp, border, shape)
    }

    val exportedBackdrop = if (useExportedBackdrop) LocalGlassExport.current else null
    val density = LocalDensity.current
    val useRefraction = enableLens && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val resScale = if (useRefraction) GLASS_RESOLUTION_SCALE else FROST_RESOLUTION_SCALE
    val userBlurFactor = (prefs.glassBlur / 26f).coerceIn(0.4f, 1.5f)
    val blurDp = (if (useRefraction) DEFAULT_BLUR_DP else FROST_BLUR_DP) * userBlurFactor
    val blurPx = with(density) { blurDp.dp.toPx() } * resScale
    val lensHeightPx = with(density) { LENS_HEIGHT_DP.dp.toPx() } * resScale
    val lensAmountPx = with(density) { LENS_AMOUNT_DP.dp.toPx() } * resScale

    val defaultTint = if (isLight) {
        Color(0xFFFAFAFA).copy(alpha = (prefs.glassOpacity * 1.1f).coerceIn(0.24f, 0.65f))
    } else {
        Color(0xFF101522).copy(alpha = prefs.glassOpacity.coerceIn(0.22f, 0.62f))
    }
    val tintColor = surfaceTint ?: defaultTint

    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            colorControls(saturation = 1.45f)
            blur(blurPx)
            if (useRefraction) {
                lens(
                    refractionHeight = lensHeightPx,
                    refractionAmount = lensAmountPx,
                    depthEffect = true,
                    chromaticAberration = true,
                )
            }
        },
        highlight = { Highlight.Default },
        shadow = { Shadow.Default },
        onDrawSurface = {
            drawRect(color = tintColor, size = size)
        },
        exportedBackdrop = exportedBackdrop,
        backdropScale = resScale,
    )
}

/**
 * Lightweight directional specular rim highlight (no backdrop capture) for high-frequency scrolling cards.
 */
@Composable
fun Modifier.liquidGlassRim(shape: CornerBasedShape): Modifier {
    val prefs = LocalUiPrefs.current
    if (prefs.lowLagMode || !isGlassSupported()) return this
    val shapeProvider = remember(shape) { ShapeProvider { shape } }
    return this.then(
        HighlightElement(
            shapeProvider = shapeProvider,
            highlight = { Highlight.Default },
        )
    )
}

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
        val solid = if (isLight) Color(0xF2F4FAFF) else Color(0xEB0C101A)
        Modifier.background(solid, shape)
    } else {
        val alpha = prefs.glassOpacity.coerceIn(0.16f, 0.84f)
        val brush = if (isLight) {
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = (alpha + 0.36f).coerceAtMost(0.92f)),
                    Color(0xFFF0F7FF).copy(alpha = (alpha + 0.22f).coerceAtMost(0.84f)),
                )
            )
        } else {
            Brush.linearGradient(
                listOf(
                    Color(0xFF161C2E).copy(alpha = (alpha + 0.24f).coerceAtMost(0.90f)),
                    Color(0xFF0A0E18).copy(alpha = (alpha + 0.14f).coerceAtMost(0.86f)),
                )
            )
        }
        Modifier.background(brush, shape)
    }

    val borderColor = if (prefs.lowLagMode) {
        if (isLight) Color(0x220F172A) else Color(0x1FFFFFFF)
    } else {
        val rim = (prefs.glassRim * 0.85f).coerceIn(0.12f, 0.55f)
        if (isLight) Color.White.copy(alpha = (rim + 0.3f).coerceAtMost(0.85f))
        else Color.White.copy(alpha = rim)
    }

    val clickableMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Box(
        modifier = modifier
            .clip(shape)
            .then(bgModifier)
            .liquidGlassRim(shape)
            .border(0.8.dp, borderColor, shape)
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
        isLight -> Color.White.copy(alpha = 0.72f)
        else -> Color.White.copy(alpha = 0.11f)
    }
    val border = when {
        selected && accentColor != null -> accentColor.copy(alpha = 0.80f)
        isLight -> Color(0x280F172A)
        else -> Color.White.copy(alpha = 0.24f)
    }

    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(CircleShape)
            .background(bg, CircleShape)
            .liquidGlassRim(CircleShape)
            .border(0.75.dp, border, CircleShape)
            .then(clickMod)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        content = content,
    )
}
