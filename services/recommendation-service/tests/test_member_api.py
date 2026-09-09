import base64
import time
from contextlib import nullcontext
from unittest.mock import MagicMock, patch
import jwt
import pytest
from fastapi.testclient import TestClient
from app.main import app
from app.core.config import settings
from app.core.auth import current_user
from app.repository.history_repository import HistoryRepository, decode_cursor
from app.core.errors import ServiceError

client = TestClient(app)

def test_unauthenticated_history_is_contract_error():
    response = client.get("/api/v1/recommendations/history")
    assert response.status_code == 401
    assert response.json() == {"success":False,"data":None,"error":{"code":"UNAUTHENTICATED","message":"Please log in."}}

@pytest.mark.parametrize("claims", [
    {"sub":"7","exp":1,"jti":"a","gen":0},
    {"sub":"7","exp":9999999999,"gen":0},
    {"sub":"7","exp":9999999999,"jti":"a","gen":"0"},
])
def test_invalid_tokens_rejected_before_redis(claims):
    with patch.object(settings,"jwt_secret","x"*32), patch("app.core.auth.get_redis") as redis:
        token=jwt.encode(claims,"x"*32,algorithm="HS256")
        with pytest.raises(ServiceError) as error: current_user("Bearer "+token)
        assert error.value.status == 401
        redis.assert_not_called()

def test_revocation_and_generation_match_java():
    token=jwt.encode({"sub":"7","exp":time.time()+60,"jti":"a","gen":2},"x"*32,algorithm="HS256")
    store=MagicMock(); store.get.return_value="2"; store.exists.return_value=0
    with patch.object(settings,"jwt_secret","x"*32), patch("app.core.auth.get_redis",return_value=store):
        assert current_user("Bearer "+token)==7
        store.get.assert_called_with("user:7:tokenGen")
        store.exists.assert_called_with("blacklist:a")
        store.exists.return_value=1
        with pytest.raises(ServiceError): current_user("Bearer "+token)
        store.exists.return_value=0; store.get.return_value="3"
        with pytest.raises(ServiceError): current_user("Bearer "+token)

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
    app.dependency_overrides[current_user]=lambda: 7
    try:
        with patch("app.api.member.skin_input",return_value={"skin_type_code":"dry","categories":[],"avoidances":[]}) as skin, \
             patch("app.api.member.RecommendationService") as service, \
             patch("app.api.member.get_connection",return_value=nullcontext(MagicMock())), \
             patch("app.api.member.HistoryRepository") as history:
            service.return_value.recommend.return_value=[{"product_id":"p"}]
            history.return_value.record.return_value=[{"product_id":"p","recommendation_item_id":42}]
            response=client.post("/api/v1/products/recommend",headers={"Authorization":"Bearer token"},json={"skinReportId":11})
            assert response.status_code==200
            assert response.json()["results"][0]["recommendation_item_id"]==42
            skin.assert_called_once_with(11,"Bearer token")
            assert history.return_value.record.call_args.args[:2]==(7,11)
    finally:
        app.dependency_overrides.clear()
