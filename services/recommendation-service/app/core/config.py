from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    service_api_key: str = ""
    posthog_enabled: bool = False
    posthog_project_token: str = ""
    posthog_host: str = "https://us.i.posthog.com"
    guest_recommend_experiment_flag_key: str = "guest-recommendation-access"
    database_url: str
    jwt_secret: str = ""
    skin_base_url: str = "http://localhost:8086"
    product_base_url: str = "http://localhost:8085"
    legacy_database_url: str | None = None
    enable_legacy_engine_api: bool = False
    redis_url: str
    recommendation_exclusion_ttl_days: int = 30

    model_config = SettingsConfigDict(env_file=".env", extra="ignore")


settings = Settings()
