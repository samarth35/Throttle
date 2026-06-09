from fastapi import APIRouter

from app.api.v1 import (
    circuits,
    drivers,
    driver_profiles,
    health,
    live,
    seasons,
    standings,
    teams,
    calendar,
    vote,
)

api_router = APIRouter()

# ── Existing CRUD routes ──────────────────────────────────────────
api_router.include_router(health.router,   prefix="/health",            tags=["health"])
api_router.include_router(seasons.router,  prefix="/api/v1/seasons",    tags=["seasons"])
api_router.include_router(drivers.router,  prefix="/api/v1/drivers",    tags=["drivers"])
api_router.include_router(teams.router,    prefix="/api/v1/teams",      tags=["teams"])
api_router.include_router(circuits.router, prefix="/api/v1/circuits",   tags=["circuits"])

# ── New feature routes (Ergast / OpenF1 proxy) ────────────────────
api_router.include_router(standings.router,       prefix="/api/v1/standings",       tags=["standings"])
api_router.include_router(live.router,            prefix="/api/v1/live",            tags=["live"])
api_router.include_router(calendar.router,        prefix="/api/v1/calendar",        tags=["calendar"])
api_router.include_router(driver_profiles.router, prefix="/api/v1/driver-profiles", tags=["driver-profiles"])
api_router.include_router(vote.router,            prefix="/api/v1/vote",            tags=["vote"])
