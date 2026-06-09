from datetime import date

from sqlalchemy import Date, ForeignKey, Integer, String
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.db.base import Base


class Race(Base):
    __tablename__ = "races"

    id: Mapped[int] = mapped_column(primary_key=True)
    season_id: Mapped[int] = mapped_column(ForeignKey("seasons.id"), index=True)
    circuit_id: Mapped[int] = mapped_column(ForeignKey("circuits.id"), index=True)
    round_number: Mapped[int] = mapped_column(Integer)
    name: Mapped[str] = mapped_column(String(120))
    race_date: Mapped[date] = mapped_column(Date)

    season: Mapped["Season"] = relationship(back_populates="races")
    circuit: Mapped["Circuit"] = relationship(back_populates="races")
    results: Mapped[list["RaceResult"]] = relationship(back_populates="race")

