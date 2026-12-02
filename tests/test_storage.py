"""End-to-end tests for dual JSONL + SQLite persistence."""

from __future__ import annotations

import base64
import json
import sqlite3
import zlib
from pathlib import Path

from f1_scraper.storage import EventPipeline, JsonlArchive, SQLiteStore


def _encode_raw_deflate(obj: object) -> str:
    raw = json.dumps(obj).encode("utf-8")
    comp = zlib.compressobj(level=6, wbits=-zlib.MAX_WBITS)
    compressed = comp.compress(raw) + comp.flush()
    return base64.b64encode(compressed).decode("ascii")


def test_event_pipeline_ingests_all_streams(tmp_path: Path) -> None:
    db_path = tmp_path / "f1.db"
    raw_dir = tmp_path / "raw"

    store = SQLiteStore(db_path, batch_size=2)
    archive = JsonlArchive(raw_dir, default_slug="test")
    pipeline = EventPipeline(store, archive, source="test")

    try:
        pipeline.process(
            "SessionInfo",
            {
                "Key": 9472,
                "Name": "Race",
                "Type": "Race",
                "StartDate": "2024-03-02T18:00:00",
                "GmtOffset": "03:00:00",
                "Path": "2024/2024-03-02_Bahrain_Grand_Prix/2024-03-02_Race/",
                "Meeting": {
                    "Name": "Bahrain Grand Prix",
                    "Circuit": {"ShortName": "Sakhir"},
                    "Country": {"Name": "Bahrain"},
                },
            },
            stream_ts="00:00:00.000",
        )

        pipeline.process(
            "DriverList",
            {
                "_kf": True,
                "1": {
                    "Tla": "VER",
                    "FullName": "Max VERSTAPPEN",
                    "BroadcastName": "M VERSTAPPEN",
                    "TeamName": "Red Bull Racing",
                    "TeamColour": "3671C6",
                    "FirstName": "Max",
                    "LastName": "Verstappen",
                    "CountryCode": "NED",
                },
            },
            stream_ts="00:00:01.000",
        )

        pipeline.process(
            "TimingData",
            {
                "Lines": {
                    "1": {
                        "Position": "1",
                        "GapToLeader": "",
                        "IntervalToPositionAhead": {"Value": ""},
                        "LastLapTime": {"Value": "1:32.608"},
                        "BestLapTime": {"Value": "1:32.608"},
                        "Sectors": {"0": {"Value": "28.9"}, "1": {"Value": "39.1"}, "2": {"Value": "24.6"}},
                        "Speeds": {"I1": {"Value": "245"}, "I2": {"Value": "265"}, "FL": {"Value": "298"}, "ST": {"Value": "319"}},
                        "InPit": False,
                        "PitOut": False,
                        "Retired": False,
                        "Stopped": False,
                        "NumberOfLaps": 10,
                        "NumberOfPitStops": 0,
                    }
                }
            },
            stream_ts="00:15:10.000",
        )

        car_payload = _encode_raw_deflate(
            {
                "Entries": [
                    {
                        "Utc": "2024-03-02T15:15:10.100Z",
                        "Cars": {"1": {"Channels": {"0": 11500, "2": 310, "3": 8, "4": 100, "5": 0, "45": 12}}},
                    }
                ]
            }
        )
        pipeline.process("CarData.z", car_payload, stream_ts="00:15:10.100")

        pos_payload = _encode_raw_deflate(
            {
                "Position": [
                    {
                        "Timestamp": "2024-03-02T15:15:10.200Z",
                        "Entries": {"1": {"Status": "OnTrack", "X": 120.5, "Y": -45.2, "Z": 10.0}},
                    }
                ]
            }
        )
        pipeline.process("Position.z", pos_payload, stream_ts="00:15:10.200")

        pipeline.process(
            "WeatherData",
            {
                "AirTemp": "18.5",
                "TrackTemp": "23.2",
                "Humidity": "48.0",
                "Pressure": "1016.2",
                "Rainfall": "0",
                "WindDirection": "140",
                "WindSpeed": "2.4",
            },
            stream_ts="00:15:11.000",
        )
        pipeline.process("TrackStatus", {"Status": "1", "Message": "AllClear"}, stream_ts="00:15:12.000")
        pipeline.process("LapCount", {"CurrentLap": 10, "TotalLaps": 57}, stream_ts="00:15:13.000")
        pipeline.process(
            "RaceControlMessages",
            {
                "Messages": {
                    "0": {
                        "Utc": "2024-03-02T15:15:14Z",
                        "Category": "Flag",
                        "Flag": "GREEN",
                        "Scope": "Track",
                        "Message": "GREEN LIGHT - PIT EXIT OPEN",
                    }
                }
            },
            stream_ts="00:15:14.000",
        )
        pipeline.process(
            "TimingAppData",
            {
                "Lines": {
                    "1": {
                        "Stints": {
                            "0": {"Compound": "SOFT", "New": "true", "TotalLaps": 10, "StartLaps": 0}
                        }
                    }
                }
            },
            stream_ts="00:15:15.000",
        )
        pipeline.process(
            "TeamRadio",
            {"Captures": [{"Utc": "2024-03-02T15:15:16Z", "RacingNumber": "1", "Path": "TeamRadio/MAXVER01.mp3"}]},
            stream_ts="00:15:16.000",
        )
        pipeline.process(
            "PitLaneTimeCollection",
            {"PitTimes": {"1": {"Duration": "23.4", "Lap": 11}, "44": {"_deleted": True}}},
            stream_ts="00:15:17.000",
        )
        pipeline.process("Heartbeat", {"Utc": "2024-03-02T15:15:18Z"}, stream_ts="00:15:18.000")

        stats = store.get_stats()
    finally:
        pipeline.close()

    assert len(stats["sessions"]) == 1
    assert stats["sessions"][0]["session_key"] == "9472"
    counts = stats["table_counts"]
    assert counts["sessions"] == 1
    assert counts["drivers"] == 1
    assert counts["timing_updates"] == 1
    assert counts["car_telemetry"] == 1
    assert counts["car_positions"] == 1
    assert counts["weather"] == 1
    assert counts["track_status"] == 1
    assert counts["lap_count"] == 1
    assert counts["race_control"] == 1
    assert counts["tire_stints"] == 1
    assert counts["team_radio"] == 1
    assert counts["pit_lane_times"] == 1
    assert counts["other_events"] == 1

    # Verify JSONL file written with all 13 events
    jsonl_files = list(raw_dir.glob("*.jsonl"))
    assert len(jsonl_files) == 1
    lines = jsonl_files[0].read_text(encoding="utf-8").splitlines()
    assert len(lines) == 13
    first_record = json.loads(lines[0])
    assert first_record["topic"] == "SessionInfo"

    # Verify normalized SQLite values
    conn = sqlite3.connect(db_path)
    try:
        speed, gear = conn.execute("SELECT speed, gear FROM car_telemetry WHERE racing_number='1'").fetchone()
        assert speed == 310
        assert gear == 8
        compound = conn.execute("SELECT compound FROM tire_stints WHERE racing_number='1'").fetchone()[0]
        assert compound == "SOFT"
    finally:
        conn.close()
