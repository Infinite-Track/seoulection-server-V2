from unittest.mock import MagicMock, patch
import pytest
from fastapi.testclient import TestClient
from app.main import app
from app.core.errors import ServiceError
from app.services.service_clients import RemoteProductRepository

client = TestClient(app)
PATH = "/api/v1/products/for-you"
IDENTITY = {"X-Seoulection-User-Id": "7", "X-Seoulection-Token-Id": "jti", "X-Seoulection-Token-Expires-At": "4102444800"}
SKIN = {"skin_report_id": 11, "skin_type_code": "dry", "categories": [{"key": "water_score", "score": 0.2}],
        "avoidances": ["ALCOHOL_SENSITIVE"], "avoid_ingredient_groups": ["SILICONE", "NONE"],
        "avoid_ingredient_names": ["niacinamide"]}


def _item(product_id):
    return {"product_id": product_id, "product_name": product_id, "brand": "B", "category": "Serum",
            "thumbnail_url": None, "mention_count": 1, "ad_ratio": 0, "price": None}


def _call(scored, catalog, params=None, skin=SKIN):
    with patch("app.api.member.latest_skin_input", return_value=skin) as skin_call, \
         patch("app.api.member.catalog_items", return_value={"items": catalog}) as catalog_call, \
         patch("app.api.member.get_redis", return_value=MagicMock()), \
         patch("app.api.member.RecommendationService") as service:
        service.return_value.recommend.return_value = scored
        response = client.get(PATH, params=params or {}, headers=IDENTITY)
    return response, service.return_value.recommend, catalog_call, skin_call


def test_for_you_requires_identity():
    assert client.get(PATH).status_code == 401


def test_for_you_orders_catalog_items_by_fit_and_drops_filtered_or_unscored():
    scored = [{"product_id": "best", "filtered": False}, {"product_id": "blocked", "filtered": True},
              {"product_id": "ok", "filtered": False}]
    # 카탈로그 순서는 점수와 반대로 준다 — 점수 순으로 다시 세우는지 보려고. "unscored" 는 추천 후보에 없던 상품이다.
    response, *_ = _call(scored, [_item("ok"), _item("unscored"), _item("blocked"), _item("best")])
    assert response.status_code == 200
    body = response.json()
    assert [item["product_id"] for item in body["items"]] == ["best", "ok"]
    assert body["next_cursor"] is None and body["has_next"] is False


def test_for_you_is_read_only_and_passes_survey_avoidance():
    """🔴 조회 전용: user_id=None · persist_exclusions=False 로 계산한다 — 목록을 본 것만으로 큐레이션 제외 목록이 바뀌면 안 된다."""
    _, recommend, _, skin_call = _call([], [])
    kwargs = recommend.call_args.kwargs
    assert kwargs["user_id"] is None and kwargs["persist_exclusions"] is False
    assert kwargs["category"] == "all" and kwargs["limit"] == 500
    assert kwargs["avoidances"] == ["ALCOHOL_SENSITIVE"]
    assert kwargs["avoid_ingredient_groups"] == ["SILICONE", "NONE"]
    assert kwargs["avoid_ingredient_names"] == ["niacinamide"]
    assert skin_call.call_args.args[0].user_id == 7


def test_for_you_forwards_screen_filters_to_catalog_without_splitting_commas():
    params = [("brand", "P.CALM"), ("category", "Serum"), ("avoidGroups", "FRAGRANCE"),
              ("avoidIngredients", "1,2-hexanediol"), ("includeIngredients", "niacinamide")]
    _, _, catalog_call, _ = _call([], [], params)
    brand, category, ingredient_params = catalog_call.call_args.args
    assert (brand, category) == ("P.CALM", "Serum")
    # 성분 이름의 쉼표가 값을 쪼개지 않는다.
    assert ingredient_params == [("avoidGroups", "FRAGRANCE"), ("avoidIngredients", "1,2-hexanediol"),
                                 ("includeIngredients", "niacinamide")]


def test_for_you_without_skin_report_is_400_not_404():
    with patch("app.api.member.latest_skin_input",
               side_effect=ServiceError(404, "UPSTREAM_RESOURCE_UNAVAILABLE", "x")):
        response = client.get(PATH, headers=IDENTITY)
    assert response.status_code == 400
    assert response.json()["error"]["code"] == "SKIN_REPORT_NOT_FOUND"


def test_for_you_propagates_other_upstream_failures():
    with patch("app.api.member.latest_skin_input", side_effect=ServiceError(503, "SERVICE_UNAVAILABLE", "x")):
        assert client.get(PATH, headers=IDENTITY).status_code == 503


def test_candidates_request_repeats_params_per_value():
    with patch("app.services.service_clients.fetch", return_value=[]) as fetch:
        RemoteProductRepository().find_all(limit=500, avoid_ingredient_groups=["SILICONE", ""],
                                           avoid_ingredient_names=["1,2-hexanediol", "niacinamide"])
    assert fetch.call_args.kwargs["params"] == [("limit", 500), ("avoidGroups", "SILICONE"),
                                                ("avoidIngredients", "1,2-hexanediol"), ("avoidIngredients", "niacinamide")]


def test_catalog_bad_request_is_a_client_error_not_503():
    from app.services.service_clients import catalog_items
    response = MagicMock(status_code=400)
    with patch("app.services.service_clients.httpx.get", return_value=response):
        try:
            catalog_items("", "", [("avoidGroups", "NOT_A_GROUP")])
            assert False, "expected ServiceError"
        except ServiceError as error:
            assert (error.status, error.code) == (400, "INVALID_PRODUCT_QUERY")


def _priced(product_id, price):
    return {**_item(product_id), "price": price}


def test_for_you_price_range_is_inclusive_and_drops_unpriced_items():
    """가격 범위(V1 #72): 양 끝 포함, 범위를 걸면 가격이 없는 상품은 빠진다 — "얼마 사이"에 드는지 알 수 없다."""
    scored = [{"product_id": p, "filtered": False} for p in ("low", "min", "mid", "max", "high", "unpriced")]
    catalog = [_priced("low", 9.99), _priced("min", 10), _priced("mid", 15.5), _priced("max", 29.99),
               _priced("high", 30), _priced("unpriced", None)]
    response, *_ = _call(scored, catalog, {"minPrice": "10", "maxPrice": "29.99"})
    assert response.status_code == 200
    assert [item["product_id"] for item in response.json()["items"]] == ["min", "mid", "max"]


def test_for_you_price_range_accepts_one_side_or_equal_bounds():
    scored = [{"product_id": p, "filtered": False} for p in ("cheap", "pricey", "unpriced")]
    catalog = [_priced("cheap", 5), _priced("pricey", 50), _priced("unpriced", None)]
    only_min, *_ = _call(scored, catalog, {"minPrice": "20"})
    assert [item["product_id"] for item in only_min.json()["items"]] == ["pricey"]
    only_max, *_ = _call(scored, catalog, {"maxPrice": "20"})
    assert [item["product_id"] for item in only_max.json()["items"]] == ["cheap"]
    equal, *_ = _call(scored, catalog, {"minPrice": "5", "maxPrice": "5.00"})
    assert [item["product_id"] for item in equal.json()["items"]] == ["cheap"]


def test_for_you_without_price_range_keeps_unpriced_items():
    scored = [{"product_id": "unpriced", "filtered": False}]
    response, *_ = _call(scored, [_priced("unpriced", None)])
    assert [item["product_id"] for item in response.json()["items"]] == ["unpriced"]


@pytest.mark.parametrize("params", [{"minPrice": "30", "maxPrice": "10"}, {"minPrice": "-1"}, {"maxPrice": "-0.01"}])
def test_for_you_invalid_price_range_is_400_before_calling_services(params):
    """최소가 최대보다 크거나 음수면 조용히 뒤집지 않고 INVALID_PRODUCT_QUERY(400) — 피부·상품 서비스를 부르지 않는다."""
    response, recommend, catalog_call, skin_call = _call([], [], params)
    assert response.status_code == 400
    assert response.json()["error"]["code"] == "INVALID_PRODUCT_QUERY"
    skin_call.assert_not_called()
    catalog_call.assert_not_called()
    recommend.assert_not_called()


def test_for_you_price_not_a_number_is_400_not_500():
    response, *_ = _call([], [], {"minPrice": "cheap"})
    assert response.status_code == 400
    assert response.json()["error"]["code"] == "INVALID_INPUT"
