PREGNANCY_SENSITIVE_AVOIDANCE_CODES = {
    "PREGNANT",
    "BREASTFEEDING",
    # 응답을 밝히고 싶지 않다는 뜻이지 "임신이 아니다"는 뜻이 아니다. 침묵을 안전으로
    # 잘못 읽으면 임신 중인데 밝히지 않은 사용자에게 임신 위험 성분을 추천할 수 있어
    # 보수적으로 취급한다.
    "PREFER_NOT_TO_SAY",
}

# PREFER_NOT_TO_SAY는 임신·수유에만 보수적으로 적용한다. 향료·알코올은 AVOIDANCE에서 성분 선호 문항
# (AVOID_INGREDIENT)으로 옮겨가는 중이라, "밝히고 싶지 않다"가 더는 이 둘에 대한 답이 아니다 — 그대로
# 두면 임신 여부만 밝히지 않은 사람에게서 향료·알코올 상품까지 빠진다.
#
# ⚠️ 아래 두 코드 자체는 지우지 말 것. 어드민이 선택지를 숨겨도 이미 저장된 답에는 남아 있고,
#    그 사용자가 설문을 다시 내기 전까지는 계속 걸러줘야 한다.
FRAGRANCE_SENSITIVE_AVOIDANCE_CODES = {
    "FRAGRANCE_ALLERGY",
}

ALCOHOL_SENSITIVE_AVOIDANCE_CODES = {
    "ALCOHOL_SENSITIVE",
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
            and (
                    product.get("fragrance_risk", 0) == 1
                    or product.get("fragrance_ingredient_hit", 0) == 1
            )
    ):
        reasons.append("fragrance_allergy_risk")

    if (
            avoidance_set & ALCOHOL_SENSITIVE_AVOIDANCE_CODES
            and product.get("alcohol_risk", 0) == 1
    ):
        reasons.append("alcohol_sensitivity_risk")

    # 설문 코드가 아니라 성분 이름으로 들어온 기피(그룹·개별 성분). 판정은 ProductRepository가 끝냈다.
    if product.get("avoided_ingredient_hit", 0) == 1:
        reasons.append("avoided_ingredient")

    return reasons
