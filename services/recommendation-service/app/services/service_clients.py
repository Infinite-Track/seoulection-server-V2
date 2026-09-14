import httpx
from app.core.auth import Identity, USER_ID_HEADER, TOKEN_ID_HEADER, TOKEN_EXPIRES_AT_HEADER
from app.core.config import settings
from app.core.errors import ServiceError


def identity_headers(identity: Identity):
    """header 모드 서비스(skin)가 읽는 신원 헤더 — 게이트웨이에게서 받은 신원을 그대로 넘긴다."""
    return {USER_ID_HEADER: str(identity.user_id),
            TOKEN_ID_HEADER: identity.token_id,
            TOKEN_EXPIRES_AT_HEADER: str(identity.expires_at)}


def fetch(url, identity: Identity | None = None):
    # ⚠️ Authorization 은 보내지 않는다 — 하류가 전부 header 모드이거나(skin) 서비스 키·공개 경로다(product).
    #    토큰은 게이트웨이와 identity 만 만진다(research.md R3).
    headers = {"X-Service-Key": settings.service_api_key}
    if identity is not None:
        headers.update(identity_headers(identity))
    try:
        response = httpx.get(url, headers=headers, timeout=5.0)
        if response.status_code in (401, 403, 404):
            raise ServiceError(response.status_code, "UPSTREAM_RESOURCE_UNAVAILABLE", "The requested resource is unavailable.")
        response.raise_for_status()
        return response.json()
    except (httpx.HTTPError, ValueError):
        raise ServiceError(503, "SERVICE_UNAVAILABLE", "Please try again shortly.")

class RemoteProductRepository:
    def find_all(self, limit=500):
        return fetch(f"{settings.product_base_url}/api/v1/products/recommendation-candidates?limit={limit}")

def skin_input(report_id, identity: Identity):
    # skin 이 리포트 주인을 검사한다(@AuthenticationPrincipal) — 신원 없이 부르면 401 이다.
    return fetch(f"{settings.skin_base_url}/api/v1/skin/reports/{report_id}/recommendation-input", identity)
