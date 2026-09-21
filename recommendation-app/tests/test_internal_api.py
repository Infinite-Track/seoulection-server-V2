from contextlib import nullcontext
from unittest.mock import MagicMock, patch
from fastapi.testclient import TestClient
from app.main import app
from app.repository.history_repository import HistoryRepository

client = TestClient(app)
PATH = "/internal/v1/recommendations/first-picks"
KEY = {"X-Service-Key": "test-service-key"}


def _post(body, headers=None, configured_key="test-service-key"):
    with patch("app.core.config.settings.service_api_key", configured_key), \
         patch("app.api.internal.get_connection", return_value=nullcontext(MagicMock())), \
         patch("app.api.internal.HistoryRepository") as history:
        history.return_value.first_pick_product_ids.return_value = ["p1"]
        return client.post(PATH, json=body, headers=headers or {}), history


def test_internal_api_requires_service_key():
    """🔴 키가 없거나 틀리면 403 — 사용자 신원 헤더가 있어도 열리지 않는다(내부 API 는 사용자 인증을 보지 않는다)."""
    body = {"user_id": 7, "product_ids": ["p1"]}
    assert _post(body)[0].status_code == 403
    assert _post(body, {"X-Service-Key": "wrong"})[0].status_code == 403
    gateway_identity = {"X-Seoulection-User-Id": "7", "X-Seoulection-Token-Id": "t", "X-Seoulection-Token-Expires-At": "9999999999"}
    response, history = _post(body, gateway_identity)
    assert response.status_code == 403
    assert response.json()["error"]["code"] == "ACCESS_DENIED"
    history.return_value.first_pick_product_ids.assert_not_called()


def test_internal_api_is_closed_when_server_key_is_not_configured():
    """🔴 fail-closed: 서버에 키가 비어 있으면 빈 키를 보내도 열리지 않는다."""
    body = {"user_id": 7, "product_ids": ["p1"]}
    assert _post(body, {"X-Service-Key": ""}, configured_key="")[0].status_code == 403
    assert _post(body, KEY, configured_key="")[0].status_code == 403


def test_first_picks_returns_subset_for_user():
    response, history = _post({"user_id": 7, "product_ids": ["p1", "p2"]}, KEY)
    assert response.status_code == 200
    assert response.json() == {"product_ids": ["p1"]}
    assert history.return_value.first_pick_product_ids.call_args.args == (7, ["p1", "p2"])


def test_first_picks_with_no_products_does_not_touch_the_database():
    with patch("app.core.config.settings.service_api_key", "test-service-key"), \
         patch("app.api.internal.get_connection") as get_connection:
        response = client.post(PATH, json={"user_id": 7, "product_ids": []}, headers=KEY)
    assert response.json() == {"product_ids": []}
    get_connection.assert_not_called()


def test_first_picks_rejects_invalid_input():
    assert _post({"user_id": 0, "product_ids": ["p1"]}, KEY)[0].status_code == 400
    assert _post({"user_id": 7, "product_ids": ["p"] * 501}, KEY)[0].status_code == 400


def test_first_pick_query_is_scoped_to_user_and_deduplicates_input():
    connection = MagicMock(); cursor = connection.cursor.return_value.__enter__.return_value
    cursor.fetchall.return_value = [("p2",), ("p1",)]
    assert HistoryRepository(connection).first_pick_product_ids(7, ["p1", "p2", "p1", ""]) == ["p1", "p2"]
    sql, params = cursor.execute.call_args.args
    assert params == (7, ["p1", "p2"], 7, 7)
    assert "min(f.recommended_at)" in sql and "max(latest.skin_report_id)" in sql
    # 상품이 없으면 쿼리하지 않는다.
    cursor.execute.reset_mock()
    assert HistoryRepository(connection).first_pick_product_ids(7, []) == []
    cursor.execute.assert_not_called()
