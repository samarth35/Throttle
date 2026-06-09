"""add grand_prix_votes table

Revision ID: 0002_add_grand_prix_votes
Revises: 0001_create_core_f1_tables
Create Date: 2026-06-06
"""

from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa

revision: str = "0002_add_grand_prix_votes"
down_revision: Union[str, None] = "0001_create_core_f1_tables"
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    op.create_table(
        "grand_prix_votes",
        sa.Column("id",         sa.Integer(),     nullable=False),
        sa.Column("session_id", sa.String(64),    nullable=False),
        sa.Column("year",       sa.Integer(),     nullable=False),
        sa.Column("race_round", sa.Integer(),     nullable=False),
        sa.Column("race_name",  sa.String(200),   nullable=False),
        sa.PrimaryKeyConstraint("id"),
        sa.UniqueConstraint("session_id", "year", name="uq_vote_session_year"),
    )
    op.create_index("ix_grand_prix_votes_session_id", "grand_prix_votes", ["session_id"], unique=False)
    op.create_index("ix_grand_prix_votes_year",       "grand_prix_votes", ["year"],       unique=False)


def downgrade() -> None:
    op.drop_index("ix_grand_prix_votes_year",       table_name="grand_prix_votes")
    op.drop_index("ix_grand_prix_votes_session_id", table_name="grand_prix_votes")
    op.drop_table("grand_prix_votes")
