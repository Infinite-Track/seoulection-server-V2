from pydantic import BaseModel, Field


class SkinCategorySnapshot(BaseModel):
    key: str
    label: str | None = None
    score: float


class RecommendRequest(BaseModel):
    # 회원 경로에서는 항상 채워진다. 비회원 "설문만" 경로는 신원·사진 리포트가 아예 없으므로
    # 둘 다 없이 온다 — 응답도 신원 없이 나가고, 추천 이력·제외 목록에도 아무것도 안 남는다.
    user_id: int | None = None
    skin_report_id: int | None = None
    skin_type_code: str = ""
    # ⚠️ 피부 특징 점수다(수분·유분·민감도…). 아래 product_category(상품 분류)와 이름이
    #    비슷하지만 전혀 다른 것이다.
    categories: list[SkinCategorySnapshot]
    # 이 요청 전체에서 뽑을 상품 개수. 카테고리당 개수가 아니다 — "all"이면 카테고리를
    # 가리지 않고 점수 상위 limit개를 준다.
    limit: int = 5
    algorithm: str | None = None
    # 추천 대상 상품 분류. "all"이면 전 카테고리를 한 풀로 보고 뽑는다.
    product_category: str = "all"
    avoidances: list[str] = Field(default_factory=list)


class FeatureContribution(BaseModel):
    feature: str
    contribution: float
    targets: list[str]


class ProductScore(BaseModel):
    product_id: str | None = None
    product_name: str
    brand: str | None = None
    # 카탈로그 원본 분류("Serum", "Ampoule"…). 화면 탭 키가 아니다.
    category: str | None = None
    # 화면 탭 키("treatments", "face masks"…). 상품명까지 훑는 키워드 매칭 결과라
    # category만으로는 알 수 없어 서버가 계산해 내려준다. 어디에도 안 걸리면 None.
    recommendation_category: str | None = None
    thumbnail_url: str | None = None

    final_score: float
    match_score: float
    dot_product: float
    cosine_similarity: float
    need_weighted_product_strength: float
    skin_type_score: float
    risk_penalty: float

    filtered: bool
    filter_reasons: list[str]
    matched_features: list[str]
    feature_contributions: list[FeatureContribution] = Field(default_factory=list)


class RecommendResponse(BaseModel):
    user_id: int | None = None
    algorithm: str
    # 점수 내림차순 평면 목록. 카테고리별로 묶어 보내지 않는다 — 각 항목이 category를
    # 갖고 있으므로 화면이 필요하면 그걸로 나누면 된다.
    results: list[ProductScore]
