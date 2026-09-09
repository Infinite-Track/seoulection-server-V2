# Recommendation service (FastAPI)

기존 recommendation-server를 services/recommendation-service로 이동했다. Python 서비스이므로
Gradle settings에 등록하지 않는다. 기존 점수 계산 엔진에 회원·비회원 API와 추천 이력 소유권을 추가했다.
Java 추천 실행 서비스는 추가하지 않는다.

## 실행

Python 가상환경에 requirements-dev.txt를 설치한다. .env.example을 .env.local로 복사하고
저장소 루트 .env에 JWT_SECRET(32바이트 이상), SERVICE_API_KEY를 설정한다.
run-local.sh는 루트의 공통 키와 서비스 .env.local을 읽고 마이그레이션 후 8000 포트로 실행한다.
PYTHON_BIN으로 가상환경 Python 경로를 지정할 수 있다.

Docker: 저장소 루트에서 docker compose -f docker-compose-local.yml up --build skin-service product-service recommendation-server gateway.
기존 Compose 서비스명/DNS와 GHCR 이미지명 recommendation-server는 배포 호환성을 위해 유지한다.

## 소유권과 API

- recommendation-db: recommendation_item과 recommendation_schema_history만 소유한다.
- POST /api/v1/products/recommend: JWT 사용자에 대해 Skin 서비스가 소유권을 확인한 리포트·설문 입력으로 계산하고 이력을 저장한다.
- GET /api/v1/recommendations/history: 사용자별 커서 페이지 조회.
- GET /api/v1/recommendations/items/{id}: 사용자 소유 이력과 Product API를 조합한 추천 상세.
- POST /api/v1/products/guest-recommend: 설문 입력으로 추천한다. 답변·추천 이력은 저장하지 않는다.
- POST /api/v1/products/guest-recommend/detail: 전달받은 추천 점수와 상품 정보로 상세를 구성한다.

피부·상품 데이터는 각 서비스 API로 읽는다. 전용 설문 계산·상품 후보 API는 SERVICE_API_KEY로 인증한다.
JWT는 Java와 같은 HS256 시크릿, blacklist:{jti}, user:{id}:tokenGen 규칙으로 검증한다.
실패 응답은 common/contract의 error-response.schema.json 구조를 따른다(Java JAR 의존 없음).
PostHog control/false는 비회원 요청을 거부하며, 비활성·평가 장애 시 허용하는 기존 QA 정책을 유지한다.
Docker Compose에서는 저장소 루트 `.env`에 `POSTHOG_ENABLED=false`를 설정한다.
`run-local.sh`로 직접 실행할 때는 이 서비스의 `.env.local`에 설정한다.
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

## 검증

DATABASE_URL=postgresql://localhost/test REDIS_URL=redis://localhost:6379 python -m pytest -q
DB를 사용하는 실환경 마이그레이션·서비스 통합 확인은 별도로 필요하다.
