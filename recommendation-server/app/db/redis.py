from redis import Redis

from app.core.config import settings


client = Redis.from_url(settings.redis_url, decode_responses=True)


def get_redis() -> Redis:
    return client
