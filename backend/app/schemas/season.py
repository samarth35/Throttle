from pydantic import BaseModel, Field


class SeasonCreate(BaseModel):
    year: int = Field(ge=1950, le=2100)


class SeasonRead(BaseModel):
    id: int
    year: int

    model_config = {"from_attributes": True}

