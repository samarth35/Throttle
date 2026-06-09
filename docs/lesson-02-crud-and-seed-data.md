# Lesson 02: CRUD And Seed Data

CRUD means:

- Create
- Read
- Update
- Delete

This project now has the first half of CRUD for four resources:

- seasons
- drivers
- teams
- circuits

For each resource, the API can create rows and read them back. We are delaying update and delete for a little later because create/list/detail endpoints are enough to learn the main backend flow.

## Request Flow

When you call `POST /api/v1/drivers`, the request moves through these pieces:

1. FastAPI receives the HTTP request.
2. Pydantic validates the JSON body with `DriverCreate`.
3. SQLAlchemy creates a `Driver` model object.
4. The database session saves it.
5. FastAPI returns the saved row using `DriverRead`.

## Why Schemas Are Separate From Models

SQLAlchemy models describe database tables.

Pydantic schemas describe API inputs and outputs.

Keeping them separate lets the API expose only the fields it should expose, even if the database later stores private or internal fields.

## Demo Data

Run this after migrations:

```powershell
cd backend
python -m app.seed.seed_demo_data
```

Then try:

```text
GET /api/v1/drivers
GET /api/v1/teams
GET /api/v1/circuits
GET /api/v1/seasons
```

