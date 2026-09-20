import logging
from redis.exceptions import RedisError
from fastapi import APIRouter, Depends, Query
from pydantic import BaseModel, Field
from app.core.auth import Identity, current_identity, current_user
from app.core.errors import ServiceError
from app.db.postgres import get_connection
from app.db.redis import get_redis
from app.core.config import settings
from app.repository.history_repository import HistoryRepository
from app.repository.recommendation_exclusion_repository import RecommendationExclusionRepository
from app.services.recommendation_service import RecommendationService, normalize_category, PRODUCT_CATEGORY_KEYWORDS
from app.services.service_clients import RemoteProductRepository, skin_input
from app.scoring.algorithms import resolve_match_algorithm
from app.schemas.recommendation import SkinCategorySnapshot

router = APIRouter()

class MemberRequest(BaseModel):
    skinReportId: int = Field(gt=0)
    limit: int = Field(default=5, ge=1, le=100)
    algorithm: str | None = None
    category: str = "all"

# skin 을 부르는 엔드포인트는 user_id 가 아니라 Identity 전체를 받는다 — skin(header 모드)에 신원을 그대로 넘겨야 한다.
@router.post("/api/v1/products/recommend")
def recommend_member(body: MemberRequest, identity: Identity = Depends(current_identity)):
    user_id = identity.user_id
    category = normalize_category(body.category)
    if category != "all" and category not in PRODUCT_CATEGORY_KEYWORDS:
        raise ServiceError(400,"INVALID_PRODUCT_QUERY","That category isn't valid.")
    try:
        algorithm = resolve_match_algorithm(body.algorithm)
    except ValueError:
        raise ServiceError(400,"INVALID_PRODUCT_QUERY","That algorithm isn't valid.")
    skin = skin_input(body.skinReportId, identity)
    service = RecommendationService(RemoteProductRepository(),
        RecommendationExclusionRepository(get_redis(), settings.recommendation_exclusion_ttl_days))
    results = service.recommend(user_id=user_id, skin_type_code=skin["skin_type_code"],
        categories=[SkinCategorySnapshot.model_validate(c) for c in skin["categories"]],
        limit=body.limit, match_algorithm=algorithm, category=category, avoidances=skin["avoidances"], persist_exclusions=False)
    with get_connection() as connection:
        results = HistoryRepository(connection).record(user_id, body.skinReportId, algorithm.version, results)
    try:
        service.recommendation_exclusion_repository.add(user_id=user_id, product_ids=[r["product_id"] for r in results])
    except RedisError:
        logging.getLogger(__name__).exception("Could not update recommendation exclusions after history commit")
    return {"user_id":user_id,"algorithm":algorithm.version,"results":results}

@router.get("/api/v1/recommendations/history")
def history(cursor: str | None = None, size: int = Query(default=20,ge=1,le=100), user_id: int = Depends(current_user)):
    with get_connection() as connection:
        return HistoryRepository(connection).page(user_id,cursor,size)

@router.get("/api/v1/recommendations/items/{item_id}")
def item(item_id: int, identity: Identity = Depends(current_identity)):
    with get_connection() as connection:
        snapshot = HistoryRepository(connection).item(identity.user_id,item_id)
    from app.services.detail import detail
    skin = skin_input(snapshot["skin_report_id"], identity)
    return detail(snapshot, skin["categories"], item_id)
