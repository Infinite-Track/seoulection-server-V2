import time


class RecommendationExclusionRepository:
    KEY_PREFIX = "recommendation:excluded-products"

    def __init__(self, redis_client, ttl_days: int = 30, now_provider=time.time):
        self.redis = redis_client
        self.ttl_seconds = ttl_days * 24 * 60 * 60
        self.now_provider = now_provider

    def find_product_ids(self, user_id: int) -> set[str]:
        key = self._key(user_id)
        now = int(self.now_provider())

        pipeline = self.redis.pipeline(transaction=True)
        pipeline.zremrangebyscore(key, "-inf", now)
        pipeline.zrange(key, 0, -1)
        _, product_ids = pipeline.execute()

        return set(product_ids)

    def add(self, user_id: int, product_ids: list[str]) -> None:
        unique_product_ids = {
            str(product_id)
            for product_id in product_ids
            if product_id
        }
        if not unique_product_ids:
            return

        expires_at = int(self.now_provider()) + self.ttl_seconds
        key = self._key(user_id)

        pipeline = self.redis.pipeline(transaction=True)
        pipeline.zadd(
            key,
            {product_id: expires_at for product_id in unique_product_ids},
        )
        pipeline.expire(key, self.ttl_seconds)
        pipeline.execute()

    def _key(self, user_id: int) -> str:
        return f"{self.KEY_PREFIX}:{user_id}"
