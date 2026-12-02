"""Configuration constants and runtime settings for f1-live-scraper."""

from __future__ import annotations

from dataclasses import dataclass, field
from pathlib import Path

SIGNALR_BASE_URL = "https://livetiming.formula1.com/signalrcore"
SIGNALR_WS_URL = "wss://livetiming.formula1.com/signalrcore"
SIGNALR_RECORD_SEPARATOR = "\x1e"
STATIC_BASE_URL = "https://livetiming.formula1.com/static"
SIGNALR_HUB = "Streaming"

DEFAULT_HEADERS: dict[str, str] = {
    "User-Agent": "BestHTTP",
    "Accept-Encoding": "gzip,identity",
}

ALL_TOPICS: tuple[str, ...] = (
    "Heartbeat",
    "CarData.z",
    "Position.z",
    "ExtrapolatedClock",
    "TopThree",
    "TimingStats",
    "TimingAppData",
    "WeatherData",
    "TrackStatus",
    "DriverList",
    "RaceControlMessages",
    "SessionInfo",
    "SessionData",
    "LapCount",
    "TimingData",
    "TeamRadio",
    "PitLaneTimeCollection",
    "ChampionshipPrediction",
    "SessionStatus",
    "TlaRcm",
    "CurrentTyres",
    "TyreStintSeries",
    "DriverRaceInfo",
    "PitStop",
    "PitStopSeries",
)

TELEMETRY_TOPICS: frozenset[str] = frozenset({"CarData.z", "Position.z"})


@dataclass(slots=True)
class ScraperConfig:
    """Runtime configuration for live scraping and session replay."""

    db_path: Path = field(default_factory=lambda: Path("data/f1_timing.db"))
    raw_dir: Path = field(default_factory=lambda: Path("data/raw"))
    topics: tuple[str, ...] = ALL_TOPICS
    batch_size: int = 500
    flush_interval_sec: float = 1.0
    reconnect_base_delay: float = 2.0
    reconnect_max_delay: float = 30.0
