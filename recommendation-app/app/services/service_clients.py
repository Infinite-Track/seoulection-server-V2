import httpx
from app.core.auth import Identity, USER_ID_HEADER, TOKEN_ID_HEADER, TOKEN_EXPIRES_AT_HEADER
from app.core.config import settings
from app.core.errors import ServiceError


def identity_headers(identity: Identity):
    """header 모드 서비스(skin)가 읽는 신원 헤더 — 게이트웨이에게서 받은 신원을 그대로 넘긴다."""
    return {USER_ID_HEADER: str(identity.user_id),
            TOKEN_ID_HEADER: identity.token_id,
            TOKEN_EXPIRES_AT_HEADER: str(identity.expires_at)}


def fetch(url, identity: Identity | None = None, params=None, bad_request: ServiceError | None = None):
    # ⚠️ Authorization 은 보내지 않는다 — 하류가 전부 header 모드이거나(skin) 서비스 키·공개 경로다(product).
    #    토큰은 게이트웨이와 identity 만 만진다(research.md R3).
    headers = {"X-Service-Key": settings.service_api_key}
    if identity is not None:
        headers.update(identity_headers(identity))
    try:
        response = httpx.get(url, headers=headers, params=params, timeout=5.0)
        # 사용자가 고른 값을 그대로 넘기는 호출만 쓴다 — 하류의 400(모르는 그룹 코드 등)은 우리 장애(503)가 아니라 요청 오류다.
        if response.status_code == 400 and bad_request is not None:
            raise bad_request
        if response.status_code in (401, 403, 404):
            raise ServiceError(response.status_code, "UPSTREAM_RESOURCE_UNAVAILABLE", "The requested resource is unavailable.")
        response.raise_for_status()
        return response.json()
    except (httpx.HTTPError, ValueError):
        raise ServiceError(503, "SERVICE_UNAVAILABLE", "Please try again shortly.")

class RemoteProductRepository:
    def find_all(self, limit=500, avoid_ingredient_groups=(), avoid_ingredient_names=()):
        """추천 후보. 기피 성분은 **그룹 코드와 이름을 그대로** 넘긴다 — 그룹을 성분 이름으로 펼치는 것도, 상품에 그 성분이
        들었는지 판정하는 것도 product-catalog 의 몫이다(avoided_ingredient_hit · alcohol_risk). 여기서는 목록을 들지 않는다.

        값마다 파라미터를 반복한다(avoidIngredients=a&avoidIngredients=b) — 성분 이름에 쉼표가 들어가서(1,2-hexanediol)
        쉼표로 이어 보내면 받는 쪽에서 쪼개진다.
        """
        params = [("limit", limit)]
        params += [("avoidGroups", code) for code in avoid_ingredient_groups or () if code]
        params += [("avoidIngredients", name) for name in avoid_ingredient_names or () if name]
        return fetch(f"{settings.product_base_url}/api/v1/products/recommendation-candidates", params=params)


def catalog_items(brand, category, ingredient_params):
    """For Your Skin 의 재료 — 기본 목록과 같은 조건으로 거른 카탈로그 상품(페이지 없음). 화면에서 고른 성분 조건을 그대로 넘긴다."""
    params = [("brand", brand or ""), ("category", category or "")] + list(ingredient_params)
    return fetch(f"{settings.product_base_url}/internal/v1/products/catalog-items", params=params,
                 bad_request=ServiceError(400, "INVALID_PRODUCT_QUERY", "Please check your request."))


def skin_input(report_id, identity: Identity):
    # skin 이 리포트 주인을 검사한다(@AuthenticationPrincipal) — 신원 없이 부르면 401 이다.
    return fetch(f"{settings.skin_base_url}/api/v1/skin/reports/{report_id}/recommendation-input", identity)


def latest_skin_input(identity: Identity):
    """이 사용자의 최신 피부 리포트 기준 입력. 리포트가 없으면 skin 이 404 를 준다 — 호출자가 SKIN_REPORT_NOT_FOUND 로 바꾼다."""
    return fetch(f"{settings.skin_base_url}/api/v1/skin/latest-report/recommendation-input", identity)


def scoring_categories(skin: dict) -> list:
    """추천 점수를 매길 피부 지표 — skin-app 이 경계(bad/good)에 맞춰 편 recommendation_categories 를 쓴다(V1 #90).
    categories(원점수·등급)는 화면에 그대로 돌려주는 값이다. 옛 skin-app 이 recommendation_categories 를 안 주면 원점수로."""
    return skin.get("recommendation_categories") or skin["categories"]
