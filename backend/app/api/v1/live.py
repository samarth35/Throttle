# live.py — Live timing endpoints (OpenF1 proxy).
#
# GET /api/v1/live/ongoing   — is there a race happening right now?
# GET /api/v1/live/session   — latest session metadata
# GET /api/v1/live/sessions  — all sessions for the current/latest meeting
# GET /api/v1/live/timings   — full live bundle for the latest (or given) session
# GET /api/v1/live/weather   — weather data for the latest session


from datetime import datetime, timezone

from fastapi import APIRouter, HTTPException, Query

from app.services import external as ext
from app.core.config import settings

router = APIRouter()


@router.get("/ongoing")
async def ongoing_race() -> dict:
    """
    Returns whether a Race session is currently live.
    Used by the homepage to show the live race banner.
    """
    try:
        session = await ext.openf1_ongoing_race()
    except HTTPException:
        return {"live": False, "session": None}

    if session is None:
        return {"live": False, "session": None}

    return {
        "live": True,
        "session": {
            "session_key":   session.get("session_key"),
            "session_name":  session.get("session_name"),
            "country_name":  session.get("country_name"),
            "circuit_short_name": session.get("circuit_short_name"),
            "date_start":    session.get("date_start"),
            "date_end":      session.get("date_end"),
            "year":          session.get("year"),
        },
    }



@router.get("/sessions")
async def weekend_sessions(year: int = ext.SEASON) -> dict:
    try:
        sessions = await ext.openf1_sessions(year)
    except HTTPException:
        return {
            "year": year,
            "sessions": [],
            "message": "OpenF1 session data requires upstream access for this season.",
        }
    now = datetime.now(timezone.utc)
    meetings: dict[int, list[dict]] = {}
    for session in sessions:
        meetings.setdefault(session["meeting_key"], []).append(session)

    ordered = sorted(
        meetings.values(),
        key=lambda group: group[0].get("date_start", ""),
    )
    current = next(
        (
            group for group in ordered
            if any(
                datetime.fromisoformat(s["date_start"].replace("Z", "+00:00")) <= now
                <= datetime.fromisoformat(s["date_end"].replace("Z", "+00:00"))
                for s in group
            )
        ),
        None,
    )
    started = [
        group for group in ordered
        if min(datetime.fromisoformat(s["date_start"].replace("Z", "+00:00")) for s in group) <= now
    ]
    latest = current or (started[-1] if started else (ordered[0] if ordered else []))
    return {"year": year, "sessions": latest}


@router.get("/session")
async def latest_session(year: int = ext.SEASON) -> dict:
    """Return the most recent session for *year*."""
    try:
        sessions = await ext.openf1_latest_sessions(year)
    except HTTPException:
        return {"session": None, "message": "OpenF1 session data is unavailable"}
    if not sessions:
        return {"session": None, "message": "No sessions found for this year"}
    now = datetime.now(timezone.utc)
    active = next(
        (
            session for session in sessions
            if datetime.fromisoformat(session["date_start"].replace("Z", "+00:00")) <= now
            <= datetime.fromisoformat(session["date_end"].replace("Z", "+00:00"))
        ),
        None,
    )
    started = [
        session for session in sessions
        if datetime.fromisoformat(session["date_start"].replace("Z", "+00:00")) <= now
    ]
    latest = active or (started[-1] if started else sessions[0])
    return {"session": latest}


@router.get("/timings")
async def live_timings(
    session_key: int | None = Query(None, description="OpenF1 session_key. Omit for latest.")
) -> dict:
    """
    Return a full live data bundle:
    positions, drivers, stints, intervals, weather, race_control.

    Assembles the leader-board server-side so the frontend just renders it.
    """
    if session_key is None:
        session_key = await ext.openf1_latest_session_key()

    if session_key is None:
        return {"session_key": None, "leaderboard": [], "weather": None, "race_control": []}

    try:
        bundle = await ext.openf1_live_bundle(session_key)
    except HTTPException:
        return {
            "session_key": session_key,
            "leaderboard": [],
            "weather": None,
            "race_control": [],
            "message": "OpenF1 live timing could not be reached.",
        }

    if not bundle["positions"] and not bundle["laps"]:
        message = (
            "Add OPENF1_USERNAME and OPENF1_PASSWORD to .env, then restart the API "
            "to access protected real-time timing."
            if not settings.openf1_username or not settings.openf1_password
            else "OpenF1 has not published timing samples for this session yet."
        )
        return {
            "session_key": session_key,
            "leaderboard": [],
            "weather": None,
            "race_control": [],
            "message": message,
        }

    # Build driver lookup
    driver_map: dict[int, dict] = {d["driver_number"]: d for d in bundle["drivers"]}

    # Latest position per driver
    pos_map: dict[int, dict] = {}
    for p in bundle["positions"]:
        num = p["driver_number"]
        if num not in pos_map or p["date"] > pos_map[num]["date"]:
            pos_map[num] = p

    # Latest stint per driver
    stint_map: dict[int, dict] = {}
    for s in bundle["stints"]:
        num = s["driver_number"]
        if num not in stint_map or s["stint_number"] > stint_map[num]["stint_number"]:
            stint_map[num] = s

    # Latest interval per driver
    interval_map: dict[int, dict] = {}
    for iv in bundle["intervals"]:
        interval_map[iv["driver_number"]] = iv

    lap_map: dict[int, dict] = {}
    for lap in bundle["laps"]:
        num = lap["driver_number"]
        if num not in lap_map or lap.get("lap_number", 0) > lap_map[num].get("lap_number", 0):
            lap_map[num] = lap

    pit_counts: dict[int, int] = {}
    for pit in bundle["pits"]:
        num = pit["driver_number"]
        pit_counts[num] = pit_counts.get(num, 0) + 1

    sorted_pos = sorted(pos_map.values(), key=lambda p: p["position"])

    leaderboard = []
    for entry in sorted_pos:
        num   = entry["driver_number"]
        drv   = driver_map.get(num, {})
        stint = stint_map.get(num, {})
        ivl   = interval_map.get(num, {})
        lap   = lap_map.get(num, {})
        leaderboard.append(
            {
                "position":       entry["position"],
                "driver_number":  num,
                "name_acronym":   drv.get("name_acronym"),
                "full_name":      drv.get("full_name"),
                "team_name":      drv.get("team_name"),
                "team_colour":    drv.get("team_colour"),
                "compound":       stint.get("compound"),
                "stint_number":   stint.get("stint_number"),
                "lap_start":      stint.get("lap_start"),
                "last_lap":       lap.get("lap_duration"),
                "sector_1":       lap.get("duration_sector_1"),
                "sector_2":       lap.get("duration_sector_2"),
                "sector_3":       lap.get("duration_sector_3"),
                "speed_trap":     lap.get("st_speed"),
                "pit_stops":      pit_counts.get(num, 0),
                "gap_to_leader":  ivl.get("gap_to_leader"),
                "interval":       ivl.get("interval"),
                "date":           entry.get("date"),
            }
        )

    # Latest weather sample
    weather = bundle["weather"][-1] if bundle["weather"] else None

    # Race control summary
    drs_active = False
    sc_active  = False
    for e in bundle["race_control"]:
        cat = e.get("category", "")
        msg = e.get("message", "")
        flag = e.get("flag", "")
        if cat == "Drs":
            drs_active = flag == "ENABLED"
        if cat == "SafetyCar":
            if "DEPLOYED" in msg:
                sc_active = True
            elif "IN THIS LAP" in msg or "WITHDRAWN" in msg:
                sc_active = False

    return {
        "session_key":  session_key,
        "leaderboard":  leaderboard,
        "weather":      weather,
        "drs_enabled":  drs_active,
        "safety_car":   sc_active,
        "race_control": bundle["race_control"][-20:] if bundle["race_control"] else [],
        "team_radio": bundle["team_radio"][-8:] if bundle["team_radio"] else [],
    }


@router.get("/weather")
async def live_weather(
    session_key: int | None = Query(None, description="OpenF1 session_key. Omit for latest.")
) -> dict:
    if session_key is None:
        session_key = await ext.openf1_latest_session_key()
    if session_key is None:
        return {"weather": None}
    weather_list = await ext.openf1_weather(session_key)
    latest = weather_list[-1] if weather_list else None
    return {"session_key": session_key, "weather": latest}
