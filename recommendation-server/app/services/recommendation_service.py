from __future__ import annotations

from app.scoring.algorithms import DEFAULT_MATCH_ALGORITHM, MatchAlgorithm
from app.scoring.scorer import score_product


PRODUCT_CATEGORY_KEYWORDS = {
    "cleansers": ("cleanser", "cleansing"),
    "toners": ("toner", "mist", "pad"),
    "treatments": (
        "serum",
        "ampoule",
        "essence",
        "retinol",
        "treatment",
        "solution",
        "acne",
        "spot",
        "wrinkle",
    ),
    "moisturizers": (
        "cream",
        "moisturizer",
        "lotion",
        "emulsion",
        "balm",
        "gel",
    ),
    "sunscreens": ("sunscreen", "sun stick"),
    "face_masks": ("mask", "patch"),
}

PRODUCT_CATEGORY_ORDER = (
    "treatments",
    "cleansers",
    "toners",
    "moisturizers",
    "sunscreens",
    "face_masks",
)

PRODUCT_CLASSIFICATION_ORDER = (
    "cleansers",
    "sunscreens",
    "face_masks",
    "toners",
    "treatments",
    "moisturizers",
)


def normalize_category(category: str | None) -> str:
    return (category or "all").strip().lower().replace(" ", "_")


def product_category(product: dict) -> str | None:
    searchable = " ".join([
        str(product.get("category") or ""),
        str(product.get("product_name") or ""),
    ]).lower()

    for category in PRODUCT_CLASSIFICATION_ORDER:
        if any(
                keyword in searchable
                for keyword in PRODUCT_CATEGORY_KEYWORDS[category]
        ):
            return category
    return None


def matches_product_category(product: dict, category: str | None) -> bool:
    normalized_category = normalize_category(category)
    if normalized_category == "all":
        return True

    if normalized_category not in PRODUCT_CATEGORY_KEYWORDS:
        raise ValueError(f"지원하지 않는 추천 카테고리입니다: {category}")

    return product_category(product) == normalized_category


class RecommendationService:
    def __init__(
        self,
        product_repository,
        recommendation_exclusion_repository,
    ):
        self.product_repository = product_repository
        self.recommendation_exclusion_repository = (
            recommendation_exclusion_repository
        )

    def recommend(
            self,
            user_id: int,
            skin_type_code: str,
            categories: list,
            limit: int = 5,
            match_algorithm: MatchAlgorithm = DEFAULT_MATCH_ALGORITHM,
            category: str | None = None,
    ):
        user_features = {
            category.key: category.score
            for category in categories
        }

        excluded_product_ids = (
            self.recommendation_exclusion_repository.find_product_ids(
                user_id=user_id,
            )
        )

        products = self.product_repository.find_all(limit=500)
        products = [
            product
            for product in products
            if matches_product_category(product, category)
        ]

        scored_products = []

        for product in products:
            product_id = product.get("product_id")

            if product_id in excluded_product_ids:
                continue

            filter_reasons = []

            scored = score_product(
                user_features=user_features,
                skin_type_code=skin_type_code,
                product=product,
                filter_reasons=filter_reasons,
                match_algorithm=match_algorithm,
            )

            scored_products.append(scored)

        scored_products.sort(
            key=lambda item: item["final_score"],
            reverse=True,
        )

        if normalize_category(category) == "all":
            # 최초 all 요청의 limit은 전체 개수가 아니라 카테고리당 개수다.
            # 프론트는 이 한 번의 응답을 여섯 탭으로 나누고, 이후 Retry부터
            # 선택한 카테고리만 다시 요청한다.
            results = []
            for product_category_key in PRODUCT_CATEGORY_ORDER:
                category_results = [
                    product
                    for product in scored_products
                    if product_category(product) == product_category_key
                ]
                results.extend(category_results[:limit])
        else:
            results = scored_products[:limit]

        self.recommendation_exclusion_repository.add(
            user_id=user_id,
            product_ids=[product.get("product_id") for product in results],
        )

        return results
