package com.throttle.f1.data.network

import com.throttle.f1.data.model.AbuDhabiDossier
import com.throttle.f1.data.model.AppVersionInfo
import com.throttle.f1.data.model.CalendarResponse
import com.throttle.f1.data.model.CircuitsResponse
import com.throttle.f1.data.model.DriverProfile
import com.throttle.f1.data.model.GridDriversResponse
import com.throttle.f1.data.model.LiveSnapshot
import com.throttle.f1.data.model.PredictorStatus
import com.throttle.f1.data.model.PreferenceSyncResponse
import com.throttle.f1.data.model.RoundResultsResponse
import com.throttle.f1.data.model.StandingsResponse
import com.throttle.f1.data.model.WsFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

sealed interface StreamEvent {
    data class State(val status: String) : StreamEvent
    data class Snapshot(val snapshot: LiveSnapshot) : StreamEvent
}

class ThrottleApiClient {
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private suspend inline fun <reified T> getJson(url: String): T = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).get().build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} for $url")
            val body = resp.body?.string() ?: error("Empty body for $url")
            json.decodeFromString<T>(body)
        }
    }

    private suspend inline fun <reified T> postJson(url: String, payload: String): T = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(jsonMedia))
            .build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code} for $url")
            val body = resp.body?.string() ?: error("Empty body for $url")
            json.decodeFromString<T>(body)
        }
    }

    suspend fun getAbuDhabiDossier(baseUrl: String): AbuDhabiDossier =
        getJson("${baseUrl.trimEnd('/')}/api/v1/weekend/abu-dhabi")

    suspend fun getSnapshot(baseUrl: String, drivers: List<String> = emptyList()): LiveSnapshot {
        val query = if (drivers.isNotEmpty()) "?drivers=${drivers.joinToString(",")}" else ""
        return getJson("${baseUrl.trimEnd('/')}/api/v1/live/snapshot$query")
    }

    suspend fun setLiveMode(
        baseUrl: String,
        mode: String? = null,
        circuitId: String? = null,
        recording: Boolean? = null,
    ): LiveSnapshot {
        val map = buildMap<String, kotlinx.serialization.json.JsonElement> {
            if (mode != null) put("mode", kotlinx.serialization.json.JsonPrimitive(mode))
            if (circuitId != null) put("circuit_id", kotlinx.serialization.json.JsonPrimitive(circuitId))
            if (recording != null) put("recording", kotlinx.serialization.json.JsonPrimitive(recording))
        }
        return postJson("${baseUrl.trimEnd('/')}/api/v1/live/mode", json.encodeToString(map))
    }

    suspend fun getCircuits(baseUrl: String): CircuitsResponse =
        getJson("${baseUrl.trimEnd('/')}/api/v1/circuits")

    suspend fun getStandings(baseUrl: String, year: Int = 2026): StandingsResponse =
        getJson("${baseUrl.trimEnd('/')}/api/v1/standings?year=$year")

    suspend fun getCalendar(baseUrl: String, year: Int = 2026): CalendarResponse =
        getJson("${baseUrl.trimEnd('/')}/api/v1/calendar?year=$year")

    suspend fun getDrivers(baseUrl: String, year: Int = 2026): GridDriversResponse =
        getJson("${baseUrl.trimEnd('/')}/api/v1/drivers?year=$year")

    suspend fun getDriverProfile(baseUrl: String, driverId: String): DriverProfile =
        getJson("${baseUrl.trimEnd('/')}/api/v1/drivers/$driverId")

    suspend fun getRoundResults(baseUrl: String, year: Int, round: Int): RoundResultsResponse =
        getJson("${baseUrl.trimEnd('/')}/api/v1/calendar/$year/$round/results")

    suspend fun getPredictorStatus(baseUrl: String): PredictorStatus =
        getJson("${baseUrl.trimEnd('/')}/api/v1/predictor/status")

    suspend fun fetchPreferenceSyncCode(baseUrl: String, code: String): PreferenceSyncResponse =
        getJson("${baseUrl.trimEnd('/')}/api/v1/preferences/sync/${code.trim().uppercase()}")

    suspend fun getAppVersion(baseUrl: String): AppVersionInfo =
        getJson("${baseUrl.trimEnd('/')}/api/v1/app/version")

    fun observeLiveStream(
        baseUrl: String,
        selectedDriversProvider: () -> List<String>,
        throttleMsProvider: () -> Long,
    ): Flow<StreamEvent> = callbackFlow {
        val cleanBase = baseUrl.trimEnd('/')
        val wsUrl = cleanBase
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://") + "/ws/live"

        var activeWs: WebSocket? = null
        var wsFailCount = 0
        var wsEverOpened = false
        var lastEmitMs = 0L
        var pollingMode = false

        val pollJob = launch(Dispatchers.IO) {
            while (isActive) {
                if (pollingMode) {
                    try {
                        val snap = getSnapshot(cleanBase, selectedDriversProvider())
                        trySend(StreamEvent.State("connected (poll)"))
                        trySend(StreamEvent.Snapshot(snap))
                    } catch (_: Exception) {
                        trySend(StreamEvent.State("reconnecting"))
                    }
                    val interval = maxOf(1500L, throttleMsProvider())
                    delay(interval)
                } else {
                    delay(500L)
                }
            }
        }

        fun connectWs() {
            if (!isActive || pollingMode) return
            trySend(StreamEvent.State(if (wsEverOpened) "reconnecting" else "connecting"))
            val req = Request.Builder().url(wsUrl).build()
            activeWs = http.newWebSocket(req, object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    wsEverOpened = true
                    wsFailCount = 0
                    trySend(StreamEvent.State("connected"))
                    val drivers = selectedDriversProvider()
                    if (drivers.isNotEmpty()) {
                        val msg = """{"action":"select_telemetry","drivers":${json.encodeToString(drivers)}}"""
                        webSocket.send(msg)
                    }
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    try {
                        val frame = json.decodeFromString<WsFrame>(text)
                        val snap = frame.data ?: return
                        val minGap = throttleMsProvider()
                        val now = System.currentTimeMillis()
                        if (frame.type == "tick" && minGap > 0 && now - lastEmitMs < minGap) {
                            return
                        }
                        lastEmitMs = now
                        trySend(StreamEvent.Snapshot(snap))
                    } catch (_: Exception) {
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    handleClose()
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    handleClose()
                }

                private fun handleClose() {
                    if (!isActive) return
                    wsFailCount += 1
                    if (!wsEverOpened && wsFailCount >= 2) {
                        pollingMode = true
                        return
                    }
                    trySend(StreamEvent.State("reconnecting"))
                    launch(Dispatchers.IO) {
                        delay(minOf(8000L, 1200L * wsFailCount))
                        connectWs()
                    }
                }
            })
        }

        connectWs()

        awaitClose {
            pollJob.cancel()
            activeWs?.cancel()
        }
    }
}
