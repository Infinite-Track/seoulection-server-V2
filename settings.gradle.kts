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
include("common:experiment")

// ── 배포 단위(실행 가능한 앱). 의존을 하기만 한다.
//    🔴 common → services 방향 의존이 생기면 그건 잘못된 것이다.
// 🔴 유일한 외부 진입점. 다른 서비스는 게이트웨이를 몰라도 된다(의존 없음).
include("services:gateway")

include("services:identity-service:identity-user")
include("services:identity-service:identity-auth")
include("services:identity-service:identity-legal")
include("services:identity-service:identity-app")

include("services:notification-service")

include("api-server")

include("services:product-service")
include("services:skin-service")
