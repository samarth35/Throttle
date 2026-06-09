from fastapi import APIRouter, Depends
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session
from fastapi import HTTPException

from app.db.session import get_db
from app.models.season import Season
from app.schemas.season import SeasonCreate, SeasonRead

router = APIRouter()


@router.get("", response_model=list[SeasonRead])
def list_seasons(db: Session = Depends(get_db)) -> list[Season]:
    return list(db.scalars(select(Season).order_by(Season.year.desc())))


@router.post("", response_model=SeasonRead, status_code=201)
def create_season(payload: SeasonCreate, db: Session = Depends(get_db)) -> Season:
    season = Season(**payload.model_dump())
    db.add(season)

    try:
        db.commit()
    except IntegrityError as exc:
        db.rollback()
        raise HTTPException(status_code=409, detail="Season already exists") from exc

    db.refresh(season)
    return season
