package com.throttle.f1.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.throttle.f1.BuildConfig
import com.throttle.f1.data.model.AppVersionInfo
import com.throttle.f1.data.network.ThrottleApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersion: String) : UpdateState
    data class Available(val info: AppVersionInfo) : UpdateState
    data class Downloading(val progress: Float, val info: AppVersionInfo) : UpdateState
    data class ReadyToInstall(val apkFile: File, val info: AppVersionInfo) : UpdateState
    data class Error(val message: String) : UpdateState
}

@Serializable
private data class GitHubAsset(
    val name: String = "",
    val browser_download_url: String = "",
)

@Serializable
private data class GitHubRelease(
    val tag_name: String = "",
    val body: String? = null,
    val published_at: String? = null,
    val assets: List<GitHubAsset> = emptyList(),
)

class InAppUpdater(
    private val context: Context,
    private val apiClient: ThrottleApiClient,
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    suspend fun checkForUpdates(serverUrl: String) {
        _state.value = UpdateState.Checking
        val manifest = fetchManifestWithFallback(serverUrl)
        if (manifest == null) {
            _state.value = UpdateState.Error("Could not reach update server or GitHub Releases.")
            return
        }

        if (manifest.versionCode > BuildConfig.VERSION_CODE && !manifest.apkUrl.isNullOrBlank()) {
            _state.value = UpdateState.Available(manifest)
        } else {
            _state.value = UpdateState.UpToDate("v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        }
    }

    private suspend fun fetchManifestWithFallback(serverUrl: String): AppVersionInfo? {
        try {
            val fromBackend = apiClient.getAppVersion(serverUrl)
            if (!fromBackend.apkUrl.isNullOrBlank()) return fromBackend
        } catch (_: Exception) {
        }

        return withContext(Dispatchers.IO) {
            try {
                val url = "https://api.github.com/repos/${BuildConfig.GITHUB_REPO}/releases/latest"
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "THROTTLE-Android/${BuildConfig.VERSION_NAME}")
                    .build()
                apiClient.http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val bodyStr = resp.body?.string() ?: return@withContext null
                    val rel = apiClient.json.decodeFromString<GitHubRelease>(bodyStr)
                    val apkAsset = rel.assets.firstOrNull {
                        it.name.endsWith(".apk", ignoreCase = true) && it.browser_download_url.isNotBlank()
                    }
                    val cleanTag = rel.tag_name.replace(Regex("^(android-)?v", RegexOption.IGNORE_CASE), "")
                    val notes = rel.body.orEmpty()
                    val codeMatch = Regex("versionCode\\s*:\\s*(\\d+)", RegexOption.IGNORE_CASE).find(notes)
                    val parsedCode = codeMatch?.groupValues?.get(1)?.toIntOrNull()
                        ?: parseSemverCode(cleanTag)
                    val shaMatch = Regex("sha256\\s*:\\s*([a-f0-9]{64})", RegexOption.IGNORE_CASE).find(notes)
                    AppVersionInfo(
                        versionCode = parsedCode,
                        versionName = cleanTag.ifBlank { "1.0.0" },
                        apkUrl = apkAsset?.browser_download_url,
                        sha256 = shaMatch?.groupValues?.get(1)?.lowercase(),
                        releaseNotes = notes.trim().ifBlank { "THROTTLE Android $cleanTag" },
                        publishedAt = rel.published_at,
                        mandatory = notes.contains("[mandatory]", ignoreCase = true),
                        source = "github_direct",
                    )
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun parseSemverCode(versionName: String): Int {
        val parts = versionName.split('.').mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
        val maj = parts.getOrElse(0) { 1 }
        val min = parts.getOrElse(1) { 0 }
        val pat = parts.getOrElse(2) { 0 }
        return maxOf(1, maj * 10000 + min * 100 + pat)
    }

    suspend fun downloadAndInstall(info: AppVersionInfo) {
        val url = info.apkUrl
        if (url.isNullOrBlank()) {
            _state.value = UpdateState.Error("Release has no downloadable APK asset.")
            return
        }

        _state.value = UpdateState.Downloading(0f, info)
        val result = withContext(Dispatchers.IO) {
            try {
                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                updatesDir.listFiles()?.forEach { it.delete() }
                val outFile = File(updatesDir, "throttle-${info.versionName}.apk")

                val req = Request.Builder().url(url).get().build()
                apiClient.http.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("Download failed (HTTP ${resp.code})")
                    val body = resp.body ?: error("Empty download response")
                    val total = body.contentLength()
                    val digest = MessageDigest.getInstance("SHA-256")
                    var downloaded = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(outFile).use { output ->
                            val buf = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                digest.update(buf, 0, read)
                                downloaded += read
                                val progress = if (total > 0L) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0.5f
                                _state.value = UpdateState.Downloading(progress, info)
                            }
                        }
                    }

                    val expectedSha = info.sha256?.trim()?.lowercase()
                    if (!expectedSha.isNullOrBlank()) {
                        val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                        if (actualSha != expectedSha) {
                            outFile.delete()
                            error("APK SHA-256 checksum mismatch.")
                        }
                    }
                }
                Result.success(outFile)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        result.onSuccess { apkFile ->
            _state.value = UpdateState.ReadyToInstall(apkFile, info)
            launchPackageInstaller(apkFile)
        }.onFailure { err ->
            _state.value = UpdateState.Error(err.message ?: "Failed to download update.")
        }
    }

    fun launchPackageInstaller(apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            return
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(installIntent)
    }
}
