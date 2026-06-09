import asyncio

from fastapi import APIRouter, HTTPException

from app.services import external as ext

router = APIRouter()
SEASON = ext.SEASON

GRID_2026: list[dict] = [
    {"ergast_id": "russell", "first_name": "George", "last_name": "Russell", "number": 63, "team": "Mercedes", "flag": "GB", "championships": 0},
    {"ergast_id": "antonelli", "first_name": "Kimi", "last_name": "Antonelli", "number": 12, "team": "Mercedes", "flag": "IT", "championships": 0},
    {"ergast_id": "leclerc", "first_name": "Charles", "last_name": "Leclerc", "number": 16, "team": "Ferrari", "flag": "MC", "championships": 0},
    {"ergast_id": "hamilton", "first_name": "Lewis", "last_name": "Hamilton", "number": 44, "team": "Ferrari", "flag": "GB", "championships": 7},
    {"ergast_id": "norris", "first_name": "Lando", "last_name": "Norris", "number": 1, "team": "McLaren", "flag": "GB", "championships": 1},
    {"ergast_id": "piastri", "first_name": "Oscar", "last_name": "Piastri", "number": 81, "team": "McLaren", "flag": "AU", "championships": 0},
    {"ergast_id": "max_verstappen", "first_name": "Max", "last_name": "Verstappen", "number": 3, "team": "Red Bull Racing", "flag": "NL", "championships": 4},
    {"ergast_id": "hadjar", "first_name": "Isack", "last_name": "Hadjar", "number": 6, "team": "Red Bull Racing", "flag": "FR", "championships": 0},
    {"ergast_id": "gasly", "first_name": "Pierre", "last_name": "Gasly", "number": 10, "team": "Alpine", "flag": "FR", "championships": 0},
    {"ergast_id": "colapinto", "first_name": "Franco", "last_name": "Colapinto", "number": 43, "team": "Alpine", "flag": "AR", "championships": 0},
    {"ergast_id": "liam_lawson", "first_name": "Liam", "last_name": "Lawson", "number": 30, "team": "Racing Bulls", "flag": "NZ", "championships": 0},
    {"ergast_id": "lindblad", "first_name": "Arvid", "last_name": "Lindblad", "number": 41, "team": "Racing Bulls", "flag": "GB", "championships": 0},
    {"ergast_id": "ocon", "first_name": "Esteban", "last_name": "Ocon", "number": 31, "team": "Haas F1 Team", "flag": "FR", "championships": 0},
    {"ergast_id": "bearman", "first_name": "Oliver", "last_name": "Bearman", "number": 87, "team": "Haas F1 Team", "flag": "GB", "championships": 0},
    {"ergast_id": "sainz", "first_name": "Carlos", "last_name": "Sainz", "number": 55, "team": "Williams", "flag": "ES", "championships": 0},
    {"ergast_id": "albon", "first_name": "Alexander", "last_name": "Albon", "number": 23, "team": "Williams", "flag": "TH", "championships": 0},
    {"ergast_id": "hulkenberg", "first_name": "Nico", "last_name": "Hulkenberg", "number": 27, "team": "Audi", "flag": "DE", "championships": 0},
    {"ergast_id": "bortoleto", "first_name": "Gabriel", "last_name": "Bortoleto", "number": 5, "team": "Audi", "flag": "BR", "championships": 0},
    {"ergast_id": "perez", "first_name": "Sergio", "last_name": "Perez", "number": 11, "team": "Cadillac", "flag": "MX", "championships": 0},
    {"ergast_id": "bottas", "first_name": "Valtteri", "last_name": "Bottas", "number": 77, "team": "Cadillac", "flag": "FI", "championships": 0},
    {"ergast_id": "alonso", "first_name": "Fernando", "last_name": "Alonso", "number": 14, "team": "Aston Martin", "flag": "ES", "championships": 2},
    {"ergast_id": "stroll", "first_name": "Lance", "last_name": "Stroll", "number": 18, "team": "Aston Martin", "flag": "CA", "championships": 0},
]


def _standings_rows(raw: dict) -> list[dict]:
    lists = raw.get("MRData", {}).get("StandingsTable", {}).get("StandingsLists", [])
    return lists[0].get("DriverStandings", []) if lists else []


@router.get("")
async def list_drivers() -> dict:
    standings_raw = await ext.ergast_driver_standings(SEASON)
    points = {
        row["Driver"]["driverId"]: {
            "points": float(row["points"]),
            "wins": int(row["wins"]),
            "position": int(row["position"]),
        }
        for row in _standings_rows(standings_raw)
    }

    drivers = []
    for entry in GRID_2026:
        standing = points.get(entry["ergast_id"], {})
        drivers.append(
            {
                **entry,
                "points": standing.get("points"),
                "wins_this_season": standing.get("wins"),
                "standings_pos": standing.get("position"),
            }
        )
    return {"year": SEASON, "drivers": drivers}


@router.get("/{driver_id}")
async def get_driver_profile(driver_id: str) -> dict:
    grid_entry = next((driver for driver in GRID_2026 if driver["ergast_id"] == driver_id), None)
    if grid_entry is None:
        raise HTTPException(status_code=404, detail=f"Driver '{driver_id}' not in {SEASON} grid")

    results = await asyncio.gather(
        ext.ergast_driver_info(driver_id),
        ext.ergast_driver_wins(driver_id),
        ext.ergast_driver_poles(driver_id),
        ext.ergast_driver_podiums(driver_id),
        ext.ergast_driver_standings(SEASON),
        return_exceptions=True,
    )

    def safe(value):
        return value if isinstance(value, dict) else {}

    info_raw, wins_raw, poles_raw, results_raw, standings_raw = [safe(result) for result in results]
    drivers = info_raw.get("MRData", {}).get("DriverTable", {}).get("Drivers", [])
    driver = drivers[0] if drivers else {}
    races = results_raw.get("MRData", {}).get("RaceTable", {}).get("Races", [])
    podiums = sum(
        1
        for race in races
        if race.get("Results") and int(race["Results"][0].get("position", 99)) <= 3
    )
    season_entry = next(
        (
            row
            for row in _standings_rows(standings_raw)
            if row["Driver"]["driverId"] == driver_id
        ),
        None,
    )

    return {
        "driver": {
            **grid_entry,
            "first_name": driver.get("givenName", grid_entry["first_name"]),
            "last_name": driver.get("familyName", grid_entry["last_name"]),
            "code": driver.get("code"),
            "nationality": driver.get("nationality"),
            "date_of_birth": driver.get("dateOfBirth"),
            "url": driver.get("url"),
        },
        "career": {
            "race_wins": int(wins_raw.get("MRData", {}).get("total", 0)),
            "poles": int(poles_raw.get("MRData", {}).get("total", 0)),
            "podiums": podiums,
        },
        "season_2026": {
            "points": float(season_entry["points"]) if season_entry else None,
            "position": int(season_entry["position"]) if season_entry else None,
            "wins": int(season_entry["wins"]) if season_entry else None,
        },
    }
