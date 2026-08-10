from uuid import UUID

from pydantic import BaseModel, Field


class SkinCategorySnapshot(BaseModel):
    key: str
    label: str | None = None
    score: float


class RecommendationBatchRequest(BaseModel):
    category: str
    batch_id: UUID


class RecommendRequest(BaseModel):
    # 회원 경로에서는 항상 채워진다. 비회원 "설문만" 경로는 신원·사진 리포트가 아예 없으므로
    # 둘 다 없이 온다 — 응답도 신원 없이 나가고, 추천 이력·제외 목록에도 아무것도 안 남는다.
    user_id: int | None = None
    skin_report_id: int | None = None
    skin_type_code: str = ""
    categories: list[SkinCategorySnapshot]
    limit: int = 5
    algorithm: str | None = None
    batches: list[RecommendationBatchRequest]
    avoidances: list[str] = Field(default_factory=list)
    # 설문 자가진단 점수. 사진(categories)과 미리 합치지 않고 그대로 넘겨받는다 —
    # 병합 정책(사진 우선 등)은 RecommendationService.merge_user_features가 결정한다.
    survey_categories: list[SkinCategorySnapshot] = Field(default_factory=list)
    # 같은 키가 사진·설문 둘 다에 있을 때 사진 쪽에 줄 가중치(0.0~1.0). None/누락이면 1.0(기존 동작 —
    # 사진 전적 신뢰)으로 처리한다. 비회원 경로는 사진이 없어 실질적으로 안 쓰인다.
    photo_weight: float | None = None


class FeatureContribution(BaseModel):
    feature: str
    contribution: float
    targets: list[str]


class ProductScore(BaseModel):
    product_id: str | None = None
    product_name: str
    brand: str | None = None
    category: str | None = None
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


class RecommendationBatchResponse(BaseModel):
    category: str
    batch_id: UUID
    results: list[ProductScore]


class RecommendResponse(BaseModel):
    user_id: int | None = None
    algorithm: str
    batches: list[RecommendationBatchResponse]
