import unittest
from contextlib import nullcontext
from unittest.mock import MagicMock, patch

from app.api.recommend import recommend
from app.schemas.recommendation import RecommendRequest


class RecommendApiTest(unittest.TestCase):
    @patch("app.api.recommend.RecommendationService")
    @patch("app.api.recommend.get_redis")
    @patch("app.api.recommend.get_connection")
    def test_returns_scored_products_as_a_flat_list(
            self,
            get_connection,
            get_redis,
            recommendation_service,
    ):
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
            limit=10,
            product_category="all",
        )

        response = recommend(request)

        # 카테고리로 묶지 않고, 서비스가 매긴 점수 순서 그대로 내보낸다.
        self.assertEqual(
            ["serum-1", "toner-1"],
            [product["product_id"] for product in response["results"]],
        )
        service.recommend.assert_called_once()
        self.assertEqual(
            "all",
            service.recommend.call_args.kwargs["category"],
        )
        self.assertEqual(10, service.recommend.call_args.kwargs["limit"])

    @patch("app.api.recommend.RecommendationService")
    @patch("app.api.recommend.get_redis")
    @patch("app.api.recommend.get_connection")
    def test_single_category_request_is_passed_through(
            self,
            get_connection,
            get_redis,
            recommendation_service,
    ):
        service = MagicMock()
        service.recommend.return_value = []
        recommendation_service.return_value = service
        get_connection.return_value = nullcontext(MagicMock())
        get_redis.return_value = MagicMock()
        request = RecommendRequest(
            user_id=7,
            skin_report_id=11,
            skin_type_code="dry",
            categories=[],
            limit=5,
            product_category="toners",
        )

        recommend(request)

        self.assertEqual(
            "toners",
            service.recommend.call_args.kwargs["category"],
        )

    def test_rejects_unsupported_category_before_touching_the_database(self):
        request = RecommendRequest(
            user_id=7,
            skin_report_id=11,
            skin_type_code="dry",
            categories=[],
            limit=10,
            product_category="perfumes",
        )

        with self.assertRaises(Exception) as caught:
            recommend(request)

        self.assertEqual(400, caught.exception.status_code)


if __name__ == "__main__":
    unittest.main()
