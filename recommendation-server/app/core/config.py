from pydantic_settings import BaseSettings

class Settings(BaseSettings):
    mongo_uri: str = "mongodb://localhost:27017"
    mongo_db_name: str = "seoulection"
    products_collection: str = "products_normalized"
    recommendation_history_collection: str = "recommendation_history"

    class Config:
        env_file = ".env"

settings = Settings()
