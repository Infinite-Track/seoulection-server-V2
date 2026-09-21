PREGNANCY_SENSITIVE_AVOIDANCE_CODES = {
    "PREGNANT",
    "BREASTFEEDING",
    # 응답을 밝히고 싶지 않다는 뜻이지 "임신이 아니다"는 뜻이 아니다. 침묵을 안전으로
    # 잘못 읽으면 임신 중인데 밝히지 않은 사용자에게 임신 위험 성분을 추천할 수 있어
    # 보수적으로 취급한다.
    "PREFER_NOT_TO_SAY",
}

FRAGRANCE_SENSITIVE_AVOIDANCE_CODES = {
    "FRAGRANCE_ALLERGY",
    "PREFER_NOT_TO_SAY",
}


def apply_hard_filter(avoidances: list[str], product: dict) -> list[str]:
    reasons = []
    avoidance_set = set(avoidances)

    if (
            avoidance_set & PREGNANCY_SENSITIVE_AVOIDANCE_CODES
            and product.get("pregnancy_risk", 0) == 1
    ):
        reasons.append("pregnancy_lactation_risk")

    if (
            avoidance_set & FRAGRANCE_SENSITIVE_AVOIDANCE_CODES
            and product.get("fragrance_risk", 0) == 1
    ):
        reasons.append("fragrance_allergy_risk")

    return reasons
