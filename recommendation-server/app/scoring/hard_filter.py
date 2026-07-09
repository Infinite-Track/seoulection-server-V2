PREGNANCY_SENSITIVE_STATUSES = {
    "pregnant",
    "lactating",
    "trying_to_conceive",
}


def apply_hard_filter(user_safety_profile: dict, product: dict) -> list[str]:
    reasons = []

    pregnancy_lactation_status = user_safety_profile.get(
        "pregnancy_lactation_status",
        "none",
    )

    if (
            pregnancy_lactation_status in PREGNANCY_SENSITIVE_STATUSES
            and product.get("pregnancy_risk", 0) == 1
    ):
        reasons.append("pregnancy_lactation_risk")

    return reasons