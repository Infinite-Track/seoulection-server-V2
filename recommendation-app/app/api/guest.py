import httpx
from fastapi import APIRouter, Depends, Header
from pydantic import BaseModel, Field
from app.core.auth import Identity, optional_identity
from app.core.config import settings
from app.core.errors import ServiceError
from app.services.guest_policy import check_experiment
from app.services.service_clients import RemoteProductRepository, scoring_categories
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
    # "더 보기" — 같은 답으로 다음 묶음을 뽑을 때 이미 본 상품을 뺀다(사진 추천과 같다). 없으면 빈 목록(예전 앱 호환).
    excludeProductIds: list[str] = Field(default_factory=list,max_length=500)

class PhotoCategory(BaseModel):
    key: str = Field(min_length=1,max_length=64)
    score: float = Field(ge=0,le=1)

class GuestPhotoRequest(BaseModel):
    skinTypeCode: str | None = Field(default=None,max_length=32)
    categories: list[PhotoCategory] = Field(min_length=1,max_length=30)
    avoidances: list[str] = Field(default_factory=list,max_length=50)
    answers: list[Answer] = Field(default_factory=list,max_length=100)
    excludeProductIds: list[str] = Field(default_factory=list,max_length=500)
    limit: int = Field(default=10,ge=1,le=100)
    algorithm: str | None = None
    category: str = "all"

class GuestDemoRequest(BaseModel):
    profileCodes: list[str] = Field(min_length=1,max_length=20)
    limit: int = Field(default=10,ge=1,le=100)
    algorithm: str | None = None
    category: str = "all"

class GuestDetailRequest(BaseModel):
    product_id: str = Field(min_length=1,max_length=64)
    matched_features: list[str] = Field(default_factory=list,max_length=20)
    feature_contributions: list[FeatureContribution] = Field(default_factory=list,max_length=20)
    survey_categories: list[SkinCategorySnapshot] = Field(default_factory=list,max_length=30)
    final_score: float = 0
    # survey_categories 중 사진 분석에서 온 지표(웹 광고 유입 비회원 사진 흐름만). 없으면 전부 설문 점수로 본다.
    photo_category_keys: list[str] = Field(default_factory=list,max_length=30)


def recommendation_scores(categories: list[dict], photo_category_keys: list[str]) -> list[dict]:
    """클라이언트가 다시 보낸 원점수를 skin-app 이 등급 경계에 맞춰 편 점수로 바꾼다(V1 #90) — 회원 상세와 같은 기준.
    상세 화면의 필요도 표시용이라 skin-app 이 안 되면 원점수로 그냥 보여 준다(fail-open)."""
    try:
        response=httpx.post(settings.skin_base_url+"/internal/v1/recommendation-scores",
            headers={"X-Service-Key":settings.service_api_key},
            json={"categories":categories,"photo_category_keys":photo_category_keys}, timeout=3.0)
        response.raise_for_status()
        return response.json()["categories"]
    except (httpx.HTTPError,ValueError,KeyError):
        return categories

def guard(identity, authorization, distinct_id):
    if identity is not None:
        pass  # 회원 — 게이트웨이가 토큰을 받아들이고 신원을 붙였다. 실험 대상 검사를 건너뛴다.
    elif authorization:
        # 토큰을 보냈는데 신원이 없다 = 게이트웨이가 토큰을 **거부**했다(만료·위조·로그아웃). 이 경로는 공개라
        # 게이트웨이가 막지 않고 신원 없이 넘긴다. 비회원으로 흘리면 막 만료된 회원이 401 대신 403(로그인 필요)을
        # 받아 프론트가 토큰 갱신을 시도하지 않는다 → 스스로 검증하던 때와 같은 계약(401)을 유지한다.
        # ⚠️ 한계: 게이트웨이의 토큰 저장소(Redis) 장애도 여기서는 401 로 보인다(503 을 구분할 신호가 없다).
        raise ServiceError(401,"UNAUTHENTICATED","Please log in.")
    else:
        check_experiment(distinct_id)

@router.post("/api/v1/products/guest-recommend")
def recommend_guest(body: GuestRequest, identity: Identity | None = Depends(optional_identity),
                    authorization: str = Header(default=""),
                    x_posthog_distinct_id: str | None = Header(default=None)):
    guard(identity,authorization,x_posthog_distinct_id)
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
    results=RecommendationService(RemoteProductRepository(),None).recommend(
        user_id=None,skin_type_code=skin["skin_type_code"],
        categories=[SkinCategorySnapshot.model_validate(c) for c in scoring_categories(skin)],
        limit=body.limit,match_algorithm=algorithm,category=category,avoidances=skin["avoidances"],
        avoid_ingredient_groups=skin.get("avoid_ingredient_groups", []), avoid_ingredient_names=skin.get("avoid_ingredient_names", []),
        requested_excluded_product_ids=body.excludeProductIds)
    # skin_type_code/skin_type_source: 설문으로 계산(COMPUTED)·자기 선언(SELF_DECLARED)한 피부타입 — 결과 화면 설명용(V1 #84).
    return {"user_id":None,"algorithm":algorithm.version,"results":results,"survey_categories":skin["categories"],
            "skin_type_code":skin.get("skin_type_code"),"skin_type_source":skin.get("skin_type_source")}

@router.post("/api/v1/products/guest-photo-recommend")
def recommend_guest_photo(body: GuestPhotoRequest):
    """광고 유입 비회원의 사진 분석 결과(브라우저가 들고 있는 지표)로 추천한다. 설문 답이 오면 사진과 합쳐 정교화한다.
    아무것도 저장하지 않는다 — "더 보기"는 클라이언트가 이미 받은 상품 id 를 excludeProductIds 로 다시 보낸다.
    광고 유입 경로 자체가 실험 대상이라 PostHog 실험 게이트는 두지 않는다(V1 과 같다)."""
    category=normalize_category(body.category)
    try:
        if category != "all" and category not in PRODUCT_CATEGORY_KEYWORDS: raise ValueError()
        algorithm=resolve_match_algorithm(body.algorithm)
    except ValueError:
        raise ServiceError(400,"INVALID_PRODUCT_QUERY","Please check category and algorithm.")
    try:
        response=httpx.post(settings.skin_base_url+"/internal/v1/guest/photo-recommendation-input",
            headers={"X-Service-Key":settings.service_api_key},
            json=body.model_dump(include={"skinTypeCode","categories","avoidances","answers"}), timeout=5.0)
        if response.status_code == 400:
            raise ServiceError(400,"INVALID_INPUT","Please check your analysis result and survey answers.")
        response.raise_for_status()
        skin=response.json()
    except (httpx.HTTPError,ValueError):
        raise ServiceError(503,"SERVICE_UNAVAILABLE","Please try again shortly.")
    results=RecommendationService(RemoteProductRepository(),None).recommend(
        user_id=None,skin_type_code=skin["skin_type_code"],
        categories=[SkinCategorySnapshot.model_validate(c) for c in scoring_categories(skin)],
        limit=body.limit,match_algorithm=algorithm,category=category,avoidances=skin["avoidances"],
        avoid_ingredient_groups=skin.get("avoid_ingredient_groups", []), avoid_ingredient_names=skin.get("avoid_ingredient_names", []),
        requested_excluded_product_ids=body.excludeProductIds)
    return {"user_id":None,"algorithm":algorithm.version,"results":results,"survey_categories":skin["categories"],
            "trusted_category_keys":skin.get("trusted_category_keys", [])}

@router.post("/api/v1/products/guest-demo-recommend")
def recommend_guest_demo(body: GuestDemoRequest):
    """광고 유입 비회원의 데모 얼굴 추천(/start, V1 #85). 로그인·사진·설문 없이 고른 얼굴 코드만으로 계산하고 저장하지 않는다.
    응답의 source = "DEMO" 로 화면이 "AI 예시 얼굴 기반 체험용 추천" 문구를 띄운다. 유입 첫 화면이라 실험 게이트는 두지 않는다."""
    category=normalize_category(body.category)
    try:
        if category != "all" and category not in PRODUCT_CATEGORY_KEYWORDS: raise ValueError()
        algorithm=resolve_match_algorithm(body.algorithm)
    except ValueError:
        raise ServiceError(400,"INVALID_PRODUCT_QUERY","Please check category and algorithm.")
    try:
        response=httpx.post(settings.skin_base_url+"/internal/v1/guest/demo-recommendation-input",
            headers={"X-Service-Key":settings.service_api_key},
            json={"profileCodes":body.profileCodes}, timeout=5.0)
        if response.status_code == 400:
            raise ServiceError(400,"INVALID_INPUT","Please check the selected demo faces.")
        response.raise_for_status()
        skin=response.json()
    except (httpx.HTTPError,ValueError):
        raise ServiceError(503,"SERVICE_UNAVAILABLE","Please try again shortly.")
    results=RecommendationService(RemoteProductRepository(),None).recommend(
        user_id=None,skin_type_code=skin.get("skin_type_code") or "",
        categories=[SkinCategorySnapshot.model_validate(c) for c in scoring_categories(skin)],
        limit=body.limit,match_algorithm=algorithm,category=category,avoidances=[],
        avoid_ingredient_groups=[], avoid_ingredient_names=[])
    return {"user_id":None,"algorithm":algorithm.version,"results":results,"survey_categories":skin["categories"],
            "source":"DEMO","demo_profile_codes":skin.get("demo_profile_codes", [])}

@router.post("/api/v1/products/guest-recommend/detail")
def guest_detail(body: GuestDetailRequest, identity: Identity | None = Depends(optional_identity),
                 authorization: str = Header(default=""),
                 x_posthog_distinct_id: str | None = Header(default=None)):
    guard(identity,authorization,x_posthog_distinct_id)
    return detail(body.model_dump(),
        recommendation_scores([c.model_dump() for c in body.survey_categories], body.photo_category_keys))
