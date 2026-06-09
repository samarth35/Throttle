from sqlalchemy import ForeignKey, Integer, Numeric, String, UniqueConstraint
from sqlalchemy.orm import Mapped, mapped_column, relationship

from app.db.base import Base


class RaceResult(Base):
    __tablename__ = "race_results"
    __table_args__ = (
        UniqueConstraint("race_id", "driver_id", name="uq_race_result_race_driver"),
    )

    id: Mapped[int] = mapped_column(primary_key=True)
    race_id: Mapped[int] = mapped_column(ForeignKey("races.id"), index=True)
    driver_id: Mapped[int] = mapped_column(ForeignKey("drivers.id"), index=True)
    team_id: Mapped[int] = mapped_column(ForeignKey("teams.id"), index=True)
    grid_position: Mapped[int | None] = mapped_column(Integer)
    finishing_position: Mapped[int | None] = mapped_column(Integer)
    status: Mapped[str] = mapped_column(String(80), default="Finished")
    points: Mapped[float] = mapped_column(Numeric(5, 2), default=0)

    race: Mapped["Race"] = relationship(back_populates="results")
    driver: Mapped["Driver"] = relationship(back_populates="results")
    team: Mapped["Team"] = relationship(back_populates="results")

