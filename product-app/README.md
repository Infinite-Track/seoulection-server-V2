# Product service

제품 도메인은 CQRS 로 갈려 있고 **프로세스도 둘로 뜬다.** 이 디렉터리는 Gradle 모듈이 아니라 두 실행 모듈의 묶음이다.

| 실행 모듈 | 역할 | 저장소 | 여는 경로 |
| --- | --- | --- | --- |
| `product-catalog` | 사용자 조회 — 홈·목록·검색·상세, 좋아요, 상품 행동 이벤트, 내부 조회 API | PostgreSQL(`product-db`, **스키마 주인** · Flyway), Redis | `/api/v1/**`, `/internal/v1/products/**` |
| `product-admin` | 어드민 쓰기 — 검수 중인 상품, 기능성 판정, 판매 링크, 성분·특성 정의 | MongoDB + PostgreSQL(`product-db`, 쓰기만 · Flyway 없음) | `/internal/admin/v1/**` (서비스 키 필수) |

- 두 모듈은 **서로 의존하지 않는다.** 공유하는 것은 `product-db` 스키마뿐이다.
- 스키마 변경은 `product-catalog/src/main/resources/db/migration` 한 곳에만 넣는다. `product-admin` 은 JPA 가 없어
  기동 시 스키마 검사를 하지 않으므로, 그 SQL 이 스키마와 맞는지는 `product-admin` 의 통합 테스트가 검증한다
  (테스트가 catalog 의 마이그레이션을 그대로 적용한다).
- 기동 순서: `product-catalog` 가 마이그레이션을 끝낸 뒤 `product-admin` 이 떠야 한다(compose 의 `depends_on`).
- `product-catalog` 에 MongoDB 의존성을 넣지 말 것 — Mongo 가 죽어도 사용자 조회는 살아 있어야 한다.
- 상품 행동 이벤트의 `recommendationItemId`는 외부 추천 시스템을 가리키는 선택적 값이다.
  추천 엔티티를 조회하거나 FK로 연결하지 않는다. `userId`도 외부 사용자 식별자다.

## Product DB

기본 DB는 `product-db`이며 `SPRING_DATASOURCE_URL`로 지정한다.
`V1__product_baseline.sql`은 새 Product DB 전용이다. 원본 `api-server`의 마이그레이션은 유지한다.
상품 8개 테이블과 Flyway 이력만 생성하며 사용자·설문·피부·추천 테이블은 만들지 않는다.
Flyway가 스키마를 생성하고 Hibernate는 `validate`로 검사한다.

이 변경은 로컬 코드와 새 DB용 스크립트만 준비한다. 데이터 복사,
기존 DB의 테이블 삭제, 게이트웨이·운영 배포 전환은 수행하지 않았다.
기존 DB에 이 새 V1을 적용하지 말고 별도 빈 Product DB를 사용한다.

## 실행

저장소 루트에서 필요한 DB/Redis와 JWT 환경변수를 지정한 후:

```sh
./gradlew :product-app:product-catalog:bootJar
./gradlew :product-app:product-admin:bootJar
./gradlew :product-app:product-catalog:bootRun   # 호스트에서 직접 실행(환경변수는 셸·IntelliJ 가 준다)
./gradlew :product-app:product-admin:bootRun
docker build -f product-app/Dockerfile --build-arg MODULE=product-catalog -t seoulection-product-catalog .
docker build -f product-app/Dockerfile --build-arg MODULE=product-admin   -t seoulection-product-admin .
```

인증 기본 모드는 기존과 동일한 token이다. 신뢰할 수 있는 게이트웨이 뒤에서만
`APP_AUTH_MODE=header`를 명시한다. 원본과 동시 실행할 때 앱·관리 포트도 구분한다.

`product-admin`의 이벤트 연동은 `KAFKA_BOOTSTRAP_SERVERS`가 필수이며 소비 그룹은
`KAFKA_CONSUMER_GROUP_ID`로 덮어쓸 수 있다(기본 `product-admin`). 계약 JAR의 로컬
CodeArtifact 인증 방법은 `skin-app/README.md`와 동일하다. CI와 Docker 빌드는 GitHub OIDC
읽기 Role로 임시 토큰을 받아 BuildKit secret으로만 전달하므로 이미지 레이어에는 토큰이 남지 않는다.

`pipeline.product.summarized.v1`을 받으면 이벤트의 `mongoId`로 `products_summarized`를 검증하고,
같은 ASIN의 `products_normalized` Mongo 문서를 읽어 PostgreSQL `products_normalized`에 upsert한다.
`products_catalog`에 ASIN이 아직 없거나 정규화 필드가 누락되면 offset을 커밋하지 않는다.

## 로컬 Compose의 공용 PostgreSQL 서버

PostgreSQL 컨테이너 하나에 `product-db`, `skin-db`, `recommendation-db`를 생성한다.
DB 생성 작업은 이미 존재하는 DB를 보존하며 테이블은 만들지 않는다.
기존 `seoulection` DB는 이전 서비스들이 계속 사용한다.

```sh
# 루트 .env에 공유 JWT_SECRET을 설정한 뒤, Product와 필요한 인프라만 실행
# DB 준비 작업 → product-app Flyway → 앱 실행 순서다.
docker compose -f docker-compose-local.yml up -d --build product-app product-admin

# IntelliJ에서 앱을 실행할 때는 인프라와 DB 준비 작업만 실행
docker compose -f docker-compose-local.yml up -d postgres redis
```

IntelliJ 실행 환경변수:

```dotenv
# DB·Redis·Mongo·포트는 application.properties 기본값이 V2 로컬 compose 호스트 포트
# (postgres 5543 · redis 6680 · mongo 27018, catalog 8185/9185 · admin 8188/9188)에 맞춰져 있어 따로 줄 필요가 없다.
# JWT_SECRET·SERVICE_API_KEY만 루트 .env에서 함께 로드한다.
```

Compose 내부 주소는 `postgres:5432`, 호스트(IntelliJ) 주소는 `localhost:5543`이다.
DB 3개는 같은 포트를 사용하며 URL 끝의 DB 이름으로 구분한다.
Compose의 Product DB 연결은 `PRODUCT_DATASOURCE_URL`, `PRODUCT_DB_USERNAME`,
`PRODUCT_DB_PASSWORD`로 재정의할 수 있다. 기존 DB 계정 정책은 변경하지 않는다.

별도 DB 생성 컨테이너는 없다. PostgreSQL의 로컬 준비 검사에서 없는 DB를 생성한다.
DB 3개가 준비되어야 healthy가 되므로 Product의 Flyway는 그 이후 실행된다.
이미 볼륨이 있어도 동작하며, 반복 검사에서는 존재하는 DB를 변경하지 않는다.
삭제된 DB를 다시 준비하려면 다음 작업만 재실행한다.

```sh
docker compose -f docker-compose-local.yml exec postgres sh /docker-entrypoint-initdb.d/99-create-service-databases.sh
```

`skin-db`와 `recommendation-db`는 비어 있다. 해당 서비스의 스키마와 데이터 이전은
별도 작업이며, 기존 recommendation-server를 빈 DB에 연결하도록 바꾸지는 않았다.

## 서비스 전용 환경 파일과 공유 JWT

루트 `.env`의 `JWT_SECRET` 하나를 Identity/Gateway/Product가 공유한다.
Compose는 루트 `.env`를 읽어 각 서비스에 같은 키를 전달한다.
서비스 `.env.example`과 `.env.local`에는 Product DB·Redis·포트 설정만 둔다.
`.env`와 `.env.local`은 Git에서 제외된다.

호스트에서 직접 실행할 때(IntelliJ 의 Java main · `bootRun`)는 Run Configuration 의 환경변수 파일 로드 기능으로
루트 `.env`와 서비스 `.env.local`을 함께 지정한다. Spring Boot 자체는 dotenv 파일을 자동으로 읽지 않는다.
(2026-09-21 이전에는 `run-local.sh` 가 이 일을 했다 — 서비스 셋에만 있고 실제 로컬 실행은 compose 라 지웠다.)
Compose용 DB 주소는 `postgres:5432`, 서비스 `.env.local`은 호스트용 `localhost:5543`이다.

셸에 별도로 export한 `JWT_SECRET`이 있으면 Compose는 `.env`보다 그 값을 우선한다.
루트 파일로 통일하려면 해당 셸 변수를 해제한 뒤 Compose를 실행한다.
