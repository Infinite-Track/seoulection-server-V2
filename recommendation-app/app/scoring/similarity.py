import math

from app.scoring.algorithms import (
    DEFAULT_MATCH_ALGORITHM,
    MatchAlgorithm,
    MatchComponents,
)


PRODUCT_FEATURES = [
    "acne",
    "blackhead",
    "water",
    "melanin",
    "oily_intensity",
    "pores",
    "red_spot",
    "rough",
    "sensitivity",
    "wrinkle",
]

CONCERN_TARGETS: dict[str, list[str]] = {
    "wrinkle": [
        "anti_wrinkle",
        "anti_aging",
        "collagen_stimulating",
        "elasticity",
        "antioxidant",
        "photoprotection",
    ],
    "blackhead": ["exfoliating"],
    "acne": ["anti_acne", "sebum_control"],
    "sensitivity": [
        "anti_inflammatory",
        "wound_healing",
        "microbiome_balance",
    ],
    "melanin": [
        "anti_hyperpigmentation",
        "brightening",
        "antioxidant",
    ],
    "water": ["hydration"],
    "rough": ["exfoliating", "barrier_repair"],
    "red_spot": ["anti_inflammatory", "microbiome_balance"],
    "oily_intensity": ["sebum_control"],
}

MATCH_THRESHOLD = 0.2
MATCHED_FEATURE_LIMIT = 3


def skin_key_for(product_key: str) -> str:
    return f"{product_key}_score"


def normalize_score(value: float) -> float:
    value = float(value or 0.0)

    if value > 1:
        value = value / 100

    return max(0.0, min(1.0, value))


def to_user_need(skin_score: float) -> float:
    skin_score = normalize_score(skin_score)
    return 1.0 - skin_score


def build_user_vector(user_features: dict, features: list[str] = PRODUCT_FEATURES) -> list[float]:
    return [
        to_user_need(user_features.get(skin_key_for(feature), 1.0))
        for feature in features
    ]


def build_product_vector(product: dict, features: list[str] = PRODUCT_FEATURES) -> list[float]:
    return [
        normalize_score(product.get(feature, 0.0))
        for feature in features
    ]


def emphasize_by_need(user_vector: list[float], exponent: float) -> list[float]:
    """필요도를 거듭제곱해 큰 고민을 더 크게 반영한다. 차이가 근소하면 결과도 근소하게 남는다."""
    if exponent == 1.0:
        return user_vector
    return [value ** exponent for value in user_vector]


def dot_product(user_vector: list[float], product_vector: list[float]) -> float:
    return sum(
        user_value * product_value
        for user_value, product_value in zip(user_vector, product_vector)
    )


def cosine_similarity(user_vector: list[float], product_vector: list[float]) -> float:
    numerator = dot_product(user_vector, product_vector)

    user_norm = math.sqrt(
        sum(user_value * user_value for user_value in user_vector)
    )

    product_norm = math.sqrt(
        sum(product_value * product_value for product_value in product_vector)
    )

    if user_norm == 0 or product_norm == 0:
        return 0.0

    return numerator / (user_norm * product_norm)


def need_weighted_product_strength(
        user_vector: list[float],
        product_vector: list[float],
) -> float:
    total_need = sum(user_vector)

    if total_need == 0:
        return 0.0

    weighted_strength = sum(
        user_value * product_value
        for user_value, product_value in zip(user_vector, product_vector)
    )

    return weighted_strength / total_need


def calculate_match_score(
        user_features: dict,
        product: dict,
        match_algorithm: MatchAlgorithm = DEFAULT_MATCH_ALGORITHM,
) -> dict:
    # 모든 알고리즘은 다크서클을 제외한 10개 피부 지표만 계산한다.
    features = [f for f in PRODUCT_FEATURES if f not in match_algorithm.excluded_features]
    user_vector = build_user_vector(user_features, features)
    product_vector = build_product_vector(product, features)
    # 필요도 강조는 순위(강도 점수)에만 쓴다. 내적·코사인·추천 이유는 사용자의 실제 필요도로 계산한다.
    ranking_vector = emphasize_by_need(
        user_vector,
        getattr(match_algorithm, "need_exponent", 1.0),
    )

    dot_product_score = dot_product(user_vector, product_vector)
    cosine_score = cosine_similarity(user_vector, product_vector)
    strength_score = need_weighted_product_strength(ranking_vector, product_vector)
    match_score = match_algorithm.calculate(
        MatchComponents(
            dot_product=dot_product_score,
            cosine_similarity=cosine_score,
            need_weighted_product_strength=strength_score,
        )
    )

    matched_feature_candidates = []

    for feature, user_value, product_value in zip(
            features,
            user_vector,
            product_vector,
    ):
        if (
                feature in CONCERN_TARGETS
                and user_value >= MATCH_THRESHOLD
                and product_value >= MATCH_THRESHOLD
        ):
            matched_feature_candidates.append(
                (user_value * product_value, feature)
            )

    matched_feature_candidates.sort(key=lambda item: item[0], reverse=True)
    feature_contributions = [
        {
            "feature": feature,
            "contribution": round(contribution, 6),
            "targets": CONCERN_TARGETS[feature],
        }
        for contribution, feature
        in matched_feature_candidates[:MATCHED_FEATURE_LIMIT]
    ]
    matched_features = [item["feature"] for item in feature_contributions]

    return {
        "algorithm": match_algorithm.version,
        "match_score": match_score,
        "dot_product": dot_product_score,
        "cosine_similarity": cosine_score,
        "need_weighted_product_strength": strength_score,
        "matched_features": matched_features,
        "feature_contributions": feature_contributions,
    }
