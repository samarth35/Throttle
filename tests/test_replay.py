"""Unit tests for f1_scraper.replay_client using mocked HTTP responses."""

from __future__ import annotations

import json
import sqlite3
from pathlib import Path

from f1_scraper.replay_client import list_sessions, replay_session
from f1_scraper.storage import EventPipeline, JsonlArchive, SQLiteStore


class _FakeResponse:
    def __init__(self, body: bytes, status: int = 200) -> None:
        self._body = body
        self.status = status

    async def __aenter__(self) -> _FakeResponse:
        return self

    async def __aexit__(self, *args: object) -> None:
        return None

    def raise_for_status(self) -> None:
        if self.status >= 400:
            raise RuntimeError(f"HTTP {self.status}")

    async def read(self) -> bytes:
        return self._body


class _FakeClientSession:
    def __init__(self, routes: dict[str, bytes]) -> None:
        self.routes = routes

    def get(self, url: str, **kwargs: object) -> _FakeResponse:
        if url not in self.routes:
            return _FakeResponse(b"", status=404)
        return _FakeResponse(self.routes[url], status=200)


async def test_list_sessions_filters_and_strips_bom() -> None:
    season_index = {
        "Year": 2024,
        "Meetings": [
            {
                "Name": "Bahrain Grand Prix",
                "Location": "Sakhir",
                "Circuit": {"ShortName": "Sakhir"},
                "Country": {"Name": "Bahrain"},
                "Sessions": [
                    {
                        "Name": "Race",
                        "Type": "Race",
                        "StartDate": "2024-03-02T18:00:00",
                        "Path": "2024/2024-03-02_Bahrain_Grand_Prix/2024-03-02_Race/",
                    }
                ],
            },
            {
                "Name": "Saudi Arabian Grand Prix",
                "Location": "Jeddah",
                "Sessions": [
                    {
                        "Name": "Race",
                        "Type": "Race",
                        "StartDate": "2024-03-09T20:00:00",
                        "Path": "2024/2024-03-09_Saudi_Arabian_Grand_Prix/2024-03-09_Race/",
                    }
                ],
            },
        ],
    }
    bom_payload = ("\ufeff" + json.dumps(season_index)).encode("utf-8")
    fake_http = _FakeClientSession({"https://livetiming.formula1.com/static/2024/Index.json": bom_payload})

    sessions = await list_sessions(2024, meeting_filter="bahrain", session=fake_http)  # type: ignore[arg-type]
    assert len(sessions) == 1
    assert sessions[0]["meeting_name"] == "Bahrain Grand Prix"
    assert sessions[0]["path"] == "2024/2024-03-02_Bahrain_Grand_Prix/2024-03-02_Race/"


async def test_replay_session_merges_chronologically(tmp_path: Path) -> None:
    base = "https://livetiming.formula1.com/static/2024/2024-03-02_Bahrain_Grand_Prix/2024-03-02_Race"
    session_index = {
        "Feeds": {
            "SessionInfo": {"KeyFramePath": "SessionInfo.json"},
            "LapCount": {"StreamPath": "LapCount.jsonStream"},
            "TrackStatus": {"StreamPath": "TrackStatus.jsonStream"},
        }
    }
    session_info = {
        "Key": 9472,
        "Name": "Race",
        "Type": "Race",
        "StartDate": "2024-03-02T18:00:00",
        "Path": "2024/2024-03-02_Bahrain_Grand_Prix/2024-03-02_Race/",
        "Meeting": {"Name": "Bahrain Grand Prix"},
    }
    lap_stream = (
        '\ufeff00:05:00.000{"CurrentLap":1,"TotalLaps":57}\n'
        '00:10:00.000{"CurrentLap":2,"TotalLaps":57}\n'
    )
    track_stream = '00:07:30.000{"Status":"2","Message":"Yellow"}\n'

    fake_http = _FakeClientSession(
        {
            f"{base}/Index.json": ("\ufeff" + json.dumps(session_index)).encode("utf-8"),
            f"{base}/SessionInfo.json": json.dumps(session_info).encode("utf-8"),
            f"{base}/LapCount.jsonStream": lap_stream.encode("utf-8"),
            f"{base}/TrackStatus.jsonStream": track_stream.encode("utf-8"),
        }
    )

    db_path = tmp_path / "replay.db"
    raw_dir = tmp_path / "raw"
    pipeline = EventPipeline(SQLiteStore(db_path), JsonlArchive(raw_dir), source="replay")
    try:
        summary = await replay_session(
            "2024/2024-03-02_Bahrain_Grand_Prix/2024-03-02_Race",
            pipeline,
            topics=["SessionInfo", "LapCount", "TrackStatus"],
            session=fake_http,  # type: ignore[arg-type]
        )
    finally:
        pipeline.close()

    assert summary["session_key"] == "9472"
    assert summary["events"] == 4

    jsonl_files = list(raw_dir.glob("*.jsonl"))
    assert len(jsonl_files) == 1
    records = [json.loads(line) for line in jsonl_files[0].read_text(encoding="utf-8").splitlines()]
    assert [r["stream_ts"] for r in records] == [
        "00:00:00.000",
        "00:05:00.000",
        "00:07:30.000",
        "00:10:00.000",
    ]

    conn = sqlite3.connect(db_path)
    try:
        laps = conn.execute("SELECT current_lap FROM lap_count ORDER BY utc").fetchall()
        assert [row[0] for row in laps] == [1, 2]
    finally:
        conn.close()
