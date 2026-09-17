// 모노레포 루트 = Gradle 빌드 루트.
//
// ⚠️ 2026-09-01 이전에는 빌드 루트가 api-server/ 였다(래퍼와 settings가 거기 있었다).
//    서비스 분리(006)로 여러 프로젝트가 서로를 project(":...")로 참조해야 하므로 루트로 올렸다.
//    project(...) 참조는 "같은 settings에 등재된 프로젝트" 사이에서만 성립한다.
//
// 여기는 "누가 이 빌드의 참가자인가"만 적는다. 의존성은 각 프로젝트의 build.gradle.kts가 정한다.
rootProject.name = "seoulection"

// ── 배포되지 않는 공통 라이브러리. 의존을 받기만 한다.
include("common:web")
include("common:contract")
include("common:security")
include("common:persistence")
include("common:kafka")

// ── 배포 단위(실행 가능한 앱). 의존을 하기만 한다.
//    🔴 common → services 방향 의존이 생기면 그건 잘못된 것이다.
// 🔴 유일한 외부 진입점. 다른 서비스는 게이트웨이를 몰라도 된다(의존 없음).
include("services:gateway")

include("services:identity-service:identity-user")
include("services:identity-service:identity-auth")
include("services:identity-service:identity-legal")
include("services:identity-service:identity-app")

// 알림도 쓰기 관리자를 가른다(DB 는 하나 — 저장소를 나누지 않는 CQRS).
//   notification-core   사용자 기능 전부 + 발송기
//   notification-admin  운영자 쓰기(기기 토큰 강제 생성·삭제). 🔴 방향은 admin → core 한쪽뿐.
include("services:notification-service")
include("services:notification-service:notification-core")
include("services:notification-service:notification-admin")

include("api-server")

// 제품만 CQRS 로 가른다(피부·알림 등 나머지는 그대로).
//   product-catalog  읽기 — 사용자 조회. PostgreSQL
//   product-admin    쓰기 — 어드민 검수. MongoDB
// 🔴 방향은 product-admin → product-catalog 한쪽뿐이다.
include("services:product-service")
include("services:product-service:product-catalog")
include("services:product-service:product-admin")
include("services:skin-service")
