# THROTTLE & f1-live-scraper

Liquid Glass Formula 1 Pit-Wall Telemetry, Live Timing, Tyre Strategy, and Abu Dhabi GP Command platform powered directly by the official **F1 SignalR Core** feed (`/signalrcore`) with automatic multi-tier fallbacks and a React + TypeScript + `glisse` Liquid Glass frontend.

## Architecture

- **Tier-1 Live Timing (`signalr`)**: Connects directly to `wss://livetiming.formula1.com/signalrcore` via `f1_scraper.signalr_client.F1SignalRClient`, decoding `.z` (`CarData.z`, `Position.z`) and merging incremental patches in memory with optional `REC` archiving to SQLite (`data/f1_timing.db`) + raw JSONL (`data/raw/`).
- **Tier-2 Fallback (`openf1`)**: Gently polls OpenF1 REST endpoints when SignalR has no active session.
- **Tier-3 Fallback (`sqlite_replay` / `simulator`)**: Replays recorded SQLite sessions or runs a 4 Hz curvature-driven 22-car Pit-Wall Simulator across all 24 circuits so the live track map, telemetry traces, and stint strategy views remain interactive offline or between race weekends.
- **Historical Data (`jolpica` → stale cache → `openf1` / bundled 2026 fallback)**: Single pooled `aiohttp.ClientSession` with TTL + stale-while-revalidate caching (zero Postgres or Docker required).

## Setup

### 1. Python Backend & Scraper

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -e ".[dev]"
```

### 2. Frontend Build

```powershell
cd frontend
npm install
npm run build
cd ..
```

## Running the Pit-Wall App

Start the single-process FastAPI server (serves both the API/WebSocket and built `frontend/dist`):

```powershell
apex-server
# or: uvicorn apex_api.main:app --host 127.0.0.1 --port 8000
```

Open **http://127.0.0.1:8000** in your browser.

For frontend hot-reload during development, run `uvicorn apex_api.main:app --port 8000` in one terminal and `cd frontend && npm run dev` in another (open `http://localhost:5173`).

## Running the CLI Scraper (`f1-scraper`)

Capture live SignalR Core streams directly into SQLite + raw JSONL:

```powershell
f1-scraper live --db data/f1_timing.db --raw-dir data/raw
f1-scraper live --duration 30 --db data/f1_timing.db --raw-dir data/raw
f1-scraper stats --db data/f1_timing.db
```

Replay archived F1 static sessions (requires `F1_TV_TOKEN`):

```powershell
$env:F1_TV_TOKEN = "<your-f1tv-bearer-token>"
f1-scraper list-sessions --year 2024 --meeting Bahrain
f1-scraper replay --path "2024/2024-03-02_Bahrain_Grand_Prix/2024-03-02_Race/"
```

## Tests

```powershell
.\.venv\Scripts\pytest.exe --basetemp=.pytest_cache/tmp -v
```
