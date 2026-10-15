from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    service_api_key: str = ""
    posthog_enabled: bool = False
    posthog_project_token: str = ""
    posthog_host: str = "https://us.i.posthog.com"
    guest_recommend_experiment_flag_key: str = "guest-recommendation-access"
    database_url: str
    # ⚠️ jwt_secret 은 없다 — header 모드라 토큰을 검증하지 않는다(app/core/auth.py). 서명 키는 게이트웨이·identity 만 안다.
    skin_base_url: str = "http://localhost:8086"
    product_base_url: str = "http://localhost:8085"
    legacy_database_url: str | None = None
    enable_legacy_engine_api: bool = False
    redis_url: str
    recommendation_exclusion_ttl_days: int = 30
    # 회원 탈퇴 이벤트 소비(app/events/user_deleted.py). 🔴 주소는 기본값이 없다 — 비면 기동 실패(조용히 소비를 안 하지 않게).
    kafka_bootstrap_servers: str = ""
    kafka_consumer_group_id: str = "recommendation"
    user_deleted_topic: str = "identity.user.deleted.v1"
    # 테스트용 스위치 — 끄면 소비 스레드를 띄우지 않는다. 운영·compose 에서는 켜 둔다.
    user_deleted_consumer_enabled: bool = True

    model_config = SettingsConfigDict(env_file=".env", extra="ignore")


settings = Settings()
