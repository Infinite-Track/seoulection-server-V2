import httpx
from app.core.config import settings
from app.core.errors import ServiceError
from app.db.redis import get_redis


def check_experiment(distinct_id):
    if not settings.posthog_enabled or not settings.posthog_project_token or not distinct_id:
        return
    try:
        response=httpx.post(settings.posthog_host.rstrip("/")+"/flags/?v=2",
            json={"api_key":settings.posthog_project_token,"distinct_id":distinct_id},timeout=2.0)
        response.raise_for_status()
        value=response.json().get("featureFlags",{}).get(settings.guest_recommend_experiment_flag_key)
    except (httpx.HTTPError, ValueError, AttributeError):
        return  # Existing QA policy: unavailable flag evaluation allows the guest path.
    if value is False or value == "control":
        raise ServiceError(403,"GUEST_RECOMMENDATION_LOGIN_REQUIRED","Please log in to get recommendations.")


def consume_quota(ip, detail=False):
    limit=200 if detail else 20
    key=f"guest-recommend{'-detail' if detail else ''}:ip:{ip}"
    count, ttl=get_redis().eval("""
        local n=redis.call('INCR',KEYS[1])
        if n==1 then redis.call('EXPIRE',KEYS[1],ARGV[1]) end
        return {n,redis.call('TTL',KEYS[1])}
    """,1,key,86400)
    if count>limit:
        error=ServiceError(429,"RATE_LIMITED","Please try again later.")
        error.headers={"Retry-After":str(max(1,ttl))}
        raise error
