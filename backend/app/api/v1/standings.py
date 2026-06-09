"""
standings.py — Championship standings endpoints.
Proxies Ergast, shapes the data, and returns clean JSON.
"""

from fastapi import APIRouter, HTTPException

from app.services import external as ext

router = APIRouter()

SEASON = ext.SEASON


@router.get("/drivers")
async def driver_standings(year: int = SEASON) -> dict:
    """
    Returns the driver championship standings for *year*.
    Shape:
        { year, round, standings: [ { position, points, wins, driver, team } ] }
    """
    try:
        raw = await ext.ergast_driver_standings(year)
    except HTTPException:
        return {
            "year": year,
            "round": None,
            "standings": [],
            "available": False,
            "message": "Championship standings are temporarily unavailable.",
        }
    lists = raw.get("MRData", {}).get("StandingsTable", {}).get("StandingsLists", [])

    if not lists:
        return {"year": year, "round": None, "standings": []}

    sl     = lists[0]
    result = []
    for s in sl.get("DriverStandings", []):
        d = s["Driver"]
        c = s["Constructors"][0] if s.get("Constructors") else {}
        result.append(
            {
                "position": int(s["position"]),
                "points":   float(s["points"]),
                "wins":     int(s["wins"]),
                "driver": {
                    "id":          d.get("driverId"),
                    "code":        d.get("code"),
                    "first_name":  d.get("givenName"),
                    "last_name":   d.get("familyName"),
                    "nationality": d.get("nationality"),
                    "dob":         d.get("dateOfBirth"),
                    "url":         d.get("url"),
                },
                "team": {
                    "id":          c.get("constructorId"),
                    "name":        c.get("name"),
                    "nationality": c.get("nationality"),
                },
            }
        )

    return {
        "year": int(sl.get("season", year)),
        "round": sl.get("round"),
        "standings": result,
        "available": True,
    }


@router.get("/constructors")
async def constructor_standings(year: int = SEASON) -> dict:
    """
    Returns the constructor championship standings for *year*.
    """
    try:
        raw = await ext.ergast_constructor_standings(year)
    except HTTPException:
        return {
            "year": year,
            "round": None,
            "standings": [],
            "available": False,
            "message": "Championship standings are temporarily unavailable.",
        }
    lists = raw.get("MRData", {}).get("StandingsTable", {}).get("StandingsLists", [])

    if not lists:
        return {"year": year, "round": None, "standings": []}

    sl     = lists[0]
    result = []
    for s in sl.get("ConstructorStandings", []):
        c = s["Constructor"]
        result.append(
            {
                "position": int(s["position"]),
                "points":   float(s["points"]),
                "wins":     int(s["wins"]),
                "team": {
                    "id":          c.get("constructorId"),
                    "name":        c.get("name"),
                    "nationality": c.get("nationality"),
                    "url":         c.get("url"),
                },
            }
        )

    return {
        "year": int(sl.get("season", year)),
        "round": sl.get("round"),
        "standings": result,
        "available": True,
    }
