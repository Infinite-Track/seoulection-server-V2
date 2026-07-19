from fastapi import APIRouter, HTTPException

from app.core.config import settings
from app.db.postgres import get_connection
from app.db.redis import get_redis
from app.repository.product_repository import ProductRepository
from app.repository.recommendation_exclusion_repository import (
    RecommendationExclusionRepository,
)
from app.schemas.recommendation import RecommendRequest, RecommendResponse
from app.services.recommendation_service import RecommendationService


router = APIRouter(prefix="/recommendations", tags=["recommendations"])


@router.post("", response_model=RecommendResponse)
def recommend(request: RecommendRequest):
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
            )
        except ValueError as error:
            raise HTTPException(status_code=404, detail=str(error))

    return {
        "batch_id": request.batch_id,
        "user_id": request.user_id,
        "results": results,
    }
