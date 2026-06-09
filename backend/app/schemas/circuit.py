from pydantic import BaseModel, Field


class CircuitBase(BaseModel):
    name: str = Field(min_length=1, max_length=120)
    country: str = Field(min_length=1, max_length=80)
    city: str | None = Field(default=None, max_length=80)
    latitude: float | None = None
    longitude: float | None = None


class CircuitCreate(CircuitBase):
    pass


class CircuitRead(CircuitBase):
    id: int

    model_config = {"from_attributes": True}

