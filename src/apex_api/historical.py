"""Historical & championship F1 data service with 3-tier fallback.

Tier 1: Jolpica-F1 (Ergast API replacement: https://api.jolpi.ca/ergast/f1)
Tier 2: OpenF1 historical REST API (https://api.openf1.org/v1) / stale cache
Tier 3: Bundled 2026 static schedule, driver grid, and circuit geometry
"""

from __future__ import annotations

import asyncio
import logging
from datetime import datetime, timedelta, timezone
from typing import Any

import aiohttp

from apex_api.cache import TTLCache
from apex_api.data.calendar_2026 import schedule as fallback_2026_schedule
from apex_api.data.grid_2026 import GRID_2026, TEAM_COLOURS, get_driver_media, get_team_logo
from apex_api.simulator import load_circuits_data

logger = logging.getLogger(__name__)

ERGAST_BASE = "https://api.jolpi.ca/ergast/f1"
OPENF1_BASE = "https://api.openf1.org/v1"
DEFAULT_SEASON = 2026


class HistoricalService:
    """Pooled async HTTP client + TTL/stale cache for schedules, standings, results, and drivers."""

    def __init__(self, http_session: aiohttp.ClientSession, cache: TTLCache | None = None) -> None:
        self.http = http_session
        self.cache = cache or TTLCache()
        self._circuits = load_circuits_data()

    async def _fetch_json(self, url: str, params: dict[str, Any] | None = None, timeout: float = 5.0) -> Any:
        async with self.http.get(url, params=params, timeout=aiohttp.ClientTimeout(total=timeout)) as resp:
            resp.raise_for_status()
            return await resp.json(content_type=None)

    async def _cached_fetch(
        self,
        key: str,
        url: str,
        *,
        params: dict[str, Any] | None = None,
        ttl: float = 300.0,
        timeout: float = 5.0,
    ) -> tuple[Any | None, str]:
        """Return ``(payload, source)`` where source is ``cache``, ``jolpica``, ``stale``, or ``error``."""
        fresh = self.cache.get(key)
        if fresh is not None:
            return fresh, "cache"
        try:
            data = await self._fetch_json(url, params=params, timeout=timeout)
            self.cache.set(key, data, ttl=ttl)
            return data, "jolpica"
        except Exception as exc:
            logger.debug("Upstream fetch failed for %s: %s", url, exc)
            stale = self.cache.get_stale(key)
            if stale is not None:
                return stale, "stale"
            return None, "error"

    async def get_calendar(self, year: int = DEFAULT_SEASON) -> dict[str, Any]:
        """Return season calendar enriched with status, next session, and circuit metadata."""
        data, source = await self._cached_fetch(
            f"calendar:{year}",
            f"{ERGAST_BASE}/{year}.json",
            params={"limit": 30},
            ttl=3600.0,
            timeout=4.0,
        )
        races_raw = (data or {}).get("MRData", {}).get("RaceTable", {}).get("Races", [])
        if not races_raw and year == 2026:
            data = fallback_2026_schedule()
            races_raw = data["MRData"]["RaceTable"]["Races"]
            source = "fallback"

        now = datetime.now(timezone.utc)
        races: list[dict[str, Any]] = []
        next_race: dict[str, Any] | None = None

        for r in races_raw:
            circuit = r.get("Circuit") or {}
            loc = circuit.get("Location") or {}
            cid = str(circuit.get("circuitId") or "")
            c_meta = self._circuits.get(cid, {})
            date_str = r.get("date") or ""
            time_str = r.get("time") or "14:00:00Z"
            try:
                race_dt = datetime.fromisoformat(f"{date_str}T{time_str}".replace("Z", "+00:00"))
            except Exception:
                race_dt = now + timedelta(days=365)

            if now > race_dt + timedelta(hours=3):
                status = "completed"
            elif race_dt - timedelta(days=3) <= now <= race_dt + timedelta(hours=3):
                status = "live"
            else:
                status = "upcoming"

            sessions: list[dict[str, str]] = []
            for label, field_key in [
                ("FP1", "FirstPractice"),
                ("FP2", "SecondPractice"),
                ("FP3", "ThirdPractice"),
                ("Sprint Qualifying", "SprintQualifying"),
                ("Sprint", "Sprint"),
                ("Qualifying", "Qualifying"),
            ]:
                s_obj = r.get(field_key)
                if isinstance(s_obj, dict) and s_obj.get("date"):
                    s_time = s_obj.get("time") or "12:00:00Z"
                    sessions.append({
                        "name": label,
                        "datetime": f"{s_obj['date']}T{s_time}",
                    })
            sessions.append({"name": "Race", "datetime": f"{date_str}T{time_str}"})

            item = {
                "round": int(r.get("round") or 0),
                "season": int(r.get("season") or year),
                "race_name": r.get("raceName") or "",
                "date": date_str,
                "time": time_str,
                "datetime": f"{date_str}T{time_str}",
                "status": status,
                "circuit_id": cid,
                "circuit_name": circuit.get("circuitName") or c_meta.get("name") or "",
                "locality": loc.get("locality") or "",
                "country": loc.get("country") or "",
                "length": c_meta.get("length") or "--",
                "laps": c_meta.get("laps"),
                "has_sprint": "Sprint" in r,
                "sessions": sessions,
            }
            races.append(item)
            if next_race is None and status in ("live", "upcoming"):
                next_race = item

        return {
            "year": year,
            "source": source,
            "total_rounds": len(races),
            "next_race": next_race,
            "races": races,
        }

    async def get_standings(self, year: int = DEFAULT_SEASON) -> dict[str, Any]:
        """Return both driver and constructor standings in a single parallel call."""
        (drv_raw, drv_src), (con_raw, con_src) = await asyncio.gather(
            self._cached_fetch(
                f"standings:drivers:{year}",
                f"{ERGAST_BASE}/{year}/driverStandings.json",
                params={"limit": 30},
                ttl=180.0,
                timeout=4.0,
            ),
            self._cached_fetch(
                f"standings:constructors:{year}",
                f"{ERGAST_BASE}/{year}/constructorStandings.json",
                params={"limit": 15},
                ttl=180.0,
                timeout=4.0,
            ),
        )

        drv_lists = (drv_raw or {}).get("MRData", {}).get("StandingsTable", {}).get("StandingsLists", [])
        drv_rows = drv_lists[0].get("DriverStandings", []) if drv_lists else []
        round_num = int(drv_lists[0].get("round", 0)) if drv_lists else 0

        drivers = []
        for row in drv_rows:
            d = row.get("Driver") or {}
            team_name = (row.get("Constructors") or [{}])[0].get("name") or "--"
            code = d.get("code") or (d.get("familyName", "---")[:3].upper())
            num = str(d.get("permanentNumber") or "")
            did = d.get("driverId") or ""
            headshot_url, team_logo = get_driver_media(
                racing_number=num or None,
                tla=code,
                ergast_id=did or None,
                team_name=team_name,
            )
            drivers.append({
                "position": int(row.get("position") or 0),
                "points": float(row.get("points") or 0),
                "wins": int(row.get("wins") or 0),
                "driver_id": did,
                "code": code,
                "number": num,
                "full_name": f"{d.get('givenName', '')} {d.get('familyName', '')}".strip(),
                "nationality": d.get("nationality") or "",
                "team_name": team_name,
                "team_colour": TEAM_COLOURS.get(team_name, "#E8002D"),
                "headshot_url": headshot_url,
                "team_logo": team_logo,
            })

        source = drv_src
        if not drivers and year == 2026:
            source = "fallback"
            for idx, entry in enumerate(GRID_2026, start=1):
                drivers.append({
                    "position": idx,
                    "points": 0.0,
                    "wins": 0,
                    "driver_id": entry["ergast_id"],
                    "code": entry["tla"],
                    "number": str(entry["number"]),
                    "full_name": f"{entry['first_name']} {entry['last_name']}",
                    "nationality": entry["flag"],
                    "team_name": entry["team"],
                    "team_colour": TEAM_COLOURS.get(entry["team"], "#E8002D"),
                    "headshot_url": entry.get("headshot_url"),
                    "team_logo": get_team_logo(entry["team"]),
                })

        con_lists = (con_raw or {}).get("MRData", {}).get("StandingsTable", {}).get("StandingsLists", [])
        con_rows = con_lists[0].get("ConstructorStandings", []) if con_lists else []
        constructors = []
        for row in con_rows:
            c = row.get("Constructor") or {}
            name = c.get("name") or "--"
            constructors.append({
                "position": int(row.get("position") or 0),
                "points": float(row.get("points") or 0),
                "wins": int(row.get("wins") or 0),
                "constructor_id": c.get("constructorId") or "",
                "name": name,
                "nationality": c.get("nationality") or "",
                "team_colour": TEAM_COLOURS.get(name, "#E8002D"),
                "team_logo": get_team_logo(name),
            })

        if not constructors and year == 2026:
            seen_teams: list[str] = []
            for entry in GRID_2026:
                if entry["team"] not in seen_teams:
                    seen_teams.append(entry["team"])
            for idx, tname in enumerate(seen_teams, start=1):
                constructors.append({
                    "position": idx,
                    "points": 0.0,
                    "wins": 0,
                    "constructor_id": tname.lower().replace(" ", "_"),
                    "name": tname,
                    "nationality": "",
                    "team_colour": TEAM_COLOURS.get(tname, "#E8002D"),
                    "team_logo": get_team_logo(tname),
                })

        return {
            "year": year,
            "round": round_num,
            "source": source if con_src != "error" else source,
            "drivers": drivers,
            "constructors": constructors,
        }

    async def get_round_results(self, year: int, round_num: int) -> dict[str, Any]:
        """Return race, qualifying, sprint, and pit stop results (Jolpica -> OpenF1 fallback)."""
        (race_raw, race_src), (quali_raw, _), (sprint_raw, _), (pits_raw, _) = await asyncio.gather(
            self._cached_fetch(f"res:race:{year}:{round_num}", f"{ERGAST_BASE}/{year}/{round_num}/results.json", params={"limit": 30}, ttl=600.0),
            self._cached_fetch(f"res:quali:{year}:{round_num}", f"{ERGAST_BASE}/{year}/{round_num}/qualifying.json", params={"limit": 30}, ttl=600.0),
            self._cached_fetch(f"res:sprint:{year}:{round_num}", f"{ERGAST_BASE}/{year}/{round_num}/sprint.json", params={"limit": 30}, ttl=600.0),
            self._cached_fetch(f"res:pits:{year}:{round_num}", f"{ERGAST_BASE}/{year}/{round_num}/pitstops.json", params={"limit": 100}, ttl=600.0),
        )

        race_list = (race_raw or {}).get("MRData", {}).get("RaceTable", {}).get("Races", [])
        quali_list = (quali_raw or {}).get("MRData", {}).get("RaceTable", {}).get("Races", [])
        sprint_list = (sprint_raw or {}).get("MRData", {}).get("RaceTable", {}).get("Races", [])
        pits_list = (pits_raw or {}).get("MRData", {}).get("RaceTable", {}).get("Races", [])

        race_meta = race_list[0] if race_list else (quali_list[0] if quali_list else {})

        race_results = []
        for r in (race_list[0].get("Results", []) if race_list else []):
            d = r.get("Driver") or {}
            c = r.get("Constructor") or {}
            fl = r.get("FastestLap") or {}
            team = c.get("name") or "--"
            race_results.append({
                "position": int(r.get("position") or 0),
                "grid": int(r.get("grid") or 0),
                "number": r.get("number") or "",
                "code": d.get("code") or (d.get("familyName", "---")[:3].upper()),
                "full_name": f"{d.get('givenName', '')} {d.get('familyName', '')}".strip(),
                "team_name": team,
                "team_colour": TEAM_COLOURS.get(team, "#E8002D"),
                "laps": int(r.get("laps") or 0),
                "status": r.get("status") or "",
                "time": (r.get("Time") or {}).get("time") or r.get("status") or "--",
                "points": float(r.get("points") or 0),
                "fastest_lap": (fl.get("Time") or {}).get("time"),
                "fastest_lap_rank": int(fl.get("rank") or 0) if fl.get("rank") else None,
            })

        qualifying_results = []
        for q in (quali_list[0].get("QualifyingResults", []) if quali_list else []):
            d = q.get("Driver") or {}
            c = q.get("Constructor") or {}
            team = c.get("name") or "--"
            qualifying_results.append({
                "position": int(q.get("position") or 0),
                "number": q.get("number") or "",
                "code": d.get("code") or (d.get("familyName", "---")[:3].upper()),
                "full_name": f"{d.get('givenName', '')} {d.get('familyName', '')}".strip(),
                "team_name": team,
                "team_colour": TEAM_COLOURS.get(team, "#E8002D"),
                "q1": q.get("Q1") or "--",
                "q2": q.get("Q2") or "--",
                "q3": q.get("Q3") or "--",
            })

        sprint_results = []
        for s in (sprint_list[0].get("SprintResults", []) if sprint_list else []):
            d = s.get("Driver") or {}
            c = s.get("Constructor") or {}
            team = c.get("name") or "--"
            sprint_results.append({
                "position": int(s.get("position") or 0),
                "number": s.get("number") or "",
                "code": d.get("code") or (d.get("familyName", "---")[:3].upper()),
                "full_name": f"{d.get('givenName', '')} {d.get('familyName', '')}".strip(),
                "team_name": team,
                "team_colour": TEAM_COLOURS.get(team, "#E8002D"),
                "time": (s.get("Time") or {}).get("time") or s.get("status") or "--",
                "points": float(s.get("points") or 0),
            })

        pit_stops = [
            {
                "driver_id": p.get("driverId") or "",
                "lap": int(p.get("lap") or 0),
                "stop": int(p.get("stop") or 0),
                "time": p.get("time") or "",
                "duration": p.get("duration") or "--",
            }
            for p in (pits_list[0].get("PitStops", []) if pits_list else [])
        ]

        source = race_src
        if not race_results and year >= 2023:
            of1_race = await self._openf1_round_fallback(year, round_num)
            if of1_race:
                race_results = of1_race
                source = "openf1"

        return {
            "year": year,
            "round": round_num,
            "source": source,
            "race_name": race_meta.get("raceName") or f"Round {round_num}",
            "date": race_meta.get("date") or "",
            "circuit_name": (race_meta.get("Circuit") or {}).get("circuitName") or "",
            "race": race_results,
            "qualifying": qualifying_results,
            "sprint": sprint_results,
            "pit_stops": pit_stops,
        }

    async def _openf1_round_fallback(self, year: int, round_num: int) -> list[dict[str, Any]]:
        """Attempt to reconstruct a race classification from OpenF1 public sessions."""
        try:
            sessions = await self._fetch_json(
                f"{OPENF1_BASE}/sessions",
                params={"year": year, "session_name": "Race"},
                timeout=5.0,
            )
            if not isinstance(sessions, list) or len(sessions) < round_num:
                return []
            sessions.sort(key=lambda s: s.get("date_start") or "")
            target = sessions[round_num - 1]
            skey = target.get("session_key")
            if not skey:
                return []
            drivers, positions = await asyncio.gather(
                self._fetch_json(f"{OPENF1_BASE}/drivers", params={"session_key": skey}, timeout=5.0),
                self._fetch_json(f"{OPENF1_BASE}/position", params={"session_key": skey}, timeout=5.0),
            )
            if not isinstance(positions, list) or not positions:
                return []
            dmap = {d["driver_number"]: d for d in drivers if isinstance(d, dict) and "driver_number" in d}
            latest: dict[int, dict[str, Any]] = {}
            for p in positions:
                n = p.get("driver_number")
                if n is not None and (n not in latest or str(p.get("date", "")) > str(latest[n].get("date", ""))):
                    latest[n] = p
            out = []
            for p in sorted(latest.values(), key=lambda x: x.get("position") or 99):
                n = p["driver_number"]
                d = dmap.get(n, {})
                team = d.get("team_name") or "--"
                out.append({
                    "position": int(p.get("position") or 0),
                    "grid": 0,
                    "number": str(n),
                    "code": d.get("name_acronym") or str(n),
                    "full_name": d.get("full_name") or str(n),
                    "team_name": team,
                    "team_colour": f"#{d['team_colour']}" if d.get("team_colour") else TEAM_COLOURS.get(team, "#E8002D"),
                    "laps": 0,
                    "status": "Finished",
                    "time": "--",
                    "points": 0.0,
                    "fastest_lap": None,
                    "fastest_lap_rank": None,
                })
            return out
        except Exception:
            return []

    async def get_drivers(self, year: int = DEFAULT_SEASON) -> dict[str, Any]:
        """Return the 2026 driver grid enriched with live standings."""
        standings = await self.get_standings(year)
        pts_map = {d["driver_id"]: d for d in standings["drivers"]}
        drivers = []
        for entry in GRID_2026:
            st = pts_map.get(entry["ergast_id"], {})
            drivers.append({
                **entry,
                "team_colour": TEAM_COLOURS.get(entry["team"], "#E8002D"),
                "team_logo": get_team_logo(entry["team"]),
                "points": st.get("points", 0.0),
                "wins_this_season": st.get("wins", 0),
                "standings_pos": st.get("position"),
            })
        return {"year": year, "source": standings["source"], "drivers": drivers}

    async def get_driver_profile(self, driver_id: str) -> dict[str, Any] | None:
        """Return detailed driver career profile with Jolpica enrichment and graceful fallback."""
        entry = next((d for d in GRID_2026 if d["ergast_id"] == driver_id), None)
        if entry is None:
            return None

        (info_raw, _), (wins_raw, _), (poles_raw, _), standings = await asyncio.gather(
            self._cached_fetch(f"drv:info:{driver_id}", f"{ERGAST_BASE}/drivers/{driver_id}.json", ttl=86400.0),
            self._cached_fetch(f"drv:wins:{driver_id}", f"{ERGAST_BASE}/drivers/{driver_id}/results/1.json", params={"limit": 1}, ttl=3600.0),
            self._cached_fetch(f"drv:poles:{driver_id}", f"{ERGAST_BASE}/drivers/{driver_id}/qualifying/1.json", params={"limit": 1}, ttl=3600.0),
            self.get_standings(DEFAULT_SEASON),
        )
        drv_list = (info_raw or {}).get("MRData", {}).get("DriverTable", {}).get("Drivers", [])
        info = drv_list[0] if drv_list else {}
        st = next((d for d in standings["drivers"] if d["driver_id"] == driver_id), None)

        return {
            "driver": {
                **entry,
                "team_colour": TEAM_COLOURS.get(entry["team"], "#E8002D"),
                "team_logo": get_team_logo(entry["team"]),
                "nationality": info.get("nationality") or entry["flag"],
                "date_of_birth": info.get("dateOfBirth"),
                "url": info.get("url"),
            },
            "career": {
                "race_wins": int((wins_raw or {}).get("MRData", {}).get("total", 0)),
                "poles": int((poles_raw or {}).get("MRData", {}).get("total", 0)),
                "championships": entry["championships"],
            },
            "season": {
                "year": DEFAULT_SEASON,
                "points": st["points"] if st else 0.0,
                "position": st["position"] if st else None,
                "wins": st["wins"] if st else 0,
            },
        }
