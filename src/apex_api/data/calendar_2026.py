"""Officially revised 2026 Formula 1 calendar fallback.

This keeps schedule-dependent pages useful during a Jolpica outage. Session
times are UTC and can be replaced by upstream data whenever it is available.
"""

from datetime import date, timedelta


_RACES = [
    (1, "Australian Grand Prix", "2026-03-08", "05:00:00Z", "albert_park", "Albert Park Grand Prix Circuit", "Melbourne", "Australia"),
    (2, "Chinese Grand Prix", "2026-03-15", "07:00:00Z", "shanghai", "Shanghai International Circuit", "Shanghai", "China"),
    (3, "Japanese Grand Prix", "2026-03-29", "05:00:00Z", "suzuka", "Suzuka Circuit", "Suzuka", "Japan"),
    (4, "Miami Grand Prix", "2026-05-03", "20:00:00Z", "miami", "Miami International Autodrome", "Miami", "USA"),
    (5, "Canadian Grand Prix", "2026-05-24", "20:00:00Z", "villeneuve", "Circuit Gilles Villeneuve", "Montreal", "Canada"),
    (6, "Monaco Grand Prix", "2026-06-07", "13:00:00Z", "monaco", "Circuit de Monaco", "Monte Carlo", "Monaco"),
    (7, "Barcelona-Catalunya Grand Prix", "2026-06-14", "13:00:00Z", "catalunya", "Circuit de Barcelona-Catalunya", "Barcelona", "Spain"),
    (8, "Austrian Grand Prix", "2026-06-28", "13:00:00Z", "red_bull_ring", "Red Bull Ring", "Spielberg", "Austria"),
    (9, "British Grand Prix", "2026-07-05", "14:00:00Z", "silverstone", "Silverstone Circuit", "Silverstone", "UK"),
    (10, "Belgian Grand Prix", "2026-07-19", "13:00:00Z", "spa", "Circuit de Spa-Francorchamps", "Spa", "Belgium"),
    (11, "Hungarian Grand Prix", "2026-07-26", "13:00:00Z", "hungaroring", "Hungaroring", "Budapest", "Hungary"),
    (12, "Dutch Grand Prix", "2026-08-23", "13:00:00Z", "zandvoort", "Circuit Zandvoort", "Zandvoort", "Netherlands"),
    (13, "Italian Grand Prix", "2026-09-06", "13:00:00Z", "monza", "Autodromo Nazionale Monza", "Monza", "Italy"),
    (14, "Spanish Grand Prix", "2026-09-13", "13:00:00Z", "madring", "Madring", "Madrid", "Spain"),
    (15, "Azerbaijan Grand Prix", "2026-09-26", "11:00:00Z", "baku", "Baku City Circuit", "Baku", "Azerbaijan"),
    (16, "Singapore Grand Prix", "2026-10-11", "12:00:00Z", "marina_bay", "Marina Bay Street Circuit", "Singapore", "Singapore"),
    (17, "United States Grand Prix", "2026-10-25", "20:00:00Z", "americas", "Circuit of the Americas", "Austin", "USA"),
    (18, "Mexico City Grand Prix", "2026-11-01", "20:00:00Z", "rodriguez", "Autodromo Hermanos Rodriguez", "Mexico City", "Mexico"),
    (19, "Sao Paulo Grand Prix", "2026-11-08", "17:00:00Z", "interlagos", "Autodromo Jose Carlos Pace", "Sao Paulo", "Brazil"),
    (20, "Las Vegas Grand Prix", "2026-11-21", "04:00:00Z", "las_vegas", "Las Vegas Strip Circuit", "Las Vegas", "USA"),
    (21, "Qatar Grand Prix", "2026-11-29", "16:00:00Z", "losail", "Lusail International Circuit", "Lusail", "Qatar"),
    (22, "Abu Dhabi Grand Prix", "2026-12-06", "13:00:00Z", "yas_marina", "Yas Marina Circuit", "Abu Dhabi", "UAE"),
]

_SESSION_OVERRIDES = {
    7: {
        "FirstPractice": ("2026-06-12", "11:30:00Z"),
        "SecondPractice": ("2026-06-12", "15:00:00Z"),
        "ThirdPractice": ("2026-06-13", "10:30:00Z"),
        "Qualifying": ("2026-06-13", "14:00:00Z"),
    },
    22: {
        "FirstPractice": ("2026-12-04", "09:30:00Z"),
        "SecondPractice": ("2026-12-04", "13:00:00Z"),
        "ThirdPractice": ("2026-12-05", "10:30:00Z"),
        "Qualifying": ("2026-12-05", "14:00:00Z"),
    },
}


def schedule() -> dict:
    """Return a Jolpica-compatible 2026 calendar payload."""
    races = []
    for round_num, name, race_date, race_time, circuit_id, circuit_name, city, country in _RACES:
        race_day = date.fromisoformat(race_date)
        race = {
            "season": "2026",
            "round": str(round_num),
            "raceName": name,
            "date": race_date,
            "time": race_time,
            "FirstPractice": {
                "date": (race_day - timedelta(days=2)).isoformat(),
                "time": "11:30:00Z",
            },
            "Qualifying": {
                "date": (race_day - timedelta(days=1)).isoformat(),
                "time": "14:00:00Z",
            },
            "Circuit": {
                "circuitId": circuit_id,
                "circuitName": circuit_name,
                "url": None,
                "Location": {
                    "locality": city,
                    "country": country,
                    "lat": None,
                    "long": None,
                },
            },
        }
        for session_name, (session_date, session_time) in _SESSION_OVERRIDES.get(round_num, {}).items():
            race[session_name] = {
                "date": session_date,
                "time": session_time,
            }
        races.append(race)

    return {
        "MRData": {
            "RaceTable": {
                "season": "2026",
                "Races": races,
            }
        },
        "_fallback": True,
    }
