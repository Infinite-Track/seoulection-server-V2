import httpx
from app.core.config import settings
from app.core.errors import ServiceError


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

