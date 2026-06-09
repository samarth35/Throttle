"""
external.py — Async HTTP service layer for third-party F1 APIs.

Wraps:
  - Ergast / Jolpica Motor Racing API  (https://api.jolpi.ca/ergast/f1)
  - OpenF1 API                          (https://api.openf1.org/v1)
  - FastF1                              (local cache, official F1 livetiming)

All functions return parsed dicts / lists or raise HTTPException on failure.
Results are cached in-process with a simple TTL dict so we don't hammer
public APIs on every frontend poll.
"""

import asyncio
import time
from typing import Any

import httpx
from fastapi import HTTPException

from app.core.config import settings
from app.data.calendar_2026 import schedule as fallback_2026_schedule

# ── Configuration ────────────────────────────────────────────────────────────
ERGAST_BASE  = "https://api.jolpi.ca/ergast/f1"
OPENF1_BASE  = "https://api.openf1.org/v1"
SEASON       = 2026
TIMEOUT      = 10.0   # seconds

# ── Simple TTL cache ─────────────────────────────────────────────────────────
_cache: dict[str, tuple[float, Any]] = {}
_openf1_token: tuple[str, float] | None = None


def _cached(key: str, ttl: float) -> Any | None:
    entry = _cache.get(key)
    if entry and (time.time() - entry[0]) < ttl:
        return entry[1]
    return None


def _store(key: str, value: Any) -> None:
    _cache[key] = (time.time(), value)


# ── HTTP helper ──────────────────────────────────────────────────────────────
async def _get(
    url: str,
    params: dict | None = None,
    timeout: float = TIMEOUT,
) -> Any:
    async with httpx.AsyncClient(timeout=timeout) as client:
        try:
            resp = await client.get(url, params=params)
            resp.raise_for_status()
            return resp.json()
        except httpx.TimeoutException:
            raise HTTPException(502, detail=f"Upstream timeout: {url}")
        except httpx.HTTPStatusError as exc:
            raise HTTPException(502, detail=f"Upstream error {exc.response.status_code}: {url}")
        except Exception as exc:
            raise HTTPException(502, detail=str(exc))


async def _openf1_access_token() -> str | None:
    global _openf1_token

    if not settings.openf1_username or not settings.openf1_password:
        return None
    if _openf1_token and _openf1_token[1] > time.time() + 30:
        return _openf1_token[0]

    async with httpx.AsyncClient(timeout=TIMEOUT) as client:
        try:
            response = await client.post(
                "https://api.openf1.org/token",
                data={
                    "username": settings.openf1_username,
                    "password": settings.openf1_password,
                },
                headers={"Content-Type": "application/x-www-form-urlencoded"},
            )
            response.raise_for_status()
            payload = response.json()
            token = payload["access_token"]
            expires_in = int(payload.get("expires_in", 3600))
            _openf1_token = (token, time.time() + expires_in)
            return token
        except Exception as exc:
            raise HTTPException(502, detail=f"OpenF1 authentication failed: {exc}")


async def _openf1_get(path: str, params: dict | None = None) -> Any:
    token = await _openf1_access_token()
    headers = {"Authorization": f"Bearer {token}"} if token else {}
    async with httpx.AsyncClient(timeout=TIMEOUT) as client:
        try:
            response = await client.get(f"{OPENF1_BASE}/{path}", params=params, headers=headers)
            response.raise_for_status()
            return response.json()
        except httpx.HTTPStatusError as exc:
            if exc.response.status_code == 401 and token is None:
                raise HTTPException(
                    503,
                    detail="Real-time OpenF1 data requires OPENF1_USERNAME and OPENF1_PASSWORD.",
                )
            raise HTTPException(502, detail=f"OpenF1 error {exc.response.status_code}")
        except httpx.TimeoutException:
            raise HTTPException(502, detail="OpenF1 request timed out")


# ════════════════════════════════════════════════════════════
# Ergast helpers
# ════════════════════════════════════════════════════════════

async def ergast_driver_standings(year: int = SEASON) -> dict:
    key = f"ergast:standings:drivers:{year}"
    if cached := _cached(key, ttl=120):
        return cached
    data = await _get(
        f"{ERGAST_BASE}/{year}/driverStandings.json",
        {"limit": 30},
        timeout=3.0,
    )
    _store(key, data)
    return data


async def ergast_constructor_standings(year: int = SEASON) -> dict:
    key = f"ergast:standings:constructors:{year}"
    if cached := _cached(key, ttl=120):
        return cached
    data = await _get(
        f"{ERGAST_BASE}/{year}/constructorStandings.json",
        {"limit": 15},
        timeout=3.0,
    )
    _store(key, data)
    return data


async def ergast_schedule(year: int = SEASON) -> dict:
    key = f"ergast:schedule:{year}"
    if cached := _cached(key, ttl=3600):
        return cached
    try:
        data = await _get(
            f"{ERGAST_BASE}/{year}.json",
            {"limit": 25},
            timeout=3.0,
        )
        races = data.get("MRData", {}).get("RaceTable", {}).get("Races", [])
        if not races and year == 2026:
            data = fallback_2026_schedule()
    except HTTPException:
        if year != 2026:
            raise
        data = fallback_2026_schedule()
    _store(key, data)
    return data


async def ergast_last_result() -> dict:
    key = "ergast:last_result"
    if cached := _cached(key, ttl=60):
        return cached
    data = await _get(f"{ERGAST_BASE}/current/last/results.json")
    _store(key, data)
    return data


async def ergast_race_results(year: int, round_num: int) -> dict:
    """Full race result for a given year/round via Jolpica."""
    key = f"ergast:race_results:{year}:{round_num}"
    if cached := _cached(key, ttl=300):
        return cached
    data = await _get(f"{ERGAST_BASE}/{year}/{round_num}/results.json", {"limit": 30})
    _store(key, data)
    return data


async def ergast_qualifying_results(year: int, round_num: int) -> dict:
    """Qualifying classification for a given year/round."""
    key = f"ergast:quali_results:{year}:{round_num}"
    if cached := _cached(key, ttl=300):
        return cached
    data = await _get(f"{ERGAST_BASE}/{year}/{round_num}/qualifying.json", {"limit": 30})
    _store(key, data)
    return data


async def ergast_sprint_results(year: int, round_num: int) -> dict:
    """Sprint race result for a given year/round (if weekend had a sprint)."""
    key = f"ergast:sprint_results:{year}:{round_num}"
    if cached := _cached(key, ttl=300):
        return cached
    data = await _get(f"{ERGAST_BASE}/{year}/{round_num}/sprint.json", {"limit": 30})
    _store(key, data)
    return data


async def ergast_driver_info(driver_id: str) -> dict:
    key = f"ergast:driver:{driver_id}"
    if cached := _cached(key, ttl=86400):
        return cached
    data = await _get(f"{ERGAST_BASE}/drivers/{driver_id}.json")
    _store(key, data)
    return data


async def ergast_driver_wins(driver_id: str) -> dict:
    key = f"ergast:driver_wins:{driver_id}"
    if cached := _cached(key, ttl=3600):
        return cached
    data = await _get(f"{ERGAST_BASE}/drivers/{driver_id}/results/1.json", {"limit": 500})
    _store(key, data)
    return data


async def ergast_driver_poles(driver_id: str) -> dict:
    key = f"ergast:driver_poles:{driver_id}"
    if cached := _cached(key, ttl=3600):
        return cached
    data = await _get(f"{ERGAST_BASE}/drivers/{driver_id}/qualifying/1.json", {"limit": 500})
    _store(key, data)
    return data


async def ergast_driver_podiums(driver_id: str) -> dict:
    key = f"ergast:driver_podiums:{driver_id}"
    if cached := _cached(key, ttl=3600):
        return cached
    data = await _get(f"{ERGAST_BASE}/drivers/{driver_id}/results.json", {"limit": 1000})
    _store(key, data)
    return data


# ════════════════════════════════════════════════════════════
# FastF1 helpers (historical session data — post-race analytics)
# ════════════════════════════════════════════════════════════

def _fastf1_session_sync(year: int, round_num: int, session_name: str) -> list[dict]:
    """
    Synchronous FastF1 data fetch — runs in a thread pool.
    Returns a list of driver result dicts for the given session.
    session_name: 'R' (Race), 'Q' (Qualifying), 'S' (Sprint), 'FP1'/'FP2'/'FP3'
    """
    try:
        import fastf1  # type: ignore
        import tempfile, os

        # Use a persistent local cache directory
        cache_dir = os.path.join(tempfile.gettempdir(), "fastf1_cache")
        os.makedirs(cache_dir, exist_ok=True)
        fastf1.Cache.enable_cache(cache_dir)

        session = fastf1.get_session(year, round_num, session_name)
        session.load(laps=False, telemetry=False, weather=False, messages=False)

        results = session.results
        if results is None or results.empty:
            return []

        out = []
        has_valid_data = False
        for _, row in results.iterrows():
            pos = str(row.get("Position", ""))
            t = str(row.get("Time", ""))
            fl = str(row.get("FastestLapTime", ""))

            if (pos not in ("", "nan", "None", "0.0", "0") or
                t not in ("", "nan", "NaT", "None") or
                fl not in ("", "nan", "NaT", "None")):
                has_valid_data = True

            out.append({
                "position":         int(float(pos)) if pos not in ("", "nan", "None") else None,
                "driver_number":    str(row.get("DriverNumber", "")),
                "abbreviation":     str(row.get("Abbreviation", "")),
                "full_name":        f"{row.get('FirstName', '')} {row.get('LastName', '')}".strip(),
                "team_name":        str(row.get("TeamName", "")),
                "team_color":       str(row.get("TeamColor", "")),
                "points":           float(row["Points"]) if "Points" in row and str(row["Points"]) not in ("", "nan") else None,
                "grid_position":    int(float(row["GridPosition"])) if "GridPosition" in row and str(row["GridPosition"]) not in ("", "nan") else None,
                "status":           str(row.get("Status", "")),
                "time":             t if t not in ("NaT", "nan", "") else None,
                "fastest_lap_time": fl if fl not in ("NaT", "nan", "") else None,
                "country_code":     str(row.get("CountryCode", "")),
            })

        if not has_valid_data:
            return []

        return out
    except Exception as exc:
        # FastF1 may not have data for future rounds or unsupported sessions
        raise ValueError(f"FastF1 fetch failed: {exc}")


async def fastf1_session_results(year: int, round_num: int, session_name: str) -> list[dict]:
    """
    Async wrapper around FastF1 session results.
    Uses asyncio.to_thread so the blocking I/O doesn't stall the event loop.
    """
    key = f"fastf1:results:{year}:{round_num}:{session_name}"
    if cached := _cached(key, ttl=600):
        return cached
    try:
        results = await asyncio.to_thread(_fastf1_session_sync, year, round_num, session_name)
        _store(key, results)
        return results
    except Exception:
        return []


async def fastf1_available_sessions(year: int, round_num: int) -> list[str]:
    """
    Returns which session types exist for a given round.
    We check this by trying to load event schedule from FastF1.
    """
    key = f"fastf1:event_sessions:{year}:{round_num}"
    if cached := _cached(key, ttl=3600):
        return cached

    def _get_event_sessions() -> list[str]:
        try:
            import fastf1, tempfile, os
            cache_dir = os.path.join(tempfile.gettempdir(), "fastf1_cache")
            os.makedirs(cache_dir, exist_ok=True)
            fastf1.Cache.enable_cache(cache_dir)
            schedule = fastf1.get_event(year, round_num)
            sessions = []
            for s in ["Practice 1", "Practice 2", "Practice 3", "Sprint Qualifying",
                      "Sprint", "Qualifying", "Race"]:
                col = s.replace(" ", "")
                if col in schedule.index or s in schedule.index:
                    sessions.append(s)
            return sessions if sessions else ["Race", "Qualifying"]
        except Exception:
            return ["Race", "Qualifying"]

    sessions = await asyncio.to_thread(_get_event_sessions)
    _store(key, sessions)
    return sessions


# ════════════════════════════════════════════════════════════
# OpenF1 helpers
# ════════════════════════════════════════════════════════════

async def openf1_latest_sessions(year: int = SEASON) -> list:
    key = f"openf1:sessions:{year}"
    if cached := _cached(key, ttl=30):
        return cached
    data = await _openf1_get("sessions", {"year": year})
    sessions = data if isinstance(data, list) else []
    _store(key, sessions)
    return sessions


async def openf1_sessions(year: int = SEASON) -> list:
    key = f"openf1:all_sessions:{year}"
    if cached := _cached(key, ttl=60):
        return cached
    data = await _openf1_get("sessions", {"year": year})
    sessions = data if isinstance(data, list) else []
    _store(key, sessions)
    return sessions


async def openf1_latest_session_key() -> int | None:
    data = await _openf1_get("sessions", {"session_key": "latest"})
    if isinstance(data, list) and data:
        return data[0]["session_key"]
    return None


async def openf1_ongoing_race() -> dict | None:
    """Returns the currently live Race session from OpenF1, or None."""
    from datetime import datetime, timezone
    key = "openf1:ongoing_race"
    if cached := _cached(key, ttl=15):
        return cached

    data = await _openf1_get("sessions", {"session_key": "latest"})
    sessions = data if isinstance(data, list) else []
    now = datetime.now(timezone.utc)
    for s in sessions:
        try:
            start = datetime.fromisoformat(s["date_start"].replace("Z", "+00:00"))
            end   = datetime.fromisoformat(s["date_end"].replace("Z", "+00:00"))
            if start <= now <= end:
                _store(key, s)
                return s
        except Exception:
            continue
    _store(key, None)
    return None


async def openf1_positions(session_key: int) -> list:
    key = f"openf1:positions:{session_key}"
    if cached := _cached(key, ttl=5):
        return cached
    data = await _openf1_get("position", {"session_key": session_key})
    result = data if isinstance(data, list) else []
    _store(key, result)
    return result


async def openf1_drivers(session_key: int) -> list:
    key = f"openf1:drivers:{session_key}"
    if cached := _cached(key, ttl=300):
        return cached
    data = await _openf1_get("drivers", {"session_key": session_key})
    result = data if isinstance(data, list) else []
    _store(key, result)
    return result


async def openf1_stints(session_key: int) -> list:
    key = f"openf1:stints:{session_key}"
    if cached := _cached(key, ttl=10):
        return cached
    data = await _openf1_get("stints", {"session_key": session_key})
    result = data if isinstance(data, list) else []
    _store(key, result)
    return result


async def openf1_intervals(session_key: int) -> list:
    key = f"openf1:intervals:{session_key}"
    if cached := _cached(key, ttl=5):
        return cached
    data = await _openf1_get("intervals", {"session_key": session_key})
    result = data if isinstance(data, list) else []
    _store(key, result)
    return result


async def openf1_weather(session_key: int) -> list:
    key = f"openf1:weather:{session_key}"
    if cached := _cached(key, ttl=30):
        return cached
    data = await _openf1_get("weather", {"session_key": session_key})
    result = data if isinstance(data, list) else []
    _store(key, result)
    return result


async def openf1_race_control(session_key: int) -> list:
    key = f"openf1:race_control:{session_key}"
    if cached := _cached(key, ttl=5):
        return cached
    data = await _openf1_get("race_control", {"session_key": session_key})
    result = data if isinstance(data, list) else []
    _store(key, result)
    return result


async def openf1_laps(session_key: int) -> list:
    key = f"openf1:laps:{session_key}"
    if cached := _cached(key, ttl=10):
        return cached
    data = await _openf1_get("laps", {"session_key": session_key})
    result = data if isinstance(data, list) else []
    _store(key, result)
    return result


async def openf1_pit_stops(session_key: int) -> list:
    key = f"openf1:pits:{session_key}"
    if cached := _cached(key, ttl=10):
        return cached
    data = await _openf1_get("pit", {"session_key": session_key})
    result = data if isinstance(data, list) else []
    _store(key, result)
    return result


async def openf1_team_radio(session_key: int) -> list:
    key = f"openf1:radio:{session_key}"
    if cached := _cached(key, ttl=20):
        return cached
    data = await _openf1_get("team_radio", {"session_key": session_key})
    result = data if isinstance(data, list) else []
    _store(key, result)
    return result


async def openf1_live_bundle(session_key: int) -> dict:
    """Fetch all live data in parallel for a session and return as one bundle."""
    positions, drivers, stints, intervals, weather, race_ctrl, laps, pits, radio = await asyncio.gather(
        openf1_positions(session_key),
        openf1_drivers(session_key),
        openf1_stints(session_key),
        openf1_intervals(session_key),
        openf1_weather(session_key),
        openf1_race_control(session_key),
        openf1_laps(session_key),
        openf1_pit_stops(session_key),
        openf1_team_radio(session_key),
        return_exceptions=True,
    )

    def safe(val: Any) -> list:
        return val if isinstance(val, list) else []

    return {
        "session_key":  session_key,
        "positions":    safe(positions),
        "drivers":      safe(drivers),
        "stints":       safe(stints),
        "intervals":    safe(intervals),
        "weather":      safe(weather),
        "race_control": safe(race_ctrl),
        "laps":         safe(laps),
        "pits":         safe(pits),
        "team_radio":   safe(radio),
    }
