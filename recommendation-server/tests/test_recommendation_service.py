import unittest
from types import SimpleNamespace
from unittest.mock import MagicMock, patch

from app.services.recommendation_service import RecommendationService


class RecommendationServiceTest(unittest.TestCase):
    @patch("app.services.recommendation_service.score_product")
    def test_excludes_recent_products_and_stores_only_selected_results(
            self,
            score_product,
    ):
        product_repository = MagicMock()
        exclusion_repository = MagicMock()
        product_repository.find_all.return_value = [
            {"product_id": "product-1", "score": 0.99},
            {"product_id": "product-2", "score": 0.40},
            {"product_id": "product-3", "score": 0.80},
        ]
        exclusion_repository.find_product_ids.return_value = {"product-1"}
        score_product.side_effect = lambda **kwargs: {
            "product_id": kwargs["product"]["product_id"],
            "final_score": kwargs["product"]["score"],
        }
        service = RecommendationService(
            product_repository=product_repository,
            recommendation_exclusion_repository=exclusion_repository,
        )

        results = service.recommend(
            user_id=7,
            skin_type_code="dry",
            categories=[SimpleNamespace(key="acne_score", score=0.8)],
            limit=2,
        )

        self.assertEqual(
            ["product-3", "product-2"],
            [product["product_id"] for product in results],
        )
        product_repository.find_all.assert_called_once_with(limit=500)
        exclusion_repository.find_product_ids.assert_called_once_with(user_id=7)
        exclusion_repository.add.assert_called_once_with(
            user_id=7,
            product_ids=["product-3", "product-2"],
        )
        self.assertEqual(2, score_product.call_count)


if __name__ == "__main__":
    unittest.main()
