from datetime import date

from pydantic import BaseModel, Field


class DriverBase(BaseModel):
    code: str = Field(min_length=2, max_length=3)
    first_name: str = Field(min_length=1, max_length=80)
    last_name: str = Field(min_length=1, max_length=80)
    nationality: str = Field(min_length=1, max_length=80)
    date_of_birth: date | None = None


class DriverCreate(DriverBase):
    pass


class DriverRead(DriverBase):
    id: int

    model_config = {"from_attributes": True}

