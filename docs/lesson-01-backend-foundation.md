# Lesson 01: Backend Foundation

This first version gives the project a backend skeleton that can grow into a full product.

## What You Have

- `backend/app/main.py`: creates the FastAPI application.
- `backend/app/api`: keeps route definitions separate from app setup.
- `backend/app/core/config.py`: reads environment variables into one typed settings object.
- `backend/app/db`: owns the database engine and session lifecycle.
- `backend/app/models`: SQLAlchemy tables for the F1 domain.
- `backend/app/schemas`: Pydantic request and response shapes.
- `backend/alembic`: database migration setup.
- `docker-compose.yml`: local PostgreSQL service.

## The Current Data Model

The first schema is intentionally simple:

- A `Season` has many `Race` rows.
- A `Circuit` has many `Race` rows.
- A `Race` has many `RaceResult` rows.
- A `Driver` has many `RaceResult` rows.
- A `Team` has many `RaceResult` rows.

That lets us answer questions like:

- Which races happened in a season?
- Which driver scored the most points?
- Which team scored points at a circuit?
- How did qualifying grid position compare to final result?

## First API Endpoints

- `GET /health`: checks whether the API process is alive.
- `GET /api/v1/seasons`: lists seasons.
- `POST /api/v1/seasons`: creates a season.

## What To Learn From This Step

FastAPI has three main jobs here:

1. Receive HTTP requests.
2. Validate inputs and outputs with Pydantic.
3. Use a database session to read or write data.

SQLAlchemy has one main job:

1. Map Python classes to database tables.

Alembic has one main job:

1. Apply database schema changes in a repeatable way.

## Next Step

The next useful lesson is adding proper CRUD for `drivers`, `teams`, and `circuits`, then seeding enough real-looking F1 data to make the API fun to query.

