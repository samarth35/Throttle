"""Vercel Python Serverless entrypoint for THROTTLE FastAPI app."""

from __future__ import annotations

import os
import sys
from pathlib import Path

_SRC_DIR = Path(__file__).resolve().parent.parent / "src"
if str(_SRC_DIR) not in sys.path:
    sys.path.insert(0, str(_SRC_DIR))

os.environ.setdefault("APEX_DB_PATH", "/tmp/f1_timing.db")
os.environ.setdefault("APEX_RAW_DIR", "/tmp/raw")
os.environ.setdefault("APEX_DISABLE_SIGNALR", "1")
os.environ.setdefault("APEX_SERVERLESS", "1")

from apex_api.main import create_app  # noqa: E402

app = create_app(enable_signalr=False, serverless=True)
