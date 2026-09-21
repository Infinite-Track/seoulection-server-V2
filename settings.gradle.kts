// 모노레포 루트 = Gradle 빌드 루트.
//
// ⚠️ 2026-09-01 이전에는 빌드 루트가 api-server/ 였다(래퍼와 settings가 거기 있었다).
//    서비스 분리(006)로 여러 프로젝트가 서로를 project(":...")로 참조해야 하므로 루트로 올렸다.
//    project(...) 참조는 "같은 settings에 등재된 프로젝트" 사이에서만 성립한다.
//
// 여기는 "누가 이 빌드의 참가자인가"만 적는다. 의존성은 각 프로젝트의 build.gradle.kts가 정한다.
rootProject.name = "seoulection"

// ── 배포되지 않는 공통 라이브러리. 의존을 받기만 한다.
//    common                 순수 Java(의존성 0) — 응답 봉투·에러 코드·도메인 예외. 도메인 계층이 import 해도 된다.
//    configuration:*  기술 하나 = 모듈 하나. 의존한다 = 그 기술을 쓴다(스타터가 api 로 따라온다).
//      web          예외 핸들러 부모(webmvc)
//      persistence  BaseEntity·JPA 감사 자동 설정(data-jpa)
//      security     인증 필터·토큰 검증. ⚠️ 아직 컴포넌트 스캔으로 붙는다 — 서비스의 scanBasePackages 참조.
//      kafka        Kafka 자동 설정. 아직 쓰는 서비스는 없다.
include("common")
include("configuration:web")
include("configuration:persistence")
include("configuration:security")
include("configuration:kafka")

// ── 배포 단위(실행 가능한 앱). 의존을 하기만 한다.
//    🔴 common → services 방향 의존이 생기면 그건 잘못된 것이다.
// 🔴 유일한 외부 진입점. 다른 서비스는 게이트웨이를 몰라도 된다(의존 없음).
include("services:gateway")

// identity: 토큰·자격증명(auth)과 그 밖의 전부(core = 사용자 프로필 + 법적 동의 + 조립)로 가른다.
//   identity-auth  로그인·가입·구글·비밀번호·탈퇴·토큰. 사용자 저장소는 자기가 정의한 UserAccountPort 로만 본다.
//   identity-core  사용자 데이터·프로필·동의 + 부트 조립(bootJar). UserAccountPort 를 구현한다.
// 🔴 방향은 identity-core → identity-auth 한쪽뿐. auth 가 core 를 알면 순환이다(조립 지점이 core 라서).
include("services:identity-service:identity-auth")
include("services:identity-service:identity-core")

// 알림도 쓰기 관리자를 가른다(DB 는 하나 — 저장소를 나누지 않는 CQRS).
//   notification-core   사용자 기능 전부 + 발송기
//   notification-admin  운영자 쓰기(기기 토큰 강제 생성·삭제). 🔴 방향은 admin → core 한쪽뿐.
include("services:notification-service")
include("services:notification-service:notification-core")
include("services:notification-service:notification-admin")

// ⚠️ legacy api-server 는 빌드에서 뺐다(2026-09-18). 이제 없는 :common:web·:common:persistence 를 참조해서
//    포함해 두면 Gradle 설정 단계에서 전체 빌드가 깨진다. 코드는 운영 전환이 끝날 때까지 참고용으로 남긴다.
// include("api-server")

// 제품만 CQRS 로 가르고 **프로세스도 둘로 띄운다**(피부·알림 등 나머지는 실행 모듈 하나).
//   product-catalog  읽기 — 사용자 조회·like·event. PostgreSQL. product-db 의 스키마 주인(Flyway).
//   product-admin    쓰기 — 어드민 검수·판매 링크·성분. MongoDB + PostgreSQL(쓰기만, Flyway 없음).
// 🔴 두 모듈은 서로 의존하지 않는다. 공유하는 것은 product-db 스키마뿐이다.
//    (services:product-service 는 이제 디렉터리일 뿐 Gradle 모듈이 아니다 — 조립용 root 모듈을 없앴다, 2026-09-18.)
include("services:product-service:product-catalog")
include("services:product-service:product-admin")
include("services:skin-service")
