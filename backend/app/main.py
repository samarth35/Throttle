from pathlib import Path

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from fastapi.staticfiles import StaticFiles

from app.api.routes import api_router

app = FastAPI(
    title="APEX / DATA API",
    description="Live timing, standings, calendar, driver profiles and race voting.",
    version="1.1.0",
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

app.include_router(api_router)

frontend = Path(__file__).parent.parent.parent / "frontend"
if frontend.is_dir():
    app.mount("/app", StaticFiles(directory=str(frontend), html=True), name="frontend")


@app.get("/")
def root() -> dict[str, str]:
    return {
        "message": "Welcome to the APEX / DATA API",
        "frontend": "http://127.0.0.1:8000/app/",
        "docs": "http://127.0.0.1:8000/docs",
    }
