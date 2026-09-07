import httpx
from app.core.config import settings
from app.core.errors import ServiceError


def fetch(url, token):
    try:
        response = httpx.get(url, headers={"Authorization": token,"X-Service-Key":settings.service_api_key}, timeout=5.0)
        if response.status_code in (401, 403, 404):
            raise ServiceError(response.status_code, "UPSTREAM_RESOURCE_UNAVAILABLE", "The requested resource is unavailable.")
        response.raise_for_status()
        return response.json()
    except (httpx.HTTPError, ValueError):
        raise ServiceError(503, "SERVICE_UNAVAILABLE", "Please try again shortly.")

class RemoteProductRepository:
    def __init__(self, token):
        self.token = token
    def find_all(self, limit=500):
        return fetch(f"{settings.product_base_url}/api/v1/products/recommendation-candidates?limit={limit}", self.token)

def skin_input(report_id, token):
    return fetch(f"{settings.skin_base_url}/api/v1/skin/reports/{report_id}/recommendation-input", token)
