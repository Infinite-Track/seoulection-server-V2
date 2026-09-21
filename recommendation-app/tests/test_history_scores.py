from datetime import datetime, timezone
from decimal import Decimal
from unittest.mock import MagicMock

from app.repository.history_repository import HistoryRepository


def test_writes_queryable_scores_and_original_snapshot_together():
    connection = MagicMock()
    cursor = connection.cursor.return_value.__enter__.return_value
    cursor.fetchone.return_value = (12,)
    result = {"product_id": "p", "product_name": "Original",
              "final_score": 0.875, "risk_penalty": 0.125}
    HistoryRepository(connection).record(7, 11, "v2", [result])
    sql, parameters = cursor.execute.call_args.args
    assert "final_score, risk_score, snapshot" in sql
    assert parameters[6:8] == (0.875, 0.125)
    assert parameters[8].obj["product_name"] == "Original"
    assert "recommendation_item_id" not in parameters[8].obj
    assert result["recommendation_item_id"] == 12


def test_history_uses_query_columns_and_preserves_full_snapshot():
    snapshot = {"product_name": "Original", "final_score": 0.8754, "risk_penalty": 0.1254}
    result = HistoryRepository.present({
        "id": 12, "skin_report_id": 11, "algorithm_version": "v2",
        "recommended_at": datetime.now(timezone.utc), "rank": 1,
        "final_score": Decimal("0.875"), "risk_score": Decimal("0.125"),
        "snapshot": snapshot,
    })
    assert result["final_score"] == Decimal("0.875")
    assert result["risk_score"] == Decimal("0.125")
    assert result["score_detail"] == snapshot
    assert result["product_name"] == "Original"
