"""Command-line interface for f1-live-scraper."""

from __future__ import annotations

import argparse
import asyncio
import logging
import os
import signal
import sys
from datetime import datetime
from pathlib import Path
from typing import Sequence

from f1_scraper.config import ALL_TOPICS, TELEMETRY_TOPICS, ScraperConfig
from f1_scraper.replay_client import list_sessions, replay_session
from f1_scraper.signalr_client import F1SignalRClient
from f1_scraper.storage import EventPipeline, JsonlArchive, SQLiteStore


def _resolve_topics(topics_arg: str, no_telemetry: bool) -> tuple[str, ...]:
    if topics_arg.strip().lower() == "all":
        selected = list(ALL_TOPICS)
    else:
        selected = [t.strip() for t in topics_arg.split(",") if t.strip()]
    if no_telemetry:
        selected = [t for t in selected if t not in TELEMETRY_TOPICS]
    return tuple(selected)


def _resolve_token(token_arg: str | None) -> str | None:
    return token_arg or os.environ.get("F1_TV_TOKEN")


def _build_pipeline(
    db_path: Path,
    raw_dir: Path,
    *,
    session_key: str | None = None,
    source: str = "live",
) -> EventPipeline:
    cfg = ScraperConfig(db_path=db_path, raw_dir=raw_dir)
    store = SQLiteStore(
        cfg.db_path,
        batch_size=cfg.batch_size,
        flush_interval_sec=cfg.flush_interval_sec,
    )
    archive = JsonlArchive(cfg.raw_dir, default_slug=session_key or source)
    return EventPipeline(store, archive, session_key=session_key, source=source)


async def _run_live(args: argparse.Namespace) -> int:
    topics = _resolve_topics(args.topics, args.no_telemetry)
    pipeline = _build_pipeline(
        Path(args.db),
        Path(args.raw_dir),
        session_key=args.session_key,
        source="live",
    )
    stop_event = asyncio.Event()
    loop = asyncio.get_running_loop()

    def _request_stop(*_: object) -> None:
        loop.call_soon_threadsafe(stop_event.set)

    prev_sigint = signal.signal(signal.SIGINT, _request_stop)
    prev_sigterm = None
    if hasattr(signal, "SIGTERM"):
        prev_sigterm = signal.signal(signal.SIGTERM, _request_stop)

    timer_handle = None
    if args.duration is not None:
        timer_handle = loop.call_later(max(0.0, args.duration), stop_event.set)

    client = F1SignalRClient(topics=topics, token=_resolve_token(args.token))
    try:
        await client.connect_and_stream(pipeline, stop_event)
    finally:
        if timer_handle is not None:
            timer_handle.cancel()
        signal.signal(signal.SIGINT, prev_sigint)
        if prev_sigterm is not None:
            signal.signal(signal.SIGTERM, prev_sigterm)
        pipeline.close()
    return 0


async def _run_list_sessions(args: argparse.Namespace) -> int:
    sessions = await list_sessions(
        args.year,
        meeting_filter=args.meeting,
        token=_resolve_token(args.token),
    )
    if not sessions:
        print(f"No sessions found for year {args.year}.")
        return 0

    print(f"{'Start Date':<22} {'Meeting':<34} {'Session':<20} {'Path'}")
    print("-" * 110)
    for item in sessions:
        print(
            f"{str(item['start_date'])[:19]:<22} "
            f"{str(item['meeting_name'])[:32]:<34} "
            f"{str(item['session_name'])[:18]:<20} "
            f"{item['path']}"
        )
    return 0


async def _run_replay(args: argparse.Namespace) -> int:
    topics = _resolve_topics(args.topics, args.no_telemetry)
    pipeline = _build_pipeline(
        Path(args.db),
        Path(args.raw_dir),
        source="replay",
    )
    try:
        summary = await replay_session(
            args.path,
            pipeline,
            topics=topics,
            limit=args.limit,
            token=_resolve_token(args.token),
        )
        print(
            f"Replayed {summary['events']} events for session {summary['session_key']} "
            f"({len(summary['topics_loaded'])} topics)."
        )
    finally:
        pipeline.close()
    return 0


def _run_stats(args: argparse.Namespace) -> int:
    db_path = Path(args.db)
    if not db_path.exists():
        print(f"Database not found: {db_path}", file=sys.stderr)
        return 1

    store = SQLiteStore(db_path)
    try:
        stats = store.get_stats()
    finally:
        store.close()

    print(f"Database: {db_path}")
    print("\nSessions:")
    if not stats["sessions"]:
        print("  (none)")
    else:
        for s in stats["sessions"]:
            print(
                f"  - [{s['session_key']}] {s['year'] or ''} {s['meeting_name'] or ''} "
                f"- {s['session_name'] or ''} ({s['source']})"
            )

    print("\nTable Row Counts:")
    for table, count in stats["table_counts"].items():
        print(f"  {table:<22} {count}")
    return 0


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        prog="f1-scraper",
        description="Formula 1 live timing SignalR Core scraper and static session replay archiver.",
    )
    parser.add_argument(
        "-v",
        "--verbose",
        action="store_true",
        help="Enable debug logging.",
    )
    sub = parser.add_subparsers(dest="command", required=True)

    live_p = sub.add_parser("live", help="Connect to the live F1 SignalR Core feed.")
    live_p.add_argument("--db", default="data/f1_timing.db", help="Path to SQLite database.")
    live_p.add_argument("--raw-dir", default="data/raw", help="Directory for raw JSONL archives.")
    live_p.add_argument("--topics", default="all", help="Comma-separated topics or 'all'.")
    live_p.add_argument("--session-key", default=None, help="Optional initial session key.")
    live_p.add_argument(
        "--no-telemetry",
        action="store_true",
        help="Skip high-frequency CarData.z and Position.z feeds.",
    )
    live_p.add_argument(
        "--duration",
        type=float,
        default=None,
        help="Stop live capture automatically after N seconds.",
    )
    live_p.add_argument(
        "--token",
        default=None,
        help="Optional F1 TV bearer token (defaults to F1_TV_TOKEN env var).",
    )

    list_p = sub.add_parser("list-sessions", help="List available sessions in F1 static archive.")
    list_p.add_argument(
        "--year",
        type=int,
        default=datetime.now().year,
        help="Championship year to query.",
    )
    list_p.add_argument("--meeting", default=None, help="Filter by meeting name or location.")
    list_p.add_argument(
        "--token",
        default=None,
        help="F1 TV bearer token (defaults to F1_TV_TOKEN env var).",
    )

    replay_p = sub.add_parser("replay", help="Replay a static F1 session archive into storage.")
    replay_p.add_argument("--path", required=True, help="Session path from list-sessions.")
    replay_p.add_argument("--db", default="data/f1_timing.db", help="Path to SQLite database.")
    replay_p.add_argument("--raw-dir", default="data/raw", help="Directory for raw JSONL archives.")
    replay_p.add_argument("--topics", default="all", help="Comma-separated topics or 'all'.")
    replay_p.add_argument(
        "--no-telemetry",
        action="store_true",
        help="Skip high-frequency CarData.z and Position.z feeds.",
    )
    replay_p.add_argument(
        "--limit",
        type=int,
        default=None,
        help="Maximum number of chronological events to ingest.",
    )
    replay_p.add_argument(
        "--token",
        default=None,
        help="F1 TV bearer token (defaults to F1_TV_TOKEN env var).",
    )

    stats_p = sub.add_parser("stats", help="Show stored sessions and row counts in SQLite.")
    stats_p.add_argument("--db", default="data/f1_timing.db", help="Path to SQLite database.")

    return parser


def main(argv: Sequence[str] | None = None) -> int:
    parser = build_parser()
    args = parser.parse_args(argv)

    logging.basicConfig(
        level=logging.DEBUG if args.verbose else logging.INFO,
        format="[%(asctime)s] %(levelname)s %(message)s",
        datefmt="%H:%M:%S",
    )

    try:
        if args.command == "live":
            return asyncio.run(_run_live(args))
        if args.command == "list-sessions":
            return asyncio.run(_run_list_sessions(args))
        if args.command == "replay":
            return asyncio.run(_run_replay(args))
        if args.command == "stats":
            return _run_stats(args)
    except PermissionError as exc:
        print(str(exc), file=sys.stderr)
        return 1
    except KeyboardInterrupt:
        return 0
    return 1
