import math
import unittest

from app.scoring.algorithms import resolve_match_algorithm
from app.scoring.similarity import (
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
            "dark_circle_score": 0.7,
        })
        self.product = {
            "acne": 0.1,
            "blackhead": 0.1,
            "dark_circle": 0.9,
        }

    def test_v1_preserves_cosine_strength_match(self):
        result = calculate_match_score(
            self.user_features,
            self.product,
            resolve_match_algorithm("v1"),
        )

        dot_product = 0.31
        cosine = dot_product / (
            math.sqrt(0.1 ** 2 + 0.3 ** 2 + 0.3 ** 2)
            * math.sqrt(0.1 ** 2 + 0.1 ** 2 + 0.9 ** 2)
        )
        strength = dot_product / 0.7

        self.assertEqual("v1", result["algorithm"])
        self.assertAlmostEqual(cosine * strength, result["match_score"])

    def test_v2_uses_raw_dot_product(self):
        result = calculate_match_score(
            self.user_features,
            self.product,
            resolve_match_algorithm("v2"),
        )

        self.assertEqual("v2", result["algorithm"])
        self.assertAlmostEqual(0.31, result["dot_product"])
        self.assertAlmostEqual(0.31, result["match_score"])

    def test_missing_algorithm_defaults_to_v2(self):
        self.assertEqual("v2", resolve_match_algorithm(None).version)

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


if __name__ == "__main__":
    unittest.main()
