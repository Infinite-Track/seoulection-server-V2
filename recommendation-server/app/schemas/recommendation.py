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
    user_id: int
    skin_report_id: int
    skin_type_code: str
    categories: list[SkinCategorySnapshot]
    limit: int = 5
    algorithm: str | None = None
    batches: list[RecommendationBatchRequest]


class FeatureContribution(BaseModel):
    feature: str
    contribution: float
    targets: list[str]


class ProductScore(BaseModel):
    product_id: str | None = None
    product_name: str
    brand: str | None = None
    category: str | None = None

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
    user_id: int
    algorithm: str
    batches: list[RecommendationBatchResponse]
