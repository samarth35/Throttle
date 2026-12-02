"""Static F1 archive discovery and chronological session replay client."""

from __future__ import annotations

import heapq
import json
import logging
import os
from typing import Any, Iterable

import aiohttp

from f1_scraper.config import ALL_TOPICS, DEFAULT_HEADERS, STATIC_BASE_URL
from f1_scraper.decoder import parse_json_stream_line
from f1_scraper.storage import EventPipeline, derive_session_key

logger = logging.getLogger(__name__)


def _normalize_session_path(session_path: str) -> str:
    cleaned = session_path.strip().lstrip("/")
    if not cleaned.endswith("/"):
        cleaned += "/"
    return cleaned


def _build_headers(token: str | None) -> dict[str, str]:
    effective_token = token if token is not None else os.environ.get("F1_TV_TOKEN")
    headers = dict(DEFAULT_HEADERS)
    if effective_token:
        headers["Authorization"] = f"Bearer {effective_token}"
    return headers


async def _fetch_text(
    session: aiohttp.ClientSession,
    url: str,
    *,
    headers: dict[str, str] | None = None,
) -> str:
    kwargs: dict[str, Any] = {"timeout": aiohttp.ClientTimeout(total=60)}
    if headers:
        kwargs["headers"] = headers
    async with session.get(url, **kwargs) as resp:
        if resp.status == 401:
            raise PermissionError(
                "F1 static archive returned 401 Unauthorized. "
                "Pass an F1 TV bearer token via --token or set the F1_TV_TOKEN environment variable."
            )
        resp.raise_for_status()
        raw = await resp.read()
        return raw.decode("utf-8-sig")


async def _fetch_json(
    session: aiohttp.ClientSession,
    url: str,
    *,
    headers: dict[str, str] | None = None,
) -> Any:
    return json.loads(await _fetch_text(session, url, headers=headers))


async def fetch_season_index(
    year: int,
    *,
    token: str | None = None,
    session: aiohttp.ClientSession | None = None,
    base_url: str = STATIC_BASE_URL,
) -> dict[str, Any]:
    """Fetch the F1 static ``Index.json`` catalog for a season year."""
    url = f"{base_url.rstrip('/')}/{year}/Index.json"
    headers = _build_headers(token)
    if session is not None:
        return await _fetch_json(session, url, headers=headers if token else None)
    async with aiohttp.ClientSession(headers=headers) as own_session:
        return await _fetch_json(own_session, url)


async def list_sessions(
    year: int,
    *,
    meeting_filter: str | None = None,
    token: str | None = None,
    session: aiohttp.ClientSession | None = None,
    base_url: str = STATIC_BASE_URL,
) -> list[dict[str, Any]]:
    """List available sessions for a season, optionally filtered by meeting name."""
    index = await fetch_season_index(year, token=token, session=session, base_url=base_url)
    meetings = index.get("Meetings", [])
    results: list[dict[str, Any]] = []
    needle = meeting_filter.lower() if meeting_filter else None

    for meeting in meetings:
        if not isinstance(meeting, dict):
            continue
        meeting_name = str(meeting.get("Name") or "")
        location = str(meeting.get("Location") or "")
        if needle and needle not in meeting_name.lower() and needle not in location.lower():
            continue

        circuit = meeting.get("Circuit") if isinstance(meeting.get("Circuit"), dict) else {}
        country = meeting.get("Country") if isinstance(meeting.get("Country"), dict) else {}

        for sess in meeting.get("Sessions", []):
            if not isinstance(sess, dict) or not sess.get("Path"):
                continue
            results.append(
                {
                    "year": year,
                    "meeting_name": meeting_name,
                    "location": location,
                    "circuit": circuit.get("ShortName") or "",
                    "country": country.get("Name") or "",
                    "session_name": sess.get("Name") or "",
                    "session_type": sess.get("Type") or "",
                    "start_date": sess.get("StartDate") or "",
                    "path": _normalize_session_path(str(sess["Path"])),
                }
            )
    return results


async def replay_session(
    session_path: str,
    pipeline: EventPipeline,
    *,
    topics: Iterable[str] = ALL_TOPICS,
    limit: int | None = None,
    token: str | None = None,
    session: aiohttp.ClientSession | None = None,
    base_url: str = STATIC_BASE_URL,
) -> dict[str, Any]:
    """Download and replay a static F1 session archive chronologically into ``pipeline``."""
    headers = _build_headers(token)
    if session is None:
        async with aiohttp.ClientSession(headers=headers) as own_session:
            return await _replay_with_session(
                own_session,
                session_path,
                pipeline,
                topics=topics,
                limit=limit,
                base_url=base_url,
                headers=None,
            )
    return await _replay_with_session(
        session,
        session_path,
        pipeline,
        topics=topics,
        limit=limit,
        base_url=base_url,
        headers=headers if token else None,
    )


async def _replay_with_session(
    http: aiohttp.ClientSession,
    session_path: str,
    pipeline: EventPipeline,
    *,
    topics: Iterable[str],
    limit: int | None,
    base_url: str,
    headers: dict[str, str] | None,
) -> dict[str, Any]:
    norm_path = _normalize_session_path(session_path)
    root = f"{base_url.rstrip('/')}/{norm_path}"

    logger.info("Fetching session index from %sIndex.json", root)
    session_index = await _fetch_json(http, f"{root}Index.json", headers=headers)
    feeds = session_index.get("Feeds", {})
    if not isinstance(feeds, dict):
        raise RuntimeError(f"Unexpected Index.json structure for {norm_path}: missing Feeds")

    # Seed SessionInfo first so session_key and sessions metadata are accurate even when
    # SessionInfo is omitted from `--topics` or when `--limit` stops early.
    session_info_feed = feeds.get("SessionInfo")
    if isinstance(session_info_feed, dict) and session_info_feed.get("KeyFramePath"):
        try:
            info_payload = await _fetch_json(
                http,
                f"{root}{session_info_feed['KeyFramePath']}",
                headers=headers,
            )
            if isinstance(info_payload, dict):
                resolved_key = derive_session_key(info_payload, fallback=pipeline.session_key)
                pipeline.session_key = resolved_key
                pipeline.state.update("SessionInfo", info_payload)
                pipeline.store.upsert_session(resolved_key, info_payload, source=pipeline.source)
        except Exception as exc:
            logger.warning("Could not prefetch SessionInfo keyframe (%s)", exc)

    requested_topics = list(topics)
    per_topic_streams: list[list[tuple[str, int, int, str, Any]]] = []
    loaded_topics: list[str] = []

    for topic_order, topic in enumerate(requested_topics):
        feed_meta = feeds.get(topic)
        if not isinstance(feed_meta, dict):
            continue

        stream_path = feed_meta.get("StreamPath")
        keyframe_path = feed_meta.get("KeyFramePath")
        events: list[tuple[str, int, int, str, Any]] = []

        if stream_path:
            logger.info("Downloading stream %s (%s)", topic, stream_path)
            text = await _fetch_text(http, f"{root}{stream_path}", headers=headers)
            for line_idx, line in enumerate(text.splitlines()):
                parsed = parse_json_stream_line(line)
                if parsed is None:
                    continue
                stream_ts, payload = parsed
                events.append((stream_ts, topic_order, line_idx, topic, payload))
        elif keyframe_path:
            logger.info("Downloading keyframe %s (%s)", topic, keyframe_path)
            payload = await _fetch_json(http, f"{root}{keyframe_path}", headers=headers)
            events.append(("00:00:00.000", topic_order, 0, topic, payload))

        if events:
            per_topic_streams.append(events)
            loaded_topics.append(topic)

    processed = 0
    for stream_ts, _topic_order, _line_idx, topic, payload in heapq.merge(*per_topic_streams):
        if limit is not None and processed >= limit:
            break
        pipeline.process(topic, payload, stream_ts=stream_ts)
        processed += 1

    pipeline.flush()
    return {
        "session_key": pipeline.session_key,
        "events": processed,
        "topics_loaded": loaded_topics,
    }
