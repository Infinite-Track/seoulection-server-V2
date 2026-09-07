# Product service

상품 홈·목록·검색·상세, 상품 좋아요, 상품 행동 이벤트만 소유하는 실행 모듈이다.
`api-server`에서 복제 후 피부 분석·설문·추천 계산·추천 이력 및 관련 API/엔티티를 제거했다.

- Gradle 참조: `common:web`, `common:security`, `common:persistence`.
- 피부 분석·설문·추천·Identity HTTP 호출과 AILabTools/Mongo 의존은 없다.
- 비회원 추천 실험은 추천 기능과 함께 제거했다. `common:experiment`는 원본 API 서버에서 계속 사용한다.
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
./gradlew :services:product-service:bootJar
./services/product-service/run-local.sh
docker build -f services/product-service/Dockerfile -t seoulection-product-service .
```

인증 기본 모드는 기존과 동일한 token이다. 신뢰할 수 있는 게이트웨이 뒤에서만
`APP_AUTH_MODE=header`를 명시한다. 원본과 동시 실행할 때 앱·관리 포트도 구분한다.

## 로컬 Compose의 공용 PostgreSQL 서버

PostgreSQL 컨테이너 하나에 `product-db`, `skin-db`, `recommendation-db`를 생성한다.
DB 생성 작업은 이미 존재하는 DB를 보존하며 테이블은 만들지 않는다.
기존 `seoulection` DB는 이전 서비스들이 계속 사용한다.

```sh
# 루트 .env에 공유 JWT_SECRET을 설정한 뒤, Product와 필요한 인프라만 실행
# DB 준비 작업 → product-service Flyway → 앱 실행 순서다.
docker compose -f docker-compose-local.yml up -d --build product-service

# IntelliJ에서 앱을 실행할 때는 인프라와 DB 준비 작업만 실행
docker compose -f docker-compose-local.yml up -d postgres redis
```

IntelliJ 실행 환경변수:

```dotenv
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5433/product-db
SPRING_DATASOURCE_USERNAME=postgres
SPRING_DATASOURCE_PASSWORD=
REDIS_HOST=localhost
REDIS_PORT=6380
SERVER_PORT=8085
MANAGEMENT_PORT=9095
# JWT_SECRET은 루트 .env에서 함께 로드한다.
```

Compose 내부 주소는 `postgres:5432`, 호스트(IntelliJ) 주소는 `localhost:5433`이다.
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

호스트에서 실행할 때는 아래 스크립트가 루트 `.env`와 서비스 `.env.local`을 읽고
루트 JWT 키를 Product에 주입한다. 터미널의 환경변수는 변경하지 않는다.

```sh
./services/product-service/run-local.sh
```

IntelliJ에서 Java main을 직접 실행할 경우 Run Configuration의 환경변수 파일 로드 기능이
지원되면 루트 `.env`와 서비스 `.env.local`을 함께 지정한다. 지원되지 않으면 위 스크립트를
IntelliJ 터미널에서 실행한다. Spring Boot 자체는 dotenv 파일을 자동으로 읽지 않는다.
Compose용 DB 주소는 `postgres:5432`, 서비스 `.env.local`은 호스트용 `localhost:5433`이다.

셸에 별도로 export한 `JWT_SECRET`이 있으면 Compose는 `.env`보다 그 값을 우선한다.
루트 파일로 통일하려면 해당 셸 변수를 해제한 뒤 Compose를 실행한다.
