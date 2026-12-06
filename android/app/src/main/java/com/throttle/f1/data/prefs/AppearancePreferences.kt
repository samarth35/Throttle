package com.throttle.f1.data.prefs

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.throttle.f1.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

private val Context.appearanceDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "throttle_appearance_prefs"
)

@Serializable
data class WebSyncAppearancePayload(
    val glassBlur: Int = 26,
    val glassOpacity: Double = 0.36,
    val glassSaturation: Int = 195,
    val glassRim: Double = 0.26,
    val topbarStyle: String = "clear",
    val accentColor: String = "#E10600",
    val bgTheme: String = "f1_velocity",
    val bgIntensity: Double = 1.0,
    val bgMotion: Boolean = true,
    val lowLagMode: Boolean = false,
    val customBgFit: String = "cover",
    val customBgDim: Double = 0.38,
    val customBgBlur: Int = 0,
    val customBgPlaybackRate: Double = 1.0,
    val lightInkMode: Boolean = false,
    val uiDensity: String = "comfortable",
    val cornerStyle: String = "rounded",
    val fontScale: Double = 1.0,
    val streamRefreshMs: Int = 0,
)

data class UserUiPreferences(
    val serverUrl: String = BuildConfig.DEFAULT_SERVER_URL,
    val accentColor: String = "#E10600",
    val bgTheme: String = "f1_velocity",
    val glassOpacity: Float = 0.36f,
    val glassBlur: Int = 26,
    val glassRim: Float = 0.26f,
    val bgMotion: Boolean = true,
    val lowLagMode: Boolean = false,
    val streamRefreshMs: Int = 0,
    val customBgUri: String? = null,
    val customBgKind: String? = null, // "image" | "video"
    val customBgFit: String = "cover", // "cover" | "contain"
    val customBgDim: Float = 0.38f,
    val customBgBlur: Int = 0,
    val customBgPlaybackRate: Float = 1.0f,
    val lightInkMode: Boolean = false,
    val uiDensity: String = "comfortable", // "comfortable" | "compact"
    val cornerStyle: String = "rounded", // "sharp" | "rounded" | "pill"
    val fontScale: Float = 1.0f,
)

class AppearancePreferencesRepository(private val context: Context) {

    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val BG_THEME = stringPreferencesKey("bg_theme")
        val GLASS_OPACITY = doublePreferencesKey("glass_opacity")
        val GLASS_BLUR = intPreferencesKey("glass_blur")
        val GLASS_RIM = doublePreferencesKey("glass_rim")
        val BG_MOTION = booleanPreferencesKey("bg_motion")
        val LOW_LAG_MODE = booleanPreferencesKey("low_lag_mode")
        val STREAM_REFRESH_MS = intPreferencesKey("stream_refresh_ms")
        val CUSTOM_BG_URI = stringPreferencesKey("custom_bg_uri")
        val CUSTOM_BG_KIND = stringPreferencesKey("custom_bg_kind")
        val CUSTOM_BG_FIT = stringPreferencesKey("custom_bg_fit")
        val CUSTOM_BG_DIM = doublePreferencesKey("custom_bg_dim")
        val CUSTOM_BG_BLUR = intPreferencesKey("custom_bg_blur")
        val CUSTOM_BG_PLAYBACK_RATE = doublePreferencesKey("custom_bg_playback_rate")
        val LIGHT_INK_MODE = booleanPreferencesKey("light_ink_mode")
        val UI_DENSITY = stringPreferencesKey("ui_density")
        val CORNER_STYLE = stringPreferencesKey("corner_style")
        val FONT_SCALE = doublePreferencesKey("font_scale")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val preferencesFlow: Flow<UserUiPreferences> = context.appearanceDataStore.data.map { p ->
        UserUiPreferences(
            serverUrl = p[Keys.SERVER_URL] ?: BuildConfig.DEFAULT_SERVER_URL,
            accentColor = p[Keys.ACCENT_COLOR] ?: "#E10600",
            bgTheme = p[Keys.BG_THEME] ?: "f1_velocity",
            glassOpacity = (p[Keys.GLASS_OPACITY] ?: 0.36).toFloat(),
            glassBlur = p[Keys.GLASS_BLUR] ?: 26,
            glassRim = (p[Keys.GLASS_RIM] ?: 0.26).toFloat(),
            bgMotion = p[Keys.BG_MOTION] ?: true,
            lowLagMode = p[Keys.LOW_LAG_MODE] ?: false,
            streamRefreshMs = p[Keys.STREAM_REFRESH_MS] ?: 0,
            customBgUri = p[Keys.CUSTOM_BG_URI],
            customBgKind = p[Keys.CUSTOM_BG_KIND],
            customBgFit = p[Keys.CUSTOM_BG_FIT] ?: "cover",
            customBgDim = (p[Keys.CUSTOM_BG_DIM] ?: 0.38).toFloat(),
            customBgBlur = p[Keys.CUSTOM_BG_BLUR] ?: 0,
            customBgPlaybackRate = (p[Keys.CUSTOM_BG_PLAYBACK_RATE] ?: 1.0).toFloat(),
            lightInkMode = p[Keys.LIGHT_INK_MODE] ?: false,
            uiDensity = p[Keys.UI_DENSITY] ?: "comfortable",
            cornerStyle = p[Keys.CORNER_STYLE] ?: "rounded",
            fontScale = (p[Keys.FONT_SCALE] ?: 1.0).toFloat(),
        )
    }

    suspend fun update(transform: (UserUiPreferences) -> UserUiPreferences) {
        context.appearanceDataStore.edit { mutable ->
            val current = UserUiPreferences(
                serverUrl = mutable[Keys.SERVER_URL] ?: BuildConfig.DEFAULT_SERVER_URL,
                accentColor = mutable[Keys.ACCENT_COLOR] ?: "#E10600",
                bgTheme = mutable[Keys.BG_THEME] ?: "f1_velocity",
                glassOpacity = (mutable[Keys.GLASS_OPACITY] ?: 0.36).toFloat(),
                glassBlur = mutable[Keys.GLASS_BLUR] ?: 26,
                glassRim = (mutable[Keys.GLASS_RIM] ?: 0.26).toFloat(),
                bgMotion = mutable[Keys.BG_MOTION] ?: true,
                lowLagMode = mutable[Keys.LOW_LAG_MODE] ?: false,
                streamRefreshMs = mutable[Keys.STREAM_REFRESH_MS] ?: 0,
                customBgUri = mutable[Keys.CUSTOM_BG_URI],
                customBgKind = mutable[Keys.CUSTOM_BG_KIND],
                customBgFit = mutable[Keys.CUSTOM_BG_FIT] ?: "cover",
                customBgDim = (mutable[Keys.CUSTOM_BG_DIM] ?: 0.38).toFloat(),
                customBgBlur = mutable[Keys.CUSTOM_BG_BLUR] ?: 0,
                customBgPlaybackRate = (mutable[Keys.CUSTOM_BG_PLAYBACK_RATE] ?: 1.0).toFloat(),
                lightInkMode = mutable[Keys.LIGHT_INK_MODE] ?: false,
                uiDensity = mutable[Keys.UI_DENSITY] ?: "comfortable",
                cornerStyle = mutable[Keys.CORNER_STYLE] ?: "rounded",
                fontScale = (mutable[Keys.FONT_SCALE] ?: 1.0).toFloat(),
            )
            val next = transform(current)
            mutable[Keys.SERVER_URL] = next.serverUrl.trim().trimEnd('/').ifBlank { BuildConfig.DEFAULT_SERVER_URL }
            mutable[Keys.ACCENT_COLOR] = next.accentColor
            mutable[Keys.BG_THEME] = next.bgTheme
            mutable[Keys.GLASS_OPACITY] = next.glassOpacity.toDouble()
            mutable[Keys.GLASS_BLUR] = next.glassBlur
            mutable[Keys.GLASS_RIM] = next.glassRim.toDouble()
            mutable[Keys.BG_MOTION] = next.bgMotion
            mutable[Keys.LOW_LAG_MODE] = next.lowLagMode
            mutable[Keys.STREAM_REFRESH_MS] = next.streamRefreshMs
            if (next.customBgUri != null) {
                mutable[Keys.CUSTOM_BG_URI] = next.customBgUri
            } else {
                mutable.remove(Keys.CUSTOM_BG_URI)
            }
            if (next.customBgKind != null) {
                mutable[Keys.CUSTOM_BG_KIND] = next.customBgKind
            } else {
                mutable.remove(Keys.CUSTOM_BG_KIND)
            }
            mutable[Keys.CUSTOM_BG_FIT] = next.customBgFit
            mutable[Keys.CUSTOM_BG_DIM] = next.customBgDim.toDouble()
            mutable[Keys.CUSTOM_BG_BLUR] = next.customBgBlur
            mutable[Keys.CUSTOM_BG_PLAYBACK_RATE] = next.customBgPlaybackRate.toDouble()
            mutable[Keys.LIGHT_INK_MODE] = next.lightInkMode
            mutable[Keys.UI_DENSITY] = next.uiDensity
            mutable[Keys.CORNER_STYLE] = next.cornerStyle
            mutable[Keys.FONT_SCALE] = next.fontScale.toDouble()
        }
    }

    suspend fun resetDefaults() {
        update { cur -> UserUiPreferences(serverUrl = cur.serverUrl) }
    }

    suspend fun applySyncJsonMap(map: Map<String, JsonElement>) {
        update { cur ->
            cur.copy(
                accentColor = map["accentColor"]?.jsonPrimitive?.content ?: cur.accentColor,
                bgTheme = map["bgTheme"]?.jsonPrimitive?.content ?: cur.bgTheme,
                glassOpacity = (map["glassOpacity"]?.jsonPrimitive?.doubleOrNull ?: cur.glassOpacity.toDouble()).toFloat(),
                glassBlur = map["glassBlur"]?.jsonPrimitive?.intOrNull ?: cur.glassBlur,
                glassRim = (map["glassRim"]?.jsonPrimitive?.doubleOrNull ?: cur.glassRim.toDouble()).toFloat(),
                bgMotion = map["bgMotion"]?.jsonPrimitive?.booleanOrNull ?: cur.bgMotion,
                lowLagMode = map["lowLagMode"]?.jsonPrimitive?.booleanOrNull ?: cur.lowLagMode,
                streamRefreshMs = map["streamRefreshMs"]?.jsonPrimitive?.intOrNull ?: cur.streamRefreshMs,
                customBgFit = map["customBgFit"]?.jsonPrimitive?.content ?: cur.customBgFit,
                customBgDim = (map["customBgDim"]?.jsonPrimitive?.doubleOrNull ?: cur.customBgDim.toDouble()).toFloat(),
                customBgBlur = map["customBgBlur"]?.jsonPrimitive?.intOrNull ?: cur.customBgBlur,
                customBgPlaybackRate = (map["customBgPlaybackRate"]?.jsonPrimitive?.doubleOrNull ?: cur.customBgPlaybackRate.toDouble()).toFloat(),
                lightInkMode = map["lightInkMode"]?.jsonPrimitive?.booleanOrNull ?: cur.lightInkMode,
                uiDensity = map["uiDensity"]?.jsonPrimitive?.content ?: cur.uiDensity,
                cornerStyle = map["cornerStyle"]?.jsonPrimitive?.content ?: cur.cornerStyle,
                fontScale = (map["fontScale"]?.jsonPrimitive?.doubleOrNull ?: cur.fontScale.toDouble()).toFloat(),
            )
        }
    }

    fun decodeOfflineSyncToken(raw: String): Map<String, JsonElement>? {
        return try {
            val trimmed = raw.trim()
            val payload = if (trimmed.startsWith("THROTTLE-UI:")) {
                val b64 = trimmed.removePrefix("THROTTLE-UI:")
                    .replace('-', '+')
                    .replace('_', '/')
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                String(bytes, Charsets.UTF_8)
            } else {
                trimmed
            }
            json.parseToJsonElement(payload).jsonObject
        } catch (_: Exception) {
            null
        }
    }

    fun exportSyncToken(prefs: UserUiPreferences): String {
        val payload = WebSyncAppearancePayload(
            glassBlur = prefs.glassBlur,
            glassOpacity = prefs.glassOpacity.toDouble(),
            glassRim = prefs.glassRim.toDouble(),
            accentColor = prefs.accentColor,
            bgTheme = prefs.bgTheme,
            bgMotion = prefs.bgMotion,
            lowLagMode = prefs.lowLagMode,
            customBgFit = prefs.customBgFit,
            customBgDim = prefs.customBgDim.toDouble(),
            customBgBlur = prefs.customBgBlur,
            customBgPlaybackRate = prefs.customBgPlaybackRate.toDouble(),
            lightInkMode = prefs.lightInkMode,
            uiDensity = prefs.uiDensity,
            cornerStyle = prefs.cornerStyle,
            fontScale = prefs.fontScale.toDouble(),
            streamRefreshMs = prefs.streamRefreshMs,
        )
        val raw = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        val encoded = Base64.encodeToString(raw, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return "THROTTLE-UI:$encoded"
    }
}
