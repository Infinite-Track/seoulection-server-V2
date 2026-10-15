// 알림 서비스 — 신규 상품 알림(푸시).
//
// 🔴 **다른 서비스의 저장소를 직접 보지 않는다**(FR-023a). 상품·사용자·동의는 전부 그 주인 서비스의
//    내부 API 로 물어본다. 그래서 여기 JPA 는 자기 테이블(기기 등록·알림 이력)만 다룬다.
//
// ⚠️ 푸시 제공자 SDK 는 **Jackson 2 를 끌고 온다**(research.md R9). 이 서비스의 클래스패스에서 멈추므로
//    괜찮지만, 절대 common/* 로 올리지 말 것 — 올리면 전 서비스로 번진다.
plugins {
    // io.spring.dependency-management 는 루트 subprojects 가 준다. 여기 있는 boot 플러그인이
    // "이 모듈은 배포 단위(bootJar)"라는 선언이다 — 라이브러리 모듈에는 없어야 한다.
    id("org.springframework.boot")
}
dependencies {
    // 조립 지점 — 부트 애플리케이션·보안 설정·마이그레이션·통합 테스트만 여기 둔다. 도메인은 아래 두 모듈에 있다.
    implementation(project(":notification-app:notification-core"))
    implementation(project(":notification-app:notification-admin"))
    implementation(project(":configuration:web"))
    implementation(project(":configuration:persistence"))
    implementation(project(":configuration:security"))
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    // 토큰 모드(app.auth.mode=token) — 게이트웨이가 신원 헤더를 주입하지 않으므로 토큰을 직접 검증한다.
    // configuration:security 는 이 둘을 compileOnly 로만 갖는다 → **쓰는 서비스가 제공해야** NimbusTokenVerifier·
    // Redis 취소/세대 저장소가 뜬다. 빠뜨리면 스캔 도중 NoClassDefFoundError 로 기동이 죽는다(#34).
    // ⚠️ jjwt 를 쓰지 말 것 — Jackson 2 를 끌고 온다(#14). 추가 전후 runtimeClasspath 의 jackson 목록 동일(2026-09-11 확인).
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.security:spring-security-oauth2-jose")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-kafka")
    // ⚠️ Redis 용 Testcontainers 모듈은 없다(#15) — GenericContainer("redis:8") + @ServiceConnection(name = "redis").
}

tasks.withType<Test> {
    // 🔴 테스트 중에 스케줄러가 스스로 스캔을 돌리면, 테스트가 스텁한 피드·수신 대상을 **동시에** 소비해
    //    "알림 1건" 단언이 순서에 따라 흔들린다. 첫 주기를 테스트가 끝날 때까지 미룬다.
    //    src/test/resources/application.properties 로 주지 않는 이유: main 의 파일을 통째로 가린다(#34).
    environment("NOTIFICATION_SCAN_INITIAL_DELAY", "PT24H")
    // 관리자 API(/internal/v1/admin/**)의 서비스 키(ServiceKeyFilter) — 운영과 같은 주입 경로(환경변수). 테스트 전용 값.
    // ⚠️ 빠뜨리면 관리자 API 테스트가 전부 403 이 된다(필터는 빈 키를 fail-closed 로 거부).
    environment("SERVICE_API_KEY", "test-only-service-key")
    // Kafka 주소는 TestcontainersConfiguration 의 컨테이너(@ServiceConnection)가 덮어쓴다. 이 값은 공통 설정의
    // ${KAFKA_BOOTSTRAP_SERVERS} 자리표시자를 채우는 용도일 뿐이다 — 없으면 "Could not resolve placeholder" 로 죽는다.
    environment("KAFKA_BOOTSTRAP_SERVERS", "replaced-by-testcontainers:9092")
}
