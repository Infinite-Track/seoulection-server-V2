import jwt
from fastapi import Header
from redis.exceptions import RedisError
from app.core.config import settings
from app.core.errors import ServiceError
from app.db.redis import get_redis


def current_user(authorization: str = Header(default="")) -> int:
    try:
        if not authorization.startswith("Bearer ") or len(settings.jwt_secret.encode()) < 32:
            raise ValueError()
        claims = jwt.decode(authorization[7:], settings.jwt_secret, algorithms=["HS256"],
            options={"require": ["sub", "exp", "jti", "gen"]})
        user_id = int(claims["sub"])
        if user_id <= 0 or not isinstance(claims["jti"], str) or not claims["jti"].strip():
            raise ValueError()
        if type(claims["gen"]) is not int:
            raise ValueError()
    except (jwt.PyJWTError, ValueError, TypeError):
        raise ServiceError(401, "UNAUTHENTICATED", "Please log in.")
    try:
        redis = get_redis()
        generation = int(redis.get(f"user:{user_id}:tokenGen") or 0)
        revoked = redis.exists(f"blacklist:{claims['jti']}")
    except (RedisError, ValueError):
        raise ServiceError(503, "SERVICE_UNAVAILABLE", "Please try again shortly.")
    if revoked or generation != claims["gen"]:
        raise ServiceError(401, "UNAUTHENTICATED", "Please log in.")
    return user_id
