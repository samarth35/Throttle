from fastapi import APIRouter, Depends, HTTPException
from sqlalchemy import select
from sqlalchemy.exc import IntegrityError
from sqlalchemy.orm import Session

from app.db.session import get_db
from app.models.circuit import Circuit
from app.schemas.circuit import CircuitCreate, CircuitRead

router = APIRouter()


@router.get("", response_model=list[CircuitRead])
def list_circuits(db: Session = Depends(get_db)) -> list[Circuit]:
    return list(db.scalars(select(Circuit).order_by(Circuit.name)))


@router.get("/{circuit_id}", response_model=CircuitRead)
def get_circuit(circuit_id: int, db: Session = Depends(get_db)) -> Circuit:
    circuit = db.get(Circuit, circuit_id)
    if circuit is None:
        raise HTTPException(status_code=404, detail="Circuit not found")
    return circuit


@router.post("", response_model=CircuitRead, status_code=201)
def create_circuit(payload: CircuitCreate, db: Session = Depends(get_db)) -> Circuit:
    circuit = Circuit(**payload.model_dump())
    db.add(circuit)

    try:
        db.commit()
    except IntegrityError as exc:
        db.rollback()
        raise HTTPException(status_code=409, detail="Circuit already exists") from exc

    db.refresh(circuit)
    return circuit

