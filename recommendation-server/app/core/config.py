from pydantic_settings import BaseSettings


class Settings(BaseSettings):
    database_url: str
    redis_url: str
    recommendation_exclusion_ttl_days: int = 30

    class Config:
        env_file = ".env"


settings = Settings()
