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

fun normalizeBgTheme(raw: String?): String = when (raw?.trim()?.lowercase()) {
    "white", "manga_morning", "light" -> "white"
    "custom" -> "custom"
    else -> "dark"
}

@Serializable
data class WebSyncAppearancePayload(
    val glassBlur: Int = 26,
    val glassOpacity: Double = 0.36,
    val glassRim: Double = 0.55,
    val accentColor: String = "#FF3B30",
    val bgTheme: String = "dark",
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
    val fontFamily: String = "inter",
    val hazeEnabled: Boolean = true,
    val hazeBlurDp: Double = 16.0,
    val glassTintBalance: Double = 0.0,
    val streamRefreshMs: Int = 0,
)

data class UserUiPreferences(
    val serverUrl: String = BuildConfig.DEFAULT_SERVER_URL,
    val accentColor: String = "#FF3B30",
    val bgTheme: String = "dark", // "dark" | "white" | "custom"
    val glassOpacity: Float = 0.42f,
    val glassBlur: Int = 22,
    val glassRim: Float = 0.55f,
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
    val fontFamily: String = "inter", // "inter" | "jakarta" | "space" | "mono" | "system"
    val hazeEnabled: Boolean = true,
    val hazeBlurDp: Float = 16f,
    val glassTintBalance: Float = 0f, // -1f (deep smoked dark) .. 0f (balanced) .. +1f (frosted white)
    val glassRimAlpha: Float = 0.55f,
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
        val FONT_FAMILY = stringPreferencesKey("font_family")
        val HAZE_ENABLED = booleanPreferencesKey("haze_enabled")
        val HAZE_BLUR_DP = doublePreferencesKey("haze_blur_dp")
        val GLASS_TINT_BALANCE = doublePreferencesKey("glass_tint_balance")
        val GLASS_RIM_ALPHA = doublePreferencesKey("glass_rim_alpha")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private fun fromPrefs(p: Preferences): UserUiPreferences = UserUiPreferences(
        serverUrl = p[Keys.SERVER_URL] ?: BuildConfig.DEFAULT_SERVER_URL,
        accentColor = p[Keys.ACCENT_COLOR] ?: "#FF3B30",
        bgTheme = normalizeBgTheme(p[Keys.BG_THEME]),
        glassOpacity = (p[Keys.GLASS_OPACITY] ?: 0.42).toFloat(),
        glassBlur = p[Keys.GLASS_BLUR] ?: 22,
        glassRim = (p[Keys.GLASS_RIM] ?: 0.55).toFloat(),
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
        fontFamily = p[Keys.FONT_FAMILY] ?: "inter",
        hazeEnabled = p[Keys.HAZE_ENABLED] ?: true,
        hazeBlurDp = (p[Keys.HAZE_BLUR_DP] ?: 16.0).toFloat(),
        glassTintBalance = (p[Keys.GLASS_TINT_BALANCE] ?: 0.0).toFloat(),
        glassRimAlpha = (p[Keys.GLASS_RIM_ALPHA] ?: 0.55).toFloat(),
    )

    val preferencesFlow: Flow<UserUiPreferences> = context.appearanceDataStore.data.map(::fromPrefs)

    suspend fun update(transform: (UserUiPreferences) -> UserUiPreferences) {
        context.appearanceDataStore.edit { mutable ->
            val current = fromPrefs(mutable)
            val next = transform(current)
            mutable[Keys.SERVER_URL] = next.serverUrl.trim().trimEnd('/').ifBlank { BuildConfig.DEFAULT_SERVER_URL }
            mutable[Keys.ACCENT_COLOR] = next.accentColor
            mutable[Keys.BG_THEME] = normalizeBgTheme(next.bgTheme)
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
            mutable[Keys.FONT_FAMILY] = next.fontFamily
            mutable[Keys.HAZE_ENABLED] = next.hazeEnabled
            mutable[Keys.HAZE_BLUR_DP] = next.hazeBlurDp.toDouble()
            mutable[Keys.GLASS_TINT_BALANCE] = next.glassTintBalance.toDouble()
            mutable[Keys.GLASS_RIM_ALPHA] = next.glassRimAlpha.toDouble()
        }
    }

    suspend fun resetDefaults() {
        update { cur -> UserUiPreferences(serverUrl = cur.serverUrl) }
    }

    suspend fun applySyncJsonMap(map: Map<String, JsonElement>) {
        update { cur ->
            val rawBg = map["bgTheme"]?.jsonPrimitive?.content
            cur.copy(
                accentColor = map["accentColor"]?.jsonPrimitive?.content ?: cur.accentColor,
                bgTheme = if (rawBg != null) normalizeBgTheme(rawBg) else cur.bgTheme,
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
                fontFamily = map["fontFamily"]?.jsonPrimitive?.content ?: cur.fontFamily,
                hazeEnabled = map["hazeEnabled"]?.jsonPrimitive?.booleanOrNull ?: cur.hazeEnabled,
                hazeBlurDp = (map["hazeBlurDp"]?.jsonPrimitive?.doubleOrNull ?: cur.hazeBlurDp.toDouble()).toFloat(),
                glassTintBalance = (map["glassTintBalance"]?.jsonPrimitive?.doubleOrNull ?: cur.glassTintBalance.toDouble()).toFloat(),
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
            fontFamily = prefs.fontFamily,
            hazeEnabled = prefs.hazeEnabled,
            hazeBlurDp = prefs.hazeBlurDp.toDouble(),
            glassTintBalance = prefs.glassTintBalance.toDouble(),
            streamRefreshMs = prefs.streamRefreshMs,
        )
        val raw = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        val encoded = Base64.encodeToString(raw, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return "THROTTLE-UI:$encoded"
    }
}
