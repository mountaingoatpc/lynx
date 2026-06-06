import os
from urllib.parse import quote

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", env_file_encoding="utf-8", extra="ignore")

    db_host: str = "localhost"
    db_port: int = 5432
    db_name: str = "lynx"
    db_user: str = "postgres"
    db_password: str = "postgres"
    db_sslmode: str = "prefer"

    api_host: str = "0.0.0.0"
    api_port: int = int(os.environ.get("PORT") or "8090")
    root_path: str = ""

    jwt_secret: str = "dev-secret-change-me-in-production"
    jwt_algorithm: str = "HS256"
    jwt_expiration_hours: int = 24

    frontend_url: str = "http://localhost:5173"
    public_url: str = "http://localhost:8090"

    redis_url: str = "redis://localhost:6379/0"

    minio_endpoint: str = "localhost:9000"
    minio_access_key: str = "minioadmin"
    minio_secret_key: str = "minioadmin"
    minio_bucket: str = "lynx-audio"
    minio_secure: bool = False

    livekit_api_key: str = "devkey"
    livekit_api_secret: str = "secret"
    livekit_url: str = "ws://localhost:7880"
    livekit_webhook_secret: str = ""

    audio_retention_hours: int = 72

    transcription_queue: str = "transcription_jobs"

    @property
    def database_url(self) -> str:
        env_url = os.environ.get("DATABASE_URL")
        if env_url:
            return env_url
        encoded_password = quote(self.db_password, safe="")
        return (
            f"postgresql://{self.db_user}:{encoded_password}"
            f"@{self.db_host}:{self.db_port}/{self.db_name}"
            f"?sslmode={self.db_sslmode}"
        )


settings = Settings()
