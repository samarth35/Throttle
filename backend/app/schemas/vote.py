from pydantic import BaseModel


class VoteCreate(BaseModel):
    session_id: str
    race_round: int
    race_name: str


class VoteRead(BaseModel):
    id: int
    session_id: str
    year: int
    race_round: int
    race_name: str

    model_config = {"from_attributes": True}


class VoteTally(BaseModel):
    race_round: int
    race_name: str
    votes: int
    percentage: float


class VoteStatus(BaseModel):
    session_id: str
    year: int
    voted_round: int | None
    tally: list[VoteTally]
    voting_open: bool = False
    eligible_round: int | None = None
    eligible_race_name: str | None = None
    message: str | None = None
