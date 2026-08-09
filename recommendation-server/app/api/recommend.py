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
    product_category,
)


router = APIRouter(prefix="/recommendations", tags=["recommendations"])


@router.post("", response_model=RecommendResponse)
def recommend(request: RecommendRequest):
    if not request.batches:
        raise HTTPException(status_code=400, detail="추천 배치가 하나 이상 필요합니다.")

    normalized_categories = [
        normalize_category(batch.category)
        for batch in request.batches
    ]
    if len(normalized_categories) != len(set(normalized_categories)):
        raise HTTPException(status_code=400, detail="추천 카테고리가 중복되었습니다.")
    if any(
            category not in PRODUCT_CATEGORY_KEYWORDS
            for category in normalized_categories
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
                category=(
                    request.batches[0].category
                    if len(request.batches) == 1
                    else "all"
                ),
                avoidances=request.avoidances,
                survey_categories=request.survey_categories,
                photo_weight=request.photo_weight,
            )
        except ValueError as error:
            raise HTTPException(status_code=404, detail=str(error))

    return {
        "user_id": request.user_id,
        "algorithm": match_algorithm.version,
        "batches": [
            {
                "category": batch.category,
                "batch_id": batch.batch_id,
                "results": [
                    result
                    for result in results
                    if product_category(result) == normalized_category
                ],
            }
            for batch, normalized_category in zip(
                request.batches,
                normalized_categories,
            )
        ],
    }
