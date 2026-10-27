import logging
from decimal import Decimal, InvalidOperation
from redis.exceptions import RedisError
from fastapi import APIRouter, Depends, Query
from pydantic import BaseModel, Field
from app.core.auth import Identity, current_identity, current_user
from app.core.errors import ServiceError
from app.db.postgres import get_connection
from app.db.redis import get_redis
from app.core.config import settings
from app.repository.history_repository import HistoryRepository, encode_cursor
from app.repository.recommendation_exclusion_repository import RecommendationExclusionRepository
from app.services.recommendation_service import RecommendationService, normalize_category, PRODUCT_CATEGORY_KEYWORDS
from app.services import report_ordering
from app.services.service_clients import RemoteProductRepository, skin_input, latest_skin_input, catalog_items, scoring_categories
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
        categories=[SkinCategorySnapshot.model_validate(c) for c in scoring_categories(skin)],
        limit=body.limit, match_algorithm=algorithm, category=category, avoidances=skin["avoidances"], persist_exclusions=False,
        avoid_ingredient_groups=skin.get("avoid_ingredient_groups", []), avoid_ingredient_names=skin.get("avoid_ingredient_names", []),
        skin_report_id=body.skinReportId)
    with get_connection() as connection:
        results = HistoryRepository(connection).record(user_id, body.skinReportId, algorithm.version, results)
    try:
        # 제외 목록은 피부 리포트 단위다 — 새로 분석한 리포트는 처음부터 다시 추천한다(V1 #76).
        service.recommendation_exclusion_repository.add(skin_report_id=body.skinReportId, product_ids=[r["product_id"] for r in results])
    except RedisError:
        logging.getLogger(__name__).exception("Could not update recommendation exclusions after history commit")
    return {"user_id":user_id,"algorithm":algorithm.version,"results":results}

@router.get("/api/v1/recommendations/history")
def history(cursor: str | None = None, size: int = Query(default=20,ge=1,le=100), user_id: int = Depends(current_user)):
    with get_connection() as connection:
        return HistoryRepository(connection).page(user_id,cursor,size)

# 추천 이력 목록 한 줄에 미리 보여줄 상품 수.
REPORT_PREVIEW_SIZE = 3

@router.get("/api/v1/recommendations/reports")
def reports(cursor: str | None = None, size: int = Query(default=20,ge=1,le=50), user_id: int = Depends(current_user)):
    """추천 이력 목록 — 피부 리포트 하나를 한 줄로(마지막 추천 시각 최신순). 같은 리포트로 받은 처음 추천과
    Recommend again 은 언제 받았든 한 줄이다. 묶는 규칙을 화면마다 두지 않으려고 서버에서 묶는다(V1 #77)."""
    with get_connection() as connection:
        repository = HistoryRepository(connection)
        rows = repository.report_summaries(user_id, cursor, size)
        has_next = len(rows) > size
        rows = rows[:size]
        items = repository.report_items(user_id, [row["skin_report_id"] for row in rows])
    by_report = {}
    for item in items:
        by_report.setdefault(item["skin_report_id"], []).append(item)
    summaries = []
    for row in rows:
        ordered = report_ordering.order(by_report.get(row["skin_report_id"], []))
        summaries.append({"skin_report_id": row["skin_report_id"], "last_recommended_at": row["last_recommended_at"],
                          "product_count": len(ordered), "preview_items": ordered[:REPORT_PREVIEW_SIZE]})
    next_cursor = None
    if has_next and rows:
        last = rows[-1]
        next_cursor = encode_cursor(last["last_recommended_at"], last["skin_report_id"])
    return {"reports": summaries, "next_cursor": next_cursor, "has_next": has_next}

@router.get("/api/v1/recommendations/reports/{skin_report_id}")
def report(skin_report_id: int, user_id: int = Depends(current_user)):
    """피부 리포트 하나로 받은 추천 전부(중복 제거, 최신 알고리즘 버전 먼저, 점수 높은 순). Your Picks 와 이력 상세가 쓴다.
    남의 리포트이거나 아직 추천을 안 받았으면 빈 목록이다."""
    with get_connection() as connection:
        items = HistoryRepository(connection).report_items(user_id, [skin_report_id])
    last = max((item["recommended_at"] for item in items), default=None)
    return {"skin_report_id": skin_report_id, "last_recommended_at": last, "items": report_ordering.order(items)}

@router.get("/api/v1/recommendations/items/{item_id}")
def item(item_id: int, identity: Identity = Depends(current_identity)):
    with get_connection() as connection:
        snapshot = HistoryRepository(connection).item(identity.user_id,item_id)
    from app.services.detail import detail
    skin = skin_input(snapshot["skin_report_id"], identity)
    return detail(snapshot, scoring_categories(skin), item_id)


# 추천 서버가 한 번에 점수 매기는 상품 수 상한(RemoteProductRepository.find_all)과 같다.
FOR_YOU_MAX_PRODUCTS = 500


def validate_price_range(min_price: Decimal | None, max_price: Decimal | None) -> None:
    """가격 범위(달러) 검증 — product-app ProductPriceRange 와 같은 규칙이다(V1 #72).
    음수이거나 min > max 면 조용히 뒤집지 않고 INVALID_PRODUCT_QUERY(400)로 거절한다. 양 끝이 같아도 된다."""
    if (min_price is not None and min_price < 0) or (max_price is not None and max_price < 0) \
            or (min_price is not None and max_price is not None and min_price > max_price):
        raise ServiceError(400, "INVALID_PRODUCT_QUERY", "Please check your request.")


def in_price_range(item: dict, min_price: Decimal | None, max_price: Decimal | None) -> bool:
    """양 끝 포함(min <= price <= max). 범위를 하나라도 걸면 가격이 없는 상품은 빠진다 — "얼마 사이"에 드는지 알 수 없다."""
    if min_price is None and max_price is None:
        return True
    if item.get("price") is None:
        return False
    try:
        # JSON 숫자는 float 로 오므로 문자열을 거쳐 Decimal 로 비교한다(29.99 가 29.989999… 로 어긋나지 않게).
        price = Decimal(str(item["price"]))
    except InvalidOperation:
        return False
    return (min_price is None or price >= min_price) and (max_price is None or price <= max_price)


@router.get("/api/v1/products/for-you")
def products_for_you(brand: str | None = None, category: str | None = None,
                     avoidGroups: list[str] = Query(default_factory=list),
                     avoidIngredients: list[str] = Query(default_factory=list),
                     includeIngredients: list[str] = Query(default_factory=list),
                     minPrice: Decimal | None = None, maxPrice: Decimal | None = None,
                     identity: Identity = Depends(current_identity)):
    """카테고리 탭의 "For Your Skin" 정렬(V1 #67) — 카탈로그 목록을 이 유저의 피부 적합도 순으로 돌려준다.

    큐레이션 추천(/products/recommend)과 점수 계산은 같지만 **조회 전용**이다: 추천 이력에 저장하지 않고, 30일 제외 목록도
    읽거나 쓰지 않는다(user_id=None 으로 계산한다). 그걸 건드리면 목록을 둘러본 것만으로 홈의 Your Pick 과 다음 큐레이션이 바뀐다.

    페이지네이션이 없다(has_next 는 항상 false) — 점수는 요청마다 계산되는 값이라 커서로 이어 읽을 기준이 없다.
    피부 리포트가 없으면 SKIN_REPORT_NOT_FOUND(400) — 클라이언트는 스캔으로 유도한다.

    minPrice·maxPrice: 가격 범위(달러, 양 끝 포함, 한쪽만 줘도 됨) — 기본 목록과 같은 규칙이다(V1 #72).
    음수이거나 minPrice > maxPrice 면 INVALID_PRODUCT_QUERY(400), 숫자가 아니면 INVALID_INPUT(400). 범위를 걸면 가격 없는 상품은 빠진다.
    """
    # 피부·상품 서비스를 부르기 전에 거절한다.
    validate_price_range(minPrice, maxPrice)
    try:
        skin = latest_skin_input(identity)
    except ServiceError as error:
        if error.status == 404:
            raise ServiceError(400, "SKIN_REPORT_NOT_FOUND", "We couldn't find that skin analysis.")
        raise
    service = RecommendationService(RemoteProductRepository(),
        RecommendationExclusionRepository(get_redis(), settings.recommendation_exclusion_ttl_days))
    scored = service.recommend(user_id=None, skin_type_code=skin["skin_type_code"],
        categories=[SkinCategorySnapshot.model_validate(c) for c in scoring_categories(skin)],
        limit=FOR_YOU_MAX_PRODUCTS, category="all", avoidances=skin["avoidances"], persist_exclusions=False,
        avoid_ingredient_groups=skin.get("avoid_ingredient_groups", []),
        avoid_ingredient_names=skin.get("avoid_ingredient_names", []))
    # 결과는 점수 내림차순이다. 하드 필터에 걸린 상품(설문의 기피 항목·기피 성분)은 순위를 주지 않는다.
    rank = {}
    for result in scored:
        if result.get("filtered") or result.get("product_id") is None:
            continue
        rank.setdefault(result["product_id"], len(rank))
    # 어떤 상품이 이 카테고리에 속하는지는 카탈로그가 정한다 — 추천 쪽 카테고리는 상품명 키워드 매칭이라 어긋날 수 있다.
    # 그래서 전체를 점수 매기고, 기본 목록과 같은 조건으로 거른 카탈로그 목록을 그 순위로 다시 세운다. 화면에서 고른 성분 조건은
    # 카탈로그 쪽 쿼리가 맡고, 설문에서 고른 기피 성분은 위 하드 필터가 맡는다.
    ingredient_params = ([("avoidGroups", v) for v in avoidGroups] + [("avoidIngredients", v) for v in avoidIngredients]
                         + [("includeIngredients", v) for v in includeIngredients])
    catalog = catalog_items(brand, category, ingredient_params)
    # 순위가 없는 상품은 뺀다: 기피에 걸렸거나, 추천 후보에 없어(정규화 데이터 없음) 적합도를 말할 수 없는 상품이다.
    # 가격 범위는 카탈로그 응답의 price 로 여기서 거른다 — 카탈로그 내부 API 가 가격 조건을 받지 않는다.
    items = sorted((item for item in catalog.get("items", [])
                    if item.get("product_id") in rank and in_price_range(item, minPrice, maxPrice)),
                   key=lambda item: rank[item["product_id"]])
    return {"items": items, "next_cursor": None, "has_next": False}

