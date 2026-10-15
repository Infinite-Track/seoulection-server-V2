# Recommendation service (FastAPI)

기존 recommendation-server를 recommendation-app로 이동했다. Python 서비스이므로
Gradle settings에 등록하지 않는다. 기존 점수 계산 엔진에 회원·비회원 API와 추천 이력 소유권을 추가했다.
Java 추천 실행 서비스는 추가하지 않는다.

## 실행

Python 가상환경에 requirements-dev.txt를 설치한다. .env.example을 .env.local로 복사하고
저장소 루트 .env에 SERVICE_API_KEY를 설정한다(JWT_SECRET은 필요 없다 — 아래 "인증" 참조).
호스트에서 직접 띄울 때는 환경변수를 준 뒤 마이그레이션 → 서버 순으로 실행한다:
`python -m app.migrate && python -m uvicorn app.main:app --host 127.0.0.1 --port 8000`

Docker: 저장소 루트에서 docker compose -f docker-compose-local.yml up --build skin-app product-app recommendation-app gateway.
로컬 compose 의 서비스명(=컨테이너 호스트명)은 다른 앱과 같이 `recommendation-app` 이다(2026-09-22). GHCR 이미지명과 운영 compose 의 `recommendation-server` 는 배포 호환성을 위해 그대로 둔다 — 운영 전환 작업에서 함께 바꾼다.

## 소유권과 API

- recommendation-db: recommendation_item과 recommendation_schema_history만 소유한다.
- POST /api/v1/products/recommend: 게이트웨이가 확인한 사용자에 대해 Skin 서비스가 소유권을 확인한 리포트·설문 입력으로 계산하고 이력을 저장한다.
- GET /api/v1/recommendations/history: 사용자별 커서 페이지 조회.
- GET /api/v1/recommendations/items/{id}: 사용자 소유 이력과 Product API를 조합한 추천 상세.
- POST /api/v1/products/guest-recommend: 설문 입력으로 추천한다. 답변·추천 이력은 저장하지 않는다.
- POST /api/v1/products/guest-recommend/detail: 전달받은 추천 점수와 상품 정보로 상세를 구성한다.

피부·상품 데이터는 각 서비스 API로 읽는다. 전용 설문 계산·상품 후보 API는 SERVICE_API_KEY로 인증한다.

## 인증 (header 모드)

토큰을 검증하지 않는다. 게이트웨이가 토큰을 전체 검증(서명·만료·로그아웃·세대)한 뒤 붙이는
`X-Seoulection-User-Id`·`X-Seoulection-Token-Id`·`X-Seoulection-Token-Expires-At`을 믿는다(`app/core/auth.py`).
셋 중 하나라도 없거나 형식이 틀리면 신원이 없는 것으로 본다. 회원 추천은 이 신원을 그대로 Skin에 넘긴다.

- 🔴 **게이트웨이를 우회해 이 서비스에 닿는 경로가 없어야 한다.** 로컬은 127.0.0.1에만 바인딩하고,
  운영 Compose에는 ports를 두지 않는다. 우회 경로가 있으면 헤더 한 줄로 아무 사용자로나 가장할 수 있다.
- 비회원 경로에 토큰은 있는데 신원 헤더가 없으면 게이트웨이가 토큰을 거부한 것이므로 401을 준다
  (비회원으로 처리하면 막 만료된 회원이 토큰 갱신 기회를 잃는다).
실패 응답은 common 의 error-response.schema.json 구조를 따른다(Java JAR 의존 없음).
PostHog control/false는 비회원 요청을 거부하며, 비활성·평가 장애 시 허용하는 기존 QA 정책을 유지한다.
Docker Compose에서는 저장소 루트 `.env`에 `POSTHOG_ENABLED=false`를 설정한다.
호스트에서 직접 실행할 때는 셸 환경변수(또는 이 서비스의 `.env.local` 을 읽어 들인 셸)로 설정한다.
활성화하려면 `POSTHOG_ENABLED=true`와 `POSTHOG_PROJECT_TOKEN`을 함께 설정한다.
API 근거: https://posthog.com/tutorials/api-feature-flags

## 데이터·배포 전환

migrations/*.sql은 이 서비스 전용이다. python -m app.migrate는 트랜잭션과 DB 잠금으로
동시 실행을 직렬화하고 이미 적용한 SQL의 checksum 변경을 거부한다.
Flyway가 다른 서비스 DB를 관리하며, 이 마이그레이션을 기존 seoulection DB에서 실행하지 않는다.
기존 추천 이력 및 상품 CSV·피부 리포트 데이터는 자동 복사하지 않는다. 새 DB들은 별도로 적재해야 한다.
이력에는 추천 당시 상품 표시 정보·점수를 snapshot으로 저장하므로 과거 이력을 위해 상품 DB를 JOIN하지 않는다.

ENABLE_LEGACY_ENGINE_API=true일 때만 기존 POST /recommendations 계산 API를 등록한다.
LEGACY_DATABASE_URL은 기존 Java API 클라이언트를 위한 호환 경로에만 쓰인다.
로컬 Compose는 이 호환 경로와 새 API를 함께 제공하며 Gateway는 새 서비스를 사용한다.
운영 Compose는 기존 Java 경로를 유지한다. 운영 DB 이전과 새 서비스 배포·Gateway 전환은 별도 작업이다.
전환 후 ENABLE_LEGACY_ENGINE_API=false로 두고 LEGACY_DATABASE_URL을 제거한다.

## 회원 탈퇴 이벤트 (identity.user.deleted.v1)

탈퇴한 사용자의 추천 이력(recommendation_item)을 지운다 — `app/events/user_deleted.py`. FastAPI 프로세스 안 스레드로 돈다(lifespan).
Java 서비스(skin·product·notification)의 계약 이벤트 소비와 같은 규칙이다: 타입 헤더 없는 순수 JSON 을 `eventType`·`schemaVersion` 으로 판단,
**성공한 뒤에만 커밋**, 실패하면 **건너뛰지 않고** 같은 메시지로 되감아 1초→최대 1분 간격으로 끝없이 재시도.

- `KAFKA_BOOTSTRAP_SERVERS` 는 기본값이 없다 — 비면 기동 실패. 그룹은 `KAFKA_CONSUMER_GROUP_ID`(기본 `recommendation`) — 🔴 다른 서비스와 같으면 안 된다.
- 소비 스레드가 죽으면 `/health` 가 503 을 준다(API 만 살아 있으면 탈퇴 정리가 멈춘 걸 모른다).
- 깨진 메시지는 그 파티션을 멈춘다(커밋하지 않는다) — consumer lag 로 발견한다.
- Redis 의 재추천 제외 키는 사용자가 아니라 리포트 단위이고 30일 TTL 로 사라지므로 지우지 않는다.
- 단위 테스트(`tests/test_user_deleted_consumer.py`)는 가짜 consumer 로 본다. 실제 브로커 확인은 로컬 compose 로.
- 호스트에서 직접 띄울 때는 `KAFKA_BOOTSTRAP_SERVERS=localhost:9094` 를 준다.

## 검증

DATABASE_URL=postgresql://localhost/test REDIS_URL=redis://localhost:6379 python -m pytest -q
DB를 사용하는 실환경 마이그레이션·서비스 통합 확인은 별도로 필요하다.
