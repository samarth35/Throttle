"""In-memory TTL + stale-while-fallback cache for external F1 API responses."""

from __future__ import annotations

import time
from typing import Any


class TTLCache:
    """Thread/async-safe single-process TTL cache retaining stale entries as fallback."""

    def __init__(self) -> None:
        self._store: dict[str, tuple[float, float, Any]] = {}

    def get(self, key: str) -> Any | None:
        """Return cached value if still within its fresh TTL, else ``None``."""
        entry = self._store.get(key)
        if entry is None:
            return None
        stored_at, ttl, value = entry
        if (time.monotonic() - stored_at) < ttl:
            return value
        return None

    def get_stale(self, key: str) -> Any | None:
        """Return cached value even if expired (for upstream outage fallback)."""
        entry = self._store.get(key)
        return entry[2] if entry is not None else None

    def set(self, key: str, value: Any, ttl: float) -> None:
        """Store ``value`` under ``key`` with a fresh lifetime of ``ttl`` seconds."""
        self._store[key] = (time.monotonic(), ttl, value)

    def clear(self) -> None:
        """Clear all cached entries."""
        self._store.clear()
