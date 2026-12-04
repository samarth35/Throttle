"""Realistic 4 Hz F1 race simulator for Tier-3 fallback and offline demo mode."""

from __future__ import annotations

import json
import math
import random
import time
from collections import deque
from dataclasses import dataclass, field
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from apex_api.data.grid_2026 import GRID_2026, TEAM_COLOURS, get_driver_media

_CIRCUITS_PATH = Path(__file__).parent / "data" / "circuits_2026.json"


def load_circuits_data() -> dict[str, dict[str, Any]]:
    """Load the normalized 2026 circuit dataset."""
    return json.loads(_CIRCUITS_PATH.read_text(encoding="utf-8"))


def _build_track_profile(points: list[list[float]]) -> tuple[list[tuple[float, float]], list[float], list[float], float]:
    """Return polyline points, cumulative distances, local corner severity [0..1], and total length."""
    if len(points) < 3:
        pts = [(0.1, 0.5), (0.9, 0.5), (0.1, 0.5)]
    else:
        pts = [(float(p[0]), float(p[1])) for p in points]

    cum_dist = [0.0]
    total = 0.0
    for i in range(1, len(pts)):
        dx = pts[i][0] - pts[i - 1][0]
        dy = pts[i][1] - pts[i - 1][1]
        total += math.hypot(dx, dy)
        cum_dist.append(total)
    total = max(total, 1e-6)

    # Compute local turning angle at each vertex to drive realistic braking/throttle zones
    n = len(pts)
    curvatures: list[float] = []
    for i in range(n):
        p_prev = pts[(i - 2) % (n - 1)]
        p_curr = pts[i]
        p_next = pts[(i + 2) % (n - 1)]
        v1x, v1y = p_curr[0] - p_prev[0], p_curr[1] - p_prev[1]
        v2x, v2y = p_next[0] - p_curr[0], p_next[1] - p_curr[1]
        m1, m2 = math.hypot(v1x, v1y), math.hypot(v2x, v2y)
        if m1 < 1e-7 or m2 < 1e-7:
            curvatures.append(0.0)
            continue
        dot = max(-1.0, min(1.0, (v1x * v2x + v1y * v2y) / (m1 * m2)))
        angle = math.acos(dot)  # 0 = straight, pi = 180deg hairpin
        curvatures.append(min(1.0, angle / 1.45))

    # Smooth curvature slightly across neighbours for natural braking & apex transitions
    smoothed: list[float] = []
    for i in range(n):
        window = [curvatures[(i + k) % n] for k in (-2, -1, 0, 1, 2)]
        smoothed.append(sum(window) / len(window))

    return pts, cum_dist, smoothed, total


def parse_lap_or_sector_sec(raw: Any) -> float | None:
    """Parse F1 timing strings like '17.451' or '1:25.178' into float seconds."""
    if raw is None:
        return None
    s = str(raw).strip()
    if not s or s == "--":
        return None
    try:
        if ":" in s:
            parts = s.split(":")
            if len(parts) == 2:
                return int(parts[0]) * 60.0 + float(parts[1])
            if len(parts) == 3:
                return int(parts[0]) * 3600.0 + int(parts[1]) * 60.0 + float(parts[2])
        val = float(s)
        return val if val > 0 else None
    except ValueError:
        return None


def sample_track_profile(
    pts: list[tuple[float, float]],
    cum_dist: list[float],
    curvatures: list[float],
    total_dist: float,
    frac: float,
) -> tuple[float, float, float]:
    """Interpolate (x, y, curvature) at normalized lap fraction [0..1)."""
    target = (frac % 1.0) * total_dist
    lo, hi = 0, len(cum_dist) - 1
    while lo < hi - 1:
        mid = (lo + hi) // 2
        if cum_dist[mid] <= target:
            lo = mid
        else:
            hi = mid
    seg_len = max(cum_dist[hi] - cum_dist[lo], 1e-8)
    t = max(0.0, min(1.0, (target - cum_dist[lo]) / seg_len))
    x = pts[lo][0] + (pts[hi][0] - pts[lo][0]) * t
    y = pts[lo][1] + (pts[hi][1] - pts[lo][1]) * t
    curv = curvatures[lo] + (curvatures[hi] - curvatures[lo]) * t
    return x, y, curv


def compute_telemetry_from_curvature(curv: float, *, top_speed: int = 328, in_pit: bool = False, in_drs: bool = False) -> dict[str, int]:
    """Derive calibrated speed, gear, RPM, throttle, brake, and DRS from track curvature."""
    if in_pit:
        return {"speed": 80, "rpm": 7200, "gear": 2, "throttle": 32, "brake": 0, "drs": 0}
    drs_val = 12 if (in_drs and curv < 0.14) else (10 if curv < 0.14 else 0)
    speed = int(max(72, min(352, top_speed - curv * (top_speed * 0.72) + (12 if drs_val == 12 else 0))))
    gear = max(1, min(8, 1 + int((speed - 65) / 36)))
    throttle = 100 if curv < 0.2 else (0 if curv > 0.5 else int(max(15, 96 - curv * 135)))
    brake = int(min(100, (curv - 0.45) * 240)) if curv > 0.45 else 0
    rpm = int(min(12600, 6800 + ((speed % 42) / 42.0) * 4800 + (800 if throttle == 100 else 0)))
    return {"speed": speed, "rpm": rpm, "gear": gear, "throttle": throttle, "brake": brake, "drs": drs_val}


def compute_session_bests(leaderboard: list[dict[str, Any]]) -> dict[str, Any]:
    """Compute true all-session fastest S1/S2/S3, ideal lap, and speed trap rankings."""
    sectors_out: list[dict[str, Any]] = []
    ideal_sum = 0.0
    ideal_complete = True

    for s_idx in range(3):
        candidates: list[tuple[float, dict[str, Any], str]] = []
        for row in leaderboard:
            best_list = row.get("best_sectors") or []
            raw_val = best_list[s_idx] if s_idx < len(best_list) else None
            if not raw_val or raw_val == "--":
                sec_list = row.get("sectors") or []
                raw_val = sec_list[s_idx].get("value") if s_idx < len(sec_list) else None
            parsed = parse_lap_or_sector_sec(raw_val)
            if parsed is not None and parsed > 5.0:
                candidates.append((parsed, row, _fmt_sector_time(parsed)))

        candidates.sort(key=lambda item: item[0])
        if candidates:
            best_t = candidates[0][0]
            ideal_sum += best_t
        else:
            best_t = 0.0
            ideal_complete = False

        top5 = []
        for parsed, row, formatted in candidates[:5]:
            top5.append({
                "racing_number": row["racing_number"],
                "tla": row["tla"],
                "full_name": row.get("full_name", row["tla"]),
                "team_name": row.get("team_name", "--"),
                "team_colour": row.get("team_colour", "E8002D"),
                "headshot_url": row.get("headshot_url"),
                "team_logo": row.get("team_logo"),
                "position": row.get("position", 99),
                "value": formatted,
                "delta": "0.000" if parsed == best_t else f"+{(parsed - best_t):.3f}",
            })
        sectors_out.append({
            "sector": s_idx + 1,
            "best": top5[0] if top5 else None,
            "top5": top5,
        })

    speed_traps: dict[str, list[dict[str, Any]]] = {}
    for trap in ("ST", "FL", "I1", "I2"):
        trap_rows: list[tuple[int, dict[str, Any]]] = []
        for row in leaderboard:
            bs = row.get("best_speeds") or {}
            raw_spd = bs.get(trap) if isinstance(bs, dict) else None
            if raw_spd is None and trap == "ST":
                try:
                    raw_spd = int(row.get("speed_trap") or 0)
                except (TypeError, ValueError):
                    raw_spd = 0
            if isinstance(raw_spd, (int, float)) and int(raw_spd) > 0:
                trap_rows.append((int(raw_spd), row))
        trap_rows.sort(key=lambda item: item[0], reverse=True)
        limit = 8 if trap == "ST" else 5
        speed_traps[trap] = [
            {
                "racing_number": row["racing_number"],
                "tla": row["tla"],
                "full_name": row.get("full_name", row["tla"]),
                "team_name": row.get("team_name", "--"),
                "team_colour": row.get("team_colour", "E8002D"),
                "headshot_url": row.get("headshot_url"),
                "team_logo": row.get("team_logo"),
                "position": row.get("position", 99),
                "speed": spd,
            }
            for spd, row in trap_rows[:limit]
        ]

    return {
        "sectors": sectors_out,
        "ideal_lap": _fmt_lap_time(ideal_sum) if ideal_complete and ideal_sum > 10 else "--",
        "speed_traps": speed_traps,
    }


def _fmt_lap_time(seconds: float) -> str:
    mins = int(seconds // 60)
    rem = seconds - mins * 60
    return f"{mins}:{rem:06.3f}"


def _fmt_sector_time(seconds: float) -> str:
    return f"{seconds:.3f}"


@dataclass
class _SimDriver:
    racing_number: str
    tla: str
    full_name: str
    team_name: str
    team_colour: str
    base_pace: float
    progress: float  # continuous laps completed (e.g., 14.382)
    speed_factor: float
    compound: str
    stints: list[dict[str, Any]] = field(default_factory=list)
    pit_stops: int = 0
    in_pit_ticks: int = 0
    pit_out_ticks: int = 0
    last_lap_sec: float = 0.0
    best_lap_sec: float = 0.0
    sector_times: list[float] = field(default_factory=lambda: [0.0, 0.0, 0.0])
    best_sectors: list[float] = field(default_factory=lambda: [999.0, 999.0, 999.0])
    mini_sectors: list[list[int]] = field(default_factory=lambda: [[2049] * 6, [2049] * 6, [2049] * 6])
    speed_trap: int = 318
    telemetry: deque[dict[str, Any]] = field(default_factory=lambda: deque(maxlen=120))
    x: float = 0.5
    y: float = 0.5
    last_sector_idx: int = 0
    current_lap_start_ts: float = 0.0


class RaceSimulator:
    """Deterministic-yet-dynamic F1 Grand Prix simulator matching LiveTimingHub schema."""

    def __init__(self, circuit_id: str = "yas_marina", seed: int = 2026) -> None:
        self._circuits = load_circuits_data()
        self._rng = random.Random(seed)
        self.circuit_id = circuit_id if circuit_id in self._circuits else "yas_marina"
        self._pts: list[tuple[float, float]] = []
        self._cum_dist: list[float] = []
        self._curvatures: list[float] = []
        self._total_dist: float = 1.0
        self._drivers: list[_SimDriver] = []
        self._race_control: deque[dict[str, Any]] = deque(maxlen=50)
        self._pit_lane_times: deque[dict[str, Any]] = deque(maxlen=30)
        self._last_tick = time.monotonic()
        self._sim_time = 0.0
        self._track_status = {"status": "1", "message": "AllClear"}
        self._weather = {
            "air_temp": 22.4,
            "track_temp": 34.8,
            "humidity": 46.0,
            "pressure": 1014.2,
            "rainfall": 0,
            "wind_direction": 215.0,
            "wind_speed": 3.4,
        }
        self._best_overall_lap = 999.0
        self._best_overall_sectors = [999.0, 999.0, 999.0]
        self._reset_circuit(self.circuit_id)

    def set_circuit(self, circuit_id: str) -> str:
        """Switch the simulator to another 2026 circuit."""
        target = circuit_id if circuit_id in self._circuits else self.circuit_id
        self._reset_circuit(target)
        return self.circuit_id

    def _reset_circuit(self, circuit_id: str) -> None:
        self.circuit_id = circuit_id
        c = self._circuits[circuit_id]
        self._pts, self._cum_dist, self._curvatures, self._total_dist = _build_track_profile(c["points"])
        self._drivers.clear()
        self._race_control.clear()
        self._pit_lane_times.clear()
        self._sim_time = 0.0
        self._last_tick = time.monotonic()
        self._best_overall_lap = 999.0
        self._best_overall_sectors = [999.0, 999.0, 999.0]

        base_lap_sec = 88.0 + (len(self._pts) % 14)
        compounds = ["SOFT", "MEDIUM", "HARD"]
        start_lap = 14

        # Order drivers realistically (top teams near front with slight variance)
        pace_order = [
            "1", "3", "16", "63", "81", "44", "12", "6",
            "55", "14", "23", "10", "30", "31", "87", "27",
            "5", "43", "41", "18", "11", "77",
        ]
        by_num = {str(d["number"]): d for d in GRID_2026}
        ordered = [by_num[n] for n in pace_order if n in by_num]

        for idx, d in enumerate(ordered):
            num = str(d["number"])
            team = d["team"]
            colour = TEAM_COLOURS.get(team, "#E8002D").lstrip("#")
            pace = base_lap_sec + idx * 0.095 + self._rng.uniform(-0.15, 0.15)
            # Spread cars around the circuit on lap 14
            gap_laps = idx * 0.022 + self._rng.uniform(0.0, 0.008)
            progress = float(start_lap) + max(0.05, 0.78 - gap_laps)

            comp = compounds[idx % 3] if idx > 5 else ("MEDIUM" if idx % 2 == 0 else "SOFT")
            first_stint_len = 11 if comp == "SOFT" else 0
            stints: list[dict[str, Any]] = []
            pit_stops = 0
            if first_stint_len > 0 and idx % 3 == 1:
                stints.append({"stint_number": 0, "compound": "SOFT", "new": True, "total_laps": 11, "start_laps": 0})
                stints.append({"stint_number": 1, "compound": "HARD", "new": True, "total_laps": 3, "start_laps": 0})
                comp = "HARD"
                pit_stops = 1
            else:
                stints.append({"stint_number": 0, "compound": comp, "new": True, "total_laps": start_lap, "start_laps": 0})

            s1 = pace * 0.30 + self._rng.uniform(-0.2, 0.2)
            s2 = pace * 0.38 + self._rng.uniform(-0.2, 0.2)
            s3 = pace - s1 - s2
            self._best_overall_sectors = [
                min(self._best_overall_sectors[0], s1),
                min(self._best_overall_sectors[1], s2),
                min(self._best_overall_sectors[2], s3),
            ]
            self._best_overall_lap = min(self._best_overall_lap, pace)

            drv = _SimDriver(
                racing_number=num,
                tla=d["tla"],
                full_name=f"{d['first_name']} {d['last_name']}",
                team_name=team,
                team_colour=colour,
                base_pace=pace,
                progress=progress,
                speed_factor=1.0,
                compound=comp,
                stints=stints,
                pit_stops=pit_stops,
                last_lap_sec=pace + self._rng.uniform(0.05, 0.55),
                best_lap_sec=pace,
                sector_times=[s1, s2, s3],
                best_sectors=[s1, s2, s3],
                speed_trap=322 - idx // 3 + self._rng.randint(-2, 4),
            )
            self._drivers.append(drv)

        now_iso = datetime.now(timezone.utc).isoformat(timespec="seconds")
        self._race_control.append({
            "utc": now_iso,
            "category": "Drs",
            "flag": "ENABLED",
            "scope": "Track",
            "message": "DRS ENABLED",
        })
        self._race_control.append({
            "utc": now_iso,
            "category": "Other",
            "flag": "GREEN",
            "scope": "Track",
            "message": f"SIMULATION ACTIVE — {c['name'].upper()}",
        })

        # Seed initial telemetry history (35 points) so charts render immediately
        for _ in range(35):
            self.step(0.25)

    def _sample_track(self, frac: float) -> tuple[float, float, float]:
        """Interpolate (x, y, curvature) at normalized lap fraction [0..1)."""
        target = (frac % 1.0) * self._total_dist
        lo, hi = 0, len(self._cum_dist) - 1
        while lo < hi - 1:
            mid = (lo + hi) // 2
            if self._cum_dist[mid] <= target:
                lo = mid
            else:
                hi = mid
        seg_len = max(self._cum_dist[hi] - self._cum_dist[lo], 1e-8)
        t = max(0.0, min(1.0, (target - self._cum_dist[lo]) / seg_len))
        x = self._pts[lo][0] + (self._pts[hi][0] - self._pts[lo][0]) * t
        y = self._pts[lo][1] + (self._pts[hi][1] - self._pts[lo][1]) * t
        curv = self._curvatures[lo] + (self._curvatures[hi] - self._curvatures[lo]) * t
        return x, y, curv

    def step(self, dt: float | None = None) -> None:
        """Advance simulation state by ``dt`` seconds (defaults to real elapsed time)."""
        now = time.monotonic()
        if dt is None:
            dt = max(0.05, min(1.0, now - self._last_tick))
        self._last_tick = now
        self._sim_time += dt
        utc_now = datetime.now(timezone.utc).isoformat(timespec="milliseconds")

        # Sort temporarily to compute DRS eligibility (< 1.0s behind car ahead)
        ranked = sorted(self._drivers, key=lambda d: d.progress, reverse=True)
        for idx, drv in enumerate(ranked):
            ahead = ranked[idx - 1] if idx > 0 else None
            gap_ahead_sec = ((ahead.progress - drv.progress) * drv.base_pace) if ahead else 99.0

            # Pit stop state machine
            if drv.in_pit_ticks > 0:
                drv.in_pit_ticks -= 1
                if drv.in_pit_ticks == 0:
                    drv.pit_out_ticks = 8
                    drv.pit_stops += 1
                    new_comp = "HARD" if drv.compound in ("SOFT", "MEDIUM") else "MEDIUM"
                    drv.compound = new_comp
                    drv.stints.append({
                        "stint_number": len(drv.stints),
                        "compound": new_comp,
                        "new": True,
                        "total_laps": 1,
                        "start_laps": 0,
                    })
                    pit_dur = round(21.2 + self._rng.uniform(0.0, 2.8), 1)
                    self._pit_lane_times.append({
                        "utc": utc_now,
                        "racing_number": drv.racing_number,
                        "tla": drv.tla,
                        "duration": f"{pit_dur:.1f}",
                        "lap": int(drv.progress) + 1,
                    })
                    self._race_control.append({
                        "utc": utc_now,
                        "category": "Other",
                        "flag": None,
                        "scope": "Driver",
                        "racing_number": drv.racing_number,
                        "message": f"CAR {drv.racing_number} ({drv.tla}) PIT EXIT ON {new_comp} ({pit_dur:.1f}s)",
                    })
            else:
                if drv.pit_out_ticks > 0:
                    drv.pit_out_ticks -= 1

                # Advance car along track with slight stochastic pace micro-variations
                lap_frac = drv.progress % 1.0
                x, y, curv = self._sample_track(lap_frac)
                # Slower through corners -> faster on straights
                local_mult = 1.18 - 0.42 * curv
                tyre_deg = max(0.95, 1.0 - 0.0012 * (drv.stints[-1]["total_laps"] if drv.stints else 1))
                delta_laps = (dt / drv.base_pace) * local_mult * tyre_deg * (1.0 + self._rng.uniform(-0.008, 0.008))
                prev_lap_num = int(drv.progress)
                drv.progress += delta_laps
                new_lap_num = int(drv.progress)

                new_frac = drv.progress % 1.0
                x, y, curv = self._sample_track(new_frac)
                drv.x, drv.y = x, y

                # Sector crossing detection
                sec_idx = 0 if new_frac < 0.33 else (1 if new_frac < 0.67 else 2)
                if sec_idx != drv.last_sector_idx:
                    completed_sec = drv.last_sector_idx
                    base_frac = (0.30, 0.38, 0.32)[completed_sec]
                    sec_time = drv.base_pace * base_frac + self._rng.uniform(-0.22, 0.32)
                    drv.sector_times[completed_sec] = sec_time
                    if sec_time < drv.best_sectors[completed_sec]:
                        drv.best_sectors[completed_sec] = sec_time
                    if sec_time < self._best_overall_sectors[completed_sec]:
                        self._best_overall_sectors[completed_sec] = sec_time
                        drv.mini_sectors[completed_sec] = [2051 if self._rng.random() < 0.5 else 2049 for _ in range(6)]
                    elif sec_time <= drv.best_sectors[completed_sec] + 0.05:
                        drv.mini_sectors[completed_sec] = [2049 if self._rng.random() < 0.7 else 2048 for _ in range(6)]
                    else:
                        drv.mini_sectors[completed_sec] = [2048 if self._rng.random() < 0.65 else 2049 for _ in range(6)]
                    drv.last_sector_idx = sec_idx

                if new_lap_num > prev_lap_num:
                    if drv.stints:
                        drv.stints[-1]["total_laps"] += 1
                    lap_sec = sum(drv.sector_times)
                    drv.last_lap_sec = lap_sec
                    if lap_sec < drv.best_lap_sec:
                        drv.best_lap_sec = lap_sec
                    if lap_sec < self._best_overall_lap:
                        self._best_overall_lap = lap_sec
                    # Occasional strategic pit stop
                    if (
                        drv.stints
                        and drv.stints[-1]["total_laps"] >= 16
                        and drv.pit_stops < 2
                        and self._rng.random() < 0.14
                    ):
                        drv.in_pit_ticks = 14

                # Derive telemetry channels from track curvature & DRS
                in_drs_zone = curv < 0.14 and 0.05 < gap_ahead_sec < 1.0
                drs_val = 12 if in_drs_zone else (10 if curv < 0.14 else 0)
                target_speed = int(max(74, min(342, 332 - curv * 245 + (14 if in_drs_zone else 0) + self._rng.randint(-3, 3))))
                if drv.in_pit_ticks > 0:
                    target_speed = 80
                gear = max(1, min(8, 1 + int((target_speed - 65) / 36)))
                throttle = 100 if curv < 0.2 else (0 if curv > 0.52 else int(max(15, 95 - curv * 130)))
                brake = 100 if curv > 0.52 else 0
                rpm = int(6800 + ((target_speed % 42) / 42.0) * 4800 + (800 if throttle == 100 else 0))
                if target_speed > drv.speed_trap - 15:
                    drv.speed_trap = max(drv.speed_trap, min(344, target_speed))

                drv.telemetry.append({
                    "utc": utc_now,
                    "speed": target_speed,
                    "rpm": min(12600, rpm),
                    "gear": gear,
                    "throttle": throttle,
                    "brake": brake,
                    "drs": drs_val,
                })
                continue

            # Car in pit lane telemetry
            drv.telemetry.append({
                "utc": utc_now,
                "speed": 80,
                "rpm": 7200,
                "gear": 2,
                "throttle": 35,
                "brake": 0,
                "drs": 0,
            })

        # Gently drift weather
        if int(self._sim_time) % 10 == 0:
            self._weather["track_temp"] = round(34.5 + math.sin(self._sim_time * 0.03) * 0.8, 1)
            self._weather["wind_speed"] = round(3.2 + math.cos(self._sim_time * 0.05) * 0.6, 1)

    def build_snapshot(self, selected_telemetry_drivers: list[str] | None = None) -> dict[str, Any]:
        """Build a normalized LiveTimingHub snapshot dictionary."""
        c = self._circuits[self.circuit_id]
        ranked = sorted(self._drivers, key=lambda d: d.progress, reverse=True)
        leader = ranked[0] if ranked else None
        current_lap = max(1, int(leader.progress) + 1) if leader else 1

        leaderboard: list[dict[str, Any]] = []
        positions: list[dict[str, Any]] = []
        stints_summary: list[dict[str, Any]] = []

        for pos, drv in enumerate(ranked, start=1):
            gap_sec = (leader.progress - drv.progress) * drv.base_pace if leader else 0.0
            ahead = ranked[pos - 2] if pos > 1 else None
            int_sec = (ahead.progress - drv.progress) * drv.base_pace if ahead else 0.0

            sectors_out = []
            for s_idx in range(3):
                val = drv.sector_times[s_idx]
                sectors_out.append({
                    "value": _fmt_sector_time(val),
                    "overall_fastest": abs(val - self._best_overall_sectors[s_idx]) < 0.002,
                    "personal_fastest": abs(val - drv.best_sectors[s_idx]) < 0.002,
                    "segments": drv.mini_sectors[s_idx],
                })

            current_stint = drv.stints[-1] if drv.stints else {}
            latest_tel = drv.telemetry[-1] if drv.telemetry else {}
            headshot_url, team_logo = get_driver_media(
                racing_number=drv.racing_number,
                tla=drv.tla,
                team_name=drv.team_name,
            )

            leaderboard.append({
                "position": pos,
                "racing_number": drv.racing_number,
                "tla": drv.tla,
                "full_name": drv.full_name,
                "team_name": drv.team_name,
                "team_colour": drv.team_colour,
                "headshot_url": headshot_url,
                "team_logo": team_logo,
                "gap_to_leader": "LEADER" if pos == 1 else f"+{gap_sec:.3f}",
                "interval": "--" if pos == 1 else f"+{int_sec:.3f}",
                "last_lap": _fmt_lap_time(drv.last_lap_sec),
                "best_lap": _fmt_lap_time(drv.best_lap_sec),
                "is_fastest_lap": abs(drv.best_lap_sec - self._best_overall_lap) < 0.002,
                "sectors": sectors_out,
                "best_sectors": [_fmt_sector_time(v) for v in drv.best_sectors],
                "best_speeds": {
                    "ST": drv.speed_trap,
                    "FL": max(195, drv.speed_trap - 88),
                    "I1": max(240, drv.speed_trap - 18),
                    "I2": max(255, drv.speed_trap - 10),
                },
                "speed_trap": str(drv.speed_trap),
                "compound": drv.compound,
                "tyre_age": current_stint.get("total_laps", 1),
                "new_tyre": current_stint.get("new", True),
                "pit_stops": drv.pit_stops,
                "in_pit": drv.in_pit_ticks > 0,
                "pit_out": drv.pit_out_ticks > 0,
                "retired": False,
                "stopped": False,
                "laps": int(drv.progress),
                "speed": latest_tel.get("speed", 0),
                "drs": latest_tel.get("drs", 0),
            })

            positions.append({
                "racing_number": drv.racing_number,
                "tla": drv.tla,
                "team_colour": drv.team_colour,
                "headshot_url": headshot_url,
                "team_logo": team_logo,
                "position": pos,
                "x": round(drv.x, 5),
                "y": round(drv.y, 5),
                "status": "OnTrack" if drv.in_pit_ticks == 0 else "Pit",
                "speed": latest_tel.get("speed", 0),
                "compound": drv.compound,
            })

            stints_summary.append({
                "racing_number": drv.racing_number,
                "tla": drv.tla,
                "team_name": drv.team_name,
                "team_colour": drv.team_colour,
                "headshot_url": headshot_url,
                "team_logo": team_logo,
                "position": pos,
                "stints": list(drv.stints),
            })

        # Telemetry payload only for requested drivers (or top 2 by default)
        if not selected_telemetry_drivers:
            target_nums = [d["racing_number"] for d in leaderboard[:2]]
        else:
            target_nums = selected_telemetry_drivers[:2]

        by_num = {d.racing_number: d for d in self._drivers}
        telemetry_map: dict[str, list[dict[str, Any]]] = {}
        for num in target_nums:
            if num in by_num:
                telemetry_map[num] = list(by_num[num].telemetry)

        session_bests = compute_session_bests(leaderboard)
        sample_radio = []
        for idx, (rnum, quote) in enumerate([
            ("1", "Front grip feels mega into Turn 6, keep me updated on Verstappen's tyres."),
            ("3", "Rear tyres are coming up to temperature nicely, push mode available."),
            ("16", "Clipped the exit kerb at Turn 9, car balance still solid."),
        ]):
            entry = next((r for r in leaderboard if r["racing_number"] == rnum), None)
            if entry:
                sample_radio.append({
                    "utc": datetime.now(timezone.utc).isoformat(timespec="seconds"),
                    "racing_number": rnum,
                    "tla": entry["tla"],
                    "full_name": entry["full_name"],
                    "team_name": entry["team_name"],
                    "team_colour": entry["team_colour"],
                    "headshot_url": entry["headshot_url"],
                    "path": f"sim_radio_{idx}.mp3",
                    "audio_url": None,
                    "transcript": quote,
                })

        return {
            "source": "simulator",
            "mode": "simulator",
            "is_live": False,
            "recording": False,
            "positions_estimated": False,
            "telemetry_estimated": False,
            "circuit_id": self.circuit_id,
            "session": {
                "session_key": f"sim_{self.circuit_id}",
                "meeting_name": f"{c['name']} (Simulated Pit Wall)",
                "circuit": c["name"],
                "country": "Simulation",
                "session_name": "Grand Prix",
                "session_type": "Race",
                "current_lap": current_lap,
                "total_laps": c["laps"],
                "clock": f"{int(self._sim_time // 60):02d}:{int(self._sim_time % 60):02d}",
            },
            "track_status": dict(self._track_status),
            "weather": dict(self._weather),
            "drs_enabled": True,
            "safety_car": False,
            "track_points": c["points"],
            "positions": positions,
            "leaderboard": leaderboard,
            "session_bests": session_bests,
            "stints": stints_summary,
            "pit_lane_times": list(reversed(self._pit_lane_times))[:15],
            "race_control": list(reversed(self._race_control))[:25],
            "team_radio": sample_radio,
            "telemetry": telemetry_map,
            "selected_drivers": target_nums,
            "updated_utc": datetime.now(timezone.utc).isoformat(timespec="milliseconds"),
        }
