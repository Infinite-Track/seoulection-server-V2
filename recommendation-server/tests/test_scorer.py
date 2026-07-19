import unittest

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


if __name__ == "__main__":
    unittest.main()
