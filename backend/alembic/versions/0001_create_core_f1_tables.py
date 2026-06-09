"""create core f1 tables

Revision ID: 0001_create_core_f1_tables
Revises:
Create Date: 2026-05-29
"""

from typing import Sequence, Union

from alembic import op
import sqlalchemy as sa

revision: str = "0001_create_core_f1_tables"
down_revision: Union[str, None] = None
branch_labels: Union[str, Sequence[str], None] = None
depends_on: Union[str, Sequence[str], None] = None


def upgrade() -> None:
    op.create_table(
        "circuits",
        sa.Column("id", sa.Integer(), nullable=False),
        sa.Column("name", sa.String(length=120), nullable=False),
        sa.Column("country", sa.String(length=80), nullable=False),
        sa.Column("city", sa.String(length=80), nullable=True),
        sa.Column("latitude", sa.Float(), nullable=True),
        sa.Column("longitude", sa.Float(), nullable=True),
        sa.PrimaryKeyConstraint("id"),
    )
    op.create_index(op.f("ix_circuits_country"), "circuits", ["country"], unique=False)
    op.create_index(op.f("ix_circuits_name"), "circuits", ["name"], unique=True)

    op.create_table(
        "drivers",
        sa.Column("id", sa.Integer(), nullable=False),
        sa.Column("code", sa.String(length=3), nullable=False),
        sa.Column("first_name", sa.String(length=80), nullable=False),
        sa.Column("last_name", sa.String(length=80), nullable=False),
        sa.Column("nationality", sa.String(length=80), nullable=False),
        sa.Column("date_of_birth", sa.Date(), nullable=True),
        sa.PrimaryKeyConstraint("id"),
    )
    op.create_index(op.f("ix_drivers_code"), "drivers", ["code"], unique=True)
    op.create_index(op.f("ix_drivers_last_name"), "drivers", ["last_name"], unique=False)

    op.create_table(
        "seasons",
        sa.Column("id", sa.Integer(), nullable=False),
        sa.Column("year", sa.Integer(), nullable=False),
        sa.PrimaryKeyConstraint("id"),
    )
    op.create_index(op.f("ix_seasons_year"), "seasons", ["year"], unique=True)

    op.create_table(
        "teams",
        sa.Column("id", sa.Integer(), nullable=False),
        sa.Column("name", sa.String(length=120), nullable=False),
        sa.Column("nationality", sa.String(length=80), nullable=False),
        sa.PrimaryKeyConstraint("id"),
    )
    op.create_index(op.f("ix_teams_name"), "teams", ["name"], unique=True)

    op.create_table(
        "races",
        sa.Column("id", sa.Integer(), nullable=False),
        sa.Column("season_id", sa.Integer(), nullable=False),
        sa.Column("circuit_id", sa.Integer(), nullable=False),
        sa.Column("round_number", sa.Integer(), nullable=False),
        sa.Column("name", sa.String(length=120), nullable=False),
        sa.Column("race_date", sa.Date(), nullable=False),
        sa.ForeignKeyConstraint(["circuit_id"], ["circuits.id"]),
        sa.ForeignKeyConstraint(["season_id"], ["seasons.id"]),
        sa.PrimaryKeyConstraint("id"),
    )
    op.create_index(op.f("ix_races_circuit_id"), "races", ["circuit_id"], unique=False)
    op.create_index(op.f("ix_races_season_id"), "races", ["season_id"], unique=False)

    op.create_table(
        "race_results",
        sa.Column("id", sa.Integer(), nullable=False),
        sa.Column("race_id", sa.Integer(), nullable=False),
        sa.Column("driver_id", sa.Integer(), nullable=False),
        sa.Column("team_id", sa.Integer(), nullable=False),
        sa.Column("grid_position", sa.Integer(), nullable=True),
        sa.Column("finishing_position", sa.Integer(), nullable=True),
        sa.Column("status", sa.String(length=80), nullable=False),
        sa.Column("points", sa.Numeric(precision=5, scale=2), nullable=False),
        sa.ForeignKeyConstraint(["driver_id"], ["drivers.id"]),
        sa.ForeignKeyConstraint(["race_id"], ["races.id"]),
        sa.ForeignKeyConstraint(["team_id"], ["teams.id"]),
        sa.PrimaryKeyConstraint("id"),
        sa.UniqueConstraint("race_id", "driver_id", name="uq_race_result_race_driver"),
    )
    op.create_index(op.f("ix_race_results_driver_id"), "race_results", ["driver_id"], unique=False)
    op.create_index(op.f("ix_race_results_race_id"), "race_results", ["race_id"], unique=False)
    op.create_index(op.f("ix_race_results_team_id"), "race_results", ["team_id"], unique=False)


def downgrade() -> None:
    op.drop_index(op.f("ix_race_results_team_id"), table_name="race_results")
    op.drop_index(op.f("ix_race_results_race_id"), table_name="race_results")
    op.drop_index(op.f("ix_race_results_driver_id"), table_name="race_results")
    op.drop_table("race_results")
    op.drop_index(op.f("ix_races_season_id"), table_name="races")
    op.drop_index(op.f("ix_races_circuit_id"), table_name="races")
    op.drop_table("races")
    op.drop_index(op.f("ix_teams_name"), table_name="teams")
    op.drop_table("teams")
    op.drop_index(op.f("ix_seasons_year"), table_name="seasons")
    op.drop_table("seasons")
    op.drop_index(op.f("ix_drivers_last_name"), table_name="drivers")
    op.drop_index(op.f("ix_drivers_code"), table_name="drivers")
    op.drop_table("drivers")
    op.drop_index(op.f("ix_circuits_name"), table_name="circuits")
    op.drop_index(op.f("ix_circuits_country"), table_name="circuits")
    op.drop_table("circuits")

