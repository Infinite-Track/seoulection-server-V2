import unittest

from app.scoring.hard_filter import apply_hard_filter


class HardFilterTest(unittest.TestCase):
    def test_pregnant_blocks_pregnancy_risk_product(self):
        reasons = apply_hard_filter(
            ["PREGNANT"],
            {"pregnancy_risk": 1, "fragrance_risk": 0},
        )

        self.assertEqual(["pregnancy_lactation_risk"], reasons)

    def test_breastfeeding_blocks_pregnancy_risk_product(self):
        reasons = apply_hard_filter(
            ["BREASTFEEDING"],
            {"pregnancy_risk": 1, "fragrance_risk": 0},
        )

        self.assertEqual(["pregnancy_lactation_risk"], reasons)

    def test_fragrance_allergy_blocks_fragrance_risk_product(self):
        reasons = apply_hard_filter(
            ["FRAGRANCE_ALLERGY"],
            {"pregnancy_risk": 0, "fragrance_risk": 1},
        )

        self.assertEqual(["fragrance_allergy_risk"], reasons)

    def test_prefer_not_to_say_is_treated_as_pregnancy_sensitive_only(self):
        # 밝히고 싶지 않다는 뜻이지 "임신이 아니다"는 뜻이 아니다 — 임신 위험은 걸러야 한다.
        # 향료·알코올은 성분 선호 문항이 따로 묻기 때문에 이 답으로는 거르지 않는다.
        reasons = apply_hard_filter(
            ["PREFER_NOT_TO_SAY"],
            {"pregnancy_risk": 1, "fragrance_risk": 1, "alcohol_risk": 1},
        )

        self.assertEqual(["pregnancy_lactation_risk"], reasons)

    def test_saved_fragrance_and_alcohol_codes_still_filter(self):
        # 어드민이 AVOIDANCE에서 두 선택지를 숨겨도 이미 저장된 답에는 코드가 남아 있다.
        reasons = apply_hard_filter(
            ["FRAGRANCE_ALLERGY", "ALCOHOL_SENSITIVE"],
            {"pregnancy_risk": 1, "fragrance_risk": 1, "alcohol_risk": 1},
        )

        self.assertEqual(
            ["fragrance_allergy_risk", "alcohol_sensitivity_risk"],
            reasons,
        )

    def test_alcohol_sensitive_blocks_alcohol_risk_product(self):
        reasons = apply_hard_filter(
            ["ALCOHOL_SENSITIVE"],
            {"pregnancy_risk": 0, "fragrance_risk": 0, "alcohol_risk": 1},
        )

        self.assertEqual(["alcohol_sensitivity_risk"], reasons)

    def test_alcohol_risk_product_is_kept_without_alcohol_avoidance(self):
        reasons = apply_hard_filter(
            ["PREGNANT", "FRAGRANCE_ALLERGY"],
            {"pregnancy_risk": 0, "fragrance_risk": 0, "alcohol_risk": 1},
        )

        self.assertEqual([], reasons)

    def test_none_avoidance_filters_nothing(self):
        reasons = apply_hard_filter(
            ["NONE"],
            {"pregnancy_risk": 1, "fragrance_risk": 1},
        )

        self.assertEqual([], reasons)

    def test_empty_avoidances_filters_nothing(self):
        reasons = apply_hard_filter(
            [],
            {"pregnancy_risk": 1, "fragrance_risk": 1},
        )

        self.assertEqual([], reasons)

    def test_avoidance_without_matching_product_risk_filters_nothing(self):
        reasons = apply_hard_filter(
            ["PREGNANT"],
            {"pregnancy_risk": 0, "fragrance_risk": 0},
        )

        self.assertEqual([], reasons)

    def test_avoided_ingredient_hit_filters_without_any_survey_code(self):
        reasons = apply_hard_filter([], {"avoided_ingredient_hit": 1})

        self.assertEqual(["avoided_ingredient"], reasons)

    def test_no_avoided_ingredient_hit_filters_nothing(self):
        reasons = apply_hard_filter([], {"avoided_ingredient_hit": 0})

        self.assertEqual([], reasons)


if __name__ == "__main__":
    unittest.main()


class FragranceIngredientHitTest(unittest.TestCase):
    def test_fragrance_in_ingredients_blocks_even_when_review_risk_is_zero(self):
        reasons = apply_hard_filter(
            ["FRAGRANCE_ALLERGY"],
            {"pregnancy_risk": 0, "fragrance_risk": 0, "fragrance_ingredient_hit": 1},
        )

        self.assertEqual(["fragrance_allergy_risk"], reasons)

