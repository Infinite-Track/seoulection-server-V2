// 어드민 쪽 제품 서비스 — 검수 중인 상품(MongoDB), 판매 링크·성분·특성 정의 쓰기(PostgreSQL). **실행 모듈**(bootJar).
//
// CQRS 의 쓰기 쪽이다. 사용자 트래픽을 받지 않고 /internal/admin/v1/** 만 연다(서비스 키 필수).
// 따로 뜨는 이유: ① Mongo 와 쓰기 규칙을 아는 건 여기뿐이다 ② 검수 큐·트렌딩 계산 같은 배치가 들어올 자리다 —
//   사용자 조회(product-catalog)와 같은 JVM 에서 돌리지 않는다 ③ 조회는 N대로 늘려도 여기는 1대로 둔다.
//
// 🔴 product-db 의 **스키마 주인이 아니다.** Flyway 를 켜지 않는다(application.properties) — 주인은 product-catalog 다.
//    한 DB 에 Flyway 주인이 둘이면 이력 테이블이 겹쳐 서로의 기동을 막는다(likely-mistakes #16c).
//    → product-catalog 가 먼저 떠서 마이그레이션을 끝내야 한다(compose 의 depends_on: service_healthy).
// 🔴 JPA 를 쓰지 않는다(JdbcTemplate). 그래서 ddl-auto=validate 같은 기동 시 스키마 검사가 없다 —
//    SQL 이 스키마와 맞는지는 **통합 테스트가 유일한 검증**이다. 테스트는 product-catalog 의 마이그레이션을
//    그대로 적용한 DB 위에서 돈다(아래 processTestResources).
plugins {
    id("org.springframework.boot")
}

group = "com.seoulection"
version = "0.0.1-SNAPSHOT"

dependencies {
    implementation(project(":configuration:web"))
    implementation(project(":configuration:security"))
    implementation(project(":configuration:kafka"))
    implementation("com.seoulection:event-contracts:0.4.0")
    implementation("org.springframework.boot:spring-boot-starter-jdbc")
    implementation("org.springframework.boot:spring-boot-starter-data-mongodb")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")
    runtimeOnly("org.postgresql:postgresql")
    // configuration:security 의 SecurityExceptionAdvice 가 @ExceptionHandler 에서 Redis 예외 타입을 참조한다(그 모듈은
    // Redis 를 compileOnly 로만 갖는다). 타입이 없으면 기동은 되지만 어드바이스 검사 때마다 TypeNotPresentException 경고가 난다.
    // ⚠️ 스타터가 아니라 **타입만** 준다 — 스타터를 넣으면 Redis 자동 설정·헬스 인디케이터가 켜져, 쓰지도 않는 Redis 가
    //    없다는 이유로 health 가 DOWN 이 된다. 인증이 자동 설정으로 바뀌면 이 줄은 없어진다.
    runtimeOnly("org.springframework.data:spring-data-redis")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    // 테스트에서만 Flyway 를 돌린다 — 스키마 주인(product-catalog)의 마이그레이션을 빈 DB 에 적용하기 위해서다.
    testImplementation("org.springframework.boot:spring-boot-starter-flyway")
    testImplementation("org.flywaydb:flyway-database-postgresql")
}

// 스키마 주인의 마이그레이션을 테스트 클래스패스로 가져온다. 복사본을 두지 않는다 — 두 벌이면 반드시 어긋난다.
// ⚠️ application.properties 까지 가져오면 이 모듈의 설정을 덮으므로 db/migration 만 고른다.
tasks.named<ProcessResources>("processTestResources") {
    from("../product-catalog/src/main/resources/db/migration") {
        into("db/migration")
    }
}

tasks.withType<Test> {
    environment("SERVICE_API_KEY", "test-only-service-key")
    // 이 모듈의 통합 테스트는 Kafka 컨테이너를 띄우지 않는다(TestcontainersConfiguration 은 Postgres 뿐).
    // 리스너(ProductSummarizedConsumer)가 없는 브로커(localhost:9092)에 붙으려 들지 않게 테스트에서만 끈다.
    // 소비자 로직은 ProductSummarizedConsumerTest(단위)가 검증한다.
    systemProperty("spring.kafka.listener.auto-startup", "false")
}
