from unittest.mock import MagicMock, patch
import pytest
from fastapi.testclient import TestClient
from app.main import app
from app.core.config import settings
from app.core.errors import ServiceError
from app.services.guest_policy import check_experiment, consume_quota
from app.services.detail import detail

client=TestClient(app)

@pytest.mark.parametrize("value", [False,"control"])
def test_control_blocks_guest(value):
    with patch.object(settings,"posthog_enabled",True), patch.object(settings,"posthog_project_token","project"), patch("app.services.guest_policy.httpx.post") as post:
        post.return_value.json.return_value={"featureFlags":{settings.guest_recommend_experiment_flag_key:value}}
        with pytest.raises(ServiceError) as e: check_experiment("distinct")
        assert e.value.status==403

def test_limit_has_retry_after():
    with patch("app.services.guest_policy.get_redis") as redis:
        redis.return_value.eval.return_value=[21,50]
        with pytest.raises(ServiceError) as e: consume_quota("127.0.0.1")
        assert e.value.headers == {"Retry-After":"50"}

def test_guest_uses_no_history_or_identity():
    with patch("app.api.guest.guard"), patch("app.api.guest.httpx.post") as post, patch("app.api.guest.RecommendationService") as service, patch("app.db.postgres.get_connection") as database:
        post.return_value.json.return_value={"skin_type_code":"dry","categories":[],"avoidances":[]}
        service.return_value.recommend.return_value=[]
        response=client.post("/api/v1/products/guest-recommend",json={"answers":[],"avoidances":[]})
        assert response.status_code==200
        assert service.return_value.recommend.call_args.kwargs["user_id"] is None
        database.assert_not_called()

def test_detail_keeps_ingredient_and_effect_contract():
    product={"product_id":"p","analysis":{"overallSafetyScore":90,"effects":[{"target":"hydration","description":"hydration","compositeStrength":"strong","bestEvidenceLevel":"A","contributingIngredients":["water"]}],"analyzedIngredients":[{"inciName":"Water","isAllergen":False}]}}
    snapshot={"product_id":"p","matched_features":["water"],"feature_contributions":[{"feature":"water","targets":["hydration"],"contribution":.4}]}
    with patch("app.services.detail.fetch",return_value=product):
        response=detail(snapshot,[{"key":"water_score","score":.2}],item_id=9)
    assert response["item_id"]==9
    assert response["top_features"][0]["effects"][0]["strength"]=="strong"
    assert response["ingredients"]["analyzed"][0]["inci_name"]=="Water"
