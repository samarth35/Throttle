package com.throttle.f1.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.throttle.f1.data.model.LiveSnapshot
import com.throttle.f1.ui.backdrop.Backdrop
import com.throttle.f1.ui.backdrop.backdrops.LayerBackdrop
import com.throttle.f1.ui.backdrop.backdrops.layerBackdrop
import com.throttle.f1.ui.backdrop.backdrops.rememberLayerBackdrop
import com.throttle.f1.ui.backdrop.drawBackdrop
import com.throttle.f1.ui.backdrop.effects.lens
import com.throttle.f1.ui.backdrop.highlight.Highlight
import com.throttle.f1.ui.backdrop.shadow.Shadow
import com.throttle.f1.ui.theme.LocalUiPrefs
import com.throttle.f1.ui.theme.parseHexColor
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

data class DockTabItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
)

@Stable
class FloatingDockScrollConnection : NestedScrollConnection {
    var isInline by mutableStateOf(false)
        private set

    private var accumulatedDelta = 0f

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val dy = available.y
        if (abs(dy) < 0.5f) return Offset.Zero
        if ((dy < 0 && accumulatedDelta > 0) || (dy > 0 && accumulatedDelta < 0)) {
            accumulatedDelta = 0f
        }
        accumulatedDelta += dy
        if (accumulatedDelta < -32f && !isInline) {
            isInline = true
            accumulatedDelta = 0f
        } else if (accumulatedDelta > 26f && isInline) {
            isInline = false
            accumulatedDelta = 0f
        }
        return Offset.Zero
    }

    fun expand() {
        isInline = false
        accumulatedDelta = 0f
    }
}

private fun trackStatusColor(status: String?, message: String?): Color {
    val s = (status ?: "1").trim()
    val m = (message ?: "").uppercase()
    return when {
        s == "5" || m.contains("RED") -> Color(0xFFEF4444)
        s == "4" || s == "6" || s == "7" || m.contains("SC") || m.contains("VSC") -> Color(0xFFF59E0B)
        s == "2" || m.contains("YELLOW") -> Color(0xFFFACC15)
        else -> Color(0xFF10B981)
    }
}

@Composable
fun FloatingGlassDock(
    tabs: List<DockTabItem>,
    selectedIndex: Int,
    studioActive: Boolean,
    snapshot: LiveSnapshot?,
    scrollConnection: FloatingDockScrollConnection,
    onSelectTab: (Int) -> Unit,
    onToggleStudio: () -> Unit,
    onQuickPitWall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = LocalUiPrefs.current
    val isInline = scrollConnection.isInline && !studioActive
    val accent = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface

    val barHeight by animateDpAsState(
        targetValue = if (isInline) 50.dp else 62.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dock_height",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Expanded Live Telemetry Mini-Pill sitting cleanly above the tab bar (BitChord Now Playing shape)
        AnimatedVisibility(
            visible = !isInline && snapshot != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            snapshot?.let { snap ->
                LiveTelemetryMiniPill(
                    snapshot = snap,
                    isInline = false,
                    onClick = onQuickPitWall,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Main Floating Dock Row: [Tab Bar Pill] + (Inline Telemetry Pill when collapsed) + [Detached Studio Circle]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isInline) {
                // Collapsed single active tab pill (tap to re-expand)
                val activeTab = tabs.getOrElse(selectedIndex.coerceIn(0, tabs.lastIndex)) { tabs.first() }
                Box(
                    modifier = Modifier
                        .height(barHeight)
                        .liquidGlass(CircleShape)
                        .clickable { scrollConnection.expand() }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = activeTab.icon,
                            contentDescription = activeTab.label,
                            tint = accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = activeTab.label,
                            color = onSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }

                // Inline Live Telemetry Mini-Pill fills the middle space
                if (snapshot != null) {
                    LiveTelemetryMiniPill(
                        snapshot = snapshot,
                        isInline = true,
                        onClick = onQuickPitWall,
                        modifier = Modifier
                            .weight(1f)
                            .height(barHeight),
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
            } else {
                // Full Floating Tab Bar with travelling refracting GlassSelectionPill
                FloatingTabPill(
                    tabs = tabs,
                    selectedIndex = if (studioActive) -1 else selectedIndex,
                    accent = accent,
                    lowLagMode = prefs.lowLagMode,
                    onSelectTab = onSelectTab,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }

            // Detached Liquid Glass Studio / Settings Button (BitChord Search Circle equivalent)
            val studioTint = if (studioActive) accent.copy(alpha = 0.28f) else null
            Box(
                modifier = Modifier
                    .size(barHeight)
                    .liquidGlass(
                        shape = CircleShape,
                        surfaceTint = studioTint,
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggleStudio,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Studio & Updates",
                    tint = if (studioActive) accent else onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun LiveTelemetryMiniPill(
    snapshot: LiveSnapshot,
    isInline: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val leader = snapshot.leaderboard.firstOrNull()
    val dotColor = trackStatusColor(snapshot.trackStatus.status, snapshot.trackStatus.message)
    val lapCur = snapshot.session.currentLap ?: 0
    val lapTot = snapshot.session.totalLaps
    val trackTemp = snapshot.weather?.trackTemp

    Box(
        modifier = modifier
            .height(if (isInline) 50.dp else 46.dp)
            .liquidGlass(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = if (isInline) 12.dp else 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )

                if (leader != null) {
                    val teamColor = parseHexColor(leader.teamColour)
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(16.dp)
                            .clip(CircleShape)
                            .background(teamColor)
                    )
                    Text(
                        text = "P1 ${leader.tla}",
                        color = onSurface,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }

                val subtitle = buildString {
                    append(snapshot.session.circuit.ifBlank { snapshot.session.meetingName }.ifBlank { "Pit Wall" })
                    if (!isInline && snapshot.session.sessionName.isNotBlank()) {
                        append(" • ${snapshot.session.sessionName}")
                    }
                }
                Text(
                    text = subtitle,
                    color = onSurface.copy(alpha = 0.68f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (lapCur > 0) {
                    Text(
                        text = if (lapTot != null && lapTot > 0) "L$lapCur/$lapTot" else "L$lapCur",
                        color = onSurface.copy(alpha = 0.88f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (!isInline && trackTemp != null) {
                    Text(
                        text = "${trackTemp.roundToInt()}°C",
                        color = MaterialTheme.colorScheme.secondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingTabPill(
    tabs: List<DockTabItem>,
    selectedIndex: Int,
    accent: Color,
    lowLagMode: Boolean,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val barGlass = rememberLayerBackdrop()
    val tabRowLayer = rememberLayerBackdrop()
    val appBackdrop = LocalAppBackdrop.current

    val safeIndex = selectedIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    val animPos = remember { Animatable(safeIndex.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(safeIndex.toFloat()) }

    LaunchedEffect(selectedIndex) {
        if (!isDragging && selectedIndex >= 0) {
            animPos.animateTo(
                targetValue = selectedIndex.toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.68f,
                    stiffness = 380f,
                ),
            )
        }
    }

    val currentPos = if (isDragging) dragPos else animPos.value
    val travelDist = abs(animPos.velocity)
    val liftAmount by animateFloatAsState(
        targetValue = if (isDragging || travelDist > 0.15f) 1f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "pill_lift",
    )

    CompositionLocalProvider(LocalGlassExport provides barGlass) {
        BoxWithConstraints(
            modifier = modifier,
        ) {
            val totalWidthPx = with(density) { (maxWidth - 8.dp).toPx() }.coerceAtLeast(1f)
            val count = tabs.size.coerceAtLeast(1)
            val tabWidthPx = totalWidthPx / count
            val tabWidthDp = (maxWidth - 8.dp) / count
            val pillShape = remember { RoundedCornerShape(percent = 50) }

            // Sibling 1: Bar Glass Background (recorded into barGlass FIRST)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlass(
                        shape = CircleShape,
                        enableLens = true,
                        useExportedBackdrop = true,
                    )
            )

            // Sibling 2: Resting Flat Selection Pill (drawn behind tab icons)
            val pillOffsetX = (currentPos.coerceIn(0f, (count - 1).toFloat()) * tabWidthPx).roundToInt()
            val stretchX = 1f + (abs(animPos.velocity) * 0.03f).coerceIn(0f, 0.18f) + liftAmount * 0.06f
            val squashY = 1f + liftAmount * 0.12f
            val useLensPill = !lowLagMode &&
                appBackdrop != null &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

            if (selectedIndex >= 0 && (!useLensPill || liftAmount <= 0.45f)) {
                val flatAlpha = if (useLensPill) (0.24f * (1f - liftAmount * 2f)).coerceIn(0f, 0.24f) else 0.24f
                Box(
                    modifier = Modifier
                        .padding(4.dp)
                        .offset { IntOffset(pillOffsetX, 0) }
                        .width(tabWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = stretchX
                            scaleY = squashY
                        }
                        .clip(pillShape)
                        .background(accent.copy(alpha = flatAlpha), pillShape)
                )
            }

            // Sibling 3: Tab Icons & Labels (recorded into tabRowLayer SECOND)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .layerBackdrop(tabRowLayer)
                    .pointerInput(count, tabWidthPx) {
                        detectTapGestures { offset ->
                            val idx = (offset.x / tabWidthPx).toInt().coerceIn(0, count - 1)
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelectTab(idx)
                        }
                    }
                    .pointerInput(count, tabWidthPx) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                dragPos = (offset.x / tabWidthPx - 0.5f).coerceIn(0f, (count - 1).toFloat())
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val nextFloat = (change.position.x / tabWidthPx - 0.5f)
                                    .coerceIn(0f, (count - 1).toFloat())
                                if (nextFloat.roundToInt() != dragPos.roundToInt()) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                dragPos = nextFloat
                            },
                            onDragEnd = {
                                val target = dragPos.roundToInt().coerceIn(0, count - 1)
                                isDragging = false
                                scope.launch { animPos.snapTo(dragPos) }
                                onSelectTab(target)
                            },
                            onDragCancel = {
                                isDragging = false
                            },
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val onSurface = MaterialTheme.colorScheme.onSurface
                tabs.forEachIndexed { idx, tab ->
                    val isSelected = idx == selectedIndex
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (isSelected) accent else onSurface.copy(alpha = 0.72f),
                            modifier = Modifier.size(19.dp),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            color = if (isSelected) accent else onSurface.copy(alpha = 0.72f),
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Sibling 4: Lifted Refracting Glass Selection Pill (drawn LAST after barGlass & tabRowLayer exist)
            if (selectedIndex >= 0 && useLensPill && liftAmount > 0.04f) {
                val fillTint = accent.copy(alpha = (0.24f * (1f - liftAmount)).coerceIn(0f, 0.24f))
                val pillBackdrop = remember(appBackdrop, barGlass, tabRowLayer, fillTint) {
                    PillCompositeBackdrop(appBackdrop, barGlass, tabRowLayer) { fillTint }
                }
                Box(
                    modifier = Modifier
                        .padding(4.dp)
                        .offset { IntOffset(pillOffsetX, 0) }
                        .width(tabWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            scaleX = stretchX
                            scaleY = squashY
                        }
                        .drawBackdrop(
                            backdrop = pillBackdrop,
                            shape = { pillShape },
                            effects = {
                                lens(
                                    refractionHeight = 12.dp.toPx() * liftAmount,
                                    refractionAmount = 14.dp.toPx() * liftAmount,
                                    chromaticAberration = true,
                                )
                            },
                            highlight = {
                                if (liftAmount > 0.08f) Highlight.Default.copy(alpha = liftAmount) else null
                            },
                            shadow = {
                                if (liftAmount > 0.08f) {
                                    Shadow(
                                        radius = 12.dp,
                                        offset = DpOffset(0.dp, 2.dp),
                                        color = Color.Black.copy(alpha = 0.28f * liftAmount),
                                    )
                                } else {
                                    null
                                }
                            },
                        )
                )
            }
        }
    }
}

private class PillCompositeBackdrop(
    private val page: Backdrop,
    private val bar: Backdrop,
    private val tabs: Backdrop,
    private val fill: () -> Color,
) : Backdrop {
    override val isCoordinatesDependent: Boolean = true

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        with(page) { drawBackdrop(density, coordinates, layerBlock) }
        with(bar) { drawBackdrop(density, coordinates, layerBlock) }
        val color = fill()
        if (color.alpha > 0f) {
            drawRect(
                color = color,
                topLeft = Offset(-size.width, -size.height),
                size = Size(size.width * 3, size.height * 3),
            )
        }
        with(tabs) { drawBackdrop(density, coordinates, layerBlock) }
    }
}
