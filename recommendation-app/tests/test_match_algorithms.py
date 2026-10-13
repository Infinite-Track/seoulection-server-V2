import math
import unittest

from app.scoring.algorithms import resolve_match_algorithm
from app.scoring.similarity import (
    CONCERN_TARGETS,
    PRODUCT_FEATURES,
    build_user_vector,
    calculate_match_score,
    skin_key_for,
)


class MatchAlgorithmTest(unittest.TestCase):
    def setUp(self):
        self.user_features = {
            skin_key_for(feature): 1.0
            for feature in PRODUCT_FEATURES
        }
        self.user_features.update({
            "acne_score": 0.9,
            "blackhead_score": 0.7,
        })
        self.product = {
            "acne": 0.1,
            "blackhead": 0.1,
        }

    def test_v1_preserves_cosine_strength_match(self):
        result = calculate_match_score(
            self.user_features,
            self.product,
            resolve_match_algorithm("v1"),
        )

        dot_product = 0.04
        cosine = dot_product / (
            math.sqrt(0.1 ** 2 + 0.3 ** 2)
            * math.sqrt(0.1 ** 2 + 0.1 ** 2)
        )
        strength = dot_product / 0.4

        self.assertEqual("v1", result["algorithm"])
        self.assertAlmostEqual(cosine * strength, result["match_score"])

    def test_v2_normalizes_dot_product_by_total_need(self):
        result = calculate_match_score(
            self.user_features,
            self.product,
            resolve_match_algorithm("v2"),
        )

        self.assertEqual("v2", result["algorithm"])
        self.assertAlmostEqual(0.04, result["dot_product"])
        self.assertAlmostEqual(0.04 / 0.4, result["match_score"])

    def test_v2_1_uses_the_same_ten_features_as_v2(self):
        result = calculate_match_score(
            self.user_features,
            self.product,
            resolve_match_algorithm("v2.1"),
        )

        self.assertEqual("v2.1", result["algorithm"])
        self.assertAlmostEqual(0.04, result["dot_product"])
        self.assertAlmostEqual(0.04 / 0.4, result["match_score"])

    def test_missing_algorithm_defaults_to_v2_2(self):
        self.assertEqual("v2.2", resolve_match_algorithm(None).version)

    def test_v2_1_stays_selectable_after_v2_2_becomes_default(self):
        self.assertEqual("v2.1", resolve_match_algorithm("v2.1").version)

    def test_v2_stays_selectable_after_v2_1_becomes_default(self):
        self.assertEqual("v2", resolve_match_algorithm("v2").version)

    def test_all_skin_scores_are_converted_to_one_minus_score(self):
        skin_scores = {
            skin_key_for(feature): index / 10
            for index, feature in enumerate(PRODUCT_FEATURES)
        }

        self.assertEqual(
            [1.0 - index / 10 for index in range(len(PRODUCT_FEATURES))],
            build_user_vector(skin_scores),
        )

    def test_unknown_algorithm_is_rejected(self):
        with self.assertRaisesRegex(ValueError, "Unsupported recommendation"):
            resolve_match_algorithm("v99")

    def test_uses_configured_concern_target_mapping(self):
        self.assertEqual(["hydration"], CONCERN_TARGETS["water"])
        self.assertNotIn("pores", CONCERN_TARGETS)
        self.assertNotIn("dark_circle", CONCERN_TARGETS)

    def test_matched_features_are_top_three_explainable_contributions(self):
        user_features = {
            skin_key_for(feature): 0.0
            for feature in PRODUCT_FEATURES
        }
        product = {
            "pores": 1.0,
            "water": 0.9,
            "acne": 0.8,
            "wrinkle": 0.7,
            "rough": 0.6,
        }

        result = calculate_match_score(user_features, product)

        self.assertEqual(
            ["water", "acne", "wrinkle"],
            result["matched_features"],
        )
        self.assertEqual(
            [
                {
                    "feature": "water",
                    "contribution": 0.9,
                    "targets": ["hydration"],
                },
                {
                    "feature": "acne",
                    "contribution": 0.8,
                    "targets": ["anti_acne", "sebum_control"],
                },
                {
                    "feature": "wrinkle",
                    "contribution": 0.7,
                    "targets": CONCERN_TARGETS["wrinkle"],
                },
            ],
            result["feature_contributions"],
        )


if __name__ == "__main__":
    unittest.main()


class TopConcernWeightTest(unittest.TestCase):
    def test_v22_prefers_product_aimed_at_the_biggest_concern(self):
        # 주름 필요도가 가장 크고(0.9) 수분·색소는 중간(0.5)인 사용자.
        user = {"wrinkle_score": 0.1, "water_score": 0.5, "melanin_score": 0.5}
        focused = {"wrinkle": 90}
        broad = {"water": 90, "melanin": 90}

        v21 = resolve_match_algorithm("v2.1")
        v22 = resolve_match_algorithm("v2.2")

        self.assertLess(
            calculate_match_score(user, focused, v21)["match_score"],
            calculate_match_score(user, broad, v21)["match_score"],
        )
        self.assertGreater(
            calculate_match_score(user, focused, v22)["match_score"],
            calculate_match_score(user, broad, v22)["match_score"],
        )

    def test_v22_keeps_near_ties_near(self):
        # 여드름 필요도 0.29, 민감도 0.28 — 거의 같은 고민은 거의 같은 무게로 남아야 한다.
        user = {"acne_score": 0.71, "sensitivity_score": 0.72}
        acne_only = {"acne": 50}
        sensitivity_only = {"sensitivity": 50}

        v22 = resolve_match_algorithm("v2.2")
        acne_score = calculate_match_score(user, acne_only, v22)["match_score"]
        sensitivity_score = calculate_match_score(user, sensitivity_only, v22)["match_score"]

        self.assertLess(acne_score / sensitivity_score, 1.1)

