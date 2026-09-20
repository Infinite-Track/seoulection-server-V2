from dataclasses import dataclass
from fastapi import Depends, Header
from app.core.errors import ServiceError

# 게이트웨이가 붙이는 신원 헤더. Java common.security.AuthenticationHeaders 와 **같은 이름**이어야 한다(계약).
# 오타 하나면 모든 회원 요청이 401 이 되는데, 비회원 경로는 멀쩡해서 늦게 드러난다.
USER_ID_HEADER = "X-Seoulection-User-Id"
TOKEN_ID_HEADER = "X-Seoulection-Token-Id"
TOKEN_EXPIRES_AT_HEADER = "X-Seoulection-Token-Expires-At"


@dataclass(frozen=True)
class Identity:
    """게이트웨이가 검증하고 붙여 준 신원. Java 의 AuthenticatedUser 와 같은 세 값이다.

    🔴 header 모드다 — 이 서비스는 토큰을 검증하지 않고 **게이트웨이가 붙인 헤더를 믿는다**(research.md R3).
    게이트웨이가 클라이언트발 X-Seoulection-* 를 먼저 지우고 자기 값을 붙이므로 성립한다.
    그러므로 **게이트웨이를 우회해 이 서비스에 닿는 경로가 없어야 한다** — 로컬은 127.0.0.1 바인딩,
    운영 compose 에서는 ports 를 두지 않는다. 우회 경로가 생기면 헤더 한 줄로 아무 사용자로나 가장할 수 있다.
    """
    user_id: int
    token_id: str
    expires_at: int  # epoch seconds


def read_identity(user_id: str, token_id: str, expires_at: str) -> Identity | None:
    """셋이 **모두** 있고 형식이 맞을 때만 신원을 만든다. Java HeaderAuthenticationFilter 와 같은 규칙이다.

    ⚠️ 일부만 있는 요청을 받아들이지 말 것 — 게이트웨이는 셋을 항상 같이 붙이므로, 일부만 있으면
    게이트웨이를 거치지 않은 요청이거나 설정 오류다.
    """
    if not all(v and v.strip() for v in (user_id, token_id, expires_at)):
        return None
    try:
        parsed_user_id = int(user_id.strip())
        parsed_expires_at = int(expires_at.strip())
    except ValueError:
        return None
    if parsed_user_id <= 0:
        return None
    return Identity(user_id=parsed_user_id, token_id=token_id.strip(), expires_at=parsed_expires_at)


def optional_identity(user_id: str = Header(default="", alias=USER_ID_HEADER),
                      token_id: str = Header(default="", alias=TOKEN_ID_HEADER),
                      expires_at: str = Header(default="", alias=TOKEN_EXPIRES_AT_HEADER)) -> Identity | None:
    """비회원도 받는 엔드포인트용 — 신원이 없으면 None."""
    return read_identity(user_id, token_id, expires_at)


def current_identity(identity: Identity | None = Depends(optional_identity)) -> Identity:
    """회원 전용 엔드포인트용. 하류(skin)에 신원을 넘겨야 하면 이것을 받는다."""
    if identity is None:
        raise ServiceError(401, "UNAUTHENTICATED", "Please log in.")
    return identity


def current_user(identity: Identity = Depends(current_identity)) -> int:
    return identity.user_id


SERVICE_KEY_HEADER = "X-Service-Key"


def require_service_key(service_key: str = Header(default="", alias=SERVICE_KEY_HEADER)) -> None:
    """내부 API(/internal/**)의 관문 — Java ServiceKeyFilter 와 같은 규칙이다.

    🔴 fail-closed: 서버에 키가 설정되지 않았으면(빈 문자열) 어떤 값을 보내도 403 이다. 키 없이 열리는 상태를 만들지 않는다.
    상수 시간 비교를 쓴다 — 일반 비교는 첫 불일치에서 멈춰 응답 시간으로 키를 한 글자씩 알아낼 수 있다.
    게이트웨이는 /internal 을 라우팅하지 않는다. 호출자는 compose 네트워크 안의 다른 서비스뿐이다.
    """
    import hmac
    from app.core.config import settings
    from app.core.errors import ServiceError
    expected = settings.service_api_key or ""
    if not expected or not hmac.compare_digest(expected.encode(), (service_key or "").encode()):
        raise ServiceError(403, "ACCESS_DENIED", "The requested resource is unavailable.")

