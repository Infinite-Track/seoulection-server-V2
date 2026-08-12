from fastapi import APIRouter, HTTPException

from app.core.config import settings
from app.db.postgres import get_connection
from app.db.redis import get_redis
from app.repository.product_repository import ProductRepository
from app.repository.recommendation_exclusion_repository import (
    RecommendationExclusionRepository,
)
from app.scoring.algorithms import resolve_match_algorithm
from app.schemas.recommendation import RecommendRequest, RecommendResponse
from app.services.recommendation_service import (
    PRODUCT_CATEGORY_KEYWORDS,
    RecommendationService,
    normalize_category,
)


router = APIRouter(prefix="/recommendations", tags=["recommendations"])


@router.post("", response_model=RecommendResponse)
def recommend(request: RecommendRequest):
    normalized_category = normalize_category(request.product_category)
    if (
            normalized_category != "all"
            and normalized_category not in PRODUCT_CATEGORY_KEYWORDS
    ):
        raise HTTPException(status_code=400, detail="지원하지 않는 추천 카테고리입니다.")

    try:
        match_algorithm = resolve_match_algorithm(request.algorithm)
    except ValueError as error:
        raise HTTPException(status_code=400, detail=str(error))

    with get_connection() as connection:
        service = RecommendationService(
            product_repository=ProductRepository(connection),
            recommendation_exclusion_repository=RecommendationExclusionRepository(
                redis_client=get_redis(),
                ttl_days=settings.recommendation_exclusion_ttl_days,
            ),
        )

        try:
            results = service.recommend(
                user_id=request.user_id,
                skin_type_code=request.skin_type_code,
                categories=request.categories,
                limit=request.limit,
                match_algorithm=match_algorithm,
                category=request.product_category,
                avoidances=request.avoidances,
                survey_categories=request.survey_categories,
                photo_weight=request.photo_weight,
            )
        except ValueError as error:
            raise HTTPException(status_code=404, detail=str(error))

    return {
        "user_id": request.user_id,
        "algorithm": match_algorithm.version,
        "results": results,
    }
