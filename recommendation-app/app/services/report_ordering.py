"""피부 리포트 하나로 받은 추천(처음 추천 + Recommend again)을 한 목록으로 세우는 규칙 (V1 ReportRecommendationOrdering).

추천 이력 화면과 추천 결과 화면(Your Picks)이 같은 순서를 보여야 하므로 서버 한 곳에만 둔다.

1. 알고리즘 버전 최신 순 — 버전마다 점수 계산식이 달라 점수를 서로 비교할 수 없다. 가장 최근 요청에 쓰인 버전의
   추천을 먼저, 이전 버전은 그 뒤에 둔다(배포 시점에 걸친 리포트에서만 섞인다).
2. 같은 버전 안에서는 추천 점수(final_score) 높은 순, 같으면 그때의 순위(rank) 순.
3. 같은 상품이 여러 번 추천됐으면 하나만 남긴다 — 더 최신 버전의 것, 같은 버전이면 점수가 높은 것.
"""


def order(items):
    """``items`` 는 HistoryRepository.present 가 만든 이력 item 들이다."""
    if not items:
        return []

    latest_by_version = {}
    for item in items:
        version = item["algorithm_version"]
        if version not in latest_by_version or item["recommended_at"] > latest_by_version[version]:
            latest_by_version[version] = item["recommended_at"]
    versions = sorted(latest_by_version, key=lambda v: (latest_by_version[v], v), reverse=True)
    version_rank = {version: index for index, version in enumerate(versions)}

    def sort_key(item):
        # 점수·시각·id 는 큰 쪽이 먼저라 부호를 뒤집는다(시각은 timestamp 로).
        return (version_rank[item["algorithm_version"]], -float(item["final_score"]), item["rank"],
                -item["recommended_at"].timestamp(), -item["recommendation_item_id"])

    by_product = {}
    for item in items:
        kept = by_product.get(item["product_id"])
        if kept is None or sort_key(item) < sort_key(kept):
            by_product[item["product_id"]] = item
    return sorted(by_product.values(), key=sort_key)
