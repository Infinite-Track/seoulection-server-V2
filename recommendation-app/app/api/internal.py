"""서비스 간 내부 API. 사용자 토큰·신원 헤더를 보지 않는다 — 인증은 서비스 키뿐이다(require_service_key).

게이트웨이는 /internal 을 라우팅하지 않는다. 새 내부 API 는 이 라우터에 추가하면 관문이 자동으로 걸린다.
"""
from fastapi import APIRouter, Depends
from pydantic import BaseModel, Field
from app.core.auth import require_service_key
from app.db.postgres import get_connection
from app.repository.history_repository import HistoryRepository

router = APIRouter(prefix="/internal/v1", dependencies=[Depends(require_service_key)])


class FirstPicksRequest(BaseModel):
    user_id: int = Field(gt=0)
    # 홈 한 화면 분량이다. 상한은 실수로 카탈로그 전체를 보내는 호출을 막으려는 것.
    product_ids: list[str] = Field(default_factory=list, max_length=500)


@router.post("/recommendations/first-picks")
def first_picks(body: FirstPicksRequest):
    """product-catalog 의 홈이 부른다 — 주어진 상품 중 이 사용자의 첫 추천에 들어 있던 것만 돌려준다."""
    if not body.product_ids:
        return {"product_ids": []}
    with get_connection() as connection:
        return {"product_ids": HistoryRepository(connection).first_pick_product_ids(body.user_id, body.product_ids)}
