import unittest
from unittest.mock import MagicMock, call

from app.repository.recommendation_exclusion_repository import (
    RecommendationExclusionRepository,
)


class RecommendationExclusionRepositoryTest(unittest.TestCase):
    def setUp(self):
        self.redis = MagicMock()
        self.pipeline = MagicMock()
        self.redis.pipeline.return_value = self.pipeline
        self.repository = RecommendationExclusionRepository(
            redis_client=self.redis,
            ttl_days=30,
            now_provider=lambda: 1_000,
        )

    def test_removes_expired_members_and_returns_active_product_ids(self):
        self.pipeline.execute.return_value = [2, ["product-2", "product-3"]]

        product_ids = self.repository.find_product_ids(skin_report_id=11)

        self.assertEqual({"product-2", "product-3"}, product_ids)
        self.assertEqual(
            [
                call.zremrangebyscore(
                    "recommendation:excluded-products:report:11",
                    "-inf",
                    1_000,
                ),
                call.zrange("recommendation:excluded-products:report:11", 0, -1),
                call.execute(),
            ],
            self.pipeline.method_calls,
        )

    def test_stores_each_product_expiration_and_sets_key_ttl_to_30_days(self):
        self.repository.add(
            skin_report_id=11,
            product_ids=["product-1", "product-2", "product-1"],
        )

        ttl_seconds = 30 * 24 * 60 * 60
        self.pipeline.zadd.assert_called_once_with(
            "recommendation:excluded-products:report:11",
            {
                "product-1": 1_000 + ttl_seconds,
                "product-2": 1_000 + ttl_seconds,
            },
        )
        self.pipeline.expire.assert_called_once_with(
            "recommendation:excluded-products:report:11",
            ttl_seconds,
        )
        self.pipeline.execute.assert_called_once_with()

    def test_does_not_create_redis_key_when_result_is_empty(self):
        self.repository.add(skin_report_id=11, product_ids=[])

        self.redis.pipeline.assert_not_called()


if __name__ == "__main__":
    unittest.main()
