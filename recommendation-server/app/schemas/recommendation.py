from uuid import UUID

from pydantic import BaseModel


class SkinCategorySnapshot(BaseModel):
    key: str
    label: str | None = None
    score: float


class RecommendRequest(BaseModel):
    batch_id: UUID
    user_id: int
    skin_report_id: int
    skin_type_code: str
    categories: list[SkinCategorySnapshot]
    limit: int = 5


class ProductScore(BaseModel):
    product_id: str | None = None
    product_name: str
    brand: str | None = None
    category: str | None = None

    final_score: float
    match_score: float
    cosine_similarity: float
    need_weighted_product_strength: float
    skin_type_score: float
    risk_penalty: float

    filtered: bool
    filter_reasons: list[str]
    matched_features: list[str]


class RecommendResponse(BaseModel):
    batch_id: UUID
    user_id: int
    results: list[ProductScore]
