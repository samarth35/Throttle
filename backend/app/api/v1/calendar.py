# calendar.py — Race calendar / schedule endpoints.
#
# GET /api/v1/calendar                           — full season schedule
# GET /api/v1/calendar/next                      — next upcoming race
# GET /api/v1/calendar/{round_num}               — single race detail
# GET /api/v1/calendar/{round_num}/results       — race results (winner, podium, classifications)
# GET /api/v1/calendar/{round_num}/qualifying    — qualifying classification
# GET /api/v1/calendar/{round_num}/sprint        — sprint race results (if applicable)

from datetime import datetime, timezone

from fastapi import APIRouter, HTTPException

from app.services import external as ext

router = APIRouter()

SEASON = ext.SEASON

# ── Country-code → flag emoji mapping ────────────────────────────────────────
_FLAG: dict[str, str] = {
    "GB": "🇬🇧", "DE": "🇩🇪", "ES": "🇪🇸", "NL": "🇳🇱", "MX": "🇲🇽",
    "AU": "🇦🇺", "MC": "🇲🇨", "CA": "🇨🇦", "JP": "🇯🇵", "BR": "🇧🇷",
    "US": "🇺🇸", "IT": "🇮🇹", "FR": "🇫🇷", "FI": "🇫🇮", "DK": "🇩🇰",
    "TH": "🇹🇭", "CN": "🇨🇳", "AR": "🇦🇷", "AT": "🇦🇹", "BE": "🇧🇪",
    "BH": "🇧🇭", "SA": "🇸🇦", "AZ": "🇦🇿", "SG": "🇸🇬", "QA": "🇶🇦",
    "AE": "🇦🇪",
}

# Country name → code fallback (Ergast uses country names in location)
_COUNTRY_CODE: dict[str, str] = {
    "UK": "GB", "Britain": "GB", "United Kingdom": "GB",
    "Germany": "DE", "Spain": "ES", "Netherlands": "NL",
    "Mexico": "MX", "Australia": "AU", "Monaco": "MC",
    "Canada": "CA", "Japan": "JP", "Brazil": "BR",
    "USA": "US", "United States": "US", "Italy": "IT",
    "France": "FR", "Finland": "FI", "Denmark": "DK",
    "Thailand": "TH", "China": "CN", "Argentina": "AR",
    "Austria": "AT", "Belgium": "BE", "Bahrain": "BH",
    "Saudi Arabia": "SA", "Azerbaijan": "AZ", "Singapore": "SG",
    "Qatar": "QA", "Abu Dhabi": "AE", "UAE": "AE",
}


def _country_flag(country: str) -> str:
    code = _COUNTRY_CODE.get(country, country[:2].upper())
    return _FLAG.get(code, "🏁")


def _shape_race(race: dict, now: datetime) -> dict:
    race_date_str = race.get("date", "")
    race_time_str = race.get("time", "14:00:00Z")
    try:
        dt = datetime.fromisoformat(f"{race_date_str}T{race_time_str.rstrip('Z')}+00:00")
    except ValueError:
        dt = None

    # Determine status — check weekend window (FP1 start → race end)
    # Use FirstPractice start if available to detect live weekends
    fp1 = race.get("FirstPractice", {})
    fp1_date = fp1.get("date", "")
    fp1_time = fp1.get("time", "00:00:00Z")
    try:
        weekend_start = datetime.fromisoformat(f"{fp1_date}T{fp1_time.rstrip('Z')}+00:00") if fp1_date else None
    except ValueError:
        weekend_start = None

    from datetime import timedelta
    if dt is None:
        status = "upcoming"
    elif dt > now:
        # Check if we're in the race weekend (FP1 started but race hasn't yet)
        if weekend_start and weekend_start <= now <= dt:
            status = "live"  # weekend is in progress
        else:
            status = "upcoming"
    else:
        # Race time has passed — check if race is still ongoing (~3 hours after start)
        if dt <= now <= dt + timedelta(hours=3):
            status = "live"
        else:
            status = "past"

    circuit = race.get("Circuit", {})
    loc     = circuit.get("Location", {})
    country = loc.get("country", "")

    sessions: dict[str, dict] = {}
    has_sprint = False
    for key in ("FirstPractice", "SecondPractice", "ThirdPractice",
                "SprintQualifying", "Sprint", "Qualifying"):
        s = race.get(key)
        if s:
            sessions[key] = {"date": s.get("date"), "time": s.get("time")}
            if key in ("Sprint", "SprintQualifying"):
                has_sprint = True

    return {
        "round":        int(race.get("round", 0)),
        "season":       int(race.get("season", SEASON)),
        "name":         race.get("raceName"),
        "date":         race_date_str,
        "time":         race_time_str,
        "status":       status,
        "has_sprint":   has_sprint,
        "flag":         _country_flag(country),
        "circuit": {
            "id":      circuit.get("circuitId"),
            "name":    circuit.get("circuitName"),
            "url":     circuit.get("url"),
            "city":    loc.get("locality"),
            "country": country,
            "lat":     loc.get("lat"),
            "long":    loc.get("long"),
        },
        "sessions": sessions,
    }


def _shape_driver_result(r: dict) -> dict:
    drv  = r.get("Driver", {})
    con  = r.get("Constructor", {})
    time = r.get("Time", {})
    fast = r.get("FastestLap", {})
    return {
        "position":      int(r.get("position", 0)),
        "driver_id":     drv.get("driverId"),
        "full_name":     f"{drv.get('givenName', '')} {drv.get('familyName', '')}".strip(),
        "code":          drv.get("code", ""),
        "number":        drv.get("permanentNumber", ""),
        "nationality":   drv.get("nationality", ""),
        "team":          con.get("name", ""),
        "team_id":       con.get("constructorId", ""),
        "laps":          int(r.get("laps", 0)),
        "grid":          int(r.get("grid", 0)),
        "status":        r.get("status", ""),
        "points":        float(r.get("points", 0)),
        "time":          time.get("time") if isinstance(time, dict) else None,
        "fastest_lap":   fast.get("Time", {}).get("time") if isinstance(fast, dict) else None,
        "fastest_lap_rank": int(fast.get("rank", 0)) if isinstance(fast, dict) else None,
    }


def _shape_quali_result(r: dict) -> dict:
    drv = r.get("Driver", {})
    con = r.get("Constructor", {})
    return {
        "position":    int(r.get("position", 0)),
        "driver_id":   drv.get("driverId"),
        "full_name":   f"{drv.get('givenName', '')} {drv.get('familyName', '')}".strip(),
        "code":        drv.get("code", ""),
        "number":      drv.get("permanentNumber", ""),
        "nationality": drv.get("nationality", ""),
        "team":        con.get("name", ""),
        "team_id":     con.get("constructorId", ""),
        "q1":          r.get("Q1"),
        "q2":          r.get("Q2"),
        "q3":          r.get("Q3"),
    }


# ════════════════════════════════════════════════════════════
# Routes
# ════════════════════════════════════════════════════════════

@router.get("")
async def get_calendar(year: int = SEASON) -> dict:
    """Return the full race schedule for *year*."""
    raw   = await ext.ergast_schedule(year)
    races = raw.get("MRData", {}).get("RaceTable", {}).get("Races", [])
    now   = datetime.now(tz=timezone.utc)

    shaped = [_shape_race(r, now) for r in races]
    past   = sum(1 for r in shaped if r["status"] == "past")
    live   = sum(1 for r in shaped if r["status"] == "live")

    return {
        "year":         year,
        "total_rounds": len(shaped),
        "rounds_done":  past,
        "live_count":   live,
        "source":       "bundled-fallback" if raw.get("_fallback") else "jolpica",
        "races":        shaped,
    }


@router.get("/next")
async def get_next_race(year: int = SEASON) -> dict:
    """Return the current live race weekend or next upcoming race."""
    raw   = await ext.ergast_schedule(year)
    races = raw.get("MRData", {}).get("RaceTable", {}).get("Races", [])
    now   = datetime.now(tz=timezone.utc)

    shaped_races = [_shape_race(r, now) for r in races]
    source = "bundled-fallback" if raw.get("_fallback") else "jolpica"

    # 1. Return any currently live weekend first
    for r in shaped_races:
        if r["status"] == "live":
            return {"next_race": r, "source": source}

    # 2. Return the next upcoming race
    for r in shaped_races:
        if r["status"] == "upcoming":
            return {"next_race": r, "source": source}

    # 3. Season complete — return last race
    if shaped_races:
        return {
            "next_race": shaped_races[-1],
            "source": source,
            "message": "Season complete",
        }

    return {"next_race": None, "message": "Schedule unavailable"}


@router.get("/weekend")
async def get_current_weekend(year: int = SEASON) -> dict:
    """
    Returns the current GP weekend (live) or the most recent completed GP weekend.
    Race and qualifying classifications use Jolpica first so this endpoint stays
    responsive. Practice data is optional and must not block the result view.
    """
    raw   = await ext.ergast_schedule(year)
    races = raw.get("MRData", {}).get("RaceTable", {}).get("Races", [])
    now   = datetime.now(tz=timezone.utc)
    shaped = [_shape_race(r, now) for r in races]

    # Find the current weekend: live > most recent past
    target = None
    for r in shaped:
        if r["status"] == "live":
            target = r
            break

    if target is None:
        # Most recent past race
        past = [r for r in shaped if r["status"] == "past"]
        if past:
            target = past[-1]

    if target is None:
        # Fallback: first upcoming (season hasn't started)
        upcoming = [r for r in shaped if r["status"] == "upcoming"]
        if upcoming:
            target = upcoming[0]

    if target is None:
        return {"round": None, "race": None, "sessions": {}}

    round_num = target["round"]

    import asyncio
    race_data, qualifying_data, sprint_data = await asyncio.gather(
        get_race_results(round_num, year),
        get_quali_results(round_num, year),
        get_sprint_results(round_num, year) if target["has_sprint"] else asyncio.sleep(
            0, result={"available": False, "results": []}
        ),
    )

    unavailable = {"available": False, "results": []}
    sessions = {
        "FP1": unavailable.copy(),
        "FP2": unavailable.copy(),
        "FP3": unavailable.copy(),
        "Sprint Qualifying": unavailable.copy(),
        "Sprint": {
            "available": bool(sprint_data.get("available")),
            "results": sprint_data.get("results", []),
            "source": sprint_data.get("source"),
        },
        "Qualifying": {
            "available": bool(qualifying_data.get("available")),
            "results": qualifying_data.get("results", []),
            "source": qualifying_data.get("source"),
        },
        "Race": {
            "available": bool(race_data.get("available")),
            "results": race_data.get("results", []),
            "source": race_data.get("source"),
        },
    }
    podium = race_data.get("podium", [])

    return {
        "round":    round_num,
        "year":     year,
        "race":     target,
        "status":   target["status"],
        "sessions": sessions,
        "podium":   podium,
    }


@router.get("/{round_num}/results")
async def get_race_results(round_num: int, year: int = SEASON) -> dict:
    """
    Full race classification for a given round.
    Uses Jolpica first for a fast classification response. FastF1 is only
    consulted when the classification feed has no result.
    """
    ergast_data: dict = {}
    ergast_results: list[dict] = []
    try:
        raw = await ext.ergast_race_results(year, round_num)
        races_table = raw.get("MRData", {}).get("RaceTable", {})
        races = races_table.get("Races", [])
        if races:
            race = races[0]
            ergast_results = [_shape_driver_result(r) for r in race.get("Results", [])]
            ergast_data = {
                "name":    race.get("raceName"),
                "date":    race.get("date"),
                "circuit": race.get("Circuit", {}).get("circuitName"),
                "round":   round_num,
            }
    except Exception:
        pass

    if ergast_results:
        drivers = ergast_results
        source  = "ergast"
    else:
        ff1_results = await ext.fastf1_session_results(year, round_num, "R")
        if not ff1_results:
            return {"round": round_num, "year": year, "available": False, "results": []}
        drivers = ff1_results
        source = "fastf1"

    podium = [d for d in drivers if (d.get("position") or 99) <= 3]
    podium.sort(key=lambda d: d.get("position") or 99)

    return {
        "round":    round_num,
        "year":     year,
        "available": True,
        "source":   source,
        "race_name": ergast_data.get("name"),
        "date":     ergast_data.get("date"),
        "circuit":  ergast_data.get("circuit"),
        "podium":   podium,
        "results":  drivers,
    }


@router.get("/{round_num}/qualifying")
async def get_quali_results(round_num: int, year: int = SEASON) -> dict:
    """Qualifying classification for a given round."""
    ergast_results: list[dict] = []
    race_name = None
    try:
        raw = await ext.ergast_qualifying_results(year, round_num)
        races = raw.get("MRData", {}).get("RaceTable", {}).get("Races", [])
        if races:
            race = races[0]
            race_name = race.get("raceName")
            ergast_results = [_shape_quali_result(r) for r in race.get("QualifyingResults", [])]
    except Exception:
        pass

    if ergast_results:
        drivers = ergast_results
        source  = "ergast"
    else:
        ff1_results = await ext.fastf1_session_results(year, round_num, "Q")
        if not ff1_results:
            return {"round": round_num, "year": year, "session": "qualifying", "available": False, "results": []}
        drivers = ff1_results
        source = "fastf1"

    return {
        "round":     round_num,
        "year":      year,
        "session":   "qualifying",
        "race_name": race_name,
        "available": True,
        "source":    source,
        "results":   drivers,
    }


@router.get("/{round_num}/sprint")
async def get_sprint_results(round_num: int, year: int = SEASON) -> dict:
    """Sprint race results for a given round (if the weekend had a sprint)."""
    ergast_results: list[dict] = []
    race_name = None
    try:
        raw = await ext.ergast_sprint_results(year, round_num)
        races = raw.get("MRData", {}).get("RaceTable", {}).get("Races", [])
        if races:
            race = races[0]
            race_name = race.get("raceName")
            ergast_results = [_shape_driver_result(r) for r in race.get("SprintResults", [])]
    except Exception:
        pass

    if ergast_results:
        drivers = ergast_results
        source  = "ergast"
    else:
        ff1_results = await ext.fastf1_session_results(year, round_num, "S")
        if not ff1_results:
            return {"round": round_num, "year": year, "session": "sprint", "available": False, "results": []}
        drivers = ff1_results
        source = "fastf1"

    return {
        "round":     round_num,
        "year":      year,
        "session":   "sprint",
        "race_name": race_name,
        "available": True,
        "source":    source,
        "results":   drivers,
    }


@router.get("/{round_num}/session/{session_code}")
async def get_generic_session_results(round_num: int, session_code: str, year: int = SEASON) -> dict:
    """Generic endpoint for any FastF1 session code (e.g. FP1, FP2, FP3, SQ, Q, S, R)."""
    # Only rely on FastF1 for these
    code = session_code.upper()
    ff1_results = await ext.fastf1_session_results(year, round_num, code)
    if not ff1_results:
        return {"round": round_num, "year": year, "session": code, "available": False, "results": []}

    return {
        "round":     round_num,
        "year":      year,
        "session":   code,
        "available": True,
        "source":    "fastf1",
        "results":   ff1_results,
    }


@router.get("/{round_num}")
async def get_race(round_num: int, year: int = SEASON) -> dict:
    """Return a single race by round number."""
    raw   = await ext.ergast_schedule(year)
    races = raw.get("MRData", {}).get("RaceTable", {}).get("Races", [])
    now   = datetime.now(tz=timezone.utc)

    for race in races:
        if int(race.get("round", -1)) == round_num:
            return {"race": _shape_race(race, now)}

    raise HTTPException(status_code=404, detail=f"Round {round_num} not found in {year} season")
