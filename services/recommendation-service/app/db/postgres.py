import psycopg

from app.core.config import settings


def get_connection():
    return psycopg.connect(settings.database_url)


def get_legacy_connection():
    if not settings.legacy_database_url:
        raise RuntimeError("Legacy engine API requires LEGACY_DATABASE_URL")
    return psycopg.connect(settings.legacy_database_url)
