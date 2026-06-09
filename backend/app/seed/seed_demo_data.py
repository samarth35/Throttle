from datetime import date

from sqlalchemy import select

from app.db.session import SessionLocal
from app.models.circuit import Circuit
from app.models.driver import Driver
from app.models.season import Season
from app.models.team import Team


def get_or_create(model: type, lookup: dict, values: dict | None = None):
    values = values or {}

    with SessionLocal() as db:
        existing = db.scalar(select(model).filter_by(**lookup))
        if existing is not None:
            return existing

        record = model(**lookup, **values)
        db.add(record)
        db.commit()
        db.refresh(record)
        return record


def seed_demo_data() -> None:
    get_or_create(Season, {"year": 2024})

    get_or_create(
        Driver,
        {"code": "VER"},
        {
            "first_name": "Max",
            "last_name": "Verstappen",
            "nationality": "Dutch",
            "date_of_birth": date(1997, 9, 30),
        },
    )
    get_or_create(
        Driver,
        {"code": "HAM"},
        {
            "first_name": "Lewis",
            "last_name": "Hamilton",
            "nationality": "British",
            "date_of_birth": date(1985, 1, 7),
        },
    )
    get_or_create(
        Driver,
        {"code": "LEC"},
        {
            "first_name": "Charles",
            "last_name": "Leclerc",
            "nationality": "Monegasque",
            "date_of_birth": date(1997, 10, 16),
        },
    )

    get_or_create(Team, {"name": "Red Bull Racing"}, {"nationality": "Austrian"})
    get_or_create(Team, {"name": "Mercedes"}, {"nationality": "German"})
    get_or_create(Team, {"name": "Ferrari"}, {"nationality": "Italian"})

    get_or_create(
        Circuit,
        {"name": "Silverstone Circuit"},
        {
            "country": "United Kingdom",
            "city": "Silverstone",
            "latitude": 52.0786,
            "longitude": -1.0169,
        },
    )
    get_or_create(
        Circuit,
        {"name": "Circuit de Monaco"},
        {
            "country": "Monaco",
            "city": "Monte Carlo",
            "latitude": 43.7347,
            "longitude": 7.4206,
        },
    )


if __name__ == "__main__":
    seed_demo_data()
    print("Demo F1 data seeded.")

