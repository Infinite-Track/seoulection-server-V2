import unittest
from contextlib import nullcontext
from unittest.mock import MagicMock, patch
from uuid import UUID

from app.api.recommend import recommend
from app.schemas.recommendation import RecommendRequest


class RecommendApiTest(unittest.TestCase):
    @patch("app.api.recommend.RecommendationService")
    @patch("app.api.recommend.get_redis")
    @patch("app.api.recommend.get_connection")
    def test_returns_results_with_each_requested_category_batch(
            self,
            get_connection,
            get_redis,
            recommendation_service,
    ):
        treatments_batch_id = UUID("550e8400-e29b-41d4-a716-446655440001")
        toners_batch_id = UUID("550e8400-e29b-41d4-a716-446655440002")
        service = MagicMock()
        service.recommend.return_value = [
            {
                "product_id": "serum-1",
                "product_name": "Repair Serum",
                "category": "Serum",
            },
            {
                "product_id": "toner-1",
                "product_name": "Hydrating Toner",
                "category": "Toner",
            },
        ]
        recommendation_service.return_value = service
        get_connection.return_value = nullcontext(MagicMock())
        get_redis.return_value = MagicMock()
        request = RecommendRequest(
            user_id=7,
            skin_report_id=11,
            skin_type_code="dry",
            categories=[],
            limit=5,
            batches=[
                {
                    "category": "treatments",
                    "batch_id": treatments_batch_id,
                },
                {
                    "category": "toners",
                    "batch_id": toners_batch_id,
                },
            ],
        )

        response = recommend(request)

        self.assertEqual(
            [treatments_batch_id, toners_batch_id],
            [batch["batch_id"] for batch in response["batches"]],
        )
        self.assertEqual(
            [["serum-1"], ["toner-1"]],
            [
                [product["product_id"] for product in batch["results"]]
                for batch in response["batches"]
            ],
        )
        service.recommend.assert_called_once()
        self.assertEqual(
            "all",
            service.recommend.call_args.kwargs["category"],
        )


if __name__ == "__main__":
    unittest.main()
