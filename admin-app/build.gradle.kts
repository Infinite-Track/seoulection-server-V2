// 어드민(백오피스) — Thymeleaf 화면. **실행 모듈**(bootJar). 2026-10-20 seoulection-admin 저장소(@78926d0)에서 옮겨 왔다.
//
// 🔴 DB 를 갖지 않는다 — 기존 데이터를 고치는 백오피스라 **각 데이터 주인의 DB 에 소비자로** 붙는다(ddl-auto=none, #16c).
//    product(성분·트렌딩·판매 링크) · skin(설문·피부 점수 정책) · identity·notification(연동 예정) — AdminDataSourceConfig 참조.
// 🔴 인증이 없다(starter-security 미포함). 밖으로 열지 말 것 — 포트포워드·터널로만 접속한다.
// ⚠️ common·configuration 모듈에 의존하지 않는다 — 옮겨 오기 전부터 독립 앱이었고, 공통 모듈을 붙이는 건 별도 작업이다.
plugins {
    id("org.springframework.boot")
}

group = "com.seoulection"
version = "0.0.1-SNAPSHOT"

dependencies {
    implementation("software.amazon.awssdk:s3:2.54.15")
    implementation("software.amazon.awssdk:sts:2.54.15")
    // 기능성 스크리닝의 이름 해석(브랜드 한글 표기·등록명 후보·동일 제품 판정)은 Gemini를 쓴다.
    // SDK 의존성 없이 RestClient로 REST를 직접 부른다 — 이 프로젝트의 다른 외부 연동
    // (MFDS, V2 product-service, 알림)과 같은 방식이고, 새 의존성이 필요 없다.

    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-thymeleaf")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-data-mongodb")
    // 설문·피부 점수 정책은 JPA(skin-db), 성분 카탈로그·트렌딩은 JdbcTemplate(product-db)다.
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    runtimeOnly("org.postgresql:postgresql")

    developmentOnly("org.springframework.boot:spring-boot-devtools")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-mongodb-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-mongodb")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    // 테스트에서만 Flyway 를 **직접** 돌린다 — 스키마 주인(skin-app·product-catalog)의 마이그레이션을 빈 DB 에 적용하기 위해서다.
    // ⚠️ starter-flyway 가 아니다. 스타터의 자동 설정은 @Primary DataSource 하나에만 db/migration 을 돌리는데,
    //    여기는 DB 가 둘이라 TestcontainersConfiguration 이 DB 마다 위치를 골라 부른다.
    testImplementation("org.flywaydb:flyway-core")
    testImplementation("org.flywaydb:flyway-database-postgresql")
}

// 스키마 주인의 마이그레이션을 테스트 클래스패스로 가져온다. 복사본을 두지 않는다 — 두 벌이면 반드시 어긋난다.
// 그래서 어드민의 매핑(엔티티·SQL)이 **주인의 현재 스키마**와 맞는지를 테스트가 증명한다.
tasks.named<ProcessResources>("processTestResources") {
    from("../skin-app/src/main/resources/db/migration") {
        into("db/skin")
    }
    from("../product-app/product-catalog/src/main/resources/db/migration") {
        into("db/product")
    }
}
