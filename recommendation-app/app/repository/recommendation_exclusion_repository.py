import time


class RecommendationExclusionRepository:
    """
    피부 리포트 하나에서 이미 추천한 상품을 TTL 동안 다시 뽑지 않게 기록한다.

    범위가 사용자가 아니라 리포트인 이유: 사용자 단위로 막으면 새로 사진 분석을 해도 그 전에 본 상품이
    전부 빠져, 상품 풀이 작을 때 새 리포트의 추천이 0개가 된다. 새로 분석한 사람은 새 결과를 기대한다 —
    "같은 리포트로 다시 뽑을 때 겹치지 않게"만 지키면 된다.
    예전 사용자 단위 키(recommendation:excluded-products:{user_id})는 더 읽지 않고 TTL로 저절로 사라진다.
    """

    KEY_PREFIX = "recommendation:excluded-products:report"

    def __init__(self, redis_client, ttl_days: int = 30, now_provider=time.time):
        self.redis = redis_client
        self.ttl_seconds = ttl_days * 24 * 60 * 60
        self.now_provider = now_provider

    def find_product_ids(self, skin_report_id: int) -> set[str]:
        key = self._key(skin_report_id)
        now = int(self.now_provider())

        pipeline = self.redis.pipeline(transaction=True)
        pipeline.zremrangebyscore(key, "-inf", now)
        pipeline.zrange(key, 0, -1)
        _, product_ids = pipeline.execute()

        return set(product_ids)

    def add(self, skin_report_id: int, product_ids: list[str]) -> None:
        unique_product_ids = {
            str(product_id)
            for product_id in product_ids
            if product_id
        }
        if not unique_product_ids:
            return

        expires_at = int(self.now_provider()) + self.ttl_seconds
        key = self._key(skin_report_id)

        pipeline = self.redis.pipeline(transaction=True)
        pipeline.zadd(
            key,
            {product_id: expires_at for product_id in unique_product_ids},
        )
        pipeline.expire(key, self.ttl_seconds)
        pipeline.execute()

    def _key(self, skin_report_id: int) -> str:
        return f"{self.KEY_PREFIX}:{skin_report_id}"
