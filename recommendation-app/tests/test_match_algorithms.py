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

    def test_missing_algorithm_defaults_to_v2_1(self):
        self.assertEqual("v2.1", resolve_match_algorithm(None).version)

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
