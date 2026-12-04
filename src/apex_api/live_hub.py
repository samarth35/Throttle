"""Unified Live Timing & Telemetry Hub with 3-tier fallback and WebSocket push."""

from __future__ import annotations

import asyncio
import json
import logging
import sqlite3
import time
from collections import deque
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any
from urllib.parse import urlencode

import aiohttp
from fastapi import WebSocket

from apex_api.data.grid_2026 import get_driver_media
from apex_api.simulator import (
    RaceSimulator,
    _build_track_profile,
    _fmt_sector_time,
    compute_session_bests,
    compute_telemetry_from_curvature,
    load_circuits_data,
    parse_lap_or_sector_sec,
    sample_track_profile,
)
from f1_scraper.config import (
    ALL_TOPICS,
    DEFAULT_HEADERS,
    SIGNALR_BASE_URL,
    SIGNALR_RECORD_SEPARATOR,
    SIGNALR_WS_URL,
    STATIC_BASE_URL,
)
from f1_scraper.decoder import StateTracker, decode_topic_payload
from f1_scraper.signalr_client import F1SignalRClient
from f1_scraper.storage import (
    EventPipeline,
    JsonlArchive,
    SQLiteStore,
    _extract_value,
    _iter_indexed_items,
    _to_bool_int,
    _to_float,
    _to_int,
    derive_session_key,
    utc_now_iso,
)

logger = logging.getLogger(__name__)

OPENF1_BASE = "https://api.openf1.org/v1"


def _resolve_circuit_meta(short_name: str, meeting_name: str = "") -> tuple[str, list[Any]]:
    """Resolve canonical circuit key and polyline from bundled circuit geometry."""
    circuits = load_circuits_data()
    slug = short_name.strip().lower().replace(" ", "_")
    if slug in circuits:
        return slug, circuits[slug].get("points", [])
    needle = short_name.strip().lower()
    meeting_l = meeting_name.strip().lower()
    for cid, meta in circuits.items():
        cname = str(meta.get("name") or "").lower()
        loc = str(meta.get("location") or "").lower()
        if needle and (cid in slug or (cname and (needle in cname or cname in needle))):
            return cid, meta.get("points", [])
        if meeting_l and (cid.replace("_", " ") in meeting_l or (loc and loc in meeting_l)):
            return cid, meta.get("points", [])
    return slug or "live", []


class LivePipelineAdapter:
    """In-memory real-time state assembler compatible with ``F1SignalRClient``."""

    def __init__(self, *, db_path: Path, raw_dir: Path) -> None:
        self.state = StateTracker()
        self.session_key: str | None = None
        self.event_count = 0
        self.last_event_monotonic = 0.0
        self.db_path = db_path
        self.raw_dir = raw_dir

        self._telemetry: dict[str, deque[dict[str, Any]]] = {}
        self._synth_telemetry: dict[str, deque[dict[str, Any]]] = {}
        self._best_sectors: dict[str, list[float | None]] = {}
        self._best_speeds: dict[str, dict[str, int]] = {}
        self._positions: dict[str, dict[str, Any]] = {}
        self._track_points: deque[list[float]] = deque(maxlen=600)
        self._race_control: deque[dict[str, Any]] = deque(maxlen=50)
        self._rc_seen: set[tuple[str, str]] = set()
        self._team_radio: deque[dict[str, Any]] = deque(maxlen=25)
        self._radio_seen: set[tuple[str, str, str]] = set()
        self._pit_lane_times: deque[dict[str, Any]] = deque(maxlen=30)

        self._recording = False
        self._recorder: EventPipeline | None = None

    @property
    def recording(self) -> bool:
        return self._recording

    def set_recording(self, enabled: bool) -> bool:
        if enabled == self._recording:
            return self._recording
        if enabled:
            store = SQLiteStore(self.db_path)
            archive = JsonlArchive(self.raw_dir, default_slug=self.session_key or "live")
            self._recorder = EventPipeline(store, archive, session_key=self.session_key, source="live")
            self._recording = True
        else:
            if self._recorder is not None:
                self._recorder.close()
                self._recorder = None
            self._recording = False
        return self._recording

    def has_active_data(self) -> bool:
        timing = self.state.get("TimingData")
        if isinstance(timing, dict) and isinstance(timing.get("Lines"), dict) and len(timing["Lines"]) > 0:
            return True
        drivers = self.state.get("DriverList")
        return isinstance(drivers, dict) and any(k != "_kf" for k in drivers)

    def process(self, topic: str, raw_payload: Any, *, stream_ts: str = "") -> None:
        """Consume a decoded/raw SignalR topic frame and update live state."""
        decoded = decode_topic_payload(topic, raw_payload)
        utc = stream_ts or utc_now_iso()
        self.event_count += 1
        self.last_event_monotonic = time.monotonic()

        if self._recording and self._recorder is not None:
            self._recorder.process(topic, raw_payload, stream_ts=stream_ts)

        if topic == "SessionInfo" and isinstance(decoded, dict):
            self.state.update("SessionInfo", decoded)
            self.session_key = derive_session_key(self.state.session_info, fallback=self.session_key)
            return

        if topic == "CarData.z" and isinstance(decoded, dict):
            self._ingest_car_data(decoded, utc)
            return

        if topic == "Position.z" and isinstance(decoded, dict):
            self._ingest_position_data(decoded, utc)
            return

        if topic == "RaceControlMessages" and isinstance(decoded, dict):
            for _, msg in _iter_indexed_items(decoded.get("Messages")):
                msg_utc = str(msg.get("Utc") or utc)
                msg_text = str(msg.get("Message") or "")
                key = (msg_utc, msg_text)
                if key in self._rc_seen:
                    continue
                self._rc_seen.add(key)
                self._race_control.append({
                    "utc": msg_utc,
                    "category": msg.get("Category"),
                    "flag": msg.get("Flag"),
                    "scope": msg.get("Scope"),
                    "sector": msg.get("Sector"),
                    "racing_number": str(msg["RacingNumber"]) if msg.get("RacingNumber") is not None else None,
                    "lap": _to_int(msg.get("Lap")),
                    "message": msg_text,
                })
            return

        if topic == "TeamRadio" and isinstance(decoded, dict):
            session_path = str(self.state.session_info.get("Path") or "").strip("/")
            for _, cap in _iter_indexed_items(decoded.get("Captures")):
                cap_utc = str(cap.get("Utc") or utc)
                rnum = str(cap.get("RacingNumber") or "")
                rel_path = str(cap.get("Path") or "")
                key = (cap_utc, rnum, rel_path)
                if key in self._radio_seen:
                    continue
                self._radio_seen.add(key)
                audio_url = f"{STATIC_BASE_URL}/{session_path}/{rel_path}" if session_path and rel_path else None
                self._team_radio.append({
                    "utc": cap_utc,
                    "racing_number": rnum,
                    "path": rel_path,
                    "audio_url": audio_url,
                })
            return

        if topic == "PitLaneTimeCollection" and isinstance(decoded, dict):
            pit_times = decoded.get("PitTimes")
            if isinstance(pit_times, dict):
                drivers = self.state.get("DriverList") or {}
                for num, entry in pit_times.items():
                    if num == "_kf" or not isinstance(entry, dict) or entry.get("_deleted"):
                        continue
                    dur = entry.get("Duration")
                    lap = _to_int(entry.get("Lap"))
                    if dur is None and lap is None:
                        continue
                    drv_info = drivers.get(str(num), {}) if isinstance(drivers, dict) else {}
                    self._pit_lane_times.append({
                        "utc": utc,
                        "racing_number": str(num),
                        "tla": drv_info.get("Tla") or str(num),
                        "duration": str(dur) if dur is not None else "--",
                        "lap": lap,
                    })
            return

        self.state.update(topic, decoded)

    def flush(self) -> None:
        if self._recording and self._recorder is not None:
            self._recorder.flush()

    def close(self) -> None:
        self.set_recording(False)

    def _ingest_car_data(self, payload: dict[str, Any], utc: str) -> None:
        entries = payload.get("Entries")
        if not isinstance(entries, list):
            return
        for entry in entries:
            if not isinstance(entry, dict):
                continue
            entry_utc = str(entry.get("Utc") or utc)
            cars = entry.get("Cars")
            if not isinstance(cars, dict):
                continue
            for num, car in cars.items():
                if not isinstance(car, dict):
                    continue
                ch = car.get("Channels")
                if not isinstance(ch, dict):
                    continue
                buf = self._telemetry.setdefault(str(num), deque(maxlen=120))
                buf.append({
                    "utc": entry_utc,
                    "rpm": _to_int(ch.get("0")) or 0,
                    "speed": _to_int(ch.get("2")) or 0,
                    "gear": _to_int(ch.get("3")) or 0,
                    "throttle": _to_int(ch.get("4")) or 0,
                    "brake": _to_int(ch.get("5")) or 0,
                    "drs": _to_int(ch.get("45")) or 0,
                })

    def _ingest_position_data(self, payload: dict[str, Any], utc: str) -> None:
        positions = payload.get("Position")
        if not isinstance(positions, list) or not positions:
            return
        latest = positions[-1]
        if not isinstance(latest, dict):
            return
        entries = latest.get("Entries")
        if not isinstance(entries, dict):
            return
        first_valid = None
        for num, coords in entries.items():
            if not isinstance(coords, dict):
                continue
            x = _to_float(coords.get("X"))
            y = _to_float(coords.get("Y"))
            if x is None or y is None:
                continue
            self._positions[str(num)] = {
                "x": x,
                "y": y,
                "z": _to_float(coords.get("Z")) or 0.0,
                "status": str(coords.get("Status") or "OnTrack"),
                "utc": str(latest.get("Timestamp") or utc),
            }
            if first_valid is None and (x != 0.0 or y != 0.0):
                first_valid = [x, y]
        if first_valid is not None:
            if not self._track_points or (
                abs(self._track_points[-1][0] - first_valid[0]) + abs(self._track_points[-1][1] - first_valid[1]) > 80.0
            ):
                self._track_points.append(first_valid)

    def build_snapshot(self, selected_telemetry_drivers: list[str] | None = None) -> dict[str, Any]:
        """Assemble a normalized pit-wall snapshot from accumulated SignalR state."""
        info = self.state.session_info
        meeting = info.get("Meeting") if isinstance(info.get("Meeting"), dict) else {}
        circuit = meeting.get("Circuit") if isinstance(meeting.get("Circuit"), dict) else {}
        country = meeting.get("Country") if isinstance(meeting.get("Country"), dict) else {}
        lap_count = self.state.get("LapCount") or {}
        clock = self.state.get("ExtrapolatedClock") or {}
        track_status_raw = self.state.get("TrackStatus") or {}
        weather_raw = self.state.get("WeatherData") or {}

        drivers_raw = self.state.get("DriverList") or {}
        timing_raw = (self.state.get("TimingData") or {}).get("Lines") or {}
        app_raw = (self.state.get("TimingAppData") or {}).get("Lines") or {}
        stats_raw = (self.state.get("TimingStats") or {}).get("Lines") or {}

        leaderboard: list[dict[str, Any]] = []
        stints_summary: list[dict[str, Any]] = []

        all_nums = set()
        if isinstance(drivers_raw, dict):
            all_nums.update(k for k in drivers_raw if k != "_kf")
        if isinstance(timing_raw, dict):
            all_nums.update(k for k in timing_raw if k != "_kf")

        for num in all_nums:
            drv = drivers_raw.get(num, {}) if isinstance(drivers_raw, dict) else {}
            line = timing_raw.get(num, {}) if isinstance(timing_raw, dict) else {}
            app = app_raw.get(num, {}) if isinstance(app_raw, dict) else {}
            stat = stats_raw.get(num, {}) if isinstance(stats_raw, dict) else {}

            pos = _to_int(line.get("Position") or stat.get("Line") or drv.get("Line")) or 99
            sectors_raw = line.get("Sectors")
            stat_best_secs = stat.get("BestSectors") if isinstance(stat, dict) else None
            drv_best_secs = self._best_sectors.setdefault(str(num), [None, None, None])

            sectors_out: list[dict[str, Any]] = []
            best_sectors_fmt: list[str] = []
            for s_idx in range(3):
                sec = None
                if isinstance(sectors_raw, list) and s_idx < len(sectors_raw):
                    sec = sectors_raw[s_idx]
                elif isinstance(sectors_raw, dict):
                    sec = sectors_raw.get(str(s_idx))
                sec = sec if isinstance(sec, dict) else {}

                stat_sec = None
                if isinstance(stat_best_secs, list) and s_idx < len(stat_best_secs):
                    stat_sec = stat_best_secs[s_idx]
                elif isinstance(stat_best_secs, dict):
                    stat_sec = stat_best_secs.get(str(s_idx))
                stat_sec = stat_sec if isinstance(stat_sec, dict) else {}

                cur_val = _extract_value(sec) or "--"
                stat_val = _extract_value(stat_sec)
                for cand in (cur_val, stat_val):
                    parsed = parse_lap_or_sector_sec(cand)
                    if parsed is not None and parsed > 5.0:
                        prev = drv_best_secs[s_idx]
                        if prev is None or parsed < prev:
                            drv_best_secs[s_idx] = parsed

                best_sectors_fmt.append(
                    _fmt_sector_time(drv_best_secs[s_idx]) if drv_best_secs[s_idx] is not None else "--"
                )

                segs = []
                for _, seg_obj in _iter_indexed_items(sec.get("Segments")):
                    st = _to_int(seg_obj.get("Status"))
                    if st is not None:
                        segs.append(st)
                sectors_out.append({
                    "value": cur_val,
                    "overall_fastest": bool(sec.get("OverallFastest")) or (_to_int(stat_sec.get("Position")) == 1),
                    "personal_fastest": bool(sec.get("PersonalFastest")),
                    "segments": segs,
                })

            stints_list: list[dict[str, Any]] = []
            for idx, st in _iter_indexed_items(app.get("Stints")):
                stints_list.append({
                    "stint_number": idx if idx is not None else len(stints_list),
                    "compound": str(st.get("Compound") or "UNKNOWN").upper(),
                    "new": bool(_to_bool_int(st.get("New"))),
                    "total_laps": _to_int(st.get("TotalLaps")) or 0,
                    "start_laps": _to_int(st.get("StartLaps")) or 0,
                })
            current_stint = stints_list[-1] if stints_list else {}

            speeds = line.get("Speeds") if isinstance(line.get("Speeds"), dict) else {}
            stat_speeds = stat.get("BestSpeeds") if isinstance(stat.get("BestSpeeds"), dict) else {}
            drv_best_spds = self._best_speeds.setdefault(str(num), {})
            for trap_key in ("I1", "I2", "FL", "ST"):
                for src_map in (stat_speeds, speeds):
                    val_int = _to_int(_extract_value(src_map.get(trap_key)))
                    if val_int is not None and val_int > 0:
                        if val_int > drv_best_spds.get(trap_key, 0):
                            drv_best_spds[trap_key] = val_int

            best_lap_obj = line.get("BestLapTime") if isinstance(line.get("BestLapTime"), dict) else {}
            stat_best_lap_obj = stat.get("PersonalBestLapTime") if isinstance(stat.get("PersonalBestLapTime"), dict) else {}
            best_lap_val = _extract_value(best_lap_obj) or _extract_value(stat_best_lap_obj) or "--"
            latest_tel = self._telemetry[num][-1] if num in self._telemetry and self._telemetry[num] else {}

            tla = str(drv.get("Tla") or num)
            colour = str(drv.get("TeamColour") or "E8002D").lstrip("#")
            team_name = str(drv.get("TeamName") or "--")
            headshot_url, team_logo = get_driver_media(
                racing_number=str(num),
                tla=tla,
                team_name=team_name,
                live_headshot=drv.get("HeadshotUrl"),
            )

            best_st_val = drv_best_spds.get("ST") or drv_best_spds.get("FL") or drv_best_spds.get("I2") or drv_best_spds.get("I1")
            speed_trap_str = str(best_st_val) if best_st_val else (_extract_value(speeds.get("ST")) or _extract_value(speeds.get("FL")) or "--")

            leaderboard.append({
                "position": pos,
                "racing_number": str(num),
                "tla": tla,
                "full_name": str(drv.get("FullName") or drv.get("BroadcastName") or tla),
                "team_name": team_name,
                "team_colour": colour,
                "headshot_url": headshot_url,
                "team_logo": team_logo,
                "gap_to_leader": "LEADER" if pos == 1 else (str(line.get("GapToLeader") or line.get("TimeDiffToFastest") or "--")),
                "interval": "--" if pos == 1 else (_extract_value(line.get("IntervalToPositionAhead")) or str(line.get("TimeDiffToPositionAhead") or "--")),
                "last_lap": _extract_value(line.get("LastLapTime")) or "--",
                "best_lap": best_lap_val,
                "is_fastest_lap": bool(best_lap_obj.get("OverallFastest")) or (_to_int(stat_best_lap_obj.get("Position")) == 1),
                "sectors": sectors_out,
                "best_sectors": best_sectors_fmt,
                "best_speeds": dict(drv_best_spds),
                "speed_trap": speed_trap_str,
                "compound": current_stint.get("compound", "UNKNOWN"),
                "tyre_age": current_stint.get("total_laps", 0),
                "new_tyre": current_stint.get("new", True),
                "pit_stops": _to_int(line.get("NumberOfPitStops")) or max(0, len(stints_list) - 1),
                "in_pit": bool(line.get("InPit")),
                "pit_out": bool(line.get("PitOut")),
                "retired": bool(line.get("Retired")),
                "stopped": bool(line.get("Stopped")),
                "laps": _to_int(line.get("NumberOfLaps")) or 0,
                "speed": latest_tel.get("speed", 0),
                "drs": latest_tel.get("drs", 0),
            })

            stints_summary.append({
                "racing_number": str(num),
                "tla": tla,
                "team_name": team_name,
                "team_colour": colour,
                "headshot_url": headshot_url,
                "team_logo": team_logo,
                "position": pos,
                "stints": stints_list,
            })

        leaderboard.sort(key=lambda r: (r["position"], r["racing_number"]))
        stints_summary.sort(key=lambda r: (r["position"], r["racing_number"]))

        by_num_lb = {r["racing_number"]: r for r in leaderboard}
        positions_out: list[dict[str, Any]] = []
        for num, pos_data in self._positions.items():
            lb = by_num_lb.get(num, {})
            positions_out.append({
                "racing_number": num,
                "tla": lb.get("tla", num),
                "team_colour": lb.get("team_colour", "E8002D"),
                "headshot_url": lb.get("headshot_url"),
                "team_logo": lb.get("team_logo"),
                "position": lb.get("position", 99),
                "x": pos_data["x"],
                "y": pos_data["y"],
                "status": pos_data["status"],
                "speed": lb.get("speed", 0),
                "compound": lb.get("compound", "UNKNOWN"),
            })

        target_nums = (
            selected_telemetry_drivers[:2]
            if selected_telemetry_drivers
            else [r["racing_number"] for r in leaderboard[:2]]
        )
        telemetry_map = {
            num: list(self._telemetry[num])
            for num in target_nums
            if num in self._telemetry
        }

        circuit_id_resolved, fallback_points = _resolve_circuit_meta(
            str(circuit.get("ShortName") or ""),
            str(meeting.get("Name") or ""),
        )
        track_points_out = list(self._track_points) if self._track_points else fallback_points

        positions_estimated = False
        telemetry_estimated = False
        if len(track_points_out) >= 6 and leaderboard:
            need_positions = len(positions_out) == 0
            need_tel = any(num not in telemetry_map or len(telemetry_map[num]) < 2 for num in target_nums)
            if need_positions or need_tel:
                pts, cum_dist, curvatures, total_dist = _build_track_profile(track_points_out)
                now_wall = time.time()
                now_iso = utc_now_iso()
                synth_speeds: dict[str, tuple[int, int]] = {}
                for row in leaderboard:
                    rnum = row["racing_number"]
                    lap_sec = parse_lap_or_sector_sec(row.get("best_lap")) or 87.5
                    lap_sec = max(70.0, min(120.0, lap_sec))
                    pos_rank = max(1, min(22, int(row.get("position") or 99)))
                    gap_parsed = parse_lap_or_sector_sec(str(row.get("gap_to_leader") or "").lstrip("+"))
                    offset_laps = (gap_parsed / lap_sec) if gap_parsed is not None else ((pos_rank - 1) * 0.032)
                    in_pit_flag = bool(row.get("in_pit") or row.get("retired") or row.get("stopped"))
                    frac = 0.985 if in_pit_flag else ((now_wall / lap_sec - offset_laps) % 1.0)
                    sx, sy, curv = sample_track_profile(pts, cum_dist, curvatures, total_dist, frac)

                    try:
                        top_spd = int(row.get("speed_trap") or 324)
                        if top_spd < 240:
                            top_spd = 324
                    except (TypeError, ValueError):
                        top_spd = 324

                    sample_vals = compute_telemetry_from_curvature(
                        curv,
                        top_speed=top_spd,
                        in_pit=in_pit_flag,
                        in_drs=(pos_rank > 1 and (parse_lap_or_sector_sec(str(row.get("interval") or "").lstrip("+")) or 9.9) < 1.0),
                    )
                    synth_speeds[rnum] = (sample_vals["speed"], sample_vals["drs"])

                    if need_positions:
                        positions_out.append({
                            "racing_number": rnum,
                            "tla": row["tla"],
                            "team_colour": row["team_colour"],
                            "headshot_url": row.get("headshot_url"),
                            "team_logo": row.get("team_logo"),
                            "position": pos_rank,
                            "x": round(sx, 5),
                            "y": round(sy, 5),
                            "status": "Pit" if in_pit_flag else "OnTrack",
                            "speed": sample_vals["speed"],
                            "compound": row.get("compound", "UNKNOWN"),
                        })

                    if rnum in target_nums and (rnum not in telemetry_map or len(telemetry_map[rnum]) < 2):
                        buf = self._synth_telemetry.setdefault(rnum, deque(maxlen=64))
                        if len(buf) < 40:
                            buf.clear()
                            for back in range(47, -1, -1):
                                hist_frac = frac if in_pit_flag else ((frac - back * 0.0045) % 1.0)
                                _, _, hcurv = sample_track_profile(pts, cum_dist, curvatures, total_dist, hist_frac)
                                hvals = compute_telemetry_from_curvature(hcurv, top_speed=top_spd, in_pit=in_pit_flag)
                                buf.append({"utc": now_iso, **hvals})
                        else:
                            buf.append({"utc": now_iso, **sample_vals})
                        telemetry_map[rnum] = list(buf)
                        telemetry_estimated = True

                if need_positions:
                    positions_estimated = True
                for row in leaderboard:
                    if row["speed"] == 0 and row["racing_number"] in synth_speeds:
                        row["speed"], row["drs"] = synth_speeds[row["racing_number"]]

        session_bests = compute_session_bests(leaderboard)
        session_path = str(info.get("Path") or "").strip("/")
        radio_out: list[dict[str, Any]] = []
        for item in reversed(self._team_radio):
            rnum = item.get("racing_number", "")
            lb = by_num_lb.get(rnum, {})
            audio_url = item.get("audio_url")
            if not audio_url and session_path and item.get("path"):
                audio_url = f"{STATIC_BASE_URL}/{session_path}/{item['path']}"
            radio_out.append({
                "utc": item.get("utc", ""),
                "racing_number": rnum,
                "tla": lb.get("tla") or rnum,
                "full_name": lb.get("full_name") or f"Car #{rnum}",
                "team_name": lb.get("team_name") or "--",
                "team_colour": lb.get("team_colour") or "E8002D",
                "headshot_url": lb.get("headshot_url"),
                "path": item.get("path", ""),
                "audio_url": audio_url,
                "transcript": item.get("transcript"),
            })
            if len(radio_out) >= 15:
                break

        drs_enabled = False
        sc_active = False
        for rc in self._race_control:
            cat = str(rc.get("category") or "")
            msg = str(rc.get("message") or "").upper()
            flag = str(rc.get("flag") or "").upper()
            if cat == "Drs" or "DRS" in msg:
                if "ENABLED" in msg or flag == "ENABLED":
                    drs_enabled = True
                elif "DISABLED" in msg or flag == "DISABLED":
                    drs_enabled = False
            if cat == "SafetyCar":
                if "DEPLOYED" in msg:
                    sc_active = True
                elif "IN THIS LAP" in msg or "WITHDRAWN" in msg or "ENDING" in msg:
                    sc_active = False

        return {
            "source": "signalr",
            "mode": "signalr",
            "is_live": True,
            "recording": self._recording,
            "positions_estimated": positions_estimated,
            "telemetry_estimated": telemetry_estimated,
            "circuit_id": circuit_id_resolved,
            "session": {
                "session_key": self.session_key or "live",
                "meeting_name": str(meeting.get("Name") or "Formula 1 Live Session"),
                "circuit": str(circuit.get("ShortName") or ""),
                "country": str(country.get("Name") or ""),
                "session_name": str(info.get("Name") or "Live Timing"),
                "session_type": str(info.get("Type") or ""),
                "current_lap": _to_int(lap_count.get("CurrentLap")),
                "total_laps": _to_int(lap_count.get("TotalLaps")),
                "clock": str(clock.get("Remaining") or "--:--:--"),
            },
            "track_status": {
                "status": str(track_status_raw.get("Status") or "1"),
                "message": str(track_status_raw.get("Message") or "AllClear"),
            },
            "weather": {
                "air_temp": _to_float(weather_raw.get("AirTemp")),
                "track_temp": _to_float(weather_raw.get("TrackTemp")),
                "humidity": _to_float(weather_raw.get("Humidity")),
                "pressure": _to_float(weather_raw.get("Pressure")),
                "rainfall": _to_int(weather_raw.get("Rainfall")),
                "wind_direction": _to_float(weather_raw.get("WindDirection")),
                "wind_speed": _to_float(weather_raw.get("WindSpeed")),
            } if weather_raw else None,
            "drs_enabled": drs_enabled,
            "safety_car": sc_active,
            "track_points": track_points_out,
            "positions": positions_out,
            "leaderboard": leaderboard,
            "session_bests": session_bests,
            "stints": stints_summary,
            "pit_lane_times": list(reversed(self._pit_lane_times))[:15],
            "race_control": list(reversed(self._race_control))[:25],
            "team_radio": radio_out,
            "telemetry": telemetry_map,
            "selected_drivers": target_nums,
            "updated_utc": utc_now_iso(),
        }


class LiveTimingHub:
    """Orchestrates SignalR Core -> OpenF1 -> SQLite Replay / Simulator fallback and WS fan-out."""

    def __init__(
        self,
        *,
        db_path: Path = Path("data/f1_timing.db"),
        raw_dir: Path = Path("data/raw"),
        enable_signalr: bool = True,
        serverless: bool = False,
    ) -> None:
        self.db_path = Path(db_path)
        self.raw_dir = Path(raw_dir)
        self._enable_signalr = enable_signalr
        self._serverless = serverless
        self._last_sim_tick = time.monotonic()

        self._mode: str = "auto"  # auto | signalr | openf1 | replay | simulator
        self._active_source: str = "simulator"
        self._replay_session_key: str | None = None

        self.adapter = LivePipelineAdapter(db_path=self.db_path, raw_dir=self.raw_dir)
        self.simulator = RaceSimulator(circuit_id="yas_marina")
        self._openf1_snapshot: dict[str, Any] | None = None
        self._openf1_last_fetch: float = 0.0
        self._signalr_last_fetch: float = 0.0
        self._signalr_lock = asyncio.Lock()

        self._clients: dict[WebSocket, list[str]] = {}
        self._stop_event = asyncio.Event()
        self._tasks: list[asyncio.Task[Any]] = []
        self._http: aiohttp.ClientSession | None = None
        self._started_at = time.monotonic()

    @property
    def mode(self) -> str:
        return self._mode

    @property
    def active_source(self) -> str:
        return self._active_source

    async def start(self, http_session: aiohttp.ClientSession) -> None:
        """Start background SignalR worker and 4 Hz broadcast loop."""
        self._http = http_session
        self._stop_event.clear()
        self._started_at = time.monotonic()
        if self._enable_signalr and not self._serverless:
            self._tasks.append(asyncio.create_task(self._signalr_worker(), name="signalr_worker"))
        if not self._serverless:
            self._tasks.append(asyncio.create_task(self._broadcast_loop(), name="live_broadcast_loop"))

    async def stop(self) -> None:
        """Stop all background tasks and close recorder cleanly."""
        self._stop_event.set()
        for task in self._tasks:
            task.cancel()
        if self._tasks:
            await asyncio.gather(*self._tasks, return_exceptions=True)
        self._tasks.clear()
        self.adapter.close()

    async def _signalr_worker(self) -> None:
        client = F1SignalRClient(topics=ALL_TOPICS)
        try:
            await client.connect_and_stream(self.adapter, self._stop_event)  # type: ignore[arg-type]
        except asyncio.CancelledError:
            raise
        except Exception as exc:
            logger.warning("SignalR worker exited: %s", exc)

    async def _fetch_openf1_snapshot(self) -> dict[str, Any] | None:
        """Poll OpenF1 public API gently (at most once every 12s) as Tier-2 fallback."""
        now = time.monotonic()
        if self._openf1_snapshot is not None and (now - self._openf1_last_fetch) < 12.0:
            return self._openf1_snapshot
        if self._http is None:
            return None

        self._openf1_last_fetch = now
        try:
            async with self._http.get(
                f"{OPENF1_BASE}/sessions",
                params={"session_key": "latest"},
                timeout=aiohttp.ClientTimeout(total=6),
            ) as resp:
                if resp.status != 200:
                    return self._openf1_snapshot
                sessions = await resp.json()
            if not isinstance(sessions, list) or not sessions:
                return None

            sess = sessions[0]
            skey = sess.get("session_key")
            if not skey:
                return None

            async def _get(ep: str) -> list[dict[str, Any]]:
                try:
                    async with self._http.get(  # type: ignore[union-attr]
                        f"{OPENF1_BASE}/{ep}",
                        params={"session_key": skey},
                        timeout=aiohttp.ClientTimeout(total=6),
                    ) as r:
                        if r.status != 200:
                            return []
                        data = await r.json()
                        return data if isinstance(data, list) else []
                except Exception:
                    return []

            drivers, positions, intervals, laps, stints, pits, weather, rc, radio = await asyncio.gather(
                _get("drivers"),
                _get("position"),
                _get("intervals"),
                _get("laps"),
                _get("stints"),
                _get("pit"),
                _get("weather"),
                _get("race_control"),
                _get("team_radio"),
            )

            if not positions and not laps:
                return None

            drv_map = {str(d.get("driver_number")): d for d in drivers if d.get("driver_number") is not None}
            pos_map: dict[str, dict[str, Any]] = {}
            for p in positions:
                n = str(p.get("driver_number"))
                if n not in pos_map or str(p.get("date", "")) > str(pos_map[n].get("date", "")):
                    pos_map[n] = p
            iv_map = {str(i.get("driver_number")): i for i in intervals if i.get("driver_number") is not None}
            lap_map: dict[str, dict[str, Any]] = {}
            for lp in laps:
                n = str(lp.get("driver_number"))
                if n not in lap_map or (lp.get("lap_number") or 0) > (lap_map[n].get("lap_number") or 0):
                    lap_map[n] = lp
            stints_by_drv: dict[str, list[dict[str, Any]]] = {}
            for st in stints:
                n = str(st.get("driver_number"))
                stints_by_drv.setdefault(n, []).append({
                    "stint_number": (st.get("stint_number") or 1) - 1,
                    "compound": str(st.get("compound") or "UNKNOWN").upper(),
                    "new": (st.get("tyre_age_at_start") or 0) == 0,
                    "total_laps": max(1, (st.get("lap_end") or st.get("lap_start") or 1) - (st.get("lap_start") or 1) + 1),
                    "start_laps": st.get("tyre_age_at_start") or 0,
                })
            pit_counts: dict[str, int] = {}
            for pt in pits:
                n = str(pt.get("driver_number"))
                pit_counts[n] = pit_counts.get(n, 0) + 1

            def _fmt_sec(v: Any) -> str:
                if isinstance(v, (int, float)):
                    if v >= 60:
                        return f"{int(v // 60)}:{(v % 60):06.3f}"
                    return f"{v:.3f}"
                return "--"

            ranked = sorted(pos_map.values(), key=lambda x: x.get("position") or 99)
            leaderboard = []
            stints_summary = []
            for p in ranked:
                n = str(p.get("driver_number"))
                d = drv_map.get(n, {})
                iv = iv_map.get(n, {})
                lp = lap_map.get(n, {})
                st_list = stints_by_drv.get(n, [])
                cur_st = st_list[-1] if st_list else {}
                pos = int(p.get("position") or 99)
                colour = str(d.get("team_colour") or "E8002D").lstrip("#")
                tla_val = d.get("name_acronym") or n
                team_val = d.get("team_name") or "--"
                headshot_url, team_logo = get_driver_media(
                    racing_number=n,
                    tla=tla_val,
                    team_name=team_val,
                    live_headshot=d.get("headshot_url"),
                )
                leaderboard.append({
                    "position": pos,
                    "racing_number": n,
                    "tla": tla_val,
                    "full_name": d.get("full_name") or n,
                    "team_name": team_val,
                    "team_colour": colour,
                    "headshot_url": headshot_url,
                    "team_logo": team_logo,
                    "gap_to_leader": "LEADER" if pos == 1 else (f"+{iv['gap_to_leader']}" if iv.get("gap_to_leader") is not None else "--"),
                    "interval": "--" if pos == 1 else (f"+{iv['interval']}" if iv.get("interval") is not None else "--"),
                    "last_lap": _fmt_sec(lp.get("lap_duration")),
                    "best_lap": _fmt_sec(lp.get("lap_duration")),
                    "is_fastest_lap": False,
                    "sectors": [
                        {"value": _fmt_sec(lp.get("duration_sector_1")), "overall_fastest": False, "personal_fastest": False, "segments": []},
                        {"value": _fmt_sec(lp.get("duration_sector_2")), "overall_fastest": False, "personal_fastest": False, "segments": []},
                        {"value": _fmt_sec(lp.get("duration_sector_3")), "overall_fastest": False, "personal_fastest": False, "segments": []},
                    ],
                    "speed_trap": str(lp.get("st_speed") or "--"),
                    "compound": cur_st.get("compound", "UNKNOWN"),
                    "tyre_age": cur_st.get("total_laps", 0),
                    "new_tyre": cur_st.get("new", True),
                    "pit_stops": pit_counts.get(n, 0),
                    "in_pit": False,
                    "pit_out": False,
                    "retired": False,
                    "stopped": False,
                    "laps": lp.get("lap_number") or 0,
                    "speed": lp.get("st_speed") or 0,
                    "drs": 0,
                })
                stints_summary.append({
                    "racing_number": n,
                    "tla": tla_val,
                    "team_name": team_val,
                    "team_colour": colour,
                    "headshot_url": headshot_url,
                    "team_logo": team_logo,
                    "position": pos,
                    "stints": st_list,
                })

            w = weather[-1] if weather else None
            circuits = load_circuits_data()
            short = str(sess.get("circuit_short_name") or "").lower().replace(" ", "_")
            track_pts = circuits.get(short, {}).get("points", [])

            self._openf1_snapshot = {
                "source": "openf1",
                "mode": self._mode,
                "is_live": False,
                "recording": self.adapter.recording,
                "circuit_id": short or "openf1",
                "session": {
                    "session_key": str(skey),
                    "meeting_name": f"{sess.get('country_name', '')} {sess.get('session_name', '')}".strip(),
                    "circuit": sess.get("circuit_short_name") or "",
                    "country": sess.get("country_name") or "",
                    "session_name": sess.get("session_name") or "Session",
                    "session_type": sess.get("session_type") or "",
                    "current_lap": max((r["laps"] for r in leaderboard), default=None),
                    "total_laps": None,
                    "clock": "--:--:--",
                },
                "track_status": {"status": "1", "message": "AllClear"},
                "weather": {
                    "air_temp": w.get("air_temperature"),
                    "track_temp": w.get("track_temperature"),
                    "humidity": w.get("humidity"),
                    "pressure": w.get("pressure"),
                    "rainfall": w.get("rainfall"),
                    "wind_direction": w.get("wind_direction"),
                    "wind_speed": w.get("wind_speed"),
                } if w else None,
                "drs_enabled": True,
                "safety_car": False,
                "track_points": track_pts,
                "positions": [],
                "leaderboard": leaderboard,
                "stints": stints_summary,
                "pit_lane_times": [
                    {
                        "utc": pt.get("date") or "",
                        "racing_number": str(pt.get("driver_number") or ""),
                        "tla": drv_map.get(str(pt.get("driver_number")), {}).get("name_acronym") or str(pt.get("driver_number")),
                        "duration": str(pt.get("pit_duration") or "--"),
                        "lap": pt.get("lap_number"),
                    }
                    for pt in reversed(pits[-15:])
                ],
                "race_control": [
                    {
                        "utc": r.get("date") or "",
                        "category": r.get("category"),
                        "flag": r.get("flag"),
                        "scope": r.get("scope"),
                        "racing_number": str(r["driver_number"]) if r.get("driver_number") is not None else None,
                        "lap": r.get("lap_number"),
                        "message": r.get("message") or "",
                    }
                    for r in reversed(rc[-25:])
                ],
                "team_radio": [
                    {
                        "utc": r.get("date") or "",
                        "racing_number": str(r.get("driver_number") or ""),
                        "path": r.get("recording_url") or "",
                        "audio_url": r.get("recording_url"),
                    }
                    for r in reversed(radio[-15:])
                ],
                "telemetry": {},
                "selected_drivers": [r["racing_number"] for r in leaderboard[:2]],
                "updated_utc": utc_now_iso(),
            }
            return self._openf1_snapshot
        except Exception as exc:
            logger.debug("OpenF1 fallback fetch failed: %s", exc)
            return self._openf1_snapshot

    def _load_sqlite_replay_snapshot(self, session_key: str | None = None) -> dict[str, Any] | None:
        """Build a snapshot from a previously captured SQLite session in ``data/f1_timing.db``."""
        if not self.db_path.exists():
            return None
        try:
            conn = sqlite3.connect(self.db_path)
            conn.row_factory = sqlite3.Row
            try:
                if session_key:
                    sess = conn.execute("SELECT * FROM sessions WHERE session_key = ?", (session_key,)).fetchone()
                else:
                    sess = conn.execute("SELECT * FROM sessions ORDER BY created_at DESC LIMIT 1").fetchone()
                if sess is None:
                    return None
                skey = sess["session_key"]
                drivers = {
                    r["racing_number"]: dict(r)
                    for r in conn.execute("SELECT * FROM drivers WHERE session_key = ?", (skey,))
                }
                timing_rows = conn.execute(
                    """
                    SELECT t.* FROM timing_updates t
                    INNER JOIN (
                        SELECT racing_number, MAX(id) AS max_id
                        FROM timing_updates WHERE session_key = ?
                        GROUP BY racing_number
                    ) latest ON t.id = latest.max_id
                    """,
                    (skey,),
                ).fetchall()
                stint_rows = conn.execute(
                    "SELECT * FROM tire_stints WHERE session_key = ? ORDER BY racing_number, stint_number, id",
                    (skey,),
                ).fetchall()
                weather = conn.execute(
                    "SELECT * FROM weather WHERE session_key = ? ORDER BY id DESC LIMIT 1",
                    (skey,),
                ).fetchone()
                rc_rows = conn.execute(
                    "SELECT * FROM race_control WHERE session_key = ? ORDER BY id DESC LIMIT 25",
                    (skey,),
                ).fetchall()
                pit_rows = conn.execute(
                    "SELECT * FROM pit_lane_times WHERE session_key = ? ORDER BY id DESC LIMIT 15",
                    (skey,),
                ).fetchall()
                pos_rows = conn.execute(
                    """
                    SELECT p.* FROM car_positions p
                    INNER JOIN (
                        SELECT racing_number, MAX(id) AS max_id
                        FROM car_positions WHERE session_key = ?
                        GROUP BY racing_number
                    ) latest ON p.id = latest.max_id
                    """,
                    (skey,),
                ).fetchall()
            finally:
                conn.close()

            stints_by_drv: dict[str, dict[int, dict[str, Any]]] = {}
            for sr in stint_rows:
                n = sr["racing_number"]
                idx = sr["stint_number"] or 0
                stints_by_drv.setdefault(n, {})[idx] = {
                    "stint_number": idx,
                    "compound": (sr["compound"] or "UNKNOWN").upper(),
                    "new": bool(sr["new_tyre"]),
                    "total_laps": sr["total_laps"] or 0,
                    "start_laps": sr["start_laps"] or 0,
                }

            leaderboard = []
            stints_summary = []
            for tr in timing_rows:
                n = tr["racing_number"]
                d = drivers.get(n, {})
                pos = _to_int(tr["position"]) or 99
                st_list = [stints_by_drv.get(n, {})[k] for k in sorted(stints_by_drv.get(n, {}))]
                cur_st = st_list[-1] if st_list else {}
                colour = str(d.get("team_colour") or "E8002D").lstrip("#")
                tla_val = d.get("tla") or n
                team_val = d.get("team_name") or "--"
                headshot_url, team_logo = get_driver_media(
                    racing_number=n,
                    tla=tla_val,
                    team_name=team_val,
                    live_headshot=d.get("headshot_url"),
                )
                leaderboard.append({
                    "position": pos,
                    "racing_number": n,
                    "tla": tla_val,
                    "full_name": d.get("full_name") or n,
                    "team_name": team_val,
                    "team_colour": colour,
                    "headshot_url": headshot_url,
                    "team_logo": team_logo,
                    "gap_to_leader": "LEADER" if pos == 1 else (tr["gap_to_leader"] or "--"),
                    "interval": "--" if pos == 1 else (tr["interval_to_ahead"] or "--"),
                    "last_lap": tr["last_lap_time"] or "--",
                    "best_lap": tr["best_lap_time"] or "--",
                    "is_fastest_lap": False,
                    "sectors": [
                        {"value": tr["sector1"] or "--", "overall_fastest": False, "personal_fastest": False, "segments": []},
                        {"value": tr["sector2"] or "--", "overall_fastest": False, "personal_fastest": False, "segments": []},
                        {"value": tr["sector3"] or "--", "overall_fastest": False, "personal_fastest": False, "segments": []},
                    ],
                    "speed_trap": tr["speed_st"] or tr["speed_fl"] or "--",
                    "compound": cur_st.get("compound", "UNKNOWN"),
                    "tyre_age": cur_st.get("total_laps", 0),
                    "new_tyre": cur_st.get("new", True),
                    "pit_stops": tr["number_of_pit_stops"] or 0,
                    "in_pit": bool(tr["in_pit"]),
                    "pit_out": bool(tr["pit_out"]),
                    "retired": bool(tr["retired"]),
                    "stopped": bool(tr["stopped"]),
                    "laps": tr["number_of_laps"] or 0,
                    "speed": 0,
                    "drs": 0,
                })
                stints_summary.append({
                    "racing_number": n,
                    "tla": tla_val,
                    "team_name": team_val,
                    "team_colour": colour,
                    "headshot_url": headshot_url,
                    "team_logo": team_logo,
                    "position": pos,
                    "stints": st_list,
                })
            leaderboard.sort(key=lambda r: (r["position"], r["racing_number"]))
            stints_summary.sort(key=lambda r: (r["position"], r["racing_number"]))
            by_num = {r["racing_number"]: r for r in leaderboard}

            return {
                "source": "sqlite_replay",
                "mode": self._mode,
                "is_live": False,
                "recording": self.adapter.recording,
                "circuit_id": str(sess["circuit"] or "replay").lower().replace(" ", "_"),
                "session": {
                    "session_key": skey,
                    "meeting_name": sess["meeting_name"] or "Recorded Session",
                    "circuit": sess["circuit"] or "",
                    "country": sess["country"] or "",
                    "session_name": sess["session_name"] or "Replay",
                    "session_type": sess["session_type"] or "",
                    "current_lap": max((r["laps"] for r in leaderboard), default=None),
                    "total_laps": None,
                    "clock": "REPLAY",
                },
                "track_status": {"status": "1", "message": "AllClear"},
                "weather": dict(weather) if weather else None,
                "drs_enabled": False,
                "safety_car": False,
                "track_points": [],
                "positions": [
                    {
                        "racing_number": pr["racing_number"],
                        "tla": by_num.get(pr["racing_number"], {}).get("tla", pr["racing_number"]),
                        "team_colour": by_num.get(pr["racing_number"], {}).get("team_colour", "E8002D"),
                        "position": by_num.get(pr["racing_number"], {}).get("position", 99),
                        "x": pr["x"],
                        "y": pr["y"],
                        "status": pr["status"] or "OnTrack",
                        "speed": 0,
                        "compound": by_num.get(pr["racing_number"], {}).get("compound", "UNKNOWN"),
                    }
                    for pr in pos_rows
                    if pr["x"] is not None and pr["y"] is not None
                ],
                "leaderboard": leaderboard,
                "stints": stints_summary,
                "pit_lane_times": [dict(r) for r in pit_rows],
                "race_control": [dict(r) for r in rc_rows],
                "team_radio": [],
                "telemetry": {},
                "selected_drivers": [r["racing_number"] for r in leaderboard[:2]],
                "updated_utc": utc_now_iso(),
            }
        except Exception as exc:
            logger.warning("SQLite replay load failed: %s", exc)
            return None

    def _advance_simulator_if_serverless(self) -> None:
        """Advance simulator smoothly on demand when running without background loops."""
        if not self._serverless:
            return
        now = time.monotonic()
        dt = min(max(now - self._last_sim_tick, 0.25), 5.0)
        self._last_sim_tick = now
        steps = max(1, min(20, int(round(dt / 0.25))))
        for _ in range(steps):
            self.simulator.step(0.25)

    def _signalr_session_is_live_or_recent(self) -> bool:
        """Check whether the SignalR session snapshot represents a live or recent (<4h) F1 session."""
        if not self.adapter.has_active_data():
            return False
        info = self.adapter.state.session_info or {}
        ss = self.adapter.state.get("SessionStatus")
        status = str((ss.get("Status") if isinstance(ss, dict) else None) or info.get("SessionStatus") or "")
        if status in {"Started", "Active", "Aborted", "Suspended", "Inactive"}:
            return True

        end_raw = info.get("EndDate")
        if isinstance(end_raw, str) and end_raw.strip():
            try:
                end_dt = datetime.fromisoformat(end_raw.strip().replace("Z", "+00:00"))
                if end_dt.tzinfo is None:
                    gmt_raw = str(info.get("GmtOffset") or "00:00:00").strip()
                    sign = -1 if gmt_raw.startswith("-") else 1
                    parts = [int(p) for p in gmt_raw.lstrip("+-").split(":")[:3]]
                    hrs = parts[0] if len(parts) > 0 else 0
                    mins = parts[1] if len(parts) > 1 else 0
                    secs = parts[2] if len(parts) > 2 else 0
                    offset = timezone(sign * timedelta(hours=hrs, minutes=mins, seconds=secs))
                    end_dt = end_dt.replace(tzinfo=offset)
                age_sec = (datetime.now(timezone.utc) - end_dt.astimezone(timezone.utc)).total_seconds()
                if -7200 <= age_sec <= 4 * 3600:
                    return True
            except Exception:
                pass
        return False

    async def _fetch_signalr_snapshot(self, *, force: bool = False) -> bool:
        """Perform a fast one-shot SignalR Core handshake + Subscribe snapshot for serverless requests."""
        if not force and self.adapter.has_active_data() and (time.monotonic() - self._signalr_last_fetch) < 2.0:
            return True

        async with self._signalr_lock:
            if not force and self.adapter.has_active_data() and (time.monotonic() - self._signalr_last_fetch) < 2.0:
                return True

            own_session = self._http is None or self._http.closed
            http = aiohttp.ClientSession(headers=DEFAULT_HEADERS) if own_session else self._http
            assert http is not None
            try:
                async with http.post(
                    f"{SIGNALR_BASE_URL}/negotiate",
                    params={"negotiateVersion": "1"},
                    headers=DEFAULT_HEADERS,
                    timeout=aiohttp.ClientTimeout(total=4),
                ) as resp:
                    if resp.status != 200:
                        return self.adapter.has_active_data()
                    neg = await resp.json()

                token = neg.get("connectionToken")
                ws_url = f"{SIGNALR_WS_URL}?{urlencode({'id': token})}" if token else SIGNALR_WS_URL
                async with http.ws_connect(
                    ws_url,
                    headers=DEFAULT_HEADERS,
                    timeout=aiohttp.ClientTimeout(total=5),
                    max_msg_size=0,
                ) as ws:
                    await ws.send_str(json.dumps({"protocol": "json", "version": 1}) + SIGNALR_RECORD_SEPARATOR)
                    await ws.receive(timeout=3)
                    await ws.send_str(
                        json.dumps({
                            "type": 1,
                            "invocationId": "1",
                            "target": "Subscribe",
                            "arguments": [list(ALL_TOPICS)],
                        }) + SIGNALR_RECORD_SEPARATOR
                    )

                    deadline = time.monotonic() + 4.0
                    while time.monotonic() < deadline:
                        rem = max(0.2, deadline - time.monotonic())
                        msg = await ws.receive(timeout=rem)
                        if msg.type != aiohttp.WSMsgType.TEXT:
                            if msg.type in (aiohttp.WSMsgType.CLOSE, aiohttp.WSMsgType.CLOSED, aiohttp.WSMsgType.ERROR):
                                break
                            continue
                        for raw_frame in msg.data.split(SIGNALR_RECORD_SEPARATOR):
                            if not raw_frame.strip():
                                continue
                            obj = json.loads(raw_frame)
                            if obj.get("type") == 3 and isinstance(obj.get("result"), dict):
                                for topic, payload in obj["result"].items():
                                    self.adapter.process(topic, payload)
                                self._signalr_last_fetch = time.monotonic()
                                return self.adapter.has_active_data()
                            if obj.get("type") == 1 and obj.get("target") == "feed" and isinstance(obj.get("arguments"), list):
                                args = obj["arguments"]
                                if len(args) >= 2:
                                    stream_ts = str(args[2]) if len(args) >= 3 and args[2] is not None else ""
                                    self.adapter.process(str(args[0]), args[1], stream_ts=stream_ts)
            except asyncio.CancelledError:
                raise
            except Exception as exc:
                logger.debug("One-shot SignalR snapshot failed: %s", exc)
            finally:
                if own_session:
                    await http.close()

        return self.adapter.has_active_data()

    async def get_snapshot(self, selected_drivers: list[str] | None = None) -> dict[str, Any]:
        """Resolve the best available live snapshot according to current mode & 3-tier fallback."""
        if self._mode == "signalr":
            if self._serverless:
                await self._fetch_signalr_snapshot()
            self._active_source = "signalr"
            snap = self.adapter.build_snapshot(selected_drivers)
            snap["mode"] = "signalr"
            return snap

        if self._mode == "openf1":
            of1 = await self._fetch_openf1_snapshot()
            if of1 is not None:
                self._active_source = "openf1"
                return of1
            self._active_source = "simulator"
            self._advance_simulator_if_serverless()
            snap = self.simulator.build_snapshot(selected_drivers)
            snap["mode"] = "openf1"
            snap["fallback_reason"] = "OpenF1 unavailable — running simulator fallback"
            return snap

        if self._mode == "replay":
            rep = self._load_sqlite_replay_snapshot(self._replay_session_key)
            if rep is not None:
                self._active_source = "sqlite_replay"
                return rep
            self._active_source = "simulator"
            self._advance_simulator_if_serverless()
            snap = self.simulator.build_snapshot(selected_drivers)
            snap["mode"] = "replay"
            snap["fallback_reason"] = "No recorded sessions in SQLite — running simulator fallback"
            return snap

        if self._mode == "simulator":
            self._active_source = "simulator"
            self._advance_simulator_if_serverless()
            snap = self.simulator.build_snapshot(selected_drivers)
            snap["mode"] = "simulator"
            snap["recording"] = self.adapter.recording
            return snap

        # AUTO mode: Tier 1 SignalR -> Tier 2 OpenF1 -> Tier 3 Simulator
        if self._serverless:
            await self._fetch_signalr_snapshot()

        if self.adapter.has_active_data() and (not self._serverless or self._signalr_session_is_live_or_recent()):
            self._active_source = "signalr"
            snap = self.adapter.build_snapshot(selected_drivers)
            snap["mode"] = "auto"
            return snap

        if not self._serverless:
            of1 = await self._fetch_openf1_snapshot()
            if of1 is not None and of1.get("leaderboard"):
                self._active_source = "openf1"
                of1["mode"] = "auto"
                return of1

        self._active_source = "simulator"
        self._advance_simulator_if_serverless()
        snap = self.simulator.build_snapshot(selected_drivers)
        snap["mode"] = "auto"
        snap["recording"] = self.adapter.recording
        snap["fallback_reason"] = "No live F1 session active — Pit-Wall Simulator engaged"
        return snap

    async def set_mode(
        self,
        *,
        mode: str | None = None,
        circuit_id: str | None = None,
        session_key: str | None = None,
        recording: bool | None = None,
    ) -> dict[str, Any]:
        """Update active mode, simulator circuit, replay session, or SQLite recording."""
        if mode in {"auto", "signalr", "openf1", "replay", "simulator"}:
            self._mode = mode
        if circuit_id:
            self.simulator.set_circuit(circuit_id)
        if session_key is not None:
            self._replay_session_key = session_key
        if recording is not None:
            self.adapter.set_recording(recording)
        return await self.get_snapshot()

    async def register_ws(self, ws: WebSocket) -> None:
        await ws.accept()
        self._clients[ws] = []
        snap = await self.get_snapshot()
        await ws.send_text(json.dumps({"type": "snapshot", "data": snap}, separators=(",", ":")))

    def unregister_ws(self, ws: WebSocket) -> None:
        self._clients.pop(ws, None)

    async def handle_ws_message(self, ws: WebSocket, raw: str) -> None:
        try:
            msg = json.loads(raw)
        except Exception:
            return
        if not isinstance(msg, dict):
            return
        action = msg.get("action")
        if action == "select_telemetry":
            drivers = msg.get("drivers")
            if isinstance(drivers, list):
                self._clients[ws] = [str(d) for d in drivers[:2]]
                snap = await self.get_snapshot(self._clients[ws])
                await ws.send_text(json.dumps({"type": "snapshot", "data": snap}, separators=(",", ":")))
        elif action == "set_mode":
            await self.set_mode(
                mode=msg.get("mode"),
                circuit_id=msg.get("circuit_id"),
                session_key=msg.get("session_key"),
                recording=msg.get("recording"),
            )
            snap = await self.get_snapshot(self._clients.get(ws))
            await ws.send_text(json.dumps({"type": "snapshot", "data": snap}, separators=(",", ":")))
        elif action == "toggle_recording":
            self.adapter.set_recording(bool(msg.get("enabled")))
            snap = await self.get_snapshot(self._clients.get(ws))
            await ws.send_text(json.dumps({"type": "snapshot", "data": snap}, separators=(",", ":")))

    async def _broadcast_loop(self) -> None:
        """Advance simulator when active and push throttled 4 Hz ticks to WebSocket clients."""
        try:
            while not self._stop_event.is_set():
                await asyncio.sleep(0.25)
                if self._active_source == "simulator" or self._mode == "simulator":
                    self.simulator.step(0.25)

                if not self._clients:
                    continue

                dead: list[WebSocket] = []
                for ws, selected in list(self._clients.items()):
                    try:
                        snap = await self.get_snapshot(selected or None)
                        await ws.send_text(json.dumps({"type": "tick", "data": snap}, separators=(",", ":")))
                    except Exception:
                        dead.append(ws)
                for ws in dead:
                    self._clients.pop(ws, None)
        except asyncio.CancelledError:
            raise
