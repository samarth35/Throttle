package com.throttle.f1.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.throttle.f1.BuildConfig
import com.throttle.f1.data.prefs.UserUiPreferences
import com.throttle.f1.ui.components.ColorWheelPicker
import com.throttle.f1.ui.components.LiquidGlassCard
import com.throttle.f1.ui.components.RimChip
import com.throttle.f1.ui.components.computeBalancedGlassTint
import com.throttle.f1.ui.components.computeGlassBorderColor
import com.throttle.f1.ui.components.liquidGlassRim
import com.throttle.f1.ui.theme.isLightAppearance
import com.throttle.f1.ui.theme.parseHexColor
import com.throttle.f1.updater.UpdateState
import java.io.File
import kotlin.math.roundToInt

private val ACCENT_SWATCHES = listOf(
    "Apple Red" to "#FF3B30",
    "F1 Scarlet" to "#E10600",
    "BitChord Pink" to "#FA2D48",
    "Yas Cyan" to "#22D3EE",
    "Sky Blue" to "#0A84FF",
    "Papaya" to "#FF8000",
    "Amber Gold" to "#F59E0B",
    "Emerald" to "#10B981",
    "Mint" to "#30D158",
    "Violet" to "#AF52DE",
    "Indigo" to "#5E5CE6",
    "Rose" to "#FF375F",
)

private val BACKDROP_MODES = listOf(
    "dark" to "Dark Black",
    "white" to "White",
    "custom" to "Custom BG",
)

private val FONT_OPTIONS = listOf(
    "inter" to "Apple (Inter)",
    "jakarta" to "Jakarta",
    "space" to "Space",
    "mono" to "JetBrains Mono",
    "system" to "System",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    prefs: UserUiPreferences,
    updateState: UpdateState,
    syncMessage: String?,
    exportedToken: String,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onUpdatePrefs: ((UserUiPreferences) -> UserUiPreferences) -> Unit,
    onResetPrefs: () -> Unit,
    onImportSyncInput: (String) -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadInstallUpdate: () -> Unit,
    onInstallDownloadedApk: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var syncInput by remember { mutableStateOf("") }
    var serverInput by remember(prefs.serverUrl) { mutableStateOf(prefs.serverUrl) }
    var showColorWheel by remember { mutableStateOf(false) }

    val crashFile = remember { File(context.filesDir, "last_crash.txt") }
    var crashLog by remember {
        mutableStateOf(
            runCatching { if (crashFile.exists()) crashFile.readText() else null }.getOrNull()
        )
    }

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            } catch (_: Exception) {
            }
            val mime = context.contentResolver.getType(uri).orEmpty().lowercase()
            val kind = if (mime.startsWith("video/")) "video" else "image"
            onUpdatePrefs {
                it.copy(
                    bgTheme = "custom",
                    customBgUri = uri.toString(),
                    customBgKind = kind,
                )
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Studio",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Liquid glass optics, typography, theme & updates",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = onResetPrefs) {
                    Text("Reset")
                }
            }
        }

        // Dismissible Last Crash Log if ever captured
        val currentCrash = crashLog
        if (!currentCrash.isNullOrBlank()) {
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), accentTint = Color(0xFFEF4444)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Last Crash Log", style = MaterialTheme.typography.titleMedium, color = Color(0xFFF87171))
                            OutlinedButton(
                                onClick = {
                                    runCatching { crashFile.delete() }
                                    crashLog = null
                                },
                            ) { Text("Clear") }
                        }
                        Text(
                            text = currentCrash.take(800),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // Theme Mode (Dark Black / White / Custom BG) + Custom Media
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Appearance & Background",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BACKDROP_MODES.forEach { (id, label) ->
                            RimChip(
                                selected = prefs.bgTheme == id,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = { onUpdatePrefs { it.copy(bgTheme = id) } },
                            ) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { mediaPicker.launch(arrayOf("image/*", "video/*")) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(if (prefs.customBgUri != null) "Replace Photo/GIF/Video" else "Upload Photo, GIF or Video")
                        }
                        if (prefs.customBgUri != null) {
                            OutlinedButton(
                                onClick = {
                                    onUpdatePrefs {
                                        it.copy(
                                            customBgUri = null,
                                            customBgKind = null,
                                            bgTheme = if (it.bgTheme == "custom") "dark" else it.bgTheme,
                                        )
                                    }
                                },
                            ) { Text("Clear") }
                        }
                    }

                    if (prefs.bgTheme == "custom") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("cover" to "Fill (Cover)", "contain" to "Fit (Contain)").forEach { (fit, label) ->
                                RimChip(
                                    selected = prefs.customBgFit == fit,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    onClick = { onUpdatePrefs { it.copy(customBgFit = fit) } },
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        }

                        Text(
                            text = "Background Scrim Overlay: ${(prefs.customBgDim * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Slider(
                            value = prefs.customBgDim,
                            onValueChange = { v -> onUpdatePrefs { it.copy(customBgDim = v) } },
                            valueRange = 0f..0.85f,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Light Mode Text (for bright wallpapers)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Switch(
                                checked = prefs.lightInkMode,
                                onCheckedChange = { v -> onUpdatePrefs { it.copy(lightInkMode = v) } },
                            )
                        }
                    }
                }
            }
        }

        // Liquid Glass & Haze Whitening/Darkening Controls + Live Preview
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Liquid Glass & Haze Studio",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    // Live Glass Preview over blurred orbs (non-recursive so it never samples appBackdrop)
                    val isLight = isLightAppearance(prefs)
                    val previewTint = computeBalancedGlassTint(prefs, isLight)
                    val previewBorder = computeGlassBorderColor(prefs, isLight)
                    val previewShape = RoundedCornerShape(14.dp)
                    val orbBlur = if (prefs.hazeEnabled && !prefs.lowLagMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        Modifier.blur((prefs.hazeBlurDp * 0.45f).dp)
                    } else {
                        Modifier
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isLight) Color(0xFFE7ECF5) else Color(0xFF0B0E16)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val accent = parseHexColor(prefs.accentColor)
                        Canvas(modifier = Modifier.fillMaxSize().then(orbBlur)) {
                            drawCircle(accent.copy(alpha = 0.85f), radius = 38.dp.toPx(), center = Offset(size.width * 0.2f, size.height * 0.5f))
                            drawCircle(Color(0xFF22D3EE).copy(alpha = 0.75f), radius = 32.dp.toPx(), center = Offset(size.width * 0.78f, size.height * 0.5f))
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.88f)
                                .height(46.dp)
                                .clip(previewShape)
                                .background(previewTint, previewShape)
                                .liquidGlassRim(previewShape)
                                .border(0.85.dp, previewBorder, previewShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Live Glass Panel Preview",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Haze & Optical Refraction", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            Text("Enable real blur + scroll-edge haze", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = prefs.hazeEnabled,
                            onCheckedChange = { v -> onUpdatePrefs { it.copy(hazeEnabled = v) } },
                        )
                    }

                    val tintDesc = when {
                        prefs.glassTintBalance < -0.25f -> "Smoked Dark (${(prefs.glassTintBalance * 100).roundToInt()}%)"
                        prefs.glassTintBalance > 0.25f -> "Frosted White (+${(prefs.glassTintBalance * 100).roundToInt()}%)"
                        else -> "Balanced Neutral"
                    }
                    Text(
                        text = "Glass Tint (Darken ↔ Whiten): $tintDesc",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = prefs.glassTintBalance,
                        onValueChange = { v -> onUpdatePrefs { it.copy(glassTintBalance = v) } },
                        valueRange = -1f..1f,
                    )

                    Text(
                        text = "Haze Blur Strength: ${prefs.hazeBlurDp.roundToInt()}dp",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = prefs.hazeBlurDp,
                        onValueChange = { v -> onUpdatePrefs { it.copy(hazeBlurDp = v) } },
                        valueRange = 4f..32f,
                    )

                    Text(
                        text = "Glass Surface Density: ${(prefs.glassOpacity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = prefs.glassOpacity,
                        onValueChange = { v -> onUpdatePrefs { it.copy(glassOpacity = v) } },
                        valueRange = 0.15f..0.85f,
                    )

                    Text(
                        text = "Specular Edge Rim: ${(prefs.glassRimAlpha * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = prefs.glassRimAlpha,
                        onValueChange = { v -> onUpdatePrefs { it.copy(glassRimAlpha = v) } },
                        valueRange = 0.1f..1f,
                    )
                }
            }
        }

        // Font Family & Scale (BitChord-inspired)
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Typography & Layout",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FONT_OPTIONS.forEach { (id, label) ->
                            RimChip(
                                selected = prefs.fontFamily == id,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = { onUpdatePrefs { it.copy(fontFamily = id) } },
                            ) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    Text(
                        text = "Text Scale: ${(prefs.fontScale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = prefs.fontScale,
                        onValueChange = { v -> onUpdatePrefs { it.copy(fontScale = v) } },
                        valueRange = 0.85f..1.20f,
                    )

                    Text("Corner Geometry", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("sharp" to "Sharp", "rounded" to "Rounded", "pill" to "Pill").forEach { (c, label) ->
                            RimChip(
                                selected = prefs.cornerStyle == c,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = { onUpdatePrefs { it.copy(cornerStyle = c) } },
                            ) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    Text("UI Density", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("comfortable" to "Comfortable", "compact" to "Compact").forEach { (d, label) ->
                            RimChip(
                                selected = prefs.uiDensity == d,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = { onUpdatePrefs { it.copy(uiDensity = d) } },
                            ) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }

        // Accent Swatches + Interactive Color Wheel Picker
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Accent Color & Palette Wheel",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        RimChip(
                            selected = showColorWheel,
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = { showColorWheel = !showColorWheel },
                        ) {
                            Text(if (showColorWheel) "Hide Wheel" else "Color Wheel", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ACCENT_SWATCHES.forEach { (name, hex) ->
                            RimChip(
                                selected = prefs.accentColor.equals(hex, ignoreCase = true),
                                accentColor = parseHexColor(hex),
                                onClick = { onUpdatePrefs { it.copy(accentColor = hex) } },
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(parseHexColor(hex))
                                        .border(0.5.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    if (showColorWheel) {
                        ColorWheelPicker(
                            currentHex = prefs.accentColor,
                            onColorSelected = { hex -> onUpdatePrefs { it.copy(accentColor = hex) } },
                        )
                    }
                }
            }
        }

        // Low Lag Mode
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Low Lag Mode", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Disables GPU blur, weather motion & throttles updates", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = prefs.lowLagMode,
                            onCheckedChange = { enabled ->
                                onUpdatePrefs {
                                    it.copy(
                                        lowLagMode = enabled,
                                        bgMotion = if (enabled) false else it.bgMotion,
                                        streamRefreshMs = if (enabled && it.streamRefreshMs == 0) 1000 else it.streamRefreshMs,
                                    )
                                }
                            },
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Live 4Hz", 500 to "2Hz", 1000 to "1Hz", 2000 to "Eco").forEach { (ms, label) ->
                            RimChip(
                                selected = prefs.streamRefreshMs == ms,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = { onUpdatePrefs { it.copy(streamRefreshMs = ms) } },
                            ) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }

        // In-App Self-Updater
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("In-App Self-Updater", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Installed: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Button(
                            onClick = onCheckUpdates,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        ) { Text("Check") }
                    }

                    when (updateState) {
                        is UpdateState.Checking -> {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text("Checking latest release...", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        }
                        is UpdateState.UpToDate -> {
                            Text("Latest version installed (${updateState.currentVersion}).", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF10B981))
                        }
                        is UpdateState.Available -> {
                            Text("Update ready: v${updateState.info.versionName}", style = MaterialTheme.typography.titleMedium, color = Color(0xFF38BDF8))
                            Button(onClick = onDownloadInstallUpdate, modifier = Modifier.fillMaxWidth()) {
                                Text("Download & Install Inside App", fontWeight = FontWeight.Bold)
                            }
                        }
                        is UpdateState.Downloading -> {
                            LinearProgressIndicator(progress = { updateState.progress }, modifier = Modifier.fillMaxWidth())
                            Text("Downloading ${(updateState.progress * 100).roundToInt()}%...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                        is UpdateState.ReadyToInstall -> {
                            Button(onClick = onInstallDownloadedApk, modifier = Modifier.fillMaxWidth()) {
                                Text("Launch Installer")
                            }
                        }
                        is UpdateState.Error -> {
                            Text(updateState.message, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFF87171))
                        }
                        UpdateState.Idle -> {
                            Text("Updates download & install directly inside THROTTLE.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Sync UI with Website + Server URL
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Sync UI & Server", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    OutlinedTextField(
                        value = syncInput,
                        onValueChange = { syncInput = it },
                        label = { Text("6-char Sync Code or THROTTLE-UI Token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onImportSyncInput(syncInput)
                                syncInput = ""
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("Apply Sync") }
                        OutlinedButton(onClick = { clipboard.setText(AnnotatedString(exportedToken)) }) {
                            Text("Copy Token")
                        }
                    }
                    if (!syncMessage.isNullOrBlank()) {
                        Text(syncMessage, style = MaterialTheme.typography.labelSmall, color = Color(0xFF10B981))
                    }
                    OutlinedTextField(
                        value = serverInput,
                        onValueChange = { serverInput = it },
                        label = { Text("Server URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { onUpdatePrefs { it.copy(serverUrl = serverInput) } },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Save Server URL") }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
