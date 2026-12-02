"""Unit tests for f1_scraper.decoder."""

from __future__ import annotations

import base64
import json
import zlib

import pytest

from f1_scraper.decoder import (
    StateTracker,
    decode_topic_payload,
    decode_z_payload,
    deep_merge,
    parse_json_stream_line,
)


def _encode_raw_deflate(obj: object) -> str:
    raw = json.dumps(obj).encode("utf-8")
    comp = zlib.compressobj(level=6, wbits=-zlib.MAX_WBITS)
    compressed = comp.compress(raw) + comp.flush()
    return base64.b64encode(compressed).decode("ascii")


def test_decode_z_payload_roundtrip() -> None:
    sample = {"Entries": [{"Utc": "2024-03-02T15:00:00Z", "Cars": {"1": {"Channels": {"2": 312}}}}]}
    encoded = _encode_raw_deflate(sample)

    assert decode_z_payload(encoded) == sample
    assert decode_topic_payload("CarData.z", encoded) == sample
    assert decode_topic_payload("WeatherData", {"AirTemp": "24.1"}) == {"AirTemp": "24.1"}


def test_deep_merge_nested_dicts_and_indexed_lists() -> None:
    base = {
        "Lines": {
            "1": {
                "Position": "1",
                "Sectors": [{"Value": "28.1"}, {"Value": ""}],
                "Stints": [{"Compound": "SOFT", "TotalLaps": 1}],
            }
        }
    }
    patch = {
        "_kf": True,
        "Lines": {
            "1": {
                "Sectors": {"1": {"Value": "39.4"}},
                "Stints": {"0": {"TotalLaps": 2}, "1": {"Compound": "MEDIUM", "TotalLaps": 1}},
            }
        },
    }

    merged = deep_merge(base, patch)
    assert "_kf" not in merged
    assert merged["Lines"]["1"]["Position"] == "1"
    assert merged["Lines"]["1"]["Sectors"] == [{"Value": "28.1"}, {"Value": "39.4"}]
    assert merged["Lines"]["1"]["Stints"] == [
        {"Compound": "SOFT", "TotalLaps": 2},
        {"Compound": "MEDIUM", "TotalLaps": 1},
    ]


def test_parse_json_stream_line_handles_bom_and_blank() -> None:
    assert parse_json_stream_line("   \n") is None
    assert parse_json_stream_line("\ufeff   ") is None

    ts, payload = parse_json_stream_line('\ufeff00:01:23.456{"CurrentLap":12,"TotalLaps":57}')
    assert ts == "00:01:23.456"
    assert payload == {"CurrentLap": 12, "TotalLaps": 57}

    with pytest.raises(ValueError):
        parse_json_stream_line("short")


def test_state_tracker_updates_and_properties() -> None:
    tracker = StateTracker()
    tracker.update("SessionInfo", {"Key": 9472, "Name": "Race"})
    tracker.update("LapCount", {"CurrentLap": 5, "TotalLaps": 57})
    tracker.update("LapCount", {"CurrentLap": 6})
    tracker.update("TrackStatus", {"Status": "1", "Message": "AllClear"})

    assert tracker.session_info["Name"] == "Race"
    assert tracker.current_lap == 6
    assert tracker.track_status_message == "AllClear"
