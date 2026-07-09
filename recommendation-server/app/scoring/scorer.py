from app.scoring.similarity import (
    calculate_match_score,
    normalize_score,
    to_user_need,
)


MATCH_WEIGHT = 0.85
SKIN_TYPE_WEIGHT = 0.15
RISK_WEIGHT = 1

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
        to_user_need("acne",user_features.get("acne_score", 0.0)),
        to_user_need("blackhead",user_features.get("blackhead_score", 0.0)),
        to_user_need("pore",user_features.get("pore_score", 0.0)),
    )

    irritation_sensitivity = max(
        to_user_need("sensitivity",user_features.get("sensitivity_score", 0.0)),
        to_user_need("red_spot",user_features.get("red_spot_score", 0.0)),
        to_user_need("rough", user_features.get("rough_score", 0.0)),
    )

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
) -> dict:
    match_result = calculate_match_score(
        user_features=user_features,
        product=product,
    )

    skin_type_score = calculate_skin_type_score(
        skin_type_code=skin_type_code,
        product=product,
    )

    risk_penalty = calculate_risk_penalty(
        user_features=user_features,
        product=product,
    )

    final_score = (
            match_result["match_score"] * MATCH_WEIGHT
            + skin_type_score * SKIN_TYPE_WEIGHT
            - risk_penalty * RISK_WEIGHT
    )

    if filter_reasons:
        final_score = -9999.0

    return {
        "product_id": str(product.get("_id")) if product.get("_id") else None,
        "product_name": product.get("product_name", ""),
        "brand": product.get("brand"),
        "category": product.get("category"),
        "final_score": round(final_score, 6),
        "match_score": round(match_result["match_score"], 6),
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
    }
