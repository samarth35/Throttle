"""APEX / DATA v2 — Lean FastAPI application & SPA static host."""

from __future__ import annotations

import logging
import os
import re
import secrets
from contextlib import asynccontextmanager
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any

import aiohttp
import uvicorn
from fastapi import FastAPI, HTTPException, Query, WebSocket, WebSocketDisconnect
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel

from apex_api.cache import TTLCache
from apex_api.historical import DEFAULT_SEASON, HistoricalService
from apex_api.live_hub import LiveTimingHub
from apex_api.simulator import load_circuits_data
from f1_scraper.storage import SQLiteStore

logger = logging.getLogger(__name__)

_PROJECT_ROOT = Path(__file__).resolve().parents[2]
_FRONTEND_DIST = _PROJECT_ROOT / "frontend" / "dist"


class LiveModeRequest(BaseModel):
    mode: str | None = None
    circuit_id: str | None = None
    session_key: str | None = None
    recording: bool | None = None


class RadioTranscribeRequest(BaseModel):
    audio_url: str
    racing_number: str | None = None
    tla: str | None = None


class PreferenceSyncRequest(BaseModel):
    preferences: dict[str, Any]


_DEFAULT_GITHUB_REPO = "samarth35/Apex-dataF1"
_PREF_SYNC_TTL_SEC = 86400
_VERSION_CACHE_TTL_SEC = 300


def _parse_version_code(tag_name: str, body: str) -> tuple[int, str]:
    """Extract (version_code, version_name) from GitHub release tag/body."""
    cleaned_tag = re.sub(r"^(android-)?v", "", tag_name.strip(), flags=re.IGNORECASE)
    version_name = cleaned_tag or "1.0.0"

    body_match = re.search(r"versionCode\s*:\s*(\d+)", body or "", flags=re.IGNORECASE)
    if body_match:
        return int(body_match.group(1)), version_name

    sem_match = re.match(r"^(\d+)(?:\.(\d+))?(?:\.(\d+))?", version_name)
    if sem_match:
        major = int(sem_match.group(1))
        minor = int(sem_match.group(2) or 0)
        patch = int(sem_match.group(3) or 0)
        return max(1, major * 10000 + minor * 100 + patch), version_name
    return 1, version_name


def create_app(
    *,
    db_path: Path | None = None,
    raw_dir: Path | None = None,
    enable_signalr: bool | None = None,
    serverless: bool | None = None,
) -> FastAPI:
    """Create and configure the APEX / DATA v2 FastAPI application."""
    resolved_db = db_path or Path(os.environ.get("APEX_DB_PATH", "data/f1_timing.db"))
    resolved_raw = raw_dir or Path(os.environ.get("APEX_RAW_DIR", "data/raw"))
    signalr_enabled = (
        enable_signalr
        if enable_signalr is not None
        else os.environ.get("APEX_DISABLE_SIGNALR", "0") != "1"
    )
    is_serverless = (
        serverless
        if serverless is not None
        else os.environ.get("APEX_SERVERLESS", "0") == "1"
    )

    cache = TTLCache()
    hub = LiveTimingHub(
        db_path=resolved_db,
        raw_dir=resolved_raw,
        enable_signalr=signalr_enabled,
        serverless=is_serverless,
    )
    circuits_data = load_circuits_data()

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        connector = aiohttp.TCPConnector(limit=24, ttl_dns_cache=300)
        http = aiohttp.ClientSession(connector=connector)
        app.state.http = http
        app.state.historical = HistoricalService(http, cache=cache)
        app.state.hub = hub
        await hub.start(http)
        try:
            yield
        finally:
            await hub.stop()
            await http.close()

    app = FastAPI(
        title="THROTTLE",
        description="Liquid Glass Formula 1 Pit-Wall Live Timing, Telemetry, Strategy & Abu Dhabi GP Command API.",
        version="3.0.0",
        lifespan=lifespan,
    )

    app.add_middleware(
        CORSMiddleware,
        allow_origins=["*"],
        allow_credentials=True,
        allow_methods=["*"],
        allow_headers=["*"],
    )

    @app.get("/health")
    async def health() -> dict[str, Any]:
        return {
            "status": "ok",
            "brand": "THROTTLE",
            "version": "3.0.0",
            "live_mode": hub.mode,
            "active_source": hub.active_source,
            "signalr_events": hub.adapter.event_count,
            "recording": hub.adapter.recording,
        }

    @app.get("/api/v1/weekend/abu-dhabi")
    async def abu_dhabi_weekend() -> dict[str, Any]:
        """2026 Abu Dhabi Grand Prix (Yas Marina, Dec 4-6, 2026) command center dossier."""
        yas = circuits_data.get("yas_marina", {})
        raw_sessions = [
            ("FP1", "Free Practice 1", "2026-12-04T09:30:00Z", 60, False),
            ("FP2", "Free Practice 2 (Twilight)", "2026-12-04T13:00:00Z", 60, True),
            ("FP3", "Free Practice 3", "2026-12-05T10:30:00Z", 60, False),
            ("Q", "Qualifying (Floodlit)", "2026-12-05T14:00:00Z", 60, True),
            ("RACE", "Abu Dhabi Grand Prix (58 Laps)", "2026-12-06T13:00:00Z", 120, True),
        ]
        now = datetime.now(timezone.utc)
        gst_tz = timezone(timedelta(hours=4))
        ist_tz = timezone(timedelta(hours=5, minutes=30))
        sessions = []
        next_session = None

        for code, name, utc_iso, dur_min, twilight in raw_sessions:
            start_dt = datetime.fromisoformat(utc_iso.replace("Z", "+00:00"))
            end_dt = start_dt + timedelta(minutes=dur_min)
            if now > end_dt:
                status = "completed"
            elif start_dt <= now <= end_dt:
                status = "live"
            else:
                status = "upcoming"
            item = {
                "code": code,
                "name": name,
                "utc": utc_iso,
                "gst_label": start_dt.astimezone(gst_tz).strftime("%a %d %b • %H:%M GST"),
                "ist_label": start_dt.astimezone(ist_tz).strftime("%a %d %b • %H:%M IST"),
                "duration_minutes": dur_min,
                "twilight": twilight,
                "status": status,
            }
            sessions.append(item)
            if next_session is None and status in ("live", "upcoming"):
                next_session = item

        captured_sessions = 0
        if resolved_db.exists():
            store = SQLiteStore(resolved_db)
            try:
                captured_sessions = len(store.get_stats()["sessions"])
            finally:
                store.close()

        return {
            "round": 22,
            "season": 2026,
            "event_name": "Etihad Airways Abu Dhabi Grand Prix",
            "subtitle": "Season Finale • Yas Island",
            "dates": "04 – 06 December 2026",
            "circuit_id": "yas_marina",
            "circuit_name": yas.get("name", "Yas Marina Circuit"),
            "location": "Abu Dhabi, United Arab Emirates",
            "points": yas.get("points", []),
            "dossier": {
                "length_km": 5.281,
                "laps": 58,
                "race_distance_km": 306.183,
                "turns": 16,
                "drs_zones": 2,
                "pit_loss_sec": 21.5,
                "compounds": ["C3", "C4", "C5"],
                "lap_record": "1:25.637 — K. Magnussen (2024)",
                "twilight_note": "Starts at sunset (17:00 GST) and finishes under floodlights — track surface cools ~8–10°C across the stint.",
            },
            "sessions": sessions,
            "next_session": next_session or sessions[-1],
            "readiness": {
                "signalr_ready": signalr_enabled or is_serverless,
                "active_source": hub.active_source,
                "live_mode": hub.mode,
                "recording": hub.adapter.recording,
                "signalr_events": hub.adapter.event_count,
                "captured_sessions": captured_sessions,
            },
        }

    @app.get("/api/v1/live/snapshot")
    async def live_snapshot(
        drivers: str | None = Query(None, description="Comma-separated racing numbers for telemetry"),
    ) -> dict[str, Any]:
        selected = [d.strip() for d in drivers.split(",") if d.strip()] if drivers else None
        return await hub.get_snapshot(selected)

    @app.post("/api/v1/live/mode")
    async def set_live_mode(req: LiveModeRequest) -> dict[str, Any]:
        return await hub.set_mode(
            mode=req.mode,
            circuit_id=req.circuit_id,
            session_key=req.session_key,
            recording=req.recording,
        )

    @app.post("/api/v1/radio/transcribe")
    async def transcribe_team_radio(req: RadioTranscribeRequest) -> dict[str, Any]:
        """Transcribe a team radio clip via OpenAI Whisper when configured, else guide browser captioning."""
        api_key = os.environ.get("OPENAI_API_KEY", "").strip()
        if not api_key:
            return {
                "status": "client_fallback",
                "transcript": None,
                "note": "No server OPENAI_API_KEY configured — use Live Browser Caption while playing or add a pit-wall note.",
            }
        if not req.audio_url.startswith("https://livetiming.formula1.com/"):
            return {
                "status": "client_fallback",
                "transcript": None,
                "note": "Unsupported audio origin for server transcription — use Live Browser Caption instead.",
            }
        try:
            async with app.state.http.get(
                req.audio_url,
                timeout=aiohttp.ClientTimeout(total=12),
            ) as audio_resp:
                if audio_resp.status != 200:
                    return {
                        "status": "client_fallback",
                        "transcript": None,
                        "note": f"Audio fetch returned HTTP {audio_resp.status} — play clip with Live Browser Caption.",
                    }
                audio_bytes = await audio_resp.read()

            form = aiohttp.FormData()
            form.add_field("file", audio_bytes, filename="radio.mp3", content_type="audio/mpeg")
            form.add_field("model", "whisper-1")
            form.add_field("language", "en")
            form.add_field(
                "prompt",
                f"Formula 1 pit-wall team radio for {req.tla or 'driver'} car {req.racing_number or ''}.",
            )
            async with app.state.http.post(
                "https://api.openai.com/v1/audio/transcriptions",
                headers={"Authorization": f"Bearer {api_key}"},
                data=form,
                timeout=aiohttp.ClientTimeout(total=20),
            ) as tr_resp:
                if tr_resp.status != 200:
                    return {
                        "status": "client_fallback",
                        "transcript": None,
                        "note": "Whisper API unavailable — use Live Browser Caption while playing the clip.",
                    }
                payload = await tr_resp.json()
                return {
                    "status": "ok",
                    "transcript": str(payload.get("text") or "").strip(),
                    "provider": "whisper",
                }
        except Exception:
            return {
                "status": "client_fallback",
                "transcript": None,
                "note": "Transcription timed out — play clip with Live Browser Caption or add a manual note.",
            }

    @app.get("/api/v1/live/recorded-sessions")
    async def recorded_sessions() -> dict[str, Any]:
        if not resolved_db.exists():
            return {"db_path": str(resolved_db), "sessions": [], "table_counts": {}}
        store = SQLiteStore(resolved_db)
        try:
            stats = store.get_stats()
        finally:
            store.close()
        return {"db_path": str(resolved_db), **stats}

    @app.websocket("/ws/live")
    async def ws_live(websocket: WebSocket) -> None:
        await hub.register_ws(websocket)
        try:
            while True:
                raw = await websocket.receive_text()
                await hub.handle_ws_message(websocket, raw)
        except WebSocketDisconnect:
            hub.unregister_ws(websocket)
        except Exception:
            hub.unregister_ws(websocket)

    @app.get("/api/v1/calendar")
    async def get_calendar(year: int = Query(DEFAULT_SEASON, ge=1950, le=2030)) -> dict[str, Any]:
        return await app.state.historical.get_calendar(year)

    @app.get("/api/v1/calendar/{year}/{round_num}/results")
    async def get_round_results(year: int, round_num: int) -> dict[str, Any]:
        return await app.state.historical.get_round_results(year, round_num)

    @app.get("/api/v1/standings")
    async def get_standings(year: int = Query(DEFAULT_SEASON, ge=1950, le=2030)) -> dict[str, Any]:
        return await app.state.historical.get_standings(year)

    @app.get("/api/v1/drivers")
    async def get_drivers(year: int = Query(DEFAULT_SEASON, ge=1950, le=2030)) -> dict[str, Any]:
        return await app.state.historical.get_drivers(year)

    @app.get("/api/v1/drivers/{driver_id}")
    async def get_driver_profile(driver_id: str) -> dict[str, Any]:
        profile = await app.state.historical.get_driver_profile(driver_id)
        if profile is None:
            raise HTTPException(status_code=404, detail=f"Driver '{driver_id}' not found")
        return profile

    @app.get("/api/v1/circuits")
    async def get_circuits() -> dict[str, Any]:
        return {"count": len(circuits_data), "circuits": circuits_data}

    @app.post("/api/v1/preferences/sync")
    async def create_preference_sync(req: PreferenceSyncRequest) -> dict[str, Any]:
        """Store UI appearance preferences under a short-lived 6-char sync code."""
        code = secrets.token_hex(3).upper()
        cache.set(f"pref_sync:{code}", req.preferences, ttl=_PREF_SYNC_TTL_SEC)
        return {"code": code, "expires_in_seconds": _PREF_SYNC_TTL_SEC}

    @app.get("/api/v1/preferences/sync/{code}")
    async def get_preference_sync(code: str) -> dict[str, Any]:
        """Retrieve stored UI appearance preferences by 6-char sync code."""
        normalized = code.strip().upper()
        prefs = cache.get(f"pref_sync:{normalized}")
        if prefs is None:
            raise HTTPException(status_code=404, detail="Sync code not found or expired")
        return {"code": normalized, "preferences": prefs}

    @app.get("/api/v1/app/version")
    async def android_app_version() -> dict[str, Any]:
        """Return latest Android APK release manifest for in-app self-updates."""
        env_url = os.environ.get("ANDROID_APK_URL", "").strip()
        env_code = os.environ.get("ANDROID_LATEST_VERSION_CODE", "").strip()
        env_name = os.environ.get("ANDROID_LATEST_VERSION_NAME", "").strip()
        if env_url or env_code or env_name:
            try:
                parsed_code = int(env_code) if env_code else 1
            except ValueError:
                parsed_code = 1
            return {
                "version_code": parsed_code,
                "version_name": env_name or "1.0.0",
                "apk_url": env_url or None,
                "sha256": os.environ.get("ANDROID_APK_SHA256", "").strip() or None,
                "release_notes": os.environ.get(
                    "ANDROID_RELEASE_NOTES", "THROTTLE Android release"
                ).strip(),
                "published_at": None,
                "mandatory": os.environ.get("ANDROID_MANDATORY", "0").strip().lower()
                in ("1", "true", "yes"),
                "source": "env",
            }

        cached_manifest = cache.get("android_app_version")
        if cached_manifest is not None:
            return cached_manifest

        repo = os.environ.get("ANDROID_GITHUB_REPO", _DEFAULT_GITHUB_REPO).strip() or _DEFAULT_GITHUB_REPO
        default_manifest: dict[str, Any] = {
            "version_code": 1,
            "version_name": "1.0.0",
            "apk_url": None,
            "sha256": None,
            "release_notes": "Initial THROTTLE Android release",
            "published_at": None,
            "mandatory": False,
            "source": "default",
        }

        try:
            async with app.state.http.get(
                f"https://api.github.com/repos/{repo}/releases/latest",
                headers={
                    "Accept": "application/vnd.github+json",
                    "User-Agent": "THROTTLE-F1-App/3.0",
                },
                timeout=aiohttp.ClientTimeout(total=5),
            ) as resp:
                if resp.status == 200:
                    rel = await resp.json()
                    tag_name = str(rel.get("tag_name") or "1.0.0")
                    body = str(rel.get("body") or "")
                    v_code, v_name = _parse_version_code(tag_name, body)
                    assets = rel.get("assets") or []
                    apk_url = None
                    sha256 = None
                    for asset in assets:
                        name = str(asset.get("name") or "").lower()
                        url = asset.get("browser_download_url")
                        if name.endswith(".apk") and url and apk_url is None:
                            apk_url = str(url)
                    sha_match = re.search(r"sha256\s*:\s*([a-f0-9]{64})", body, flags=re.IGNORECASE)
                    if sha_match:
                        sha256 = sha_match.group(1).lower()
                    manifest = {
                        "version_code": v_code,
                        "version_name": v_name,
                        "apk_url": apk_url,
                        "sha256": sha256,
                        "release_notes": body.strip() or f"THROTTLE Android {v_name}",
                        "published_at": rel.get("published_at"),
                        "mandatory": "[mandatory]" in body.lower(),
                        "source": "github_releases",
                    }
                    cache.set("android_app_version", manifest, ttl=_VERSION_CACHE_TTL_SEC)
                    return manifest
        except Exception as exc:
            logger.debug("GitHub release check skipped/failed: %s", exc)

        cache.set("android_app_version", default_manifest, ttl=60)
        return default_manifest

    @app.get("/api/v1/predictor/status")
    async def predictor_status() -> dict[str, Any]:
        sessions_count = 0
        table_counts: dict[str, int] = {}
        if resolved_db.exists():
            store = SQLiteStore(resolved_db)
            try:
                stats = store.get_stats()
                sessions_count = len(stats["sessions"])
                table_counts = stats["table_counts"]
            finally:
                store.close()
        return {
            "status": "ready_for_training_data",
            "db_path": str(resolved_db),
            "captured_sessions": sessions_count,
            "rows": {
                "timing_updates": table_counts.get("timing_updates", 0),
                "car_telemetry": table_counts.get("car_telemetry", 0),
                "car_positions": table_counts.get("car_positions", 0),
                "tire_stints": table_counts.get("tire_stints", 0),
                "weather": table_counts.get("weather", 0),
            },
            "planned_models": [
                {
                    "id": "tyre_deg",
                    "name": "Tyre Degradation & Pace Curve",
                    "description": "Predict lap-time drop-off per compound using captured stint age, track temp, and fuel-adjusted pace.",
                    "status": "planned",
                },
                {
                    "id": "undercut_window",
                    "name": "Pit Window & Undercut Simulator",
                    "description": "Real-time pit-loss gap projection using PitLaneTimeCollection and live track positions.",
                    "status": "planned",
                },
                {
                    "id": "finish_prob",
                    "name": "Monte Carlo Race Finish Predictor",
                    "description": "Win, podium, and points probabilities updated every lap from live telemetry and race control events.",
                    "status": "planned",
                },
            ],
        }

    # Serve compiled React SPA if present
    if _FRONTEND_DIST.is_dir():
        assets_dir = _FRONTEND_DIST / "assets"
        if assets_dir.is_dir():
            app.mount("/assets", StaticFiles(directory=str(assets_dir)), name="assets")

        @app.get("/")
        async def serve_root() -> FileResponse:
            return FileResponse(_FRONTEND_DIST / "index.html")

        @app.get("/{full_path:path}")
        async def serve_spa(full_path: str) -> Any:
            if full_path.startswith("api/") or full_path.startswith("ws/"):
                raise HTTPException(status_code=404, detail="Not found")
            candidate = _FRONTEND_DIST / full_path
            if candidate.is_file():
                return FileResponse(candidate)
            return FileResponse(_FRONTEND_DIST / "index.html")
    else:
        @app.get("/")
        async def root_fallback() -> dict[str, str]:
            return {
                "name": "THROTTLE",
                "docs": "/docs",
                "health": "/health",
                "note": "Build frontend/ with `npm run build` to serve the UI at /",
            }

    return app


app = create_app()


def run() -> None:
    """Entrypoint for `apex-server` CLI script."""
    host = os.environ.get("APEX_HOST", "127.0.0.1")
    port = int(os.environ.get("APEX_PORT", "8000"))
    uvicorn.run("apex_api.main:app", host=host, port=port, reload=False)
