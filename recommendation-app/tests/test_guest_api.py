from unittest.mock import MagicMock, patch
import pytest
from fastapi.testclient import TestClient
from app.main import app
from app.core.config import settings
from app.core.errors import ServiceError
from app.services.guest_policy import check_experiment
from app.services.detail import detail

client=TestClient(app)

@pytest.mark.parametrize("value", [False,"control"])
def test_control_blocks_guest(value):
    with patch.object(settings,"posthog_enabled",True), patch.object(settings,"posthog_project_token","project"), patch("app.services.guest_policy.httpx.post") as post:
        post.return_value.json.return_value={"featureFlags":{settings.guest_recommend_experiment_flag_key:value}}
        with pytest.raises(ServiceError) as e: check_experiment("distinct")
        assert e.value.status==403

def test_guest_uses_no_history_or_identity():
    with patch("app.api.guest.guard"), patch("app.api.guest.httpx.post") as post, patch("app.api.guest.RecommendationService") as service, patch("app.db.postgres.get_connection") as database:
        post.return_value.json.return_value={"skin_type_code":"dry","categories":[],"avoidances":[]}
        service.return_value.recommend.return_value=[]
        response=client.post("/api/v1/products/guest-recommend",json={"answers":[],"avoidances":[]})
        assert response.status_code==200
        assert service.return_value.recommend.call_args.kwargs["user_id"] is None
        database.assert_not_called()

GATEWAY_IDENTITY={"X-Seoulection-User-Id":"7","X-Seoulection-Token-Id":"jti-7","X-Seoulection-Token-Expires-At":"9999999999"}

def _guest_call(headers):
    with patch("app.api.guest.check_experiment") as experiment, \
         patch("app.api.guest.httpx.post") as post, patch("app.api.guest.RecommendationService") as service:
        post.return_value.json.return_value={"skin_type_code":"dry","categories":[],"avoidances":[]}
        service.return_value.recommend.return_value=[]
        response=client.post("/api/v1/products/guest-recommend",json={"answers":[],"avoidances":[]},headers=headers)
        return response, experiment

def test_guest_member_with_gateway_identity_skips_experiment():
    response, experiment = _guest_call(GATEWAY_IDENTITY)
    assert response.status_code==200
    experiment.assert_not_called()

def test_guest_anonymous_goes_through_experiment():
    response, experiment = _guest_call({"X-PostHog-Distinct-Id":"d-1"})
    assert response.status_code==200
    experiment.assert_called_once_with("d-1")

def test_guest_with_token_but_no_identity_is_401():
    """🔴 토큰을 보냈는데 신원이 없다 = 게이트웨이가 토큰을 거부했다(만료·로그아웃). 비회원으로 흘리면
    막 만료된 회원이 401 대신 403(로그인 필요)을 받아 프론트가 토큰 갱신을 시도하지 않는다."""
    response, experiment = _guest_call({"Authorization":"Bearer expired-token"})
    assert response.status_code==401
    assert response.json()["error"]["code"]=="UNAUTHENTICATED"
    experiment.assert_not_called()

def test_detail_keeps_ingredient_and_effect_contract():
    # product-catalog 의 실제 응답 모양: 효능 이름은 표시용("Hydration"), 상품 단위 요약값(overallSafetyScore)은 없다.
    product={"product_id":"p","review_keywords":[{"keyword":"moisturizing","multiple":2.1}],
             "analysis":{"effects":[{"target":"Hydration","description":"hydration","compositeStrength":"strong","bestEvidenceLevel":"A","contributingIngredients":["water"]}],"analyzedIngredients":[{"inciName":"Water","isAllergen":False}]}}
    snapshot={"product_id":"p","matched_features":["water"],"feature_contributions":[{"feature":"water","targets":["hydration"],"contribution":.4}]}
    with patch("app.services.detail.fetch",return_value=product):
        response=detail(snapshot,[{"key":"water_score","score":.2}],item_id=9)
    assert response["item_id"]==9
    # 🔴 "Hydration"(표시용)과 "hydration"(CONCERN_TARGETS)이 같은 효능으로 매칭돼야 한다.
    assert response["top_features"][0]["effects"][0]["strength"]=="strong"
    assert response["top_features"][0]["effects"][0]["target"]=="Hydration"
    assert response["ingredients"]["analyzed"][0]["inci_name"]=="Water"
    assert response["review_keywords"]==[{"keyword":"moisturizing","multiple":2.1}]
    assert "overall_safety_score" not in response and "inci_coverage" not in response


def test_detail_matches_multi_word_effect_targets():
    """여러 단어 효능("Barrier Repair")도 snake_case 타깃(barrier_repair)과 매칭된다. 매칭된 특징이 없을 때의 추론 경로도 같이 본다."""
    product={"product_id":"p","analysis":{"effects":[{"target":"Barrier Repair","compositeStrength":"moderate"}]}}
    snapshot={"product_id":"p","matched_features":[],"feature_contributions":[]}
    with patch("app.services.detail.fetch",return_value=product):
        response=detail(snapshot,[])
    inferred=[f for f in response["top_features"] if any(e["target"]=="Barrier Repair" for e in f["effects"])]
    assert inferred, response["top_features"]
    assert response["review_keywords"]==[]


PHOTO_BODY={"categories":[{"key":"pores_score","score":0.4}],"excludeProductIds":["seen-1"]}

def test_guest_photo_recommend_passes_photo_to_skin_and_excludes_seen_products():
    with patch("app.api.guest.httpx.post") as post, patch("app.api.guest.RecommendationService") as service, \
         patch("app.api.guest.check_experiment") as experiment:
        post.return_value.status_code=200
        post.return_value.json.return_value={"skin_type_code":None,"categories":[{"key":"pores_score","score":0.4,"level":"bad"}],
            "avoidances":[],"avoid_ingredient_groups":[],"avoid_ingredient_names":[],"trusted_category_keys":["pores_score"]}
        service.return_value.recommend.return_value=[]
        response=client.post("/api/v1/products/guest-photo-recommend",json=PHOTO_BODY)
    assert response.status_code==200
    assert post.call_args.args[0].endswith("/internal/v1/guest/photo-recommendation-input")
    assert post.call_args.kwargs["json"]=={"skinTypeCode":None,"categories":[{"key":"pores_score","score":0.4}],"avoidances":[],"answers":[]}
    kwargs=service.return_value.recommend.call_args.kwargs
    assert kwargs["user_id"] is None and kwargs["limit"]==10
    assert kwargs["requested_excluded_product_ids"]==["seen-1"]
    assert response.json()["trusted_category_keys"]==["pores_score"]
    experiment.assert_not_called()

@pytest.mark.parametrize("body", [
    {"categories":[]},
    {"categories":[{"key":"pores_score","score":1.5}]},
    {"categories":[{"key":"pores_score","score":0.4}],"excludeProductIds":["x"]*501},
])
def test_guest_photo_recommend_rejects_invalid_body(body):
    with patch("app.api.guest.httpx.post") as post:
        response=client.post("/api/v1/products/guest-photo-recommend",json=body)
    assert response.status_code in (400,422)
    post.assert_not_called()

def test_guest_photo_recommend_maps_skin_400_to_invalid_input():
    with patch("app.api.guest.httpx.post") as post:
        post.return_value.status_code=400
        response=client.post("/api/v1/products/guest-photo-recommend",json=PHOTO_BODY)
    assert response.status_code==400
    assert response.json()["error"]["code"]=="INVALID_INPUT"


def test_guest_recommend_excludes_seen_products_and_passes_skin_type_source():
    with patch("app.api.guest.guard"), patch("app.api.guest.httpx.post") as post, patch("app.api.guest.RecommendationService") as service:
        post.return_value.status_code=200
        post.return_value.json.return_value={"skin_type_code":"combination","skin_type_source":"COMPUTED",
            "categories":[{"key":"water_score","score":0.4}],"avoidances":[],"avoid_ingredient_groups":[],"avoid_ingredient_names":[]}
        service.return_value.recommend.return_value=[]
        response=client.post("/api/v1/products/guest-recommend",json={"answers":[],"avoidances":[],"limit":10,"excludeProductIds":["seen-1","seen-2"]})
    assert response.status_code==200
    assert post.call_args.kwargs["json"]=={"answers":[],"avoidances":[]}
    kwargs=service.return_value.recommend.call_args.kwargs
    assert kwargs["requested_excluded_product_ids"]==["seen-1","seen-2"] and kwargs["limit"]==10
    assert response.json()["skin_type_code"]=="combination"
    assert response.json()["skin_type_source"]=="COMPUTED"


def test_guest_demo_recommend_uses_skin_demo_input_and_marks_source():
    with patch("app.api.guest.httpx.post") as post, patch("app.api.guest.RecommendationService") as service, \
         patch("app.api.guest.check_experiment") as experiment:
        post.return_value.status_code=200
        post.return_value.json.return_value={"skin_type_code":None,"categories":[{"key":"wrinkle_score","score":0.2,"level":"bad"}],
            "avoidances":[],"avoid_ingredient_groups":[],"avoid_ingredient_names":[],"demo_profile_codes":["DEMO_WRINKLES"]}
        service.return_value.recommend.return_value=[]
        response=client.post("/api/v1/products/guest-demo-recommend",json={"profileCodes":["DEMO_WRINKLES","DEMO_WRINKLES"]})
    assert response.status_code==200
    assert post.call_args.args[0].endswith("/internal/v1/guest/demo-recommendation-input")
    assert post.call_args.kwargs["json"]=={"profileCodes":["DEMO_WRINKLES","DEMO_WRINKLES"]}
    kwargs=service.return_value.recommend.call_args.kwargs
    assert kwargs["user_id"] is None and kwargs["limit"]==10 and kwargs["skin_type_code"]==""
    body=response.json()
    assert body["source"]=="DEMO" and body["demo_profile_codes"]==["DEMO_WRINKLES"]
    experiment.assert_not_called()

@pytest.mark.parametrize("body", [{"profileCodes":[]}, {"profileCodes":["x"]*21}, {}])
def test_guest_demo_recommend_rejects_invalid_body(body):
    with patch("app.api.guest.httpx.post") as post:
        response=client.post("/api/v1/products/guest-demo-recommend",json=body)
    assert response.status_code in (400,422)
    post.assert_not_called()

def test_guest_demo_recommend_maps_skin_400_to_invalid_input():
    with patch("app.api.guest.httpx.post") as post:
        post.return_value.status_code=400
        response=client.post("/api/v1/products/guest-demo-recommend",json={"profileCodes":["NOPE"]})
    assert response.status_code==400
    assert response.json()["error"]["code"]=="INVALID_INPUT"

