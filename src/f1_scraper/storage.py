"""Dual persistence pipeline: raw JSONL event archive and normalized SQLite store."""

from __future__ import annotations

import json
import re
import sqlite3
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Iterable

from f1_scraper.decoder import StateTracker, decode_topic_payload

SCHEMA_SQL = """
PRAGMA journal_mode=WAL;
PRAGMA synchronous=NORMAL;

CREATE TABLE IF NOT EXISTS sessions (
    session_key TEXT PRIMARY KEY,
    year INTEGER,
    meeting_name TEXT,
    circuit TEXT,
    country TEXT,
    session_name TEXT,
    session_type TEXT,
    start_date TEXT,
    gmt_offset TEXT,
    path TEXT,
    source TEXT,
    created_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS drivers (
    session_key TEXT NOT NULL,
    racing_number TEXT NOT NULL,
    tla TEXT,
    full_name TEXT,
    broadcast_name TEXT,
    team_name TEXT,
    team_colour TEXT,
    first_name TEXT,
    last_name TEXT,
    country_code TEXT,
    headshot_url TEXT,
    updated_utc TEXT,
    PRIMARY KEY (session_key, racing_number)
);

CREATE TABLE IF NOT EXISTS timing_updates (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_key TEXT NOT NULL,
    utc TEXT NOT NULL,
    racing_number TEXT NOT NULL,
    position TEXT,
    gap_to_leader TEXT,
    interval_to_ahead TEXT,
    last_lap_time TEXT,
    best_lap_time TEXT,
    sector1 TEXT,
    sector2 TEXT,
    sector3 TEXT,
    speed_i1 TEXT,
    speed_i2 TEXT,
    speed_fl TEXT,
    speed_st TEXT,
    in_pit INTEGER,
    pit_out INTEGER,
    retired INTEGER,
    stopped INTEGER,
    number_of_laps INTEGER,
    number_of_pit_stops INTEGER
);

CREATE TABLE IF NOT EXISTS car_telemetry (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_key TEXT NOT NULL,
    utc TEXT NOT NULL,
    racing_number TEXT NOT NULL,
    rpm INTEGER,
    speed INTEGER,
    gear INTEGER,
    throttle INTEGER,
    brake INTEGER,
    drs INTEGER
);

CREATE TABLE IF NOT EXISTS car_positions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_key TEXT NOT NULL,
    utc TEXT NOT NULL,
    racing_number TEXT NOT NULL,
    status TEXT,
    x REAL,
    y REAL,
    z REAL
);

CREATE TABLE IF NOT EXISTS weather (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_key TEXT NOT NULL,
    utc TEXT NOT NULL,
    air_temp REAL,
    track_temp REAL,
    humidity REAL,
    pressure REAL,
    rainfall INTEGER,
    wind_direction REAL,
    wind_speed REAL
);

CREATE TABLE IF NOT EXISTS track_status (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_key TEXT NOT NULL,
    utc TEXT NOT NULL,
    status TEXT,
    message TEXT
);

CREATE TABLE IF NOT EXISTS lap_count (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_key TEXT NOT NULL,
    utc TEXT NOT NULL,
    current_lap INTEGER,
    total_laps INTEGER
);

CREATE TABLE IF NOT EXISTS race_control (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_key TEXT NOT NULL,
    utc TEXT NOT NULL,
    category TEXT,
    flag TEXT,
    scope TEXT,
    sector TEXT,
    racing_number TEXT,
    lap INTEGER,
    message TEXT
);

CREATE TABLE IF NOT EXISTS tire_stints (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_key TEXT NOT NULL,
    utc TEXT NOT NULL,
    racing_number TEXT NOT NULL,
    stint_number INTEGER,
    compound TEXT,
    new_tyre INTEGER,
    total_laps INTEGER,
    start_laps INTEGER,
    tyres_not_changed INTEGER
);

CREATE TABLE IF NOT EXISTS team_radio (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_key TEXT NOT NULL,
    utc TEXT NOT NULL,
    racing_number TEXT,
    audio_path TEXT
);

CREATE TABLE IF NOT EXISTS pit_lane_times (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_key TEXT NOT NULL,
    utc TEXT NOT NULL,
    racing_number TEXT NOT NULL,
    duration TEXT,
    lap INTEGER
);

CREATE TABLE IF NOT EXISTS other_events (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    session_key TEXT NOT NULL,
    utc TEXT NOT NULL,
    topic TEXT NOT NULL,
    payload_json TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_timing_session_utc ON timing_updates(session_key, utc);
CREATE INDEX IF NOT EXISTS idx_timing_driver ON timing_updates(session_key, racing_number, utc);
CREATE INDEX IF NOT EXISTS idx_telemetry_session_utc ON car_telemetry(session_key, utc);
CREATE INDEX IF NOT EXISTS idx_telemetry_driver ON car_telemetry(session_key, racing_number, utc);
CREATE INDEX IF NOT EXISTS idx_positions_session_utc ON car_positions(session_key, utc);
CREATE INDEX IF NOT EXISTS idx_positions_driver ON car_positions(session_key, racing_number, utc);
CREATE INDEX IF NOT EXISTS idx_weather_session_utc ON weather(session_key, utc);
CREATE INDEX IF NOT EXISTS idx_track_status_session_utc ON track_status(session_key, utc);
CREATE INDEX IF NOT EXISTS idx_lap_count_session_utc ON lap_count(session_key, utc);
CREATE INDEX IF NOT EXISTS idx_race_control_session_utc ON race_control(session_key, utc);
CREATE INDEX IF NOT EXISTS idx_tire_stints_driver ON tire_stints(session_key, racing_number, utc);
CREATE INDEX IF NOT EXISTS idx_other_events_topic ON other_events(session_key, topic, utc);
"""

ALL_DATA_TABLES: tuple[str, ...] = (
    "sessions",
    "drivers",
    "timing_updates",
    "car_telemetry",
    "car_positions",
    "weather",
    "track_status",
    "lap_count",
    "race_control",
    "tire_stints",
    "team_radio",
    "pit_lane_times",
    "other_events",
)


def utc_now_iso() -> str:
    return datetime.now(timezone.utc).isoformat(timespec="milliseconds")


def sanitize_slug(value: str) -> str:
    slug = re.sub(r"[^A-Za-z0-9._-]+", "_", value.strip("/"))
    return slug.strip("_") or "session"


def _to_int(val: Any) -> int | None:
    if val is None or val == "":
        return None
    if isinstance(val, bool):
        return int(val)
    try:
        return int(val)
    except (TypeError, ValueError):
        return None


def _to_float(val: Any) -> float | None:
    if val is None or val == "":
        return None
    try:
        return float(val)
    except (TypeError, ValueError):
        return None


def _to_bool_int(val: Any) -> int | None:
    if val is None:
        return None
    if isinstance(val, bool):
        return int(val)
    if isinstance(val, (int, float)):
        return int(bool(val))
    if isinstance(val, str):
        lowered = val.strip().lower()
        if lowered in {"true", "1", "yes"}:
            return 1
        if lowered in {"false", "0", "no"}:
            return 0
    return None


def _to_str(val: Any) -> str | None:
    if val is None:
        return None
    return str(val)


def _iter_indexed_items(container: Any) -> Iterable[tuple[int | None, dict[str, Any]]]:
    """Yield ``(index, item_dict)`` from either a list or a string-index dict."""
    if isinstance(container, list):
        for idx, item in enumerate(container):
            if isinstance(item, dict):
                yield idx, item
    elif isinstance(container, dict):
        for key, item in container.items():
            if key == "_kf" or not isinstance(item, dict):
                continue
            idx = int(key) if key.isdigit() else None
            yield idx, item


def _extract_value(obj: Any) -> str | None:
    if isinstance(obj, dict):
        val = obj.get("Value")
        return _to_str(val) if val is not None and val != "" else None
    if isinstance(obj, (str, int, float)):
        s = str(obj)
        return s if s != "" else None
    return None


def _extract_sector_value(sectors: Any, index: int) -> str | None:
    if isinstance(sectors, list) and 0 <= index < len(sectors):
        return _extract_value(sectors[index])
    if isinstance(sectors, dict):
        return _extract_value(sectors.get(str(index)))
    return None


def derive_session_key(session_info: dict[str, Any], fallback: str | None = None) -> str:
    """Derive a stable session_key from F1 SessionInfo metadata."""
    key = session_info.get("Key")
    if key is not None and str(key).strip():
        return str(key).strip()
    path = session_info.get("Path")
    if isinstance(path, str) and path.strip("/"):
        return sanitize_slug(path)
    return fallback or f"live_{datetime.now(timezone.utc).strftime('%Y%m%d_%H%M%S')}"


class JsonlArchive:
    """Append-only raw JSONL archive partitioned by session slug."""

    def __init__(self, raw_dir: Path, default_slug: str = "live") -> None:
        self.raw_dir = Path(raw_dir)
        self.default_slug = sanitize_slug(default_slug)
        self._handles: dict[str, Any] = {}
        self._writes_since_flush = 0

    def _get_handle(self, slug: str) -> Any:
        safe_slug = sanitize_slug(slug) if slug else self.default_slug
        handle = self._handles.get(safe_slug)
        if handle is None:
            self.raw_dir.mkdir(parents=True, exist_ok=True)
            path = self.raw_dir / f"{safe_slug}.jsonl"
            handle = path.open("a", encoding="utf-8", buffering=1)
            self._handles[safe_slug] = handle
        return handle

    def write(
        self,
        *,
        session_slug: str,
        received_utc: str,
        stream_ts: str,
        topic: str,
        data: Any,
    ) -> None:
        handle = self._get_handle(session_slug)
        record = {
            "received_utc": received_utc,
            "stream_ts": stream_ts,
            "topic": topic,
            "data": data,
        }
        handle.write(json.dumps(record, separators=(",", ":"), ensure_ascii=False) + "\n")
        self._writes_since_flush += 1
        if self._writes_since_flush >= 100:
            self.flush()

    def flush(self) -> None:
        for handle in self._handles.values():
            handle.flush()
        self._writes_since_flush = 0

    def close(self) -> None:
        self.flush()
        for handle in self._handles.values():
            handle.close()
        self._handles.clear()


class SQLiteStore:
    """Normalized SQLite persistence with batched inserts and WAL mode."""

    _INSERT_SQL: dict[str, str] = {
        "timing_updates": """
            INSERT INTO timing_updates (
                session_key, utc, racing_number, position, gap_to_leader, interval_to_ahead,
                last_lap_time, best_lap_time, sector1, sector2, sector3,
                speed_i1, speed_i2, speed_fl, speed_st,
                in_pit, pit_out, retired, stopped, number_of_laps, number_of_pit_stops
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        "car_telemetry": """
            INSERT INTO car_telemetry (
                session_key, utc, racing_number, rpm, speed, gear, throttle, brake, drs
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        "car_positions": """
            INSERT INTO car_positions (
                session_key, utc, racing_number, status, x, y, z
            ) VALUES (?, ?, ?, ?, ?, ?, ?)
        """,
        "weather": """
            INSERT INTO weather (
                session_key, utc, air_temp, track_temp, humidity, pressure,
                rainfall, wind_direction, wind_speed
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        "track_status": """
            INSERT INTO track_status (session_key, utc, status, message)
            VALUES (?, ?, ?, ?)
        """,
        "lap_count": """
            INSERT INTO lap_count (session_key, utc, current_lap, total_laps)
            VALUES (?, ?, ?, ?)
        """,
        "race_control": """
            INSERT INTO race_control (
                session_key, utc, category, flag, scope, sector, racing_number, lap, message
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        "tire_stints": """
            INSERT INTO tire_stints (
                session_key, utc, racing_number, stint_number, compound,
                new_tyre, total_laps, start_laps, tyres_not_changed
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        """,
        "team_radio": """
            INSERT INTO team_radio (session_key, utc, racing_number, audio_path)
            VALUES (?, ?, ?, ?)
        """,
        "pit_lane_times": """
            INSERT INTO pit_lane_times (session_key, utc, racing_number, duration, lap)
            VALUES (?, ?, ?, ?, ?)
        """,
        "other_events": """
            INSERT INTO other_events (session_key, utc, topic, payload_json)
            VALUES (?, ?, ?, ?)
        """,
    }

    def __init__(self, db_path: Path, batch_size: int = 500, flush_interval_sec: float = 1.0) -> None:
        self.db_path = Path(db_path)
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        self.batch_size = max(1, batch_size)
        self.flush_interval_sec = max(0.1, flush_interval_sec)

        self.conn = sqlite3.connect(self.db_path)
        self.conn.executescript(SCHEMA_SQL)
        self.conn.commit()

        self._buffers: dict[str, list[tuple[Any, ...]]] = {table: [] for table in self._INSERT_SQL}
        self._driver_upserts: dict[tuple[str, str], tuple[Any, ...]] = {}
        self._pending_count = 0
        self._last_flush = time.monotonic()

    def upsert_session(
        self,
        session_key: str,
        session_info: dict[str, Any],
        source: str = "live",
    ) -> None:
        """Insert or update session metadata from SessionInfo."""
        meeting = session_info.get("Meeting") if isinstance(session_info.get("Meeting"), dict) else {}
        circuit = meeting.get("Circuit") if isinstance(meeting.get("Circuit"), dict) else {}
        country = meeting.get("Country") if isinstance(meeting.get("Country"), dict) else {}
        start_date = _to_str(session_info.get("StartDate"))
        path = _to_str(session_info.get("Path"))

        year = None
        if start_date and len(start_date) >= 4 and start_date[:4].isdigit():
            year = int(start_date[:4])
        elif path and len(path.strip("/")) >= 4 and path.strip("/")[:4].isdigit():
            year = int(path.strip("/")[:4])

        self.conn.execute(
            """
            INSERT INTO sessions (
                session_key, year, meeting_name, circuit, country,
                session_name, session_type, start_date, gmt_offset, path, source, created_at
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(session_key) DO UPDATE SET
                year = COALESCE(excluded.year, sessions.year),
                meeting_name = COALESCE(excluded.meeting_name, sessions.meeting_name),
                circuit = COALESCE(excluded.circuit, sessions.circuit),
                country = COALESCE(excluded.country, sessions.country),
                session_name = COALESCE(excluded.session_name, sessions.session_name),
                session_type = COALESCE(excluded.session_type, sessions.session_type),
                start_date = COALESCE(excluded.start_date, sessions.start_date),
                gmt_offset = COALESCE(excluded.gmt_offset, sessions.gmt_offset),
                path = COALESCE(excluded.path, sessions.path),
                source = COALESCE(excluded.source, sessions.source)
            """,
            (
                session_key,
                year,
                _to_str(meeting.get("Name")),
                _to_str(circuit.get("ShortName")),
                _to_str(country.get("Name")),
                _to_str(session_info.get("Name")),
                _to_str(session_info.get("Type")),
                start_date,
                _to_str(session_info.get("GmtOffset")),
                path,
                source,
                utc_now_iso(),
            ),
        )
        self.conn.commit()

    def _queue(self, table: str, row: tuple[Any, ...]) -> None:
        self._buffers[table].append(row)
        self._pending_count += 1

    def ingest(
        self,
        session_key: str,
        topic: str,
        utc: str,
        payload: Any,
        *,
        source: str = "live",
    ) -> None:
        """Normalize a decoded F1 topic payload into SQLite rows."""
        if topic == "SessionInfo" and isinstance(payload, dict):
            self.upsert_session(session_key, payload, source=source)
        elif topic == "DriverList" and isinstance(payload, dict):
            self._ingest_driver_list(session_key, utc, payload)
        elif topic == "TimingData" and isinstance(payload, dict):
            self._ingest_timing_data(session_key, utc, payload)
        elif topic == "CarData.z" and isinstance(payload, dict):
            self._ingest_car_data(session_key, utc, payload)
        elif topic == "Position.z" and isinstance(payload, dict):
            self._ingest_position_data(session_key, utc, payload)
        elif topic == "WeatherData" and isinstance(payload, dict):
            self._ingest_weather(session_key, utc, payload)
        elif topic == "TrackStatus" and isinstance(payload, dict):
            self._ingest_track_status(session_key, utc, payload)
        elif topic == "LapCount" and isinstance(payload, dict):
            self._ingest_lap_count(session_key, utc, payload)
        elif topic == "RaceControlMessages" and isinstance(payload, dict):
            self._ingest_race_control(session_key, utc, payload)
        elif topic == "TimingAppData" and isinstance(payload, dict):
            self._ingest_timing_app_data(session_key, utc, payload)
        elif topic == "TeamRadio" and isinstance(payload, dict):
            self._ingest_team_radio(session_key, utc, payload)
        elif topic == "PitLaneTimeCollection" and isinstance(payload, dict):
            self._ingest_pit_lane(session_key, utc, payload)
        else:
            self._queue(
                "other_events",
                (session_key, utc, topic, json.dumps(payload, separators=(",", ":"), ensure_ascii=False)),
            )

        if self._pending_count >= self.batch_size or (time.monotonic() - self._last_flush) >= self.flush_interval_sec:
            self.flush()

    def _ingest_driver_list(self, session_key: str, utc: str, payload: dict[str, Any]) -> None:
        for num, info in payload.items():
            if num == "_kf" or not isinstance(info, dict):
                continue
            self._driver_upserts[(session_key, str(num))] = (
                session_key,
                str(num),
                _to_str(info.get("Tla")),
                _to_str(info.get("FullName")),
                _to_str(info.get("BroadcastName")),
                _to_str(info.get("TeamName")),
                _to_str(info.get("TeamColour")),
                _to_str(info.get("FirstName")),
                _to_str(info.get("LastName")),
                _to_str(info.get("CountryCode")),
                _to_str(info.get("HeadshotUrl")),
                utc,
            )
            self._pending_count += 1

    def _ingest_timing_data(self, session_key: str, utc: str, payload: dict[str, Any]) -> None:
        lines = payload.get("Lines")
        if not isinstance(lines, dict):
            return
        for num, line in lines.items():
            if num == "_kf" or not isinstance(line, dict):
                continue
            sectors = line.get("Sectors")
            speeds = line.get("Speeds") if isinstance(line.get("Speeds"), dict) else {}
            row = (
                session_key,
                utc,
                str(num),
                _to_str(line.get("Position")),
                _to_str(line.get("GapToLeader")),
                _extract_value(line.get("IntervalToPositionAhead")),
                _extract_value(line.get("LastLapTime")),
                _extract_value(line.get("BestLapTime")),
                _extract_sector_value(sectors, 0),
                _extract_sector_value(sectors, 1),
                _extract_sector_value(sectors, 2),
                _extract_value(speeds.get("I1")),
                _extract_value(speeds.get("I2")),
                _extract_value(speeds.get("FL")),
                _extract_value(speeds.get("ST")),
                _to_bool_int(line.get("InPit")),
                _to_bool_int(line.get("PitOut")),
                _to_bool_int(line.get("Retired")),
                _to_bool_int(line.get("Stopped")),
                _to_int(line.get("NumberOfLaps")),
                _to_int(line.get("NumberOfPitStops")),
            )
            self._queue("timing_updates", row)

    def _ingest_car_data(self, session_key: str, utc: str, payload: dict[str, Any]) -> None:
        entries = payload.get("Entries")
        if not isinstance(entries, list):
            return
        for entry in entries:
            if not isinstance(entry, dict):
                continue
            entry_utc = _to_str(entry.get("Utc")) or utc
            cars = entry.get("Cars")
            if not isinstance(cars, dict):
                continue
            for num, car in cars.items():
                if not isinstance(car, dict):
                    continue
                channels = car.get("Channels")
                if not isinstance(channels, dict):
                    continue
                self._queue(
                    "car_telemetry",
                    (
                        session_key,
                        entry_utc,
                        str(num),
                        _to_int(channels.get("0")),
                        _to_int(channels.get("2")),
                        _to_int(channels.get("3")),
                        _to_int(channels.get("4")),
                        _to_int(channels.get("5")),
                        _to_int(channels.get("45")),
                    ),
                )

    def _ingest_position_data(self, session_key: str, utc: str, payload: dict[str, Any]) -> None:
        positions = payload.get("Position")
        if not isinstance(positions, list):
            return
        for item in positions:
            if not isinstance(item, dict):
                continue
            item_utc = _to_str(item.get("Timestamp")) or utc
            entries = item.get("Entries")
            if not isinstance(entries, dict):
                continue
            for num, coords in entries.items():
                if not isinstance(coords, dict):
                    continue
                self._queue(
                    "car_positions",
                    (
                        session_key,
                        item_utc,
                        str(num),
                        _to_str(coords.get("Status")),
                        _to_float(coords.get("X")),
                        _to_float(coords.get("Y")),
                        _to_float(coords.get("Z")),
                    ),
                )

    def _ingest_weather(self, session_key: str, utc: str, payload: dict[str, Any]) -> None:
        self._queue(
            "weather",
            (
                session_key,
                utc,
                _to_float(payload.get("AirTemp")),
                _to_float(payload.get("TrackTemp")),
                _to_float(payload.get("Humidity")),
                _to_float(payload.get("Pressure")),
                _to_int(payload.get("Rainfall")),
                _to_float(payload.get("WindDirection")),
                _to_float(payload.get("WindSpeed")),
            ),
        )

    def _ingest_track_status(self, session_key: str, utc: str, payload: dict[str, Any]) -> None:
        self._queue(
            "track_status",
            (session_key, utc, _to_str(payload.get("Status")), _to_str(payload.get("Message"))),
        )

    def _ingest_lap_count(self, session_key: str, utc: str, payload: dict[str, Any]) -> None:
        self._queue(
            "lap_count",
            (session_key, utc, _to_int(payload.get("CurrentLap")), _to_int(payload.get("TotalLaps"))),
        )

    def _ingest_race_control(self, session_key: str, utc: str, payload: dict[str, Any]) -> None:
        messages = payload.get("Messages")
        for _, msg in _iter_indexed_items(messages):
            msg_utc = _to_str(msg.get("Utc")) or utc
            self._queue(
                "race_control",
                (
                    session_key,
                    msg_utc,
                    _to_str(msg.get("Category")),
                    _to_str(msg.get("Flag")),
                    _to_str(msg.get("Scope")),
                    _to_str(msg.get("Sector")),
                    _to_str(msg.get("RacingNumber")),
                    _to_int(msg.get("Lap")),
                    _to_str(msg.get("Message")),
                ),
            )

    def _ingest_timing_app_data(self, session_key: str, utc: str, payload: dict[str, Any]) -> None:
        lines = payload.get("Lines")
        if not isinstance(lines, dict):
            return
        for num, line in lines.items():
            if num == "_kf" or not isinstance(line, dict):
                continue
            stints = line.get("Stints")
            for idx, stint in _iter_indexed_items(stints):
                if not any(
                    k in stint
                    for k in ("Compound", "New", "TotalLaps", "StartLaps", "TyresNotChanged")
                ):
                    continue
                self._queue(
                    "tire_stints",
                    (
                        session_key,
                        utc,
                        str(num),
                        idx,
                        _to_str(stint.get("Compound")),
                        _to_bool_int(stint.get("New")),
                        _to_int(stint.get("TotalLaps")),
                        _to_int(stint.get("StartLaps")),
                        _to_bool_int(stint.get("TyresNotChanged")),
                    ),
                )

    def _ingest_team_radio(self, session_key: str, utc: str, payload: dict[str, Any]) -> None:
        captures = payload.get("Captures")
        for _, capture in _iter_indexed_items(captures):
            cap_utc = _to_str(capture.get("Utc")) or utc
            self._queue(
                "team_radio",
                (
                    session_key,
                    cap_utc,
                    _to_str(capture.get("RacingNumber")),
                    _to_str(capture.get("Path")),
                ),
            )

    def _ingest_pit_lane(self, session_key: str, utc: str, payload: dict[str, Any]) -> None:
        pit_times = payload.get("PitTimes")
        if not isinstance(pit_times, dict):
            return
        for num, entry in pit_times.items():
            if num == "_kf" or not isinstance(entry, dict):
                continue
            if entry.get("_deleted"):
                continue
            duration = _to_str(entry.get("Duration"))
            lap = _to_int(entry.get("Lap"))
            if duration is None and lap is None:
                continue
            self._queue("pit_lane_times", (session_key, utc, str(num), duration, lap))

    def flush(self) -> None:
        """Write all queued rows to SQLite inside a single transaction."""
        if not self._pending_count and not self._driver_upserts:
            self._last_flush = time.monotonic()
            return

        with self.conn:
            if self._driver_upserts:
                self.conn.executemany(
                    """
                    INSERT INTO drivers (
                        session_key, racing_number, tla, full_name, broadcast_name,
                        team_name, team_colour, first_name, last_name, country_code,
                        headshot_url, updated_utc
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT(session_key, racing_number) DO UPDATE SET
                        tla = COALESCE(excluded.tla, drivers.tla),
                        full_name = COALESCE(excluded.full_name, drivers.full_name),
                        broadcast_name = COALESCE(excluded.broadcast_name, drivers.broadcast_name),
                        team_name = COALESCE(excluded.team_name, drivers.team_name),
                        team_colour = COALESCE(excluded.team_colour, drivers.team_colour),
                        first_name = COALESCE(excluded.first_name, drivers.first_name),
                        last_name = COALESCE(excluded.last_name, drivers.last_name),
                        country_code = COALESCE(excluded.country_code, drivers.country_code),
                        headshot_url = COALESCE(excluded.headshot_url, drivers.headshot_url),
                        updated_utc = excluded.updated_utc
                    """,
                    list(self._driver_upserts.values()),
                )
                self._driver_upserts.clear()

            for table, rows in self._buffers.items():
                if rows:
                    self.conn.executemany(self._INSERT_SQL[table], rows)
                    rows.clear()

        self._pending_count = 0
        self._last_flush = time.monotonic()

    def get_stats(self) -> dict[str, Any]:
        """Return stored sessions and row counts across all tables."""
        self.flush()
        sessions = [
            dict(zip([col[0] for col in cur.description], row))
            for cur in [
                self.conn.execute(
                    """
                    SELECT session_key, year, meeting_name, circuit, session_name,
                           session_type, start_date, source
                    FROM sessions
                    ORDER BY start_date DESC, created_at DESC
                    """
                )
            ]
            for row in cur.fetchall()
        ]
        counts: dict[str, int] = {}
        for table in ALL_DATA_TABLES:
            row = self.conn.execute(f"SELECT COUNT(*) FROM {table}").fetchone()
            counts[table] = int(row[0]) if row else 0
        return {"sessions": sessions, "table_counts": counts}

    def close(self) -> None:
        self.flush()
        self.conn.close()


class EventPipeline:
    """Coordinates decoding, state tracking, JSONL archiving, and SQLite ingestion."""

    def __init__(
        self,
        store: SQLiteStore,
        archive: JsonlArchive,
        *,
        session_key: str | None = None,
        source: str = "live",
    ) -> None:
        self.store = store
        self.archive = archive
        self.state = StateTracker()
        self.session_key = session_key
        self.source = source
        self.event_count = 0

    def process(self, topic: str, raw_payload: Any, stream_ts: str = "") -> Any:
        """Decode, track, archive, and normalize a single F1 topic event."""
        decoded = decode_topic_payload(topic, raw_payload)
        self.state.update(topic, decoded)

        if topic == "SessionInfo" and isinstance(decoded, dict):
            resolved = derive_session_key(decoded, fallback=self.session_key)
            self.session_key = resolved

        active_key = self.session_key or derive_session_key(self.state.session_info)
        if self.session_key is None:
            self.session_key = active_key

        received_utc = utc_now_iso()
        effective_ts = stream_ts or received_utc
        session_slug = sanitize_slug(
            self.state.session_info.get("Path") or active_key
        )

        self.archive.write(
            session_slug=session_slug,
            received_utc=received_utc,
            stream_ts=effective_ts,
            topic=topic,
            data=decoded,
        )
        self.store.ingest(
            active_key,
            topic,
            effective_ts,
            decoded,
            source=self.source,
        )
        self.event_count += 1
        return decoded

    def flush(self) -> None:
        self.archive.flush()
        self.store.flush()

    def close(self) -> None:
        self.archive.close()
        self.store.close()
