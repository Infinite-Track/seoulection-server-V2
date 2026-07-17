from fastapi import APIRouter, HTTPException

from app.db.mongo import get_database
from app.repository.product_repository import ProductRepository
from app.repository.recommendation_history_repository import RecommendationHistoryRepository
from app.schemas.recommendation import RecommendRequest, RecommendResponse
from app.services.recommendation_service import RecommendationService


router = APIRouter(prefix="/recommendations", tags=["recommendations"])


@router.post("", response_model=RecommendResponse)
def recommend(request: RecommendRequest):
    db = get_database()

    service = RecommendationService(
        product_repository=ProductRepository(db),
        recommendation_history_repository=RecommendationHistoryRepository(db),
    )

    try:
        results = service.recommend(
            batch_id=request.batch_id,
            user_id=request.user_id,
            skin_report_id=request.skin_report_id,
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
