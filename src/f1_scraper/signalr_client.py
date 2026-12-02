"""Async SignalR Core client for the official Formula 1 live timing WebSocket feed."""

from __future__ import annotations

import asyncio
import json
import logging
import os
import time
from typing import Iterable
from urllib.parse import urlencode

import aiohttp

from f1_scraper.config import (
    ALL_TOPICS,
    DEFAULT_HEADERS,
    SIGNALR_BASE_URL,
    SIGNALR_RECORD_SEPARATOR,
    SIGNALR_WS_URL,
)
from f1_scraper.storage import EventPipeline

logger = logging.getLogger(__name__)


class F1SignalRClient:
    """Connects to F1's SignalR Core Streaming hub over WebSockets."""

    def __init__(
        self,
        topics: Iterable[str] = ALL_TOPICS,
        *,
        token: str | None = None,
        base_url: str = SIGNALR_BASE_URL,
        ws_url: str = SIGNALR_WS_URL,
        headers: dict[str, str] | None = None,
        reconnect_base_delay: float = 2.0,
        reconnect_max_delay: float = 30.0,
    ) -> None:
        self.topics = tuple(topics)
        self.token = token if token is not None else os.environ.get("F1_TV_TOKEN")
        self.base_url = base_url.rstrip("/")
        self.ws_url = ws_url
        self.headers = dict(headers or DEFAULT_HEADERS)
        if self.token:
            self.headers["Authorization"] = f"Bearer {self.token}"
        self.reconnect_base_delay = reconnect_base_delay
        self.reconnect_max_delay = reconnect_max_delay

    async def negotiate(self, session: aiohttp.ClientSession) -> str:
        """Negotiate a SignalR Core connection token and preserve session cookies."""
        url = f"{self.base_url}/negotiate"
        async with session.post(
            url,
            params={"negotiateVersion": "1"},
            timeout=aiohttp.ClientTimeout(total=20),
        ) as resp:
            resp.raise_for_status()
            data = await resp.json(content_type=None)
        token = data.get("connectionToken") or data.get("connectionId")
        if not token:
            raise RuntimeError(f"SignalR Core negotiate response missing connectionToken: {data}")
        return str(token)

    def _build_ws_url(self, connection_token: str) -> str:
        query = urlencode({"id": connection_token})
        return f"{self.ws_url}?{query}"

    async def connect_and_stream(
        self,
        pipeline: EventPipeline,
        stop_event: asyncio.Event,
    ) -> None:
        """Stream live events into ``pipeline`` until ``stop_event`` is set."""
        attempt = 0
        last_log = time.monotonic()

        while not stop_event.is_set():
            try:
                async with aiohttp.ClientSession(headers=self.headers) as session:
                    conn_token = await self.negotiate(session)
                    ws_url = self._build_ws_url(conn_token)
                    logger.info("Connecting to F1 SignalR Core WebSocket (%d topics)...", len(self.topics))

                    async with session.ws_connect(ws_url, heartbeat=15.0) as ws:
                        attempt = 0
                        # SignalR Core JSON protocol handshake
                        handshake = json.dumps({"protocol": "json", "version": 1}) + SIGNALR_RECORD_SEPARATOR
                        await ws.send_str(handshake)

                        hs_msg = await ws.receive(timeout=10.0)
                        if hs_msg.type != aiohttp.WSMsgType.TEXT:
                            raise RuntimeError(f"Unexpected SignalR Core handshake response: {hs_msg.type}")
                        hs_first = hs_msg.data.split(SIGNALR_RECORD_SEPARATOR)[0].strip()
                        if hs_first:
                            hs_obj = json.loads(hs_first)
                            if isinstance(hs_obj, dict) and hs_obj.get("error"):
                                raise RuntimeError(f"SignalR Core handshake failed: {hs_obj['error']}")

                        subscribe_frame = {
                            "type": 1,
                            "invocationId": "1",
                            "target": "Subscribe",
                            "arguments": [list(self.topics)],
                        }
                        await ws.send_str(json.dumps(subscribe_frame) + SIGNALR_RECORD_SEPARATOR)
                        logger.info("Subscribed to F1 SignalR Core Streaming hub.")

                        while not stop_event.is_set():
                            try:
                                msg = await ws.receive(timeout=0.5)
                            except asyncio.TimeoutError:
                                now = time.monotonic()
                                if now - last_log >= 10.0:
                                    self._log_progress(pipeline)
                                    last_log = now
                                pipeline.flush()
                                continue

                            if msg.type == aiohttp.WSMsgType.TEXT:
                                keep_going = self._handle_text_frame(msg.data, pipeline)
                                now = time.monotonic()
                                if now - last_log >= 10.0:
                                    self._log_progress(pipeline)
                                    last_log = now
                                if not keep_going:
                                    break
                            elif msg.type in (
                                aiohttp.WSMsgType.CLOSE,
                                aiohttp.WSMsgType.CLOSING,
                                aiohttp.WSMsgType.CLOSED,
                            ):
                                logger.warning("SignalR Core WebSocket closed by server.")
                                break
                            elif msg.type == aiohttp.WSMsgType.ERROR:
                                raise RuntimeError(f"WebSocket error: {ws.exception()}")
            except asyncio.CancelledError:
                raise
            except Exception as exc:
                if stop_event.is_set():
                    break
                delay = min(self.reconnect_max_delay, self.reconnect_base_delay * (2**attempt))
                attempt += 1
                logger.warning("SignalR connection interrupted (%s). Reconnecting in %.1fs...", exc, delay)
                pipeline.flush()
                try:
                    await asyncio.wait_for(stop_event.wait(), timeout=delay)
                except asyncio.TimeoutError:
                    pass
            else:
                if not stop_event.is_set():
                    pipeline.flush()
                    try:
                        await asyncio.wait_for(stop_event.wait(), timeout=self.reconnect_base_delay)
                    except asyncio.TimeoutError:
                        pass

        pipeline.flush()

    def _handle_text_frame(self, raw_data: str, pipeline: EventPipeline) -> bool:
        """Process one or more ``\\x1e``-delimited SignalR Core JSON messages.

        Returns ``False`` when a SignalR Close frame (``type == 7``) is received.
        """
        for chunk in raw_data.split(SIGNALR_RECORD_SEPARATOR):
            stripped = chunk.strip()
            if not stripped:
                continue

            frame = json.loads(stripped)
            if not isinstance(frame, dict):
                continue

            msg_type = frame.get("type")
            if msg_type == 3:
                # Completion message for Subscribe invocation containing initial snapshot
                result = frame.get("result")
                if isinstance(result, dict):
                    for topic, payload in result.items():
                        pipeline.process(topic, payload)
            elif msg_type == 1:
                # Hub invocation message (`target == "feed"`)
                if frame.get("target") != "feed":
                    continue
                args = frame.get("arguments")
                if not isinstance(args, list) or len(args) < 2:
                    continue
                topic = str(args[0])
                payload = args[1]
                utc = str(args[2]) if len(args) > 2 and args[2] is not None else ""
                pipeline.process(topic, payload, stream_ts=utc)
            elif msg_type == 6:
                # SignalR Core Ping frame
                continue
            elif msg_type == 7:
                # SignalR Core Close frame
                logger.warning("SignalR Core close frame received: %s", frame.get("error") or "closed")
                return False

        return True

    def _log_progress(self, pipeline: EventPipeline) -> None:
        info = pipeline.state.session_info
        session_name = info.get("Name") or pipeline.session_key or "pending"
        lap = pipeline.state.current_lap
        track_status = pipeline.state.track_status_message or "unknown"
        logger.info(
            "Events: %d | Session: %s | Lap: %s | Track: %s",
            pipeline.event_count,
            session_name,
            lap if lap is not None else "-",
            track_status,
        )
