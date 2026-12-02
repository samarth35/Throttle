"""Payload decoding, JSON stream parsing, and recursive state tracking."""

from __future__ import annotations

import base64
import json
import zlib
from copy import deepcopy
from typing import Any


def decode_z_payload(payload: str) -> dict[str, Any] | list[Any]:
    """Decode a base64 + raw-deflate compressed F1 `.z` payload into JSON."""
    compressed = base64.b64decode(payload)
    # F1 `.z` streams use raw deflate without zlib/gzip headers.
    decompressed = zlib.decompress(compressed, -zlib.MAX_WBITS)
    return json.loads(decompressed.decode("utf-8-sig"))


def decode_topic_payload(topic: str, payload: Any) -> Any:
    """Decode `.z` compressed payloads and return other payloads unchanged."""
    if topic.endswith(".z") and isinstance(payload, str):
        return decode_z_payload(payload)
    return payload


def _is_int_key(key: Any) -> bool:
    return isinstance(key, str) and key.isdigit()


def deep_merge(base: Any, patch: Any) -> Any:
    """Recursively merge an F1 SignalR diff patch into existing state.

    F1 frequently sends list element updates as dicts keyed by stringified
    indices (e.g. ``{"0": {"Compound": "SOFT"}}``). When ``base`` is a list
    and ``patch`` is such a dict, elements are updated/extended by index.
    """
    if isinstance(base, dict) and isinstance(patch, dict):
        result = dict(base)
        for key, value in patch.items():
            if key == "_kf":
                continue
            if key in result:
                result[key] = deep_merge(result[key], value)
            else:
                result[key] = deepcopy(value)
        return result

    if isinstance(base, list) and isinstance(patch, dict) and all(_is_int_key(k) for k in patch):
        result_list = list(base)
        for key, value in patch.items():
            idx = int(key)
            while len(result_list) <= idx:
                result_list.append({})
            result_list[idx] = deep_merge(result_list[idx], value)
        return result_list

    return deepcopy(patch)


def parse_json_stream_line(line: str) -> tuple[str, Any] | None:
    """Parse one line from an F1 `.jsonStream` file into ``(timestamp, payload)``.

    Lines are prefixed with a 12-character ``HH:MM:SS.fff`` offset followed by
    JSON data, optionally starting with a UTF-8 BOM.
    """
    cleaned = line.lstrip("\ufeff").strip()
    if not cleaned:
        return None
    if len(cleaned) < 13:
        raise ValueError(f"Malformed jsonStream line (too short): {cleaned!r}")
    stream_ts = cleaned[:12]
    payload_str = cleaned[12:].strip()
    if not payload_str:
        return None
    return stream_ts, json.loads(payload_str)


class StateTracker:
    """Maintains merged in-memory state across all received F1 topics."""

    def __init__(self) -> None:
        self.topics: dict[str, Any] = {}

    def update(self, topic: str, payload: Any) -> Any:
        """Merge ``payload`` into the tracked state for ``topic`` and return it."""
        if topic in self.topics and isinstance(self.topics[topic], (dict, list)) and isinstance(payload, dict):
            self.topics[topic] = deep_merge(self.topics[topic], payload)
        else:
            self.topics[topic] = deepcopy(payload)
        return self.topics[topic]

    def get(self, topic: str, default: Any = None) -> Any:
        """Return the current accumulated state for a topic."""
        return self.topics.get(topic, default)

    @property
    def session_info(self) -> dict[str, Any]:
        info = self.topics.get("SessionInfo")
        return info if isinstance(info, dict) else {}

    @property
    def current_lap(self) -> int | None:
        lap_count = self.topics.get("LapCount")
        if isinstance(lap_count, dict):
            val = lap_count.get("CurrentLap")
            return int(val) if isinstance(val, (int, float)) else None
        return None

    @property
    def track_status_message(self) -> str | None:
        status = self.topics.get("TrackStatus")
        if isinstance(status, dict):
            msg = status.get("Message")
            return str(msg) if msg is not None else None
        return None
