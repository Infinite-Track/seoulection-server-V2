// identity 의 본체 + 조립 지점 — 사용자 데이터·프로필(user), 법적 동의(legal), 부트 애플리케이션·SecurityConfig·마이그레이션.
// (2026-09-17 identity-user · identity-legal · identity-app 을 합쳤다.)
//
// 🔴 identity-auth 에 의존하고, auth 가 정의한 UserAccountPort 를 구현한다(user.adapter.out.auth).
//    auth 는 이 모듈을 모른다 — 합치기 전 auth → user 의존을 포트로 뒤집어 순환을 끊었다.
plugins {
    // io.spring.dependency-management 는 루트 subprojects 가 준다. 여기 있는 boot 플러그인이
    // "이 모듈은 배포 단위(bootJar)"라는 선언이다 — 라이브러리 모듈에는 없어야 한다.
    id("org.springframework.boot")
}
// identity 는 자기 마이그레이션(db/migration/V1__identity_baseline.sql)을 갖는다.
// main 에서는 아직 끈다 — 저장소를 api-server 와 공유하는 동안 스키마 주인은 하나여야 한다(#16c).
// 테스트는 각자 컨테이너를 쓰므로 켜도 안전하고, 그래야 마이그레이션이 실제로 검증된다.
//
// ⚠️ src/test/resources/application.properties 로 설정하지 말 것 — 이름이 같으면 main 것을 **통째로 가린다**
//    (병합 아님). DB·JWT·CORS 가 전부 사라져 "Could not resolve placeholder" 로 죽는다(2026-09-02 실측).
tasks.withType<Test> {
    // 🔴 테스트는 **마이그레이션이 만든 스키마**를 validate 한다 — 엔티티로 만들면(create-drop)
    //    마이그레이션이 틀려도 통과한다(likely-mistakes #26). 실제로 create-drop 에서는
    //    ON CONFLICT 가 기대는 유일 제약이 없어 동의 저장이 죽었다(2026-09-02).
    environment("SPRING_FLYWAY_ENABLED", "true")
    // 내부 API(/internal/**)의 서비스 키 — 운영과 같은 주입 경로(환경변수)를 태운다. 테스트 전용 값.
    // ⚠️ 빠뜨리면 내부 API 테스트가 전부 403 이 된다(ServiceKeyFilter 는 빈 키를 fail-closed 로 거부).
    environment("SERVICE_API_KEY", "test-only-service-key")
    // Kafka 주소는 TestcontainersConfiguration 의 컨테이너(@ServiceConnection)가 덮어쓴다. 이 값은 공통 설정의
    // ${KAFKA_BOOTSTRAP_SERVERS} 자리표시자를 채우는 용도일 뿐이다 — 없으면 컨텍스트가 "Could not resolve placeholder" 로 죽는다.
    environment("KAFKA_BOOTSTRAP_SERVERS", "replaced-by-testcontainers:9092")
    // 테스트는 릴레이를 직접 부른다. 백그라운드 회차가 같은 행을 먼저 잠그면 단언이 흔들린다.
    environment("IDENTITY_OUTBOX_RELAY_ENABLED", "false")
}

dependencies {
    implementation(project(":identity-app:identity-auth"))
    // common·configuration:security 는 auth 가 api 로 물려준다. configuration:web(예외 핸들러 부모)·persistence(BaseEntity·JPA 감사)는 직접 쓴다.
    implementation(project(":configuration:web"))
    implementation(project(":configuration:persistence"))
    // 회원 탈퇴 이벤트 발행(outbox 릴레이). 공통 기본값(acks=all·멱등성)을 쓰려면 application.properties 의 import 도 필요하다.
    implementation(project(":configuration:kafka"))
    // ⚠️ auth 가 compileOnly 로 선언한 스타터는 여기서 실제로 제공해야 한다.
    //    빠뜨리면 컴파일은 되고 런타임에 NoClassDefFoundError 가 난다.
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.security:spring-security-oauth2-jose")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-kafka")
}
