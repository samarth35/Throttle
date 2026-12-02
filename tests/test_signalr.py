"""Unit tests for SignalR Core framing in f1_scraper.signalr_client."""

from __future__ import annotations

import json
from pathlib import Path

from f1_scraper.config import SIGNALR_RECORD_SEPARATOR
from f1_scraper.signalr_client import F1SignalRClient
from f1_scraper.storage import EventPipeline, JsonlArchive, SQLiteStore


def _make_pipeline(tmp_path: Path) -> EventPipeline:
    store = SQLiteStore(tmp_path / "signalr.db", batch_size=1)
    archive = JsonlArchive(tmp_path / "raw", default_slug="live")
    return EventPipeline(store, archive, source="live")


def test_signalr_core_completion_snapshot(tmp_path: Path) -> None:
    pipeline = _make_pipeline(tmp_path)
    client = F1SignalRClient()
    frame = (
        json.dumps(
            {
                "type": 3,
                "invocationId": "1",
                "result": {
                    "SessionInfo": {"Key": 1300, "Name": "Race", "Meeting": {"Name": "Las Vegas Grand Prix"}},
                    "TrackStatus": {"Status": "1", "Message": "AllClear"},
                },
            }
        )
        + SIGNALR_RECORD_SEPARATOR
    )
    try:
        keep_going = client._handle_text_frame(frame, pipeline)
        stats = pipeline.store.get_stats()
    finally:
        pipeline.close()

    assert keep_going is True
    assert pipeline.event_count == 2
    assert stats["sessions"][0]["session_key"] == "1300"
    assert stats["table_counts"]["track_status"] == 1


def test_signalr_core_feed_invocation_and_ping(tmp_path: Path) -> None:
    pipeline = _make_pipeline(tmp_path)
    client = F1SignalRClient()
    payload = (
        json.dumps({"type": 6})
        + SIGNALR_RECORD_SEPARATOR
        + json.dumps(
            {
                "type": 1,
                "target": "feed",
                "arguments": ["LapCount", {"CurrentLap": 42, "TotalLaps": 50}, "2026-11-22T04:15:00Z"],
            }
        )
        + SIGNALR_RECORD_SEPARATOR
    )
    try:
        keep_going = client._handle_text_frame(payload, pipeline)
        stats = pipeline.store.get_stats()
    finally:
        pipeline.close()

    assert keep_going is True
    assert pipeline.event_count == 1
    assert pipeline.state.current_lap == 42
    assert stats["table_counts"]["lap_count"] == 1


def test_signalr_core_close_frame_stops_loop(tmp_path: Path) -> None:
    pipeline = _make_pipeline(tmp_path)
    client = F1SignalRClient()
    close_frame = json.dumps({"type": 7, "error": "Server shutting down"}) + SIGNALR_RECORD_SEPARATOR
    try:
        keep_going = client._handle_text_frame(close_frame, pipeline)
    finally:
        pipeline.close()

    assert keep_going is False
