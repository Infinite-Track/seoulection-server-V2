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

    def test_prefer_not_to_say_is_treated_as_both_sensitive(self):
        # 밝히고 싶지 않다는 뜻이지 안전하다는 뜻이 아니다 — 두 위험 모두 걸러야 한다.
        reasons = apply_hard_filter(
            ["PREFER_NOT_TO_SAY"],
            {"pregnancy_risk": 1, "fragrance_risk": 1},
        )

        self.assertEqual(
            ["pregnancy_lactation_risk", "fragrance_allergy_risk"],
            reasons,
        )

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


if __name__ == "__main__":
    unittest.main()
