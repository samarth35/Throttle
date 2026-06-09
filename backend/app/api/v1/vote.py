"""
vote.py — Grand Prix fan vote endpoints.

GET  /api/v1/vote?session_id=&year=   — get vote status + tally for a session
POST /api/v1/vote                     — cast or change a vote
DELETE /api/v1/vote/{session_id}      — remove a vote

Votes are stored in PostgreSQL (grand_prix_votes table).
"""

from collections import Counter
from datetime import datetime, timedelta, timezone

from fastapi import APIRouter, Depends, HTTPException
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.db.session import get_db
from app.models.vote import GrandPrixVote
from app.schemas.vote import VoteCreate, VoteStatus, VoteTally
from app.services import external as ext

router  = APIRouter()
SEASON  = ext.SEASON


# ── helpers ──────────────────────────────────────────────────────────────────

def _build_status(
    session_id: str,
    year: int,
    all_votes: list[GrandPrixVote],
    eligible_race: dict | None = None,
) -> VoteStatus:
    my_vote = next(
        (v for v in all_votes if v.session_id == session_id and v.year == year), None
    )

    # Count all votes for the year
    year_votes = [v for v in all_votes if v.year == year]
    tally_raw  = Counter(v.race_round for v in year_votes)
    total      = max(sum(tally_raw.values()), 1)

    # Build name map from year_votes
    name_map: dict[int, str] = {}
    for v in year_votes:
        name_map.setdefault(v.race_round, v.race_name)

    tally = [
        VoteTally(
            race_round  = rnd,
            race_name   = name_map.get(rnd, f"Round {rnd}"),
            votes       = cnt,
            percentage  = round(cnt / total * 100, 1),
        )
        for rnd, cnt in sorted(tally_raw.items(), key=lambda x: -x[1])
    ]

    return VoteStatus(
        session_id   = session_id,
        year         = year,
        voted_round  = my_vote.race_round if my_vote else None,
        tally        = tally,
        voting_open=eligible_race is not None,
        eligible_round=eligible_race["round"] if eligible_race else None,
        eligible_race_name=eligible_race["name"] if eligible_race else None,
        message=(
            "Voting is open for the race currently in progress."
            if eligible_race
            else "Voting opens when the race starts and closes at the end of the live race window."
        ),
    )


async def _current_live_race(year: int) -> dict | None:
    raw = await ext.ergast_schedule(year)
    races = raw.get("MRData", {}).get("RaceTable", {}).get("Races", [])
    now = datetime.now(timezone.utc)

    for race in races:
        date_value = race.get("date")
        time_value = race.get("time")
        if not date_value or not time_value:
            continue
        start = datetime.fromisoformat(f"{date_value}T{time_value.rstrip('Z')}+00:00")
        if start <= now <= start + timedelta(hours=4):
            return {
                "round": int(race["round"]),
                "name": race["raceName"],
            }
    return None


# ── routes ───────────────────────────────────────────────────────────────────

@router.get("", response_model=VoteStatus)
async def get_vote_status(
    session_id: str,
    year: int = SEASON,
    db: Session = Depends(get_db),
) -> VoteStatus:
    """Return the voter's current vote and the full tally for *year*."""
    all_votes = list(db.scalars(select(GrandPrixVote).where(GrandPrixVote.year == year)))
    return _build_status(session_id, year, all_votes, await _current_live_race(year))


@router.post("", response_model=VoteStatus)
async def cast_vote(payload: VoteCreate, year: int = SEASON, db: Session = Depends(get_db)) -> VoteStatus:
    """
    Cast (or update) a vote for a Grand Prix.
    If the session_id already has a vote for this year, it is replaced.
    """
    eligible_race = await _current_live_race(year)
    if eligible_race is None:
        raise HTTPException(status_code=409, detail="Voting is closed because no race is currently in progress")
    if payload.race_round != eligible_race["round"]:
        raise HTTPException(status_code=422, detail="Votes are accepted only for the current live race")

    existing = db.scalar(
        select(GrandPrixVote).where(
            GrandPrixVote.session_id == payload.session_id,
            GrandPrixVote.year       == year,
        )
    )

    if existing:
        # Change vote
        existing.race_round = payload.race_round
        existing.race_name  = eligible_race["name"]
    else:
        vote = GrandPrixVote(
            session_id  = payload.session_id,
            year        = year,
            race_round  = payload.race_round,
            race_name   = eligible_race["name"],
        )
        db.add(vote)

    db.commit()

    all_votes = list(db.scalars(select(GrandPrixVote).where(GrandPrixVote.year == year)))
    return _build_status(payload.session_id, year, all_votes, eligible_race)


@router.delete("/{session_id}", response_model=VoteStatus)
async def remove_vote(session_id: str, year: int = SEASON, db: Session = Depends(get_db)) -> VoteStatus:
    """Remove a voter's vote for the current season."""
    existing = db.scalar(
        select(GrandPrixVote).where(
            GrandPrixVote.session_id == session_id,
            GrandPrixVote.year       == year,
        )
    )
    if existing:
        db.delete(existing)
        db.commit()

    all_votes = list(db.scalars(select(GrandPrixVote).where(GrandPrixVote.year == year)))
    return _build_status(session_id, year, all_votes, await _current_live_race(year))
