import httpx
from fastapi import APIRouter, Request, Header
from pydantic import BaseModel, Field
from app.core.auth import current_user
from app.core.config import settings
from app.core.errors import ServiceError
from app.services.guest_policy import check_experiment, consume_quota
from app.services.service_clients import RemoteProductRepository
from app.services.recommendation_service import RecommendationService, normalize_category, PRODUCT_CATEGORY_KEYWORDS
from app.schemas.recommendation import SkinCategorySnapshot, FeatureContribution
from app.scoring.algorithms import resolve_match_algorithm
from app.services.detail import detail

router=APIRouter()

class Answer(BaseModel):
    questionKey: str = Field(min_length=1,max_length=32)
    codes: list[str] = Field(max_length=50)

class GuestRequest(BaseModel):
    answers: list[Answer] = Field(max_length=100)
    avoidances: list[str] = Field(max_length=50)
    limit: int = Field(default=5,ge=1,le=100)
    algorithm: str | None = None
    category: str = "all"

class GuestDetailRequest(BaseModel):
    product_id: str = Field(min_length=1,max_length=64)
    matched_features: list[str] = Field(default_factory=list,max_length=20)
    feature_contributions: list[FeatureContribution] = Field(default_factory=list,max_length=20)
    survey_categories: list[SkinCategorySnapshot] = Field(default_factory=list,max_length=30)
    final_score: float = 0

def guard(request, authorization, distinct_id, detail_request=False):
    if authorization:
        current_user(authorization)
    else:
        check_experiment(distinct_id)
    consume_quota(request.client.host if request.client else "unknown",detail_request)

@router.post("/api/v1/products/guest-recommend")
def recommend_guest(body: GuestRequest, request: Request, authorization: str = Header(default=""),
                    x_posthog_distinct_id: str | None = Header(default=None)):
    guard(request,authorization,x_posthog_distinct_id)
    category=normalize_category(body.category)
    try:
        if category != "all" and category not in PRODUCT_CATEGORY_KEYWORDS: raise ValueError()
        algorithm=resolve_match_algorithm(body.algorithm)
    except ValueError:
        raise ServiceError(400,"INVALID_PRODUCT_QUERY","Please check category and algorithm.")
    try:
        response=httpx.post(settings.skin_base_url+"/internal/v1/survey/recommendation-input",
            headers={"X-Service-Key":settings.service_api_key},
            json=body.model_dump(include={"answers","avoidances"}), timeout=5.0)
        if response.status_code == 400:
            raise ServiceError(400,"INVALID_INPUT","Please check your survey answers.")
        response.raise_for_status()
        skin=response.json()
    except (httpx.HTTPError,ValueError):
        raise ServiceError(503,"SERVICE_UNAVAILABLE","Please try again shortly.")
    results=RecommendationService(RemoteProductRepository(authorization),None).recommend(
        user_id=None,skin_type_code=skin["skin_type_code"],
        categories=[SkinCategorySnapshot.model_validate(c) for c in skin["categories"]],
        limit=body.limit,match_algorithm=algorithm,category=category,avoidances=skin["avoidances"])
    return {"user_id":None,"algorithm":algorithm.version,"results":results,"survey_categories":skin["categories"]}

@router.post("/api/v1/products/guest-recommend/detail")
def guest_detail(body: GuestDetailRequest, request: Request, authorization: str = Header(default=""),
                 x_posthog_distinct_id: str | None = Header(default=None)):
    guard(request,authorization,x_posthog_distinct_id,True)
    return detail(body.model_dump(),[c.model_dump() for c in body.survey_categories],authorization)
