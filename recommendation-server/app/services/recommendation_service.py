from __future__ import annotations

from app.scoring.algorithms import DEFAULT_MATCH_ALGORITHM, MatchAlgorithm
from app.scoring.hard_filter import apply_hard_filter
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


def merge_user_features(
        categories: list,
        survey_categories: list,
        photo_weight: float | None = None,
) -> dict:
    """사진 분석 특징 점수와 설문 자가진단 점수를 photo_weight로 가중 병합한다.

    같은 키가 둘 다에 있으면 photo_weight로 섞는다 — 사진이 잘못 찍혔을 수도 있어서
    무조건 사진이 이기게 두지 않는다. 한쪽에만 있는 키는 그 값을 그대로 쓴다
    (섞을 대상이 없으니 가중치가 의미 없다). 이 병합 정책은 스코어링 로직의 일부라
    api-server가 아니라 여기(추천 알고리즘이 사는 곳)에 둔다 — 나중에 정책이
    바뀌어도(예: 알고리즘 버전마다 다른 병합 규칙) api-server를 건드릴 필요가 없다.

    photo_weight가 없으면(None) 1.0 — 사진을 전적으로 신뢰하던 기존 동작과 같다.
    실제 값은 api-server가 SkinReport.photoSharpness(분석 시점에 이미지 품질로 계산한
    값, 없으면 어드민이 정한 기본값)에서 채워 보낸다.
    """
    weight = photo_weight if photo_weight is not None else 1.0

    photo_features = {category.key: category.score for category in categories}
    survey_features = {category.key: category.score for category in survey_categories}

    user_features = dict(photo_features)
    for key, survey_score in survey_features.items():
        if key in photo_features:
            user_features[key] = weight * photo_features[key] + (1 - weight) * survey_score
        else:
            user_features[key] = survey_score
    return user_features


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
            user_id: int | None,
            skin_type_code: str,
            categories: list,
            limit: int = 5,
            match_algorithm: MatchAlgorithm = DEFAULT_MATCH_ALGORITHM,
            category: str | None = None,
            avoidances: list[str] = (),
            survey_categories: list = (),
            photo_weight: float | None = None,
    ):
        # user_id가 없으면 비회원 요청이다 — 신원이 없으니 남길 이력도, 뺄 이력도 없다.
        # (제외 목록 조회·기록을 아예 건드리지 않는다. 대충 지어낸 id로 흉내 내지 않는다 —
        # 그러면 Redis에 그 가짜 id로 뭔가가 남는다.)
        user_features = merge_user_features(categories, survey_categories, photo_weight)

        excluded_product_ids = (
            self.recommendation_exclusion_repository.find_product_ids(
                user_id=user_id,
            )
            if user_id is not None
            else set()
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

            filter_reasons = apply_hard_filter(avoidances, product)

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

        if user_id is not None:
            self.recommendation_exclusion_repository.add(
                user_id=user_id,
                product_ids=[product.get("product_id") for product in results],
            )

        return results
