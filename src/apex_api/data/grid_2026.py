"""2026 Formula 1 grid metadata, TLAs, constructor palette, team logos, and driver portraits."""

from __future__ import annotations

TEAM_COLOURS: dict[str, str] = {
    "Mercedes": "#27F4D2",
    "Ferrari": "#E8002D",
    "McLaren": "#FF8000",
    "Red Bull Racing": "#3671C6",
    "Alpine": "#FF87BC",
    "Racing Bulls": "#6692FF",
    "Haas F1 Team": "#B6BABD",
    "Williams": "#64C4FF",
    "Audi": "#D8FF00",
    "Cadillac": "#E5E7EB",
    "Aston Martin": "#229971",
}

TEAM_LOGOS: dict[str, str] = {
    "Mercedes": "https://media.formula1.com/image/upload/c_lfill,w_64/q_auto/v1740000000/common/f1/2026/mercedes/2026mercedeslogowhite.webp",
    "Ferrari": "https://media.formula1.com/image/upload/c_lfill,w_64/q_auto/v1740000000/common/f1/2026/ferrari/2026ferrarilogowhite.webp",
    "McLaren": "https://media.formula1.com/image/upload/c_lfill,w_64/q_auto/v1740000000/common/f1/2026/mclaren/2026mclarenlogowhite.webp",
    "Red Bull Racing": "https://media.formula1.com/image/upload/c_lfill,w_64/q_auto/v1740000000/common/f1/2026/redbullracing/2026redbullracinglogowhite.webp",
    "Alpine": "https://media.formula1.com/image/upload/c_lfill,w_64/q_auto/v1740000000/common/f1/2026/alpine/2026alpinelogowhite.webp",
    "Racing Bulls": "https://media.formula1.com/image/upload/c_lfill,w_64/q_auto/v1740000000/common/f1/2026/racingbulls/2026racingbullslogowhite.webp",
    "Haas F1 Team": "https://media.formula1.com/image/upload/c_lfill,w_64/q_auto/v1740000000/common/f1/2026/haasf1team/2026haasf1teamlogowhite.webp",
    "Williams": "https://media.formula1.com/image/upload/c_lfill,w_64/q_auto/v1740000000/common/f1/2026/williams/2026williamslogowhite.webp",
    "Audi": "https://media.formula1.com/image/upload/c_lfill,w_64/q_auto/v1740000000/common/f1/2026/audi/2026audilogowhite.webp",
    "Cadillac": "https://media.formula1.com/image/upload/c_lfill,w_64/q_auto/v1740000000/common/f1/2026/cadillac/2026cadillaclogowhite.webp",
    "Aston Martin": "https://media.formula1.com/image/upload/c_lfill,w_64/q_auto/v1740000000/common/f1/2026/astonmartin/2026astonmartinlogowhite.webp",
}

_TEAM_ALIASES: dict[str, str] = {
    "red bull": "Red Bull Racing",
    "rb": "Racing Bulls",
    "haas": "Haas F1 Team",
    "sauber": "Audi",
    "kick sauber": "Audi",
}

GRID_2026: list[dict] = [
    {
        "ergast_id": "russell",
        "tla": "RUS",
        "first_name": "George",
        "last_name": "Russell",
        "number": 63,
        "team": "Mercedes",
        "flag": "GB",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/G/GEORUS01_George_Russell/georus01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "antonelli",
        "tla": "ANT",
        "first_name": "Kimi",
        "last_name": "Antonelli",
        "number": 12,
        "team": "Mercedes",
        "flag": "IT",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/K/ANDANT01_Kimi_Antonelli/andant01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "leclerc",
        "tla": "LEC",
        "first_name": "Charles",
        "last_name": "Leclerc",
        "number": 16,
        "team": "Ferrari",
        "flag": "MC",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/C/CHALEC01_Charles_Leclerc/chalec01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "hamilton",
        "tla": "HAM",
        "first_name": "Lewis",
        "last_name": "Hamilton",
        "number": 44,
        "team": "Ferrari",
        "flag": "GB",
        "championships": 7,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/L/LEWHAM01_Lewis_Hamilton/lewham01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "norris",
        "tla": "NOR",
        "first_name": "Lando",
        "last_name": "Norris",
        "number": 1,
        "team": "McLaren",
        "flag": "GB",
        "championships": 1,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/L/LANNOR01_Lando_Norris/lannor01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "piastri",
        "tla": "PIA",
        "first_name": "Oscar",
        "last_name": "Piastri",
        "number": 81,
        "team": "McLaren",
        "flag": "AU",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/O/OSCPIA01_Oscar_Piastri/oscpia01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "max_verstappen",
        "tla": "VER",
        "first_name": "Max",
        "last_name": "Verstappen",
        "number": 3,
        "team": "Red Bull Racing",
        "flag": "NL",
        "championships": 4,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/M/MAXVER01_Max_Verstappen/maxver01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "hadjar",
        "tla": "HAD",
        "first_name": "Isack",
        "last_name": "Hadjar",
        "number": 6,
        "team": "Red Bull Racing",
        "flag": "FR",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/I/ISAHAD01_Isack_Hadjar/isahad01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "gasly",
        "tla": "GAS",
        "first_name": "Pierre",
        "last_name": "Gasly",
        "number": 10,
        "team": "Alpine",
        "flag": "FR",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/P/PIEGAS01_Pierre_Gasly/piegas01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "colapinto",
        "tla": "COL",
        "first_name": "Franco",
        "last_name": "Colapinto",
        "number": 43,
        "team": "Alpine",
        "flag": "AR",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/F/FRACOL01_Franco_Colapinto/fracol01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "liam_lawson",
        "tla": "LAW",
        "first_name": "Liam",
        "last_name": "Lawson",
        "number": 30,
        "team": "Racing Bulls",
        "flag": "NZ",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/L/LIALAW01_Liam_Lawson/lialaw01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "lindblad",
        "tla": "LIN",
        "first_name": "Arvid",
        "last_name": "Lindblad",
        "number": 41,
        "team": "Racing Bulls",
        "flag": "GB",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/A/ARVLIN01_Arvid_Lindblad/arvlin01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "ocon",
        "tla": "OCO",
        "first_name": "Esteban",
        "last_name": "Ocon",
        "number": 31,
        "team": "Haas F1 Team",
        "flag": "FR",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/E/ESTOCO01_Esteban_Ocon/estoco01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "bearman",
        "tla": "BEA",
        "first_name": "Oliver",
        "last_name": "Bearman",
        "number": 87,
        "team": "Haas F1 Team",
        "flag": "GB",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/O/OLIBEA01_Oliver_Bearman/olibea01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "sainz",
        "tla": "SAI",
        "first_name": "Carlos",
        "last_name": "Sainz",
        "number": 55,
        "team": "Williams",
        "flag": "ES",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/C/CARSAI01_Carlos_Sainz/carsai01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "albon",
        "tla": "ALB",
        "first_name": "Alexander",
        "last_name": "Albon",
        "number": 23,
        "team": "Williams",
        "flag": "TH",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/A/ALEALB01_Alexander_Albon/alealb01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "hulkenberg",
        "tla": "HUL",
        "first_name": "Nico",
        "last_name": "Hulkenberg",
        "number": 27,
        "team": "Audi",
        "flag": "DE",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/N/NICHUL01_Nico_Hulkenberg/nichul01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "bortoleto",
        "tla": "BOR",
        "first_name": "Gabriel",
        "last_name": "Bortoleto",
        "number": 5,
        "team": "Audi",
        "flag": "BR",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/G/GABBOR01_Gabriel_Bortoleto/gabbor01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "perez",
        "tla": "PER",
        "first_name": "Sergio",
        "last_name": "Perez",
        "number": 11,
        "team": "Cadillac",
        "flag": "MX",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/S/SERPER01_Sergio_Perez/serper01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "bottas",
        "tla": "BOT",
        "first_name": "Valtteri",
        "last_name": "Bottas",
        "number": 77,
        "team": "Cadillac",
        "flag": "FI",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/V/VALBOT01_Valtteri_Bottas/valbot01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "alonso",
        "tla": "ALO",
        "first_name": "Fernando",
        "last_name": "Alonso",
        "number": 14,
        "team": "Aston Martin",
        "flag": "ES",
        "championships": 2,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/F/FERALO01_Fernando_Alonso/feralo01.png.transform/1col/image.png",
    },
    {
        "ergast_id": "stroll",
        "tla": "STR",
        "first_name": "Lance",
        "last_name": "Stroll",
        "number": 18,
        "team": "Aston Martin",
        "flag": "CA",
        "championships": 0,
        "headshot_url": "https://media.formula1.com/d_driver_fallback_image.png/content/dam/fom-website/drivers/L/LANSTR01_Lance_Stroll/lanstr01.png.transform/1col/image.png",
    },
]

DRIVER_BY_NUMBER: dict[str, dict] = {str(d["number"]): d for d in GRID_2026}
DRIVER_BY_TLA: dict[str, dict] = {d["tla"]: d for d in GRID_2026}
DRIVER_BY_ERGAST_ID: dict[str, dict] = {d["ergast_id"]: d for d in GRID_2026}


def get_team_logo(team_name: str | None) -> str | None:
    """Resolve official transparent team logo URL with fuzzy alias support."""
    if not team_name:
        return None
    if team_name in TEAM_LOGOS:
        return TEAM_LOGOS[team_name]
    lowered = team_name.strip().lower()
    if lowered in _TEAM_ALIASES:
        return TEAM_LOGOS[_TEAM_ALIASES[lowered]]
    for canonical, url in TEAM_LOGOS.items():
        if canonical.lower() in lowered or lowered in canonical.lower():
            return url
    return None


def get_driver_media(
    *,
    racing_number: str | None = None,
    tla: str | None = None,
    ergast_id: str | None = None,
    team_name: str | None = None,
    live_headshot: str | None = None,
) -> tuple[str | None, str | None]:
    """Return ``(headshot_url, team_logo)`` using live URL if present else 2026 registry."""
    entry = None
    if ergast_id and ergast_id in DRIVER_BY_ERGAST_ID:
        entry = DRIVER_BY_ERGAST_ID[ergast_id]
    elif racing_number and str(racing_number) in DRIVER_BY_NUMBER:
        entry = DRIVER_BY_NUMBER[str(racing_number)]
    elif tla and tla.upper() in DRIVER_BY_TLA:
        entry = DRIVER_BY_TLA[tla.upper()]

    headshot = live_headshot or (entry.get("headshot_url") if entry else None)
    logo = get_team_logo(team_name or (entry.get("team") if entry else None))
    return headshot, logo
