"""Tests for APEX / DATA v2 FastAPI backend, WebSocket stream, simulator, and SignalR adapter."""

from __future__ import annotations

import base64
import json
import zlib
from pathlib import Path

from fastapi.testclient import TestClient

from apex_api.live_hub import LivePipelineAdapter
from apex_api.main import create_app


def _encode_z(payload: dict) -> str:
    raw = json.dumps(payload).encode("utf-8")
    comp = zlib.compressobj(level=6, wbits=-zlib.MAX_WBITS)
    return base64.b64encode(comp.compress(raw) + comp.flush()).decode("ascii")


def test_live_pipeline_adapter_normalizes_signalr_streams(tmp_path: Path) -> None:
    adapter = LivePipelineAdapter(db_path=tmp_path / "t.db", raw_dir=tmp_path / "raw")

    adapter.process(
        "SessionInfo",
        {
            "Key": 9999,
            "Name": "Race",
            "Type": "Race",
            "Path": "2026/2026-07-05_British_Grand_Prix/2026-07-05_Race/",
            "Meeting": {"Name": "British Grand Prix", "Circuit": {"ShortName": "Silverstone"}, "Country": {"Name": "UK"}},
        },
    )
    adapter.process(
        "DriverList",
        {
            "1": {"Tla": "NOR", "FullName": "Lando NORRIS", "TeamName": "McLaren", "TeamColour": "FF8000"},
            "44": {"Tla": "HAM", "FullName": "Lewis HAMILTON", "TeamName": "Ferrari", "TeamColour": "E8002D"},
        },
    )
    adapter.process(
        "TimingData",
        {
            "Lines": {
                "1": {
                    "Position": "1",
                    "GapToLeader": "",
                    "LastLapTime": {"Value": "1:28.111"},
                    "BestLapTime": {"Value": "1:27.900", "OverallFastest": True},
                    "Sectors": [{"Value": "28.100", "OverallFastest": True, "Segments": [{"Status": 2051}]}, {"Value": "35.200"}, {"Value": "24.811"}],
                    "Speeds": {"ST": {"Value": "324"}},
                    "NumberOfLaps": 12,
                },
                "44": {
                    "Position": "2",
                    "GapToLeader": "+1.245",
                    "IntervalToPositionAhead": {"Value": "+1.245"},
                    "LastLapTime": {"Value": "1:28.500"},
                    "NumberOfLaps": 12,
                },
            }
        },
    )
    adapter.process(
        "TimingAppData",
        {"Lines": {"1": {"Stints": {"0": {"Compound": "MEDIUM", "New": "true", "TotalLaps": 12}}}}},
    )
    adapter.process(
        "CarData.z",
        _encode_z({"Entries": [{"Utc": "2026-07-05T14:15:00Z", "Cars": {"1": {"Channels": {"0": 11500, "2": 318, "3": 8, "4": 100, "5": 0, "45": 12}}}}]}),
    )
    adapter.process(
        "Position.z",
        _encode_z({"Position": [{"Timestamp": "2026-07-05T14:15:00Z", "Entries": {"1": {"Status": "OnTrack", "X": 1234.0, "Y": -456.0, "Z": 10.0}}}]}),
    )
    adapter.process("WeatherData", {"AirTemp": "21.5", "TrackTemp": "33.0", "Humidity": "50.0", "Rainfall": "0"})
    adapter.process("TrackStatus", {"Status": "1", "Message": "AllClear"})
    adapter.process("RaceControlMessages", {"Messages": {"0": {"Category": "Drs", "Flag": "ENABLED", "Message": "DRS ENABLED"}}})

    assert adapter.has_active_data()
    snap = adapter.build_snapshot(["1"])
    assert snap["source"] == "signalr"
    assert snap["session"]["session_key"] == "9999"
    assert snap["leaderboard"][0]["tla"] == "NOR"
    assert snap["leaderboard"][0]["compound"] == "MEDIUM"
    assert snap["leaderboard"][0]["speed"] == 318
    assert snap["telemetry"]["1"][0]["drs"] == 12
    assert snap["positions"][0]["x"] == 1234.0
    assert snap["drs_enabled"] is True


def test_api_endpoints_and_websocket_simulator(tmp_path: Path) -> None:
    app = create_app(db_path=tmp_path / "apex.db", raw_dir=tmp_path / "raw", enable_signalr=False)
    with TestClient(app) as client:
        # Health
        r = client.get("/health")
        assert r.status_code == 200
        assert r.json()["status"] == "ok"
        assert r.json()["brand"] == "THROTTLE"

        # Abu Dhabi GP Command Dossier
        r = client.get("/api/v1/weekend/abu-dhabi")
        assert r.status_code == 200
        abudhabi = r.json()
        assert abudhabi["circuit_id"] == "yas_marina"
        assert len(abudhabi["sessions"]) == 5
        assert len(abudhabi["points"]) > 10
        assert abudhabi["dossier"]["laps"] == 58

        # Default live snapshot uses yas_marina + includes media URLs
        r = client.get("/api/v1/live/snapshot")
        assert r.status_code == 200
        default_snap = r.json()
        assert default_snap["circuit_id"] == "yas_marina"
        assert default_snap["leaderboard"][0]["headshot_url"]
        assert default_snap["leaderboard"][0]["team_logo"]

        # Circuits
        r = client.get("/api/v1/circuits")
        assert r.status_code == 200
        circuits_body = r.json()
        assert circuits_body["count"] >= 22
        assert "silverstone" in circuits_body["circuits"]

        # Switch live mode to simulator on Monza
        r = client.post("/api/v1/live/mode", json={"mode": "simulator", "circuit_id": "monza"})
        assert r.status_code == 200
        snap = r.json()
        assert snap["source"] == "simulator"
        assert snap["circuit_id"] == "monza"
        assert len(snap["leaderboard"]) == 22
        assert len(snap["positions"]) == 22
        assert len(snap["telemetry"]) == 2

        # WebSocket initial snapshot + live tick
        with client.websocket_connect("/ws/live") as ws:
            msg1 = ws.receive_json()
            assert msg1["type"] == "snapshot"
            assert msg1["data"]["circuit_id"] == "monza"

            ws.send_json({"action": "select_telemetry", "drivers": ["1", "44"]})
            msg2 = ws.receive_json()
            assert "1" in msg2["data"]["telemetry"]
            assert "44" in msg2["data"]["telemetry"]

            tick = ws.receive_json()
            assert tick["type"] in ("tick", "snapshot")
            assert len(tick["data"]["positions"]) == 22

        # Calendar 2026 (works even without upstream via fallback)
        r = client.get("/api/v1/calendar?year=2026")
        assert r.status_code == 200
        cal = r.json()
        assert cal["total_rounds"] >= 22

        # Standings 2026 & Drivers & Predictor
        st_res = client.get("/api/v1/standings?year=2026")
        assert st_res.status_code == 200
        assert st_res.json()["drivers"][0]["headshot_url"]
        assert st_res.json()["constructors"][0]["team_logo"]
        drv_res = client.get("/api/v1/drivers?year=2026")
        assert drv_res.status_code == 200
        assert len(drv_res.json()["drivers"]) == 22
        assert drv_res.json()["drivers"][0]["headshot_url"]
        assert drv_res.json()["drivers"][0]["team_logo"]

        pred_res = client.get("/api/v1/predictor/status")
        assert pred_res.status_code == 200
        assert len(pred_res.json()["planned_models"]) == 3

        # Preference Sync round-trip & missing code 404
        sync_payload = {"accentColor": "#22D3EE", "lowLagMode": True, "bgTheme": "custom"}
        sync_post = client.post("/api/v1/preferences/sync", json={"preferences": sync_payload})
        assert sync_post.status_code == 200
        sync_code = sync_post.json()["code"]
        assert len(sync_code) == 6
        assert sync_post.json()["expires_in_seconds"] == 86400

        sync_get = client.get(f"/api/v1/preferences/sync/{sync_code.lower()}")
        assert sync_get.status_code == 200
        assert sync_get.json()["code"] == sync_code
        assert sync_get.json()["preferences"] == sync_payload

        sync_miss = client.get("/api/v1/preferences/sync/ZZZZZZ")
        assert sync_miss.status_code == 404


def test_app_version_env_override(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setenv("ANDROID_LATEST_VERSION_CODE", "10203")
    monkeypatch.setenv("ANDROID_LATEST_VERSION_NAME", "1.2.3")
    monkeypatch.setenv("ANDROID_APK_URL", "https://example.com/throttle-1.2.3.apk")
    monkeypatch.setenv("ANDROID_APK_SHA256", "a" * 64)
    monkeypatch.setenv("ANDROID_RELEASE_NOTES", "In-app update test build")
    monkeypatch.setenv("ANDROID_MANDATORY", "true")

    app = create_app(db_path=tmp_path / "apex_ver.db", raw_dir=tmp_path / "raw_ver", enable_signalr=False)
    with TestClient(app) as client:
        r = client.get("/api/v1/app/version")
        assert r.status_code == 200
        body = r.json()
        assert body["version_code"] == 10203
        assert body["version_name"] == "1.2.3"
        assert body["apk_url"] == "https://example.com/throttle-1.2.3.apk"
        assert body["sha256"] == "a" * 64
        assert body["release_notes"] == "In-app update test build"
        assert body["mandatory"] is True
        assert body["source"] == "env"
