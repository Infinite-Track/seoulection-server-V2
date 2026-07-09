import math


PRODUCT_FEATURES = [
    "acne",
    "blackhead",
    "dark_circle",
    "water",
    "melanin",
    "oily_intensity",
    "pores",
    "red_spot",
    "rough",
    "sensitivity",
    "wrinkle",
]

GOOD_WHEN_HIGH = {
    "water",
}

BAD_WHEN_HIGH = {
    "acne",
    "blackhead",
    "dark_circle",
    "melanin",
    "oily_intensity",
    "pores",
    "red_spot",
    "rough",
    "sensitivity",
    "wrinkle",
}

MATCH_THRESHOLD = 0.2


def skin_key_for(product_key: str) -> str:
    return f"{product_key}_score"


def normalize_score(value: float) -> float:
    value = float(value or 0.0)

    if value > 1:
        value = value / 100

    return max(0.0, min(1.0, value))


def to_user_need(product_key: str, skin_score: float) -> float:
    skin_score = normalize_score(skin_score)

    if product_key in GOOD_WHEN_HIGH:
        return 1.0 - skin_score

    return skin_score


def build_user_vector(user_features: dict) -> list[float]:
    return [
        to_user_need(
            product_key=feature,
            skin_score=user_features.get(skin_key_for(feature), 0.0),
        )
        for feature in PRODUCT_FEATURES
    ]


def build_product_vector(product: dict) -> list[float]:
    return [
        normalize_score(product.get(feature, 0.0))
        for feature in PRODUCT_FEATURES
    ]


def cosine_similarity(user_vector: list[float], product_vector: list[float]) -> float:
    dot_product = sum(
        user_value * product_value
        for user_value, product_value in zip(user_vector, product_vector)
    )

    user_norm = math.sqrt(
        sum(user_value * user_value for user_value in user_vector)
    )

    product_norm = math.sqrt(
        sum(product_value * product_value for product_value in product_vector)
    )

    if user_norm == 0 or product_norm == 0:
        return 0.0

    return dot_product / (user_norm * product_norm)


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


def calculate_match_score(user_features: dict, product: dict) -> dict:
    user_vector = build_user_vector(user_features)
    product_vector = build_product_vector(product)

    cosine_score = cosine_similarity(user_vector, product_vector)
    strength_score = need_weighted_product_strength(user_vector, product_vector)
    match_score = cosine_score * strength_score

    matched_features = []

    for feature, user_value, product_value in zip(
            PRODUCT_FEATURES,
            user_vector,
            product_vector,
    ):
        if user_value >= MATCH_THRESHOLD and product_value >= MATCH_THRESHOLD:
            matched_features.append(feature)

    return {
        "match_score": match_score,
        "cosine_similarity": cosine_score,
        "need_weighted_product_strength": strength_score,
        "matched_features": matched_features,
    }