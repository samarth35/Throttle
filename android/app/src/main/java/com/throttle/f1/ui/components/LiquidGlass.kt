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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.throttle.f1.data.prefs.UserUiPreferences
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
import com.throttle.f1.ui.theme.isLightAppearance

val LocalAppBackdrop = staticCompositionLocalOf<Backdrop?> { null }
val LocalGlassExport = compositionLocalOf<LayerBackdrop?> { null }

fun isGlassSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= Build.VERSION_CODES.S

private const val GLASS_RESOLUTION_SCALE = 0.33f
private const val FROST_RESOLUTION_SCALE = 0.25f
private const val LENS_HEIGHT_DP = 24f
private const val LENS_AMOUNT_DP = 24f

/**
 * Computes a balanced, high-visibility glass tint color that responds to user darkening/whitening
 * (`glassTintBalance` in -1f..+1f) without ever blowing out into solid white or disappearing into pure black.
 */
fun computeBalancedGlassTint(prefs: UserUiPreferences, isLight: Boolean): Color {
    val darkObsidian = Color(0xFF10131C)
    val neutralSlate = if (isLight) Color(0xFFF3F6FC) else Color(0xFF171B26)
    val brightFrost = Color(0xFFF6F8FC)

    val balance = prefs.glassTintBalance.coerceIn(-1f, 1f)
    val baseColor = when {
        balance < 0f -> lerp(neutralSlate, darkObsidian, -balance)
        else -> lerp(neutralSlate, brightFrost, balance * 0.72f)
    }

    val safeAlpha = if (isLight) {
        (0.45f + prefs.glassOpacity * 0.38f).coerceIn(0.45f, 0.84f)
    } else {
        (0.28f + prefs.glassOpacity * 0.44f).coerceIn(0.26f, 0.74f)
    }
    return baseColor.copy(alpha = safeAlpha)
}

fun computeGlassBorderColor(prefs: UserUiPreferences, isLight: Boolean): Color {
    val rimAlpha = (0.14f + prefs.glassRimAlpha * 0.40f).coerceIn(0.14f, 0.56f)
    return if (isLight) Color(0xFF0A0D14).copy(alpha = rimAlpha * 0.42f)
    else Color.White.copy(alpha = rimAlpha)
}

@Composable
fun Modifier.liquidGlass(
    shape: CornerBasedShape,
    surfaceTint: Color? = null,
    enableLens: Boolean = true,
    useExportedBackdrop: Boolean = false,
): Modifier {
    val prefs = LocalUiPrefs.current
    val isLight = isLightAppearance(prefs)
    val borderColor = computeGlassBorderColor(prefs, isLight)

    if (prefs.lowLagMode || !prefs.hazeEnabled) {
        val solid = surfaceTint ?: if (isLight) Color(0xF0F4F6FA) else Color(0xEB12151E)
        return this
            .clip(shape)
            .background(solid, shape)
            .border(0.75.dp, borderColor, shape)
    }

    val backdrop = LocalAppBackdrop.current
    if (!isGlassSupported() || backdrop == null) {
        val fallbackTint = surfaceTint ?: computeBalancedGlassTint(prefs, isLight)
        return this
            .clip(shape)
            .background(fallbackTint, shape)
            .border(0.75.dp, borderColor, shape)
    }

    val exportedBackdrop = if (useExportedBackdrop) LocalGlassExport.current else null
    val density = LocalDensity.current
    val useRefraction = enableLens && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val resScale = if (useRefraction) GLASS_RESOLUTION_SCALE else FROST_RESOLUTION_SCALE
    val blurDp = prefs.hazeBlurDp.coerceIn(2f, 32f) * (if (useRefraction) 0.75f else 1.0f)
    val blurPx = with(density) { blurDp.dp.toPx() } * resScale
    val lensHeightPx = with(density) { LENS_HEIGHT_DP.dp.toPx() } * resScale
    val lensAmountPx = with(density) { LENS_AMOUNT_DP.dp.toPx() } * resScale
    val tintColor = surfaceTint ?: computeBalancedGlassTint(prefs, isLight)
    val rimStrength = prefs.glassRimAlpha.coerceIn(0.05f, 1f)

    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            colorControls(saturation = 1.38f)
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
        highlight = { Highlight.Default.copy(alpha = rimStrength) },
        shadow = { Shadow.Default },
        onDrawSurface = {
            drawRect(color = tintColor, size = size)
        },
        exportedBackdrop = exportedBackdrop,
        backdropScale = resScale,
    )
}

@Composable
fun Modifier.liquidGlassRim(shape: CornerBasedShape): Modifier {
    val prefs = LocalUiPrefs.current
    if (prefs.lowLagMode || !isGlassSupported()) return this
    val rimStrength = prefs.glassRimAlpha.coerceIn(0.05f, 1f)
    val shapeProvider = remember(shape) { ShapeProvider { shape } }
    return this.then(
        HighlightElement(
            shapeProvider = shapeProvider,
            highlight = { Highlight.Default.copy(alpha = rimStrength) },
        )
    )
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp? = null,
    accentTint: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val prefs = LocalUiPrefs.current
    val isLight = isLightAppearance(prefs)
    val radius = cardCornerRadius(prefs.cornerStyle)
    val shape = RoundedCornerShape(radius)
    val defaultPad = if (prefs.uiDensity == "compact") 12.dp else 16.dp
    val pad = contentPadding ?: defaultPad

    val baseTint = computeBalancedGlassTint(prefs, isLight)
    val topColor = if (accentTint != null) lerp(baseTint, accentTint, 0.14f) else baseTint
    val bottomColor = if (isLight) {
        lerp(baseTint, Color(0xFFE9EDF5), 0.35f)
    } else {
        lerp(baseTint, Color(0xFF0A0C12), 0.45f)
    }

    val bgModifier = if (prefs.lowLagMode) {
        val solid = if (isLight) Color(0xFFF3F5FA) else Color(0xFF12151E)
        Modifier.background(if (accentTint != null) lerp(solid, accentTint, 0.10f) else solid, shape)
    } else {
        Modifier.background(Brush.linearGradient(listOf(topColor, bottomColor)), shape)
    }

    val borderColor = if (accentTint != null) {
        accentTint.copy(alpha = 0.42f)
    } else {
        computeGlassBorderColor(prefs, isLight)
    }
    val clickableMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Box(
        modifier = modifier
            .clip(shape)
            .then(bgModifier)
            .liquidGlassRim(shape)
            .border(0.85.dp, borderColor, shape)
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
    val isLight = isLightAppearance(prefs)
    val chipAccent = accentColor ?: MaterialTheme.colorScheme.primary

    val bg = when {
        selected -> chipAccent.copy(alpha = if (isLight) 0.18f else 0.24f)
        isLight -> Color(0xFFF0F2F7)
        else -> Color(0xFF1A1E29)
    }
    val border = when {
        selected -> chipAccent.copy(alpha = 0.85f)
        isLight -> Color(0x280A0D14)
        else -> Color.White.copy(alpha = 0.20f)
    }

    val clickMod = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(CircleShape)
            .background(bg, CircleShape)
            .liquidGlassRim(CircleShape)
            .border(0.8.dp, border, CircleShape)
            .then(clickMod)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        content = content,
    )
}
