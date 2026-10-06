from datetime import datetime, timezone
from decimal import Decimal

from app.services.report_ordering import order

FIRST = datetime(2026, 10, 6, 8, 42, 44, tzinfo=timezone.utc)
RETRY = datetime(2026, 10, 6, 8, 45, 24, tzinfo=timezone.utc)


def item(item_id, version, at, product_id, rank, score):
    return {"recommendation_item_id": item_id, "algorithm_version": version, "recommended_at": at,
            "product_id": product_id, "rank": rank, "final_score": Decimal(score), "skin_report_id": 29}


def test_same_version_by_score_then_rank():
    ordered = order([
        item(1, "v2.2", FIRST, "first-2", 2, "0.240"),
        item(2, "v2.2", RETRY, "retry-1", 1, "0.231"),
        item(3, "v2.2", FIRST, "first-1", 1, "0.248"),
        item(4, "v2.2", RETRY, "tie", 3, "0.240"),
    ])
    assert [i["product_id"] for i in ordered] == ["first-1", "first-2", "tie", "retry-1"]


def test_newest_version_first_regardless_of_score():
    ordered = order([
        item(1, "v2.1", FIRST, "old-high", 1, "0.900"),
        item(2, "v2.2", RETRY, "new-low", 2, "0.200"),
        item(3, "v2.2", RETRY, "new-high", 1, "0.250"),
    ])
    assert [i["product_id"] for i in ordered] == ["new-high", "new-low", "old-high"]


def test_deduplicates_by_product():
    ordered = order([
        item(1, "v2.1", FIRST, "dup", 1, "0.900"),
        item(2, "v2.2", RETRY, "dup", 3, "0.210"),
        item(3, "v2.2", RETRY, "twice", 1, "0.230"),
        item(4, "v2.2", RETRY, "twice", 2, "0.220"),
    ])
    assert [i["recommendation_item_id"] for i in ordered] == [3, 2]


def test_empty():
    assert order([]) == []
