from app.scoring.algorithms import DEFAULT_MATCH_ALGORITHM, MatchAlgorithm
from app.scoring.similarity import (
    calculate_match_score,
    normalize_score,
    to_user_need,
)


def clamp_score(value: float) -> float:
    return max(0.0, min(1.0, value))


def calculate_skin_type_score(skin_type_code: str, product: dict) -> float:
    if not skin_type_code:
        return 0.0

    key = f"skin_type_{skin_type_code}"
    return normalize_score(product.get(key, 0.0))



def calculate_risk_penalty(
        user_features: dict,
        product: dict,
) -> float:
    comedogenic_sensitivity = max(
        to_user_need(user_features.get("acne_score", 1.0)),
        to_user_need(user_features.get("blackhead_score", 1.0)),
        to_user_need(user_features.get("pores_score", 1.0)),
    )

    # 자극 민감도는 민감도 점수로만 본다. 거칠기·홍조까지 max로 묶으면 둘 중 하나만 낮아도
    # 레티놀 같은 효능 성분(INCI 자극도 high)이 점수 0이 되어, 주름·여드름 고민에 맞는 제품이 빠졌다.
    irritation_sensitivity = to_user_need(user_features.get("sensitivity_score", 1.0))

    comedogenic_penalty = (
            comedogenic_sensitivity
            * normalize_score(product.get("comedogenicity_risk", 0.0))
    )
    irritation_penalty = (
            irritation_sensitivity
            * normalize_score(product.get("irritancy_risk", 0.0))
    )

    return irritation_penalty + comedogenic_penalty


def score_product(
        user_features: dict,
        skin_type_code: str,
        product: dict,
        filter_reasons: list[str],
        match_algorithm: MatchAlgorithm = DEFAULT_MATCH_ALGORITHM,
) -> dict:
    match_result = calculate_match_score(
        user_features=user_features,
        product=product,
        match_algorithm=match_algorithm,
    )

    skin_type_score = calculate_skin_type_score(
        skin_type_code=skin_type_code,
        product=product,
    )

    risk_penalty = calculate_risk_penalty(
        user_features=user_features,
        product=product,
    )

    # 최종 점수에는 피부 고민 매칭만 담는다. 피부 타입 적합도와 위험도를 가중합하면
    # 서로 단위가 다른 값을 임의의 계수로 섞게 되고, 높은 위험도가 좋은 매칭 자체를
    # 뒤집을 수 있다. 두 값은 RecommendationService 의 명시적인 정렬 우선순위에서
    # 각각 tie-breaker 로 사용한다.
    final_score = clamp_score(match_result["match_score"])

    if filter_reasons:
        final_score = -9999.0

    return {
        "product_id": product.get("product_id"),
        "product_name": product.get("product_name", ""),
        "brand": product.get("brand"),
        "category": product.get("category"),
        "thumbnail_url": product.get("thumbnail_url"),
        "final_score": round(final_score, 6),
        "match_score": round(match_result["match_score"], 6),
        "dot_product": round(match_result["dot_product"], 6),
        "cosine_similarity": round(match_result["cosine_similarity"], 6),
        "need_weighted_product_strength": round(
            match_result["need_weighted_product_strength"],
            6,
        ),
        "skin_type_score": round(skin_type_score, 6),
        "risk_penalty": round(risk_penalty, 6),
        "filtered": bool(filter_reasons),
        "filter_reasons": filter_reasons,
        "matched_features": match_result["matched_features"],
        "feature_contributions": match_result["feature_contributions"],
    }
