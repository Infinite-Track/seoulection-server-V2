import unittest

from app.scoring.algorithms import NormalizedDotProductAlgorithm
from app.scoring.similarity import PRODUCT_FEATURES, skin_key_for
from app.scoring.scorer import score_product


class ScorerTest(unittest.TestCase):
    def test_uses_postgres_product_id_field(self):
        result = score_product(
            user_features={},
            skin_type_code="dry",
            product={"product_id": "product-1", "product_name": "serum"},
            filter_reasons=[],
        )

        self.assertEqual("product-1", result["product_id"])

    def test_default_v2_1_uses_ten_skin_features(self):
        # 모든 알고리즘은 다크서클을 제외한 10개 특징만 쓴다.
        user_features = {
            skin_key_for(feature): 0.0
            for feature in PRODUCT_FEATURES
        }
        product = {
            feature: 1.0
            for feature in PRODUCT_FEATURES
        }
        product.update({
            "product_id": "product-1",
            "product_name": "all-in-one serum",
            "skin_type_dry": 1.0,
        })

        result = score_product(
            user_features=user_features,
            skin_type_code="dry",
            product=product,
            filter_reasons=[],
        )

        self.assertEqual(10.0, result["dot_product"])
        self.assertEqual(1.0, result["match_score"])
        self.assertEqual(1.0, result["final_score"])
        self.assertEqual(3, len(result["feature_contributions"]))

    def test_v2_also_uses_ten_skin_features(self):
        user_features = {
            skin_key_for(feature): 0.0
            for feature in PRODUCT_FEATURES
        }
        product = {
            feature: 1.0
            for feature in PRODUCT_FEATURES
        }
        product.update({"product_id": "product-1", "product_name": "serum"})

        result = score_product(
            user_features=user_features,
            skin_type_code="",
            product=product,
            filter_reasons=[],
            match_algorithm=NormalizedDotProductAlgorithm(),
        )

        self.assertEqual(10.0, result["dot_product"])


if __name__ == "__main__":
    unittest.main()
