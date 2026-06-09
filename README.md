# APEX / DATA

APEX / DATA is a full-stack Formula racing dashboard built with FastAPI,
PostgreSQL, and a dependency-free frontend. It combines season schedules,
championship standings, historical classifications, circuit geometry, and
optional live-session data in one responsive interface.

This repository is also a learning project: the backend is deliberately split
into routes, services, schemas, models, migrations, and seed data so each layer
can be explored independently.

## V1 Features

- 2026 race calendar with session times and race status
- Driver and constructor championship standings
- Historical race and qualifying classifications
- Most recent Grand Prix result with podium and full classification
- Responsive circuit outlines for every 2026 venue
- Weekend overview with the next session and countdown
- Driver grid and profile details
- Race-only Driver of the Race voting
- Light and dark themes with saved preference
- Responsive desktop and mobile navigation
- Automatic Jolpica fallback schedule during upstream outages
- Optional OpenF1 live timing proxy

## Stack

| Layer | Technology |
| --- | --- |
| API | FastAPI, Uvicorn |
| Database | PostgreSQL |
| ORM and migrations | SQLAlchemy, Alembic |
| Validation and settings | Pydantic |
| External data | Jolpica, FastF1, OpenF1 |
| Frontend | HTML, CSS, vanilla JavaScript |
| Local services | Docker Compose |

## Data Sources

- [Jolpica](https://jolpi.ca/) supplies schedules, standings, and completed
  race and qualifying classifications.
- [FastF1](https://docs.fastf1.dev/) is used for optional historical session
  enrichment.
- [OpenF1](https://openf1.org/) supplies live-session data when credentials
  with the required access are configured.
- Circuit centerlines are derived from
  [bacinger/f1-circuits](https://github.com/bacinger/f1-circuits).

The application remains useful without an OpenF1 subscription. Live timing is
the only V1 feature that requires OpenF1 credentials and appropriate upstream
access.

## Project Structure

```text
.
|-- backend/
|   |-- alembic/              # Database migrations
|   |-- app/
|   |   |-- api/v1/           # FastAPI route modules
|   |   |-- core/             # Application settings
|   |   |-- data/             # Bundled 2026 fallback schedule
|   |   |-- db/               # Engine and session setup
|   |   |-- models/           # SQLAlchemy models
|   |   |-- schemas/          # Pydantic schemas
|   |   |-- seed/             # Demo data seeding
|   |   `-- services/         # External F1 data clients
|   |-- alembic.ini
|   `-- requirements.txt
|-- frontend/
|   |-- css/redesign.css
|   |-- js/
|   |   |-- circuit-data.js   # 2026 circuit geometry registry
|   |   `-- ...               # Feature modules
|   `-- index.html
|-- docs/                     # Step-by-step learning notes
|-- .env.example
`-- docker-compose.yml
```

## Local Setup

### 1. Configure the environment

From the repository root:

```powershell
Copy-Item .env.example .env
```

The included values connect the API to the Docker PostgreSQL service. OpenF1
credentials are optional:

```dotenv
OPENF1_USERNAME=
OPENF1_PASSWORD=
```

Do not commit `.env`.

### 2. Start PostgreSQL

```powershell
docker compose up -d db
```

### 3. Create the Python environment

```powershell
cd backend
python -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install --upgrade pip
pip install -r requirements.txt
```

On macOS or Linux, activate it with:

```bash
source .venv/bin/activate
```

### 4. Apply migrations and seed data

Run these commands from `backend/`:

```powershell
alembic upgrade head
python -m app.seed.seed_demo_data
```

### 5. Start the application

```powershell
uvicorn app.main:app --reload
```

Open:

- Web app: <http://127.0.0.1:8000/app/>
- API documentation: <http://127.0.0.1:8000/docs>
- Health check: <http://127.0.0.1:8000/health>

FastAPI serves the frontend from the same process, so a separate frontend
development server is not required.

## Useful API Routes

```text
GET  /health
GET  /api/v1/calendar
GET  /api/v1/calendar/next
GET  /api/v1/calendar/weekend
GET  /api/v1/calendar/{round}/results
GET  /api/v1/calendar/{round}/qualifying
GET  /api/v1/standings/drivers
GET  /api/v1/standings/constructors
GET  /api/v1/driver-profiles
GET  /api/v1/live/sessions
GET  /api/v1/live/timings
GET  /api/v1/vote
POST /api/v1/vote
```

Interactive schemas and response examples are available through Swagger at
`/docs`.

## Learning Notes

The `docs/` directory contains the early guided lessons used to build the
backend foundation:

- `lesson-01-backend-foundation.md`
- `lesson-02-crud-and-seed-data.md`

## V1 Limitations

- Live timing depends on OpenF1 access and upstream availability.
- Practice-session classifications may be unavailable while FastF1 data is
  unpublished or still processing.
- The editorial section currently contains static project content.
- This is an independent project and is not affiliated with Formula 1, the
  FIA, or any team.
