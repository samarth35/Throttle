from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    app_name: str = "F1 Data API"
    environment: str = "local"
    database_url: str
    openf1_username: str | None = None
    openf1_password: str | None = None

    model_config = SettingsConfigDict(env_file="../.env", env_file_encoding="utf-8")


settings = Settings()
