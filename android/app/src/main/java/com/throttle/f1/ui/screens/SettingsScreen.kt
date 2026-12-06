package com.throttle.f1.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.throttle.f1.BuildConfig
import com.throttle.f1.data.prefs.UserUiPreferences
import com.throttle.f1.ui.components.LiquidGlassCard
import com.throttle.f1.ui.components.RimChip
import com.throttle.f1.ui.theme.parseHexColor
import com.throttle.f1.updater.UpdateState
import java.io.File
import kotlin.math.roundToInt

private val ACCENT_SWATCHES = listOf(
    "F1 Red" to "#E10600",
    "Yas Cyan" to "#22D3EE",
    "Papaya" to "#FF8000",
    "Gold" to "#F59E0B",
    "Violet" to "#A855F7",
)

private val BACKDROP_THEMES = listOf(
    "f1_velocity" to "F1 Velocity",
    "manga_morning" to "Manga",
    "washi_papercraft" to "Papercraft",
    "monza_crimson" to "Monza",
    "custom" to "Custom",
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
    onSetLiveMode: (String) -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var syncInput by remember { mutableStateOf("") }
    var serverInput by remember(prefs.serverUrl) { mutableStateOf(prefs.serverUrl) }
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
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Studio & App Updates",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                OutlinedButton(onClick = onResetPrefs) {
                    Text("Reset")
                }
            }
        }

        // Dismissible Last Crash Log (if captured)
        val currentCrash = crashLog
        if (!currentCrash.isNullOrBlank()) {
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Last Crash Log",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFFF87171),
                            )
                            OutlinedButton(
                                onClick = {
                                    runCatching { crashFile.delete() }
                                    crashLog = null
                                },
                            ) {
                                Text("Clear")
                            }
                        }
                        Text(
                            text = currentCrash.take(800),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                        )
                    }
                }
            }
        }

        // In-App Self-Updater Card
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "In-App Self-Updater",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Installed: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            )
                        }
                        Button(
                            onClick = onCheckUpdates,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        ) {
                            Text("Check Update")
                        }
                    }

                    when (updateState) {
                        is UpdateState.Checking -> {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            Text("Checking latest release...", style = MaterialTheme.typography.bodyMedium)
                        }
                        is UpdateState.UpToDate -> {
                            Text(
                                text = "You are on the latest version (${updateState.currentVersion}).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF10B981),
                            )
                        }
                        is UpdateState.Available -> {
                            Text(
                                text = "Update available: v${updateState.info.versionName} (code ${updateState.info.versionCode})",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFF22D3EE),
                            )
                            if (updateState.info.releaseNotes.isNotBlank()) {
                                Text(
                                    text = updateState.info.releaseNotes,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                )
                            }
                            Button(
                                onClick = onDownloadInstallUpdate,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Download & Install Inside App", fontWeight = FontWeight.Bold)
                            }
                        }
                        is UpdateState.Downloading -> {
                            LinearProgressIndicator(
                                progress = { updateState.progress },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Text(
                                text = "Downloading APK ${(updateState.progress * 100).roundToInt()}%...",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        is UpdateState.ReadyToInstall -> {
                            Text(
                                text = "APK ready: v${updateState.info.versionName}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF10B981),
                            )
                            Button(onClick = onInstallDownloadedApk, modifier = Modifier.fillMaxWidth()) {
                                Text("Launch Installer")
                            }
                        }
                        is UpdateState.Error -> {
                            Text(
                                text = updateState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFF87171),
                            )
                        }
                        UpdateState.Idle -> {
                            Text(
                                text = "Updates download & install directly inside THROTTLE via GitHub Releases / backend.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            )
                        }
                    }
                }
            }
        }

        // Low Lag Mode & Telemetry Cadence
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Low Lag Mode",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Solid surfaces, zero blur/animations, and throttled stream updates.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            )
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

                    Text(
                        text = "Telemetry Refresh Cadence",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                    )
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

        // Sync UI Preferences from Website
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Sync UI with Website",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Enter a 6-character code or paste a THROTTLE-UI:... token from the website Studio tab.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                    )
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
                        ) {
                            Text("Apply Sync")
                        }
                        OutlinedButton(
                            onClick = { clipboard.setText(AnnotatedString(exportedToken)) },
                        ) {
                            Text("Copy My Token")
                        }
                    }
                    if (!syncMessage.isNullOrBlank()) {
                        Text(
                            text = syncMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF10B981),
                        )
                    }
                }
            }
        }

        // Custom Background & Theme Controls
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Backdrop & Custom Media",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BACKDROP_THEMES.forEach { (id, label) ->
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
                            Text(if (prefs.customBgUri != null) "Replace Photo/GIF/Video" else "Pick Photo, GIF, or Video")
                        }
                        if (prefs.customBgUri != null) {
                            OutlinedButton(
                                onClick = {
                                    onUpdatePrefs {
                                        it.copy(
                                            customBgUri = null,
                                            customBgKind = null,
                                            bgTheme = if (it.bgTheme == "custom") "f1_velocity" else it.bgTheme,
                                        )
                                    }
                                },
                            ) {
                                Text("Clear")
                            }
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
                            text = "Dim Overlay: ${(prefs.customBgDim * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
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
                            Text("Light Ink Mode (for bright wallpapers)", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = prefs.lightInkMode,
                                onCheckedChange = { v -> onUpdatePrefs { it.copy(lightInkMode = v) } },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Backdrop Animation / Video Motion", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = prefs.bgMotion,
                            onCheckedChange = { v -> onUpdatePrefs { it.copy(bgMotion = v) } },
                        )
                    }
                }
            }
        }

        // Accent, Corners, Density & Font Scale
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Accent, Glass & Geometry",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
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
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }

                    Text("Corner Style", style = MaterialTheme.typography.labelSmall)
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

                    Text("UI Density", style = MaterialTheme.typography.labelSmall)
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

                    Text("Typography Scale: ${(prefs.fontScale * 100).roundToInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = prefs.fontScale,
                        onValueChange = { v -> onUpdatePrefs { it.copy(fontScale = v) } },
                        valueRange = 0.85f..1.20f,
                    )
                }
            }
        }

        // Backend Server & Feed Mode
        item {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Backend Server & Feed Mode",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    OutlinedTextField(
                        value = serverInput,
                        onValueChange = { serverInput = it },
                        label = { Text("Server URL (e.g. https://throttle-f1.vercel.app or http://10.0.2.2:8000)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { onUpdatePrefs { it.copy(serverUrl = serverInput) } },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Save & Reconnect")
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("auto" to "Auto", "signalr" to "SignalR", "openf1" to "OpenF1", "simulator" to "Sim").forEach { (m, label) ->
                            RimChip(
                                onClick = { onSetLiveMode(m) },
                            ) {
                                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
