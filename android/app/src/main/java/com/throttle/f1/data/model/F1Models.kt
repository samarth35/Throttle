package com.throttle.f1.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SectorInfo(
    val value: String = "",
    @SerialName("overall_fastest") val overallFastest: Boolean = false,
    @SerialName("personal_fastest") val personalFastest: Boolean = false,
    val segments: List<Int> = emptyList(),
)

@Serializable
data class LeaderboardEntry(
    val position: Int = 0,
    @SerialName("racing_number") val racingNumber: String = "",
    val tla: String = "",
    @SerialName("full_name") val fullName: String = "",
    @SerialName("team_name") val teamName: String = "",
    @SerialName("team_colour") val teamColour: String = "#E10600",
    @SerialName("headshot_url") val headshotUrl: String? = null,
    @SerialName("team_logo") val teamLogo: String? = null,
    @SerialName("gap_to_leader") val gapToLeader: String = "",
    val interval: String = "",
    @SerialName("last_lap") val lastLap: String = "",
    @SerialName("best_lap") val bestLap: String = "",
    @SerialName("is_fastest_lap") val isFastestLap: Boolean = false,
    val sectors: List<SectorInfo> = emptyList(),
    @SerialName("best_sectors") val bestSectors: List<String> = emptyList(),
    @SerialName("best_speeds") val bestSpeeds: Map<String, Int> = emptyMap(),
    @SerialName("speed_trap") val speedTrap: String = "",
    val compound: String = "UNKNOWN",
    @SerialName("tyre_age") val tyreAge: Int = 0,
    @SerialName("new_tyre") val newTyre: Boolean = true,
    @SerialName("pit_stops") val pitStops: Int = 0,
    @SerialName("in_pit") val inPit: Boolean = false,
    @SerialName("pit_out") val pitOut: Boolean = false,
    val retired: Boolean = false,
    val stopped: Boolean = false,
    val laps: Int = 0,
    val speed: Int = 0,
    val drs: Int = 0,
)

@Serializable
data class CarPosition(
    @SerialName("racing_number") val racingNumber: String = "",
    val tla: String = "",
    @SerialName("team_colour") val teamColour: String = "#E10600",
    @SerialName("headshot_url") val headshotUrl: String? = null,
    @SerialName("team_logo") val teamLogo: String? = null,
    val position: Int = 0,
    val x: Double = 0.0,
    val y: Double = 0.0,
    val status: String = "",
    val speed: Int = 0,
    val compound: String = "",
)

@Serializable
data class TelemetrySample(
    val utc: String = "",
    val speed: Int = 0,
    val rpm: Int = 0,
    val gear: Int = 0,
    val throttle: Int = 0,
    val brake: Int = 0,
    val drs: Int = 0,
)

@Serializable
data class StintItem(
    @SerialName("stint_number") val stintNumber: Int = 0,
    val compound: String = "UNKNOWN",
    val new: Boolean = true,
    @SerialName("total_laps") val totalLaps: Int = 0,
    @SerialName("start_laps") val startLaps: Int = 0,
)

@Serializable
data class DriverStints(
    @SerialName("racing_number") val racingNumber: String = "",
    val tla: String = "",
    @SerialName("team_name") val teamName: String = "",
    @SerialName("team_colour") val teamColour: String = "#E10600",
    @SerialName("headshot_url") val headshotUrl: String? = null,
    @SerialName("team_logo") val teamLogo: String? = null,
    val position: Int = 0,
    val stints: List<StintItem> = emptyList(),
)

@Serializable
data class PitLaneEntry(
    val utc: String = "",
    @SerialName("racing_number") val racingNumber: String = "",
    val tla: String = "",
    val duration: String = "",
    val lap: Int? = null,
)

@Serializable
data class RaceControlItem(
    val utc: String = "",
    val category: String? = null,
    val flag: String? = null,
    val scope: String? = null,
    val sector: String? = null,
    @SerialName("racing_number") val racingNumber: String? = null,
    val lap: Int? = null,
    val message: String = "",
)

@Serializable
data class TeamRadioItem(
    val utc: String = "",
    @SerialName("racing_number") val racingNumber: String = "",
    val tla: String? = null,
    @SerialName("full_name") val fullName: String? = null,
    @SerialName("team_name") val teamName: String? = null,
    @SerialName("team_colour") val teamColour: String? = null,
    @SerialName("headshot_url") val headshotUrl: String? = null,
    val path: String = "",
    @SerialName("audio_url") val audioUrl: String? = null,
    val transcript: String? = null,
)

@Serializable
data class WeatherData(
    @SerialName("air_temp") val airTemp: Double? = null,
    @SerialName("track_temp") val trackTemp: Double? = null,
    val humidity: Double? = null,
    val pressure: Double? = null,
    val rainfall: Double? = null,
    @SerialName("wind_direction") val windDirection: Double? = null,
    @SerialName("wind_speed") val windSpeed: Double? = null,
)

@Serializable
data class SessionInfo(
    @SerialName("session_key") val sessionKey: String = "",
    @SerialName("meeting_name") val meetingName: String = "",
    val circuit: String = "",
    val country: String = "",
    @SerialName("session_name") val sessionName: String = "",
    @SerialName("session_type") val sessionType: String = "",
    @SerialName("current_lap") val currentLap: Int? = null,
    @SerialName("total_laps") val totalLaps: Int? = null,
    val clock: String = "",
)

@Serializable
data class TrackStatus(
    val status: String = "1",
    val message: String = "AllClear",
)

@Serializable
data class LiveSnapshot(
    val source: String = "simulator",
    val mode: String = "auto",
    @SerialName("is_live") val isLive: Boolean = false,
    val recording: Boolean = false,
    @SerialName("positions_estimated") val positionsEstimated: Boolean = false,
    @SerialName("telemetry_estimated") val telemetryEstimated: Boolean = false,
    @SerialName("circuit_id") val circuitId: String = "yas_marina",
    @SerialName("fallback_reason") val fallbackReason: String? = null,
    val session: SessionInfo = SessionInfo(),
    @SerialName("track_status") val trackStatus: TrackStatus = TrackStatus(),
    val weather: WeatherData? = null,
    @SerialName("drs_enabled") val drsEnabled: Boolean = false,
    @SerialName("safety_car") val safetyCar: Boolean = false,
    @SerialName("track_points") val trackPoints: List<List<Double>> = emptyList(),
    val positions: List<CarPosition> = emptyList(),
    val leaderboard: List<LeaderboardEntry> = emptyList(),
    @SerialName("session_bests") val sessionBests: SessionBests? = null,
    val stints: List<DriverStints> = emptyList(),
    @SerialName("pit_lane_times") val pitLaneTimes: List<PitLaneEntry> = emptyList(),
    @SerialName("race_control") val raceControl: List<RaceControlItem> = emptyList(),
    @SerialName("team_radio") val teamRadio: List<TeamRadioItem> = emptyList(),
    val telemetry: Map<String, List<TelemetrySample>> = emptyMap(),
    @SerialName("selected_drivers") val selectedDrivers: List<String> = emptyList(),
    @SerialName("updated_utc") val updatedUtc: String = "",
)

@Serializable
data class WsFrame(
    val type: String = "",
    val data: LiveSnapshot? = null,
)

@Serializable
data class CircuitMeta(
    val id: String = "",
    val name: String = "",
    val length: String = "",
    val laps: Int = 0,
    val points: List<List<Double>> = emptyList(),
)

@Serializable
data class CircuitsResponse(
    val count: Int = 0,
    val circuits: Map<String, CircuitMeta> = emptyMap(),
)

@Serializable
data class AbuDhabiSession(
    val code: String = "",
    val name: String = "",
    val utc: String = "",
    @SerialName("gst_label") val gstLabel: String = "",
    @SerialName("ist_label") val istLabel: String = "",
    @SerialName("duration_minutes") val durationMinutes: Int = 60,
    val twilight: Boolean = false,
    val status: String = "upcoming",
)

@Serializable
data class AbuDhabiTechSpecs(
    @SerialName("length_km") val lengthKm: Double = 5.281,
    val laps: Int = 58,
    @SerialName("race_distance_km") val raceDistanceKm: Double = 306.183,
    val turns: Int = 16,
    @SerialName("drs_zones") val drsZones: Int = 2,
    @SerialName("pit_loss_sec") val pitLossSec: Double = 21.5,
    val compounds: List<String> = emptyList(),
    @SerialName("lap_record") val lapRecord: String = "",
    @SerialName("twilight_note") val twilightNote: String = "",
)

@Serializable
data class AbuDhabiReadiness(
    @SerialName("signalr_ready") val signalrReady: Boolean = true,
    @SerialName("active_source") val activeSource: String = "simulator",
    @SerialName("live_mode") val liveMode: String = "auto",
    val recording: Boolean = false,
    @SerialName("signalr_events") val signalrEvents: Int = 0,
    @SerialName("captured_sessions") val capturedSessions: Int = 0,
)

@Serializable
data class AbuDhabiDossier(
    val round: Int = 22,
    val season: Int = 2026,
    @SerialName("event_name") val eventName: String = "Etihad Airways Abu Dhabi Grand Prix",
    val subtitle: String = "Season Finale • Yas Island",
    val dates: String = "04 – 06 December 2026",
    @SerialName("circuit_id") val circuitId: String = "yas_marina",
    @SerialName("circuit_name") val circuitName: String = "Yas Marina Circuit",
    val location: String = "Abu Dhabi, United Arab Emirates",
    val points: List<List<Double>> = emptyList(),
    val dossier: AbuDhabiTechSpecs = AbuDhabiTechSpecs(),
    val sessions: List<AbuDhabiSession> = emptyList(),
    @SerialName("next_session") val nextSession: AbuDhabiSession = AbuDhabiSession(),
    val readiness: AbuDhabiReadiness = AbuDhabiReadiness(),
)

@Serializable
data class DriverStanding(
    val position: Int = 0,
    val points: Double = 0.0,
    val wins: Int = 0,
    @SerialName("driver_id") val driverId: String = "",
    val code: String = "",
    val number: String = "",
    @SerialName("full_name") val fullName: String = "",
    val nationality: String = "",
    @SerialName("team_name") val teamName: String = "",
    @SerialName("team_colour") val teamColour: String = "#E10600",
    @SerialName("headshot_url") val headshotUrl: String? = null,
    @SerialName("team_logo") val teamLogo: String? = null,
)

@Serializable
data class ConstructorStanding(
    val position: Int = 0,
    val points: Double = 0.0,
    val wins: Int = 0,
    @SerialName("constructor_id") val constructorId: String = "",
    val name: String = "",
    val nationality: String = "",
    @SerialName("team_colour") val teamColour: String = "#E10600",
    @SerialName("team_logo") val teamLogo: String? = null,
)

@Serializable
data class StandingsResponse(
    val season: Int = 2026,
    val drivers: List<DriverStanding> = emptyList(),
    val constructors: List<ConstructorStanding> = emptyList(),
)

@Serializable
data class CalendarSession(
    val name: String = "",
    val datetime: String = "",
)

@Serializable
data class CalendarRace(
    val round: Int = 0,
    val season: Int = 2026,
    @SerialName("race_name") val raceName: String = "",
    val date: String = "",
    val time: String = "",
    val datetime: String = "",
    val status: String = "upcoming",
    @SerialName("circuit_id") val circuitId: String = "",
    @SerialName("circuit_name") val circuitName: String = "",
    val locality: String = "",
    val country: String = "",
    val length: String = "",
    val laps: Int? = null,
    @SerialName("has_sprint") val hasSprint: Boolean = false,
    val sessions: List<CalendarSession> = emptyList(),
)

@Serializable
data class CalendarResponse(
    val season: Int = 2026,
    @SerialName("total_rounds") val totalRounds: Int = 0,
    val races: List<CalendarRace> = emptyList(),
)

@Serializable
data class GridDriver(
    @SerialName("ergast_id") val ergastId: String = "",
    val tla: String = "",
    @SerialName("first_name") val firstName: String = "",
    @SerialName("last_name") val lastName: String = "",
    val number: Int = 0,
    val team: String = "",
    @SerialName("team_colour") val teamColour: String = "#E10600",
    @SerialName("headshot_url") val headshotUrl: String? = null,
    @SerialName("team_logo") val teamLogo: String? = null,
    val flag: String = "",
    val championships: Int = 0,
    val points: Double = 0.0,
    @SerialName("wins_this_season") val winsThisSeason: Int = 0,
    @SerialName("standings_pos") val standingsPos: Int? = null,
)

@Serializable
data class GridDriversResponse(
    val season: Int = 2026,
    val drivers: List<GridDriver> = emptyList(),
)

@Serializable
data class AppVersionInfo(
    @SerialName("version_code") val versionCode: Int = 1,
    @SerialName("version_name") val versionName: String = "1.0.0",
    @SerialName("apk_url") val apkUrl: String? = null,
    val sha256: String? = null,
    @SerialName("release_notes") val releaseNotes: String = "",
    @SerialName("published_at") val publishedAt: String? = null,
    val mandatory: Boolean = false,
    val source: String = "default",
)

@Serializable
data class PreferenceSyncResponse(
    val code: String = "",
    val preferences: Map<String, kotlinx.serialization.json.JsonElement> = emptyMap(),
)

@Serializable
data class SessionBestEntry(
    @SerialName("racing_number") val racingNumber: String = "",
    val tla: String = "",
    @SerialName("full_name") val fullName: String = "",
    @SerialName("team_name") val teamName: String = "",
    @SerialName("team_colour") val teamColour: String = "#E10600",
    @SerialName("headshot_url") val headshotUrl: String? = null,
    @SerialName("team_logo") val teamLogo: String? = null,
    val position: Int = 0,
    val value: String = "",
    val delta: String = "",
)

@Serializable
data class SessionSectorBest(
    val sector: Int = 1,
    val best: SessionBestEntry? = null,
    val top5: List<SessionBestEntry> = emptyList(),
)

@Serializable
data class SpeedTrapEntry(
    @SerialName("racing_number") val racingNumber: String = "",
    val tla: String = "",
    @SerialName("full_name") val fullName: String = "",
    @SerialName("team_name") val teamName: String = "",
    @SerialName("team_colour") val teamColour: String = "#E10600",
    @SerialName("headshot_url") val headshotUrl: String? = null,
    @SerialName("team_logo") val teamLogo: String? = null,
    val position: Int = 0,
    val speed: Int = 0,
)

@Serializable
data class SessionBests(
    val sectors: List<SessionSectorBest> = emptyList(),
    @SerialName("ideal_lap") val idealLap: String = "",
    @SerialName("speed_traps") val speedTraps: Map<String, List<SpeedTrapEntry>> = emptyMap(),
)

@Serializable
data class PlannedModel(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val status: String = "planned",
)

@Serializable
data class PredictorStatus(
    val status: String = "",
    @SerialName("db_path") val dbPath: String = "",
    @SerialName("captured_sessions") val capturedSessions: Int = 0,
    val rows: Map<String, Int> = emptyMap(),
    @SerialName("planned_models") val plannedModels: List<PlannedModel> = emptyList(),
)

@Serializable
data class DriverProfileInfo(
    @SerialName("ergast_id") val ergastId: String = "",
    val tla: String = "",
    @SerialName("first_name") val firstName: String = "",
    @SerialName("last_name") val lastName: String = "",
    val number: Int = 0,
    val team: String = "",
    @SerialName("team_colour") val teamColour: String = "#E10600",
    @SerialName("headshot_url") val headshotUrl: String? = null,
    @SerialName("team_logo") val teamLogo: String? = null,
    val flag: String = "",
    val championships: Int = 0,
    val nationality: String = "",
    @SerialName("date_of_birth") val dateOfBirth: String? = null,
)

@Serializable
data class DriverCareerStats(
    @SerialName("race_wins") val raceWins: Int = 0,
    val poles: Int = 0,
    val championships: Int = 0,
)

@Serializable
data class DriverSeasonStats(
    val year: Int = 2026,
    val points: Double = 0.0,
    val position: Int? = null,
    val wins: Int = 0,
)

@Serializable
data class DriverProfile(
    val driver: DriverProfileInfo = DriverProfileInfo(),
    val career: DriverCareerStats = DriverCareerStats(),
    val season: DriverSeasonStats = DriverSeasonStats(),
)

@Serializable
data class RaceResultEntry(
    val position: Int = 0,
    val grid: Int = 0,
    val number: String = "",
    val code: String = "",
    @SerialName("full_name") val fullName: String = "",
    @SerialName("team_name") val teamName: String = "",
    @SerialName("team_colour") val teamColour: String = "#E10600",
    val laps: Int = 0,
    val status: String = "",
    val time: String = "",
    val points: Double = 0.0,
    @SerialName("fastest_lap") val fastestLap: String? = null,
)

@Serializable
data class RoundResultsResponse(
    val year: Int = 2026,
    val round: Int = 0,
    val source: String = "",
    @SerialName("race_name") val raceName: String = "",
    val date: String = "",
    @SerialName("circuit_name") val circuitName: String = "",
    val race: List<RaceResultEntry> = emptyList(),
)

@Serializable
data class PreferenceSyncCreateResponse(
    val code: String = "",
    @SerialName("expires_in_seconds") val expiresInSeconds: Int = 86400,
)
