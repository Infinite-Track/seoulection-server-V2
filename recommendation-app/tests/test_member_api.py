import base64
from contextlib import nullcontext
from unittest.mock import MagicMock, patch
import pytest
from fastapi.testclient import TestClient
from app.main import app
from app.core.auth import Identity, current_identity
from app.repository.history_repository import HistoryRepository, decode_cursor
from app.core.errors import ServiceError

client = TestClient(app)

# 게이트웨이가 붙이는 신원 헤더 한 벌. ⚠️ 토큰 검증(서명·만료·로그아웃·세대)은 이 서비스가 아니라 게이트웨이의 일이다 —
# 그 검사는 gateway 의 GatewayIdentityHeaderTest 가 지킨다. 여기서는 "헤더를 올바르게 읽고 넘기는가"만 본다.
GATEWAY_IDENTITY = {"X-Seoulection-User-Id":"7","X-Seoulection-Token-Id":"jti-7","X-Seoulection-Token-Expires-At":"9999999999"}

def test_unauthenticated_history_is_contract_error():
    response = client.get("/api/v1/recommendations/history")
    assert response.status_code == 401
    assert response.json() == {"success":False,"data":None,"error":{"code":"UNAUTHENTICATED","message":"Please log in."}}

@pytest.mark.parametrize("headers", [
    # 🔴 일부만 있으면 신원이 아니다 — 게이트웨이는 셋을 항상 같이 붙인다(Java HeaderAuthenticationFilter 와 같은 규칙).
    {"X-Seoulection-User-Id":"7"},
    {"X-Seoulection-User-Id":"7","X-Seoulection-Token-Id":"jti-7"},
    {"X-Seoulection-Token-Id":"jti-7","X-Seoulection-Token-Expires-At":"9999999999"},
    # 형식이 틀리면 신원이 아니다.
    {**GATEWAY_IDENTITY,"X-Seoulection-User-Id":"abc"},
    {**GATEWAY_IDENTITY,"X-Seoulection-User-Id":"0"},
    {**GATEWAY_IDENTITY,"X-Seoulection-Token-Expires-At":"soon"},
    {**GATEWAY_IDENTITY,"X-Seoulection-Token-Id":"  "},
    # 토큰만 있고 신원 헤더가 없다 = 게이트웨이를 거치지 않았거나 게이트웨이가 거부했다. 이 서비스는 토큰을 보지 않는다.
    {"Authorization":"Bearer whatever"},
])
def test_incomplete_or_malformed_identity_is_401(headers):
    response = client.get("/api/v1/recommendations/history", headers=headers)
    assert response.status_code == 401
    assert response.json()["error"]["code"] == "UNAUTHENTICATED"

def test_history_is_scoped_to_gateway_identity():
    with patch("app.api.member.get_connection",return_value=nullcontext(MagicMock())), \
         patch("app.api.member.HistoryRepository") as history:
        history.return_value.page.return_value={"items":[]}
        response = client.get("/api/v1/recommendations/history", headers=GATEWAY_IDENTITY)
        assert response.status_code == 200
        assert history.return_value.page.call_args.args[0] == 7

@pytest.mark.parametrize("raw", ["bad", "2026-01-01T00:00:00|1", "2026-01-01T00:00:00Z|-1"])
def test_invalid_cursor(raw):
    encoded=base64.urlsafe_b64encode(raw.encode()).decode()
    with pytest.raises(ServiceError): decode_cursor(encoded)

def test_item_queries_are_scoped_to_authenticated_user():
    connection=MagicMock(); cursor=connection.cursor.return_value.__enter__.return_value
    cursor.fetchone.return_value=None
    with pytest.raises(ServiceError): HistoryRepository(connection).item(7,99)
    assert cursor.execute.call_args.args[1] == (7,99)
    assert "user_id=%s AND id=%s" in cursor.execute.call_args.args[0]

def test_member_uses_owned_skin_input_and_records_results():
    identity=Identity(user_id=7,token_id="jti-7",expires_at=9999999999)
    app.dependency_overrides[current_identity]=lambda: identity
    try:
        with patch("app.api.member.skin_input",return_value={"skin_type_code":"dry","categories":[],"avoidances":[]}) as skin, \
             patch("app.api.member.RecommendationService") as service, \
             patch("app.api.member.get_connection",return_value=nullcontext(MagicMock())), \
             patch("app.api.member.HistoryRepository") as history:
            service.return_value.recommend.return_value=[{"product_id":"p"}]
            history.return_value.record.return_value=[{"product_id":"p","recommendation_item_id":42}]
            response=client.post("/api/v1/products/recommend",json={"skinReportId":11})
            assert response.status_code==200
            assert response.json()["results"][0]["recommendation_item_id"]==42
            # 신원까지 넘겨야 skin(header 모드)이 리포트 주인을 검사할 수 있다.
            skin.assert_called_once_with(11,identity)
            assert history.return_value.record.call_args.args[:2]==(7,11)
    finally:
        app.dependency_overrides.clear()

def test_skin_call_forwards_gateway_identity_and_no_token():
    """skin(header 모드)은 신원 헤더로 리포트 주인을 검사한다 — 게이트웨이에게서 받은 신원을 **그대로** 넘겨야 한다.

    ⚠️ 토큰은 넘기지 않는다. 토큰은 게이트웨이와 identity 만 만진다(research.md R3).
    """
    skin_response=MagicMock(status_code=200); skin_response.json.return_value={"skin_type_code":"dry","categories":[],"avoidances":[]}
    with patch("app.services.service_clients.httpx.get",return_value=skin_response) as http_get, \
         patch("app.api.member.RecommendationService") as service, \
         patch("app.api.member.get_connection",return_value=nullcontext(MagicMock())), \
         patch("app.api.member.HistoryRepository") as history:
        service.return_value.recommend.return_value=[]
        history.return_value.record.return_value=[]
        response=client.post("/api/v1/products/recommend",json={"skinReportId":11},
                             headers={**GATEWAY_IDENTITY,"Authorization":"Bearer original-token"})
        assert response.status_code==200
        assert http_get.call_args.args[0].endswith("/api/v1/skin/reports/11/recommendation-input")
        sent=http_get.call_args.kwargs["headers"]
        assert {k:sent[k] for k in GATEWAY_IDENTITY} == GATEWAY_IDENTITY
        assert "Authorization" not in sent


def _report_item(item_id, report_id, version, at, product_id, rank, score):
    from datetime import datetime, timezone
    from decimal import Decimal
    return {"recommendation_item_id": item_id, "skin_report_id": report_id, "algorithm_version": version,
            "recommended_at": datetime.fromisoformat(at).replace(tzinfo=timezone.utc), "product_id": product_id,
            "rank": rank, "final_score": Decimal(score), "risk_score": Decimal("0.010"), "product_name": product_id}


def test_reports_require_identity():
    assert client.get("/api/v1/recommendations/reports").status_code == 401
    assert client.get("/api/v1/recommendations/reports/29").status_code == 401


def test_reports_group_one_row_per_skin_report():
    from datetime import datetime, timezone
    last = datetime(2026, 10, 6, 8, 45, 24, tzinfo=timezone.utc)
    with patch("app.api.member.get_connection", return_value=nullcontext(MagicMock())), \
         patch("app.api.member.HistoryRepository") as history:
        history.return_value.report_summaries.return_value = [{"skin_report_id": 29, "last_recommended_at": last}]
        history.return_value.report_items.return_value = [
            _report_item(1, 29, "v2.1", "2026-10-06T08:42:44", "old", 1, "0.900"),
            _report_item(2, 29, "v2.2", "2026-10-06T08:45:24", "a", 1, "0.240"),
            _report_item(3, 29, "v2.2", "2026-10-06T08:45:24", "b", 2, "0.230"),
            _report_item(4, 29, "v2.2", "2026-10-06T08:45:24", "c", 3, "0.220"),
            _report_item(5, 29, "v2.2", "2026-10-06T08:42:51", "a", 4, "0.100"),
        ]
        response = client.get("/api/v1/recommendations/reports", headers=GATEWAY_IDENTITY)
        assert response.status_code == 200
        body = response.json()
        assert history.return_value.report_summaries.call_args.args == (7, None, 20)
        assert history.return_value.report_items.call_args.args == (7, [29])
        assert body["has_next"] is False and body["next_cursor"] is None
        assert body["reports"][0]["skin_report_id"] == 29
        assert body["reports"][0]["product_count"] == 4
        assert [i["product_id"] for i in body["reports"][0]["preview_items"]] == ["a", "b", "c"]


def test_reports_next_cursor_is_last_report():
    from datetime import datetime, timezone
    at = datetime(2026, 10, 6, 8, 45, 24, tzinfo=timezone.utc)
    with patch("app.api.member.get_connection", return_value=nullcontext(MagicMock())), \
         patch("app.api.member.HistoryRepository") as history:
        history.return_value.report_summaries.return_value = [
            {"skin_report_id": 29, "last_recommended_at": at},
            {"skin_report_id": 28, "last_recommended_at": at},
        ]
        history.return_value.report_items.return_value = []
        body = client.get("/api/v1/recommendations/reports?size=1", headers=GATEWAY_IDENTITY).json()
        assert body["has_next"] is True
        assert decode_cursor(body["next_cursor"]) == (at, 29)


def test_report_detail_orders_items_and_is_scoped_to_user():
    with patch("app.api.member.get_connection", return_value=nullcontext(MagicMock())), \
         patch("app.api.member.HistoryRepository") as history:
        history.return_value.report_items.return_value = [
            _report_item(1, 29, "v2.2", "2026-10-06T08:42:44", "first", 1, "0.248"),
            _report_item(2, 29, "v2.2", "2026-10-06T08:45:24", "retry", 1, "0.231"),
        ]
        body = client.get("/api/v1/recommendations/reports/29", headers=GATEWAY_IDENTITY).json()
        assert history.return_value.report_items.call_args.args == (7, [29])
        assert [i["product_id"] for i in body["items"]] == ["first", "retry"]
        assert body["last_recommended_at"].startswith("2026-10-06T08:45:24")

        history.return_value.report_items.return_value = []
        empty = client.get("/api/v1/recommendations/reports/30", headers=GATEWAY_IDENTITY).json()
        assert empty["items"] == [] and empty["last_recommended_at"] is None
