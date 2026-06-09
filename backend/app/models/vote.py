from sqlalchemy import Integer, String, UniqueConstraint
from sqlalchemy.orm import Mapped, mapped_column

from app.db.base import Base


class GrandPrixVote(Base):
    """One vote row per (session_id, race_round) — session_id is a browser fingerprint."""

    __tablename__ = "grand_prix_votes"
    __table_args__ = (
        UniqueConstraint("session_id", "year", name="uq_vote_session_year"),
    )

    id: Mapped[int] = mapped_column(primary_key=True)
    session_id: Mapped[str] = mapped_column(String(64), index=True)
    year: Mapped[int] = mapped_column(Integer, index=True)
    race_round: Mapped[int] = mapped_column(Integer)
    race_name: Mapped[str] = mapped_column(String(200))
