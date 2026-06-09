from pydantic import BaseModel, Field


class TeamBase(BaseModel):
    name: str = Field(min_length=1, max_length=120)
    nationality: str = Field(min_length=1, max_length=80)


class TeamCreate(TeamBase):
    pass


class TeamRead(TeamBase):
    id: int

    model_config = {"from_attributes": True}

