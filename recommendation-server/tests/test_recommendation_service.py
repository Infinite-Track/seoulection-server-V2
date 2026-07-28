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
            {
                "product_id": "product-1",
                "product_name": "first serum",
                "category": "Serum",
                "score": 0.99,
            },
            {
                "product_id": "product-2",
                "product_name": "second serum",
                "category": "Serum",
                "score": 0.40,
            },
            {
                "product_id": "product-3",
                "product_name": "third serum",
                "category": "Serum",
                "score": 0.80,
            },
        ]
        exclusion_repository.find_product_ids.return_value = {"product-1"}
        score_product.side_effect = lambda **kwargs: {
            "product_id": kwargs["product"]["product_id"],
            "product_name": kwargs["product"]["product_name"],
            "category": kwargs["product"]["category"],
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
        self.assertEqual(
            "v2",
            score_product.call_args.kwargs["match_algorithm"].version,
        )

    @patch("app.services.recommendation_service.score_product")
    def test_filters_products_for_selected_category(self, score_product):
        product_repository = MagicMock()
        exclusion_repository = MagicMock()
        product_repository.find_all.return_value = [
            {
                "product_id": "serum-1",
                "product_name": "Calming Ampoule",
                "category": "Ampoule",
                "score": 0.9,
            },
            {
                "product_id": "toner-1",
                "product_name": "Hydrating Toner",
                "category": "Toner",
                "score": 0.8,
            },
        ]
        exclusion_repository.find_product_ids.return_value = set()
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
            categories=[],
            limit=5,
            category="treatments",
        )

        self.assertEqual(["serum-1"], [product["product_id"] for product in results])
        self.assertEqual(1, score_product.call_count)
        exclusion_repository.add.assert_called_once_with(
            user_id=7,
            product_ids=["serum-1"],
        )

    @patch("app.services.recommendation_service.score_product")
    def test_all_returns_limit_per_category(self, score_product):
        product_repository = MagicMock()
        exclusion_repository = MagicMock()
        product_repository.find_all.return_value = [
            {
                "product_id": "treatment-low",
                "product_name": "Calming Serum",
                "category": "Serum",
                "score": 0.5,
            },
            {
                "product_id": "treatment-high",
                "product_name": "Repair Ampoule",
                "category": "Ampoule",
                "score": 0.9,
            },
            {
                "product_id": "toner-high",
                "product_name": "Hydrating Toner",
                "category": "Toner",
                "score": 0.8,
            },
        ]
        exclusion_repository.find_product_ids.return_value = set()
        score_product.side_effect = lambda **kwargs: {
            "product_id": kwargs["product"]["product_id"],
            "product_name": kwargs["product"]["product_name"],
            "category": kwargs["product"]["category"],
            "final_score": kwargs["product"]["score"],
        }
        service = RecommendationService(
            product_repository=product_repository,
            recommendation_exclusion_repository=exclusion_repository,
        )

        results = service.recommend(
            user_id=7,
            skin_type_code="dry",
            categories=[],
            limit=1,
            category="all",
        )

        self.assertEqual(
            ["treatment-high", "toner-high"],
            [product["product_id"] for product in results],
        )


if __name__ == "__main__":
    unittest.main()
